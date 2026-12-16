/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Codex <codex@openai.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.endtoend.support

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.github.roamswent.roam.data.GuideCaptureSender
import com.github.roamswent.roam.data.ScanLocationSource
import com.github.roamswent.roam.model.ai.GeminiClient
import com.github.roamswent.roam.model.ai.GuideRepositoryImpl
import com.github.roamswent.roam.model.ai.ImagePayload
import com.github.roamswent.roam.model.ai.ImagePreparer
import com.github.roamswent.roam.model.ai.ImageScreen
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.ai.NetworkUnavailableException
import com.github.roamswent.roam.model.ai.ScreenVerdict
import com.github.roamswent.roam.model.interests.SharedPreferencesUserInterestsRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationProvider
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import com.github.roamswent.roam.repository.CaptureSender
import com.github.roamswent.roam.ui.permission.LocationPermissionController
import com.github.roamswent.roam.ui.permission.LocationPermissionState
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

/*
 * Fakes for discovering a monument: the device location and the remote AI services the scan
 * pipeline calls. The real capture sender and guide repository still run on top of them, so a
 * journey covers image preparation and the whole guide pipeline without reaching Gemini.
 */

/** Fixed position of the fake device, returned by [FakeLocationProvider]. */
val DEVICE_LOCATION = Coordinates(48.85837, 2.29448)

class FakeDiscoveryServices(
    val gemini: ScriptedGeminiClient = ScriptedGeminiClient(),
    val imageScreen: ScriptedImageScreen = ScriptedImageScreen(),
    private val galleryImageUri: Uri? = null,
) {
  // Fixed coordinates make the guide request predictable and protect the user's real location.
  val locationProvider = FakeLocationProvider()
  // Keep the real repository so the test covers image preparation and the full guide pipeline.
  // Its remote image screening, Gemini, and location services use the fakes below.
  private val repository =
      GuideRepositoryImpl(
          imagePreparer = ImagePreparer(),
          imageScreen = imageScreen,
          geminiClient = gemini,
          locationProvider = locationProvider,
          pause = {},
      )

  private fun productionSender(locationSource: ScanLocationSource) =
      GuideCaptureSender(
          context = ApplicationProvider.getApplicationContext(),
          guideRepository = repository,
          userInterestsRepository =
              SharedPreferencesUserInterestsRepository(ApplicationProvider.getApplicationContext()),
          locationSource = locationSource,
      )

  private val cameraSender = productionSender(ScanLocationSource.forScan(isGalleryImage = false))
  private val gallerySender = productionSender(ScanLocationSource.forScan(isGalleryImage = true))

  // The production senders read the photo and pass it to the real repository. The app injects a
  // single sender for every scan, so the gallery photo goes to the one located by its EXIF
  // metadata, as ScanReviewRoute chooses in production.
  val captureSender: CaptureSender =
      object : CaptureSender {
        override suspend fun prepare(uri: Uri) = senderFor(uri).prepare(uri)

        override suspend fun send(uri: Uri): Result<MonumentGuide> = senderFor(uri).send(uri)

        private fun senderFor(uri: Uri) =
            if (uri.toString() == galleryImageUri?.toString()) gallerySender else cameraSender
      }
}

/**
 * Fake image-screening service.
 *
 * It rejects the first photo and accepts every later photo. This lets the journey test both the
 * not-a-monument message and guide generation.
 */
class ScriptedImageScreen(private val rejectFirst: Boolean = true) : ImageScreen {
  private val callCount = AtomicInteger()
  val images = java.util.concurrent.CopyOnWriteArrayList<ImagePayload>()
  val calls: Int
    get() = callCount.get()

  override suspend fun screen(image: ImagePayload): ScreenVerdict {
    // Save the image so the test can compare it with the photo captured by the camera.
    images += image
    val call = callCount.incrementAndGet()
    val isMonument = !rejectFirst || call > 1
    return ScreenVerdict(
        isMonument = isMonument,
        injectionSuspected = false,
        reason = if (isMonument) "test monument" else "no monument in test image",
    )
  }
}

/** Returns fixed coordinates and counts how often the guide pipeline requests them. */
class FakeLocationProvider : LocationProvider {
  private val callCount = AtomicInteger()
  val calls: Int
    get() = callCount.get()

  override suspend fun currentCoordinates(): Coordinates? {
    callCount.incrementAndGet()
    return DEVICE_LOCATION
  }
}

/**
 * Fake Gemini service with a fixed sequence of replies:
 * - the first call fails, to test the network error;
 * - the second call waits, to test cancellation;
 * - later calls return a guide for the Eiffel Tower.
 */
class ScriptedGeminiClient(
    private val failFirstCall: Boolean = true,
    private val cancelSecondCall: Boolean = true,
    private val guideReplies: List<String> = listOf(GUIDE_REPLY),
) : GeminiClient {
  private val callCount = AtomicInteger()
  val prompts = java.util.concurrent.CopyOnWriteArrayList<String>()
  private val cancellationGate = CompletableDeferred<Unit>()
  val secondCallStarted = CompletableDeferred<Unit>()
  val secondCallCancelled = CompletableDeferred<Unit>()
  val calls: Int
    get() = callCount.get()

  override suspend fun generate(
      prompt: String,
      image: ImagePayload,
  ): String {
    // Save each prompt so the test can check that it includes the fake precise location.
    val call = callCount.incrementAndGet().also { prompts += prompt }
    if (failFirstCall && call == 1) {
      throw NetworkUnavailableException()
    }
    if (cancelSecondCall && call == 2) {
      secondCallStarted.complete(Unit)

      try {
        cancellationGate.await()
      } catch (e: CancellationException) {
        secondCallCancelled.complete(Unit)
        throw e
      }
    }
    val successfulCall = call - if (failFirstCall) 1 else 0
    return guideReplies.getOrElse(successfulCall - 1) { guideReplies.last() }
  }

  companion object {
    private const val GUIDE_REPLY =
        """{"monumentName":"Eiffel Tower","confidence":0.92,"history":"Built in 1889.","facts":["It grew taller in summer."],"culture":"A symbol of Paris.","language":"en","monumentLatitude":48.8584,"monumentLongitude":2.2945}"""
  }
}

class GrantedLocationPermissionController : LocationPermissionController {
  override val state =
      MutableStateFlow(
          LocationPermissionState(
              isGranted = true,
              decision = LocationPermissionDecision.GRANTED,
          )
      )

  override fun hasPermission(): Boolean = true

  override fun refreshPermissionState() = Unit

  override fun requestPermission() = Unit
}
