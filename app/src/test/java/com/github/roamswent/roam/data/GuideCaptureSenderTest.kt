/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.github.roamswent.roam.model.ai.DiscoveryRequest
import com.github.roamswent.roam.model.ai.ImagePayload
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.ai.MonumentGuideRepository
import com.github.roamswent.roam.model.ai.MonumentNotIdentifiedException
import com.github.roamswent.roam.model.ai.RejectedImageException
import com.github.roamswent.roam.model.ai.RejectionReason
import com.github.roamswent.roam.model.interests.UserInterestsRepository
import com.github.roamswent.roam.model.interests.UserInterestsState
import com.github.roamswent.roam.model.location.Coordinates
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GuideCaptureSenderTest {
  private val context = mockk<Context>()
  private val contentResolver = mockk<ContentResolver>()
  private val uri = Uri.parse("content://example/capture.jpg")
  private val bytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
  private val guide =
      MonumentGuide(
          monumentName = "Eiffel Tower",
          confidence = 0.95,
          history = "Built in 1889.",
          facts = listOf("330 meters tall"),
          culture = "Symbol of Paris.",
          language = "en",
      )

  @Before
  fun setUp() {
    every { context.contentResolver } returns contentResolver
    every { contentResolver.getType(uri) } returns null
  }

  @Test
  fun sendReadsBytesAndReturnsTheGuide() = runTest {
    every { contentResolver.getType(uri) } returns "image/jpeg"
    val repository = FakeMonumentGuideRepository { guide }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            FakeUserInterestsRepository(),
            readBytes = { bytes },
            preparePhoto = ::ImagePayload,
        )

    val result = sender.send(uri)

    assertEquals(Result.success(guide), result)
    val request = requireNotNull(repository.lastRequest)
    assertEquals("image/jpeg", request.image.mimeType)
    assertTrue(request.image.bytes.contentEquals(bytes))
    assertNull(request.location)
    assertTrue(request.preferences.interests.isEmpty())
  }

  @Test
  fun cameraScanLetsThePipelineAskTheDeviceAndNeverReadsPhotoMetadata() = runTest {
    val repository = FakeMonumentGuideRepository { guide }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            FakeUserInterestsRepository(),
            readBytes = { bytes },
            preparePhoto = ::ImagePayload,
            readPhotoLocation = { error("A camera scan must not read photo metadata") },
        )

    assertTrue(sender.send(uri).isSuccess)

    val request = requireNotNull(repository.lastRequest)
    assertNull(request.location)
    assertTrue(request.useDeviceLocation)
  }

  @Test
  fun galleryScanUsesThePhotoLocationAndNeverTheDevice() = runTest {
    val photoLocation = Coordinates(48.8584, 2.2945)
    val repository = FakeMonumentGuideRepository { guide }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            FakeUserInterestsRepository(),
            readBytes = { bytes },
            preparePhoto = ::ImagePayload,
            locationSource = ScanLocationSource.PHOTO_METADATA,
            readPhotoLocation = { photoLocation },
        )

    assertTrue(sender.send(uri).isSuccess)

    val request = requireNotNull(repository.lastRequest)
    assertEquals(photoLocation, request.location)
    assertFalse(request.useDeviceLocation)
  }

  @Test
  fun galleryScanWithoutPhotoLocationHasNoLocationAndNeverTheDevice() = runTest {
    val repository = FakeMonumentGuideRepository { guide }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            FakeUserInterestsRepository(),
            readBytes = { bytes },
            preparePhoto = ::ImagePayload,
            locationSource = ScanLocationSource.PHOTO_METADATA,
            readPhotoLocation = { null },
        )

    assertTrue(sender.send(uri).isSuccess)

    val request = requireNotNull(repository.lastRequest)
    assertNull(request.location)
    assertFalse(request.useDeviceLocation)
  }

  @Test
  fun galleryScanReadsTheLocationFromTheBytesItSends() = runTest {
    var readFrom: ByteArray? = null
    val repository = FakeMonumentGuideRepository { guide }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            FakeUserInterestsRepository(),
            readBytes = { bytes },
            preparePhoto = ::ImagePayload,
            locationSource = ScanLocationSource.PHOTO_METADATA,
            readPhotoLocation = {
              readFrom = it
              null
            },
        )

    sender.send(uri)

    assertTrue(requireNotNull(readFrom).contentEquals(bytes))
    assertTrue(requireNotNull(repository.lastRequest).image.bytes.contentEquals(bytes))
  }

  @Test
  fun sendForwardsPngMimeTypeFromContentResolver() = runTest {
    val pngUri = Uri.parse("content://example/image.png")
    every { contentResolver.getType(pngUri) } returns "image/png"
    val repository = FakeMonumentGuideRepository { guide }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            FakeUserInterestsRepository(),
            readBytes = { bytes },
            preparePhoto = ::ImagePayload,
        )

    val result = sender.send(pngUri)

    assertEquals(Result.success(guide), result)
    assertEquals("image/png", requireNotNull(repository.lastRequest).image.mimeType)
  }

  @Test
  fun sendForwardsJpegMimeTypeFromContentResolver() = runTest {
    every { contentResolver.getType(uri) } returns "image/jpeg"
    val repository = FakeMonumentGuideRepository { guide }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            FakeUserInterestsRepository(),
            readBytes = { bytes },
            preparePhoto = ::ImagePayload,
        )

    sender.send(uri)

    assertEquals("image/jpeg", requireNotNull(repository.lastRequest).image.mimeType)
  }

  @Test
  fun sendFallsBackToJpegWhenMimeTypeIsUnavailable() = runTest {
    every { contentResolver.getType(uri) } returns null
    val repository = FakeMonumentGuideRepository { guide }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            FakeUserInterestsRepository(),
            readBytes = { bytes },
            preparePhoto = ::ImagePayload,
        )

    sender.send(uri)

    assertEquals("image/jpeg", requireNotNull(repository.lastRequest).image.mimeType)
  }

  @Test
  fun sendDetectsPngMimeTypeWhenContentResolverTypeIsUnavailable() = runTest {
    val pngUri = Uri.parse("content://example/image.png")
    val pngBytes =
        byteArrayOf(
            0x89.toByte(),
            0x50,
            0x4E,
            0x47,
            0x0D,
            0x0A,
            0x1A,
            0x0A,
        ) + ByteArray(16)
    every { contentResolver.getType(pngUri) } returns null
    val repository = FakeMonumentGuideRepository { guide }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            FakeUserInterestsRepository(),
            readBytes = { pngBytes },
            preparePhoto = ::ImagePayload,
        )

    sender.send(pngUri)

    val image = requireNotNull(repository.lastRequest).image
    assertEquals("image/png", image.mimeType)
    assertTrue(image.bytes.contentEquals(pngBytes))
  }

  @Test
  fun sendReturnsFailureWhenImageFormatIsUnknown() = runTest {
    val uri = Uri.parse("content://example/invalid")
    val invalidBytes = byteArrayOf(1, 2, 3, 4)

    every { contentResolver.getType(uri) } returns null

    val repository = FakeMonumentGuideRepository { guide }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            FakeUserInterestsRepository(),
            readBytes = { invalidBytes },
            preparePhoto = ::ImagePayload,
        )

    val result = sender.send(uri)

    assertTrue(result.isFailure)
    val exception = result.exceptionOrNull()
    assertTrue(exception is IOException)
    assertEquals("Unsupported image format", exception?.message)
  }

  @Test
  fun sendIncludesRepositoryInterestsInTheDiscoveryRequest() = runTest {
    val interestsRepository = FakeUserInterestsRepository(listOf("art", "architecture"))
    val repository = FakeMonumentGuideRepository { guide }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            userInterestsRepository = interestsRepository,
            readBytes = { bytes },
            preparePhoto = ::ImagePayload,
        )

    sender.send(uri)

    assertEquals(
        listOf("art", "architecture"),
        requireNotNull(repository.lastRequest).preferences.interests,
    )
  }

  @Test
  fun sendWrapsAThrownDiscoveryExceptionAsFailure() = runTest {
    val repository = FakeMonumentGuideRepository { throw MonumentNotIdentifiedException() }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            FakeUserInterestsRepository(),
            readBytes = { bytes },
            preparePhoto = ::ImagePayload,
        )

    val result = sender.send(uri)

    assertTrue(result.isFailure)
    assertTrue(result.exceptionOrNull() is MonumentNotIdentifiedException)
  }

  @Test
  fun sendRethrowsCancellationExceptionInsteadOfWrappingIt() = runTest {
    val repository = FakeMonumentGuideRepository { throw CancellationException("cancelled") }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            FakeUserInterestsRepository(),
            readBytes = { bytes },
            preparePhoto = ::ImagePayload,
        )

    var caught: CancellationException? = null
    try {
      sender.send(uri)
    } catch (e: CancellationException) {
      caught = e
    }

    assertNotNull(caught)
  }

  @Test
  fun sendReusesThePhotoPreparedAhead() = runTest {
    val repository = FakeMonumentGuideRepository { guide }
    val photo = CountingPhoto()
    val sender = countingSender(repository, photo)

    sender.prepare(uri)
    assertNull(repository.lastRequest)
    assertTrue(sender.send(uri).isSuccess)

    assertEquals(1, photo.reads)
    assertEquals(1, photo.preparations)
    val request = requireNotNull(repository.lastRequest)
    assertEquals(photo.prepared, request.image)
    assertTrue(request.isImagePrepared)
  }

  @Test
  fun sendWithoutPreparationPreparesThePhotoItself() = runTest {
    val repository = FakeMonumentGuideRepository { guide }
    val photo = CountingPhoto()

    assertTrue(countingSender(repository, photo).send(uri).isSuccess)

    assertEquals(1, photo.preparations)
    assertEquals(photo.prepared, requireNotNull(repository.lastRequest).image)
  }

  @Test
  fun retryingAFailedScanDoesNotPrepareThePhotoAgain() = runTest {
    var fail = true
    val repository = FakeMonumentGuideRepository {
      if (fail) throw MonumentNotIdentifiedException() else guide
    }
    val photo = CountingPhoto()
    val sender = countingSender(repository, photo)

    assertTrue(sender.send(uri).isFailure)
    fail = false
    assertTrue(sender.send(uri).isSuccess)

    assertEquals(1, photo.reads)
    assertEquals(1, photo.preparations)
  }

  @Test
  fun sendStartedDuringThePreparationWaitsForItsResult() = runTest {
    val repository = FakeMonumentGuideRepository { guide }
    val photo = CountingPhoto()
    val sender = countingSender(repository, photo)

    // The preparation holds the lock but has not run yet: its dispatcher is still queued.
    val preparation = launch(start = CoroutineStart.UNDISPATCHED) { sender.prepare(uri) }
    val result = async(start = CoroutineStart.UNDISPATCHED) { sender.send(uri) }
    assertEquals(0, photo.preparations)
    assertFalse(result.isCompleted)
    advanceUntilIdle()

    assertTrue(preparation.isCompleted)
    assertTrue(result.await().isSuccess)
    assertEquals(1, photo.preparations)
  }

  @Test
  fun sendStillWorksAfterACancelledPreparation() = runTest {
    val photo = CountingPhoto()
    val sender = countingSender(FakeMonumentGuideRepository { guide }, photo)

    val preparation = launch(start = CoroutineStart.UNDISPATCHED) { sender.prepare(uri) }
    preparation.cancel()
    runCurrent()
    assertTrue(preparation.isCancelled)
    assertEquals(0, photo.preparations)

    assertTrue(sender.send(uri).isSuccess)
    assertEquals(1, photo.preparations)
  }

  @Test
  fun aFailedPreparationIsSilentAndSendReportsTheFailure() = runTest {
    val repository = FakeMonumentGuideRepository { guide }
    val photo = CountingPhoto()
    val rejection = RejectedImageException(RejectionReason.Undecodable)
    photo.failure = rejection
    val sender = countingSender(repository, photo)

    sender.prepare(uri)
    val failed = sender.send(uri)

    assertEquals(
        RejectionReason.Undecodable,
        (failed.exceptionOrNull() as RejectedImageException).reason,
    )
    assertNull(repository.lastRequest)

    photo.failure = null
    assertTrue(sender.send(uri).isSuccess)
    assertEquals(3, photo.preparations)
  }

  @Test
  fun anotherPhotoIsNeverSentWithThePreviousPreparation() = runTest {
    val otherUri = Uri.parse("content://example/other.jpg")
    every { contentResolver.getType(otherUri) } returns "image/png"
    val repository = FakeMonumentGuideRepository { guide }
    val sender =
        GuideCaptureSender(
            context,
            repository,
            FakeUserInterestsRepository(),
            readBytes = { if (it == otherUri) byteArrayOf(9) else bytes },
            preparePhoto = ::ImagePayload,
        )

    sender.prepare(uri)
    sender.send(otherUri)

    assertEquals(
        ImagePayload(byteArrayOf(9), "image/png"),
        requireNotNull(repository.lastRequest).image,
    )
  }

  @Test
  fun galleryScanKeepsThePhotoLocationFoundWhilePreparing() = runTest {
    val photoLocation = Coordinates(48.8584, 2.2945)
    val repository = FakeMonumentGuideRepository { guide }
    val photo = CountingPhoto()
    val sender =
        countingSender(repository, photo, ScanLocationSource.PHOTO_METADATA) { raw ->
          // Only the raw bytes hold the metadata.
          photoLocation.takeIf { raw.contentEquals(bytes) }
        }

    sender.prepare(uri)
    sender.send(uri)

    val request = requireNotNull(repository.lastRequest)
    assertEquals(photoLocation, request.location)
    assertFalse(request.useDeviceLocation)
  }

  @Test
  fun interestsChosenAfterThePreparationAreSent() = runTest {
    val interests = FakeUserInterestsRepository()
    val repository = FakeMonumentGuideRepository { guide }
    val sender = countingSender(repository, CountingPhoto(), interests = interests)

    sender.prepare(uri)
    interests.saveInterests(listOf("art"))
    sender.send(uri)

    assertEquals(listOf("art"), requireNotNull(repository.lastRequest).preferences.interests)
  }

  /** A photo counting how often it is read and prepared; [failure] makes the preparation fail. */
  private inner class CountingPhoto {
    val prepared = ImagePayload(byteArrayOf(7), "image/jpeg")
    var reads = 0
    var preparations = 0
    var failure: Exception? = null

    fun read(): ByteArray {
      reads++
      return bytes
    }

    fun prepare(): ImagePayload {
      preparations++
      failure?.let { throw it }
      return prepared
    }
  }

  private fun TestScope.countingSender(
      repository: MonumentGuideRepository,
      photo: CountingPhoto,
      locationSource: ScanLocationSource = ScanLocationSource.DEVICE,
      interests: UserInterestsRepository = FakeUserInterestsRepository(),
      readPhotoLocation: (ByteArray) -> Coordinates? = { null },
  ) =
      GuideCaptureSender(
          context,
          repository,
          interests,
          readBytes = { photo.read() },
          locationSource = locationSource,
          readPhotoLocation = readPhotoLocation,
          preparePhoto = { _, _ -> photo.prepare() },
          dispatcher = StandardTestDispatcher(testScheduler),
      )

  private class FakeUserInterestsRepository(private var interests: List<String> = emptyList()) :
      UserInterestsRepository {
    override fun getUserInterests() = UserInterestsState(hasBeenAsked = true, interests = interests)

    override fun updateInterests(interests: List<String>) {
      this.interests = interests
    }

    override fun saveInterests(interests: List<String>) {
      this.interests = interests
    }

    override fun skipInterests() {
      interests = emptyList()
    }
  }

  private class FakeMonumentGuideRepository(private val result: () -> MonumentGuide) :
      MonumentGuideRepository {
    var lastRequest: DiscoveryRequest? = null

    override suspend fun guideFor(request: DiscoveryRequest): MonumentGuide {
      lastRequest = request
      return result()
    }
  }
}
