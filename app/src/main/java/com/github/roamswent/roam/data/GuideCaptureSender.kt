// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.github.roamswent.roam.model.ai.DiscoveryRequest
import com.github.roamswent.roam.model.ai.ImagePayload
import com.github.roamswent.roam.model.ai.ImagePreparer
import com.github.roamswent.roam.model.ai.ImageValidator
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.ai.MonumentGuideRepository
import com.github.roamswent.roam.model.ai.UserPreferences
import com.github.roamswent.roam.model.interests.UserInterestsRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.ExifLocationReader
import com.github.roamswent.roam.repository.CaptureSender
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Sends the captured photo through the AI discovery pipeline. [readBytes] is injectable so tests
 * don't need a real [Context]/content resolver.
 *
 * The observed location depends on [locationSource]. For [ScanLocationSource.DEVICE] the pipeline
 * asks the device for its current position. For [ScanLocationSource.PHOTO_METADATA] it is only the
 * position [readPhotoLocation] finds in the photo's own bytes, or none: the device is never asked.
 *
 * The latest photo is read and prepared once, on [dispatcher], by whichever of [prepare] and [send]
 * comes first, then reused by later sends. Only the prepared photo is kept, not the raw one, and a
 * failed preparation is not kept, so the next call tries again.
 *
 * @param preparePhoto Checks and re-encodes the raw bytes with their MIME type, as
 *   [ImagePreparer.prepare] does. The pipeline relies on it and does not prepare the photo again.
 */
class GuideCaptureSender(
    private val context: Context,
    private val guideRepository: MonumentGuideRepository,
    private val userInterestsRepository: UserInterestsRepository,
    private val readBytes: (Uri) -> ByteArray = { uri ->
      checkNotNull(context.contentResolver.openInputStream(uri)) { "cannot open $uri" }
          .use { it.readBytes() }
    },
    private val locationSource: ScanLocationSource = ScanLocationSource.DEVICE,
    private val readPhotoLocation: (ByteArray) -> Coordinates? = ExifLocationReader::read,
    private val preparePhoto: (ByteArray, String) -> ImagePayload = ImagePreparer()::prepare,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : CaptureSender {

  private class PreparedCapture(
      val uri: Uri,
      val photo: ImagePayload,
      val photoLocation: Coordinates?,
  )

  private val fromPhotoMetadata = locationSource == ScanLocationSource.PHOTO_METADATA

  /**
   * Held while preparing, so a send started meanwhile waits for the result instead of redoing it.
   */
  private val preparationMutex = Mutex()
  private var preparedCapture: PreparedCapture? = null

  override suspend fun prepare(uri: Uri) {
    try {
      preparedCapture(uri)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      // Not an error for the user yet: send() prepares the photo again and reports the failure.
      Log.w(TAG, "Could not prepare the photo ahead of the scan", e)
    }
  }

  private suspend fun preparedCapture(uri: Uri): PreparedCapture = preparationMutex.withLock {
    preparedCapture?.takeIf { it.uri == uri }
        ?: withContext(dispatcher) { readAndPrepare(uri) }.also { preparedCapture = it }
  }

  private fun readAndPrepare(uri: Uri): PreparedCapture {
    val bytes = readBytes(uri)
    val mimeType =
        context.contentResolver.getType(uri)
            ?: ImageValidator.detectFormat(bytes)?.mimeType
            ?: throw IOException("Unsupported image format")
    return PreparedCapture(
        uri = uri,
        photo = preparePhoto(bytes, mimeType),
        // Read from the raw bytes: preparing the photo drops its metadata.
        photoLocation = if (fromPhotoMetadata) readPhotoLocation(bytes) else null,
    )
  }

  override suspend fun send(uri: Uri): Result<MonumentGuide> =
      try {
        val capture = preparedCapture(uri)
        Result.success(
            guideRepository.guideFor(
                DiscoveryRequest(
                    image = capture.photo,
                    location = capture.photoLocation,
                    preferences =
                        UserPreferences(
                            language = Locale.getDefault().language,
                            interests = userInterestsRepository.getUserInterests().interests,
                        ),
                    useDeviceLocation = !fromPhotoMetadata,
                    isImagePrepared = true,
                )
            )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }

  private companion object {
    const val TAG = "GuideCaptureSender"
  }
}
