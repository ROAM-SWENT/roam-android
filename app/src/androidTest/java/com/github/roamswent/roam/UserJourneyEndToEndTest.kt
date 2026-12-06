/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Codex <codex@openai.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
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
import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.authentication.AuthenticatedUser
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.interests.SharedPreferencesUserInterestsRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationProvider
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import com.github.roamswent.roam.model.permission.SharedPreferencesLocationPermissionDecisionRepository
import com.github.roamswent.roam.repository.CaptureSender
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.authentication.SignInViewModel
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** How long the journey keeps tapping the shutter before it fails. */
private const val CAPTURE_TIMEOUT_MILLIS = 30_000L

/** How long one shutter tap may take to open the photo review screen. */
private const val CAPTURE_RETRY_MILLIS = 3_000L

/**
 * Tests one user journey with Roam's real screens and navigation. The test uses Android's
 * permission dialogs and fake sign-in and AI services.
 */
@RunWith(AndroidJUnit4::class)
class UserJourneyEndToEndTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  // Roam saves the result of the location permission prompt here.
  private val locationPermissionDecisions =
      SharedPreferencesLocationPermissionDecisionRepository(
          ApplicationProvider.getApplicationContext()
      )
  private var latestCapturedPhoto: File? = null
  private val permissionControllerPackages =
      listOf(
          PERMISSION_CONTROLLER_PACKAGE,
          "com.google.android.permissioncontroller",
          "com.google.android.packageinstaller",
          "com.google.android.packageinstaller",
      )
  private val allowResourceNames =
      listOf(
          "permission_allow_foreground_only_button",
          "permission_allow_one_time_button",
          "permission_allow_button",
      )
  // Set once the interests prompt is answered or loading is known to have started, so later
  // validate taps skip the prompt poll.
  private var interestsPromptHandled = false

  private fun captureFiles(): List<File> {
    val directory = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "captures")

    return directory.listFiles()?.filter {
      it.isFile && it.name.startsWith("capture_") && it.extension == "jpg"
    } ?: emptyList()
  }

  @After
  fun clearLocationPermissionDecision() {
    // Remove saved permission data so it cannot affect another test.
    ApplicationProvider.getApplicationContext<Context>()
        .getSharedPreferences("location_permission", Context.MODE_PRIVATE)
        .edit()
        .clear()
        .commit()
  }

  @Test
  fun userCanSignInCaptureRetryCancelAndViewGuide() {
    // The app screens and navigation are real. These fakes replace sign-in and remote AI services.
    val services = FakeDiscoveryServices()
    val auth = FakeFirebaseSignIn()
    val authViewModel = SignInViewModel(FakeAuthRepository())

    // Show the real app. The sign-in callback skips the Google account dialog. The real capture
    // sender and guide repository still run, but their outside services are fakes.
    composeTestRule.runOnUiThread {
      composeTestRule.activity.setContent {
        SampleAppTheme {
          RoamApp(
              authViewModel = authViewModel,
              testOverrides =
                  RoamAppTestOverrides(
                      captureSender = services.captureSender,
                      savedGuideRepository = FakeSavedGuideRepository(),
                      // Simulate successful sign-in without Firebase, then request permission
                      // through the app's real Android permission controller.
                      onSignInClick = { onSignedIn ->
                        auth.signIn()
                        onSignedIn()
                      },
                      onSignedIn = { it.requestPermission() },
                  ),
          )
        }
      }
    }

    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.sign_in_title))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.sign_in_google_button))
        .performClick()
    assertEquals(1, auth.signInCalls)

    // Permissions and the saved choice start empty. Sign-in opens the real Android location
    // prompt. Choose precise location, then check Android's grants and Roam's saved choice.
    acceptPreciseLocationPermission()
    acceptPermissionDialogIfVisible()
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      locationPermissionDecisions.getDecision() == LocationPermissionDecision.GRANTED
    }
    assertEquals(LocationPermissionDecision.GRANTED, locationPermissionDecisions.getDecision())
    assertPermissionGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
    assertPermissionGranted(Manifest.permission.ACCESS_FINE_LOCATION)
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    // Both the camera's close button and Android's Back button should return to Home.
    enterCapture()
    composeTestRule.onNodeWithTag(C.Tag.scan_close_button).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    enterCapture()
    pressSystemBack()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    // Take a photo, choose Retake, and confirm. The app should return to the camera.
    enterCapture()
    capturePhoto()
    composeTestRule.onNodeWithTag(C.Tag.scan_retake_button).performClick()
    waitAndAssertDisplayed(C.Tag.scan_retake_dialog)
    composeTestRule.onNodeWithTag(C.Tag.scan_retake_confirm).performClick()
    waitAndAssertDisplayed(C.Tag.scan_camera_screen)

    // The first fake screen says this photo is not a monument. Check the error message and make
    // sure no location or guide request was made. Cancel should return to the camera.
    capturePhoto()
    val rejectedPhoto = readCapturedPhoto()
    composeTestRule.onNodeWithTag(C.Tag.scan_validate_button).performClick()
    skipInterestsPromptIfShown()
    val notMonumentError = composeTestRule.activity.getString(R.string.loading_error_not_identified)
    waitForLoadingTerminalState(notMonumentError)
    composeTestRule.onNodeWithText(notMonumentError).assertIsDisplayed()
    assertEquals(1, services.imageScreen.calls)
    assertPhotoWasScreened(services, 0, rejectedPhoto)
    assertEquals(0, services.gemini.calls)
    assertEquals(0, services.locationProvider.calls)
    composeTestRule.onNodeWithTag(C.Tag.loading_screen_cancel_button).performClick()
    waitAndAssertDisplayed(C.Tag.scan_camera_screen)

    // The next photo passes screening. The first fake Gemini call fails with a network error.
    // Check the error message, captured photo, and location in the guide request.
    capturePhoto()
    val networkFailurePhoto = readCapturedPhoto()
    composeTestRule.onNodeWithTag(C.Tag.scan_validate_button).performClick()
    skipInterestsPromptIfShown()
    val networkError = composeTestRule.activity.getString(R.string.loading_error_network)
    waitForLoadingTerminalState(networkError)
    composeTestRule.onNodeWithText(networkError).assertIsDisplayed()
    assertEquals(1, services.gemini.calls)
    assertEquals(2, services.imageScreen.calls)
    assertPhotoWasScreened(services, 1, networkFailurePhoto)
    assertEquals(1, services.locationProvider.calls)
    assertGuideRequestIncludedPreciseLocation(services, 0)

    // The second fake Gemini call waits until it is cancelled. Press Cancel on the loading screen
    // and check that the app returns to the camera and stops the request.
    composeTestRule.onNodeWithTag(C.Tag.loading_screen_cancel_button).performClick()
    waitAndAssertDisplayed(C.Tag.scan_camera_screen)
    capturePhoto()
    val cancelledPhoto = readCapturedPhoto()
    composeTestRule.onNodeWithTag(C.Tag.scan_validate_button).performClick()
    skipInterestsPromptIfShown()
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      services.gemini.secondCallStarted.isCompleted
    }
    assertEquals(2, services.gemini.calls)
    assertPhotoWasScreened(services, 2, cancelledPhoto)
    assertGuideRequestIncludedPreciseLocation(services, 1)

    composeTestRule.onNodeWithTag(C.Tag.loading_screen_cancel_button).performClick()
    waitAndAssertDisplayed(C.Tag.scan_camera_screen)
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      services.gemini.secondCallCancelled.isCompleted
    }

    // Take a new photo and get a guide. Check the guide, photo, location, and number of service
    // calls so missing or repeated steps fail the test.
    capturePhoto()
    val firstGuidePhoto = readCapturedPhoto()
    composeTestRule.onNodeWithTag(C.Tag.scan_validate_button).performClick()
    skipInterestsPromptIfShown()
    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_picture).assertIsDisplayed()
    composeTestRule.onNodeWithText("Eiffel Tower").assertIsDisplayed()
    composeTestRule.onNodeWithText("Built in 1889.").assertIsDisplayed()
    assertEquals(3, services.gemini.calls)
    assertPhotoWasScreened(services, 3, firstGuidePhoto)
    assertEquals(3, services.locationProvider.calls)
    assertGuideRequestIncludedPreciseLocation(services, 2)

    // The guide's Back button should return to Home.
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_back_button).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    // Get another guide, then use Android's Back button to return to Home.
    enterCapture()
    capturePhoto()
    val secondGuidePhoto = readCapturedPhoto()
    composeTestRule.onNodeWithTag(C.Tag.scan_validate_button).performClick()
    skipInterestsPromptIfShown()
    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_picture).assertIsDisplayed()
    composeTestRule.onNodeWithText("Eiffel Tower").assertIsDisplayed()
    assertEquals(4, services.gemini.calls)
    assertPhotoWasScreened(services, 4, secondGuidePhoto)
    assertEquals(4, services.locationProvider.calls)
    assertGuideRequestIncludedPreciseLocation(services, 3)

    pressSystemBack()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    // The dock reaches the collection and explore screens, and the Home tab returns.
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)
    composeTestRule.onNodeWithTag(C.Tag.dock_container).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_container).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    // Home is the first screen after sign-in. Android's Back button should close the app here.
    pressSystemBack()

    composeTestRule.waitUntil(timeoutMillis = 5_000) { composeTestRule.activity.isFinishing }
  }

  private fun enterCapture() {
    // Open the camera from Home. On the first visit, accept Android's camera permission prompt.
    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()
    if (!hasPermission(Manifest.permission.CAMERA)) {
      acceptPermissionDialog()
      assertPermissionGranted(Manifest.permission.CAMERA)
    }

    waitAndAssertDisplayed(C.Tag.scan_camera_screen)
  }

  private fun capturePhoto() {
    // Use the camera shutter and wait for the photo review screen. On a slow device the camera
    // may still be starting when its screen appears, and a tap then fails and leaves the camera
    // streaming, so tap again until a photo is taken.
    val existingFiles = captureFiles().toSet()
    val deadline = SystemClock.uptimeMillis() + CAPTURE_TIMEOUT_MILLIS

    while (
        composeTestRule.onAllNodesWithTag(C.Tag.scan_review_screen).fetchSemanticsNodes().isEmpty()
    ) {
      check(SystemClock.uptimeMillis() < deadline) {
        "No photo was taken within $CAPTURE_TIMEOUT_MILLIS ms"
      }
      composeTestRule.onNodeWithTag(C.Tag.scan_shutter_button).performClick()
      try {
        composeTestRule.waitUntil(timeoutMillis = CAPTURE_RETRY_MILLIS) {
          composeTestRule
              .onAllNodesWithTag(C.Tag.scan_review_screen)
              .fetchSemanticsNodes()
              .isNotEmpty()
        }
      } catch (_: ComposeTimeoutException) {
        // The camera was not ready yet: tap again.
      }
    }
    waitAndAssertDisplayed(C.Tag.scan_review_screen)

    val newFiles = captureFiles().filterNot { it in existingFiles }

    check(newFiles.size == 1) { "Expected exactly one new capture, found ${newFiles.size}" }

    latestCapturedPhoto = newFiles.single()
  }

  private fun pressSystemBack() {
    // Send Android Back through the Activity so the current screen handles it.
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()
  }

  private fun waitAndAssertDisplayed(tag: String) {
    // Wait for the screen to appear, then check that it is visible.
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
  }

  // A fresh install answers the real first-run interests prompt on the first validate tap,
  // before the loading screen may start. Poll briefly and tap the prompt's Skip action when it
  // appears; when the prompt is absent the journey continues immediately without failing. Once
  // the prompt is answered, later validate taps return immediately instead of polling again.
  private fun skipInterestsPromptIfShown() {
    if (interestsPromptHandled) {
      return
    }
    val deadline = System.currentTimeMillis() + INTERESTS_PROMPT_POLL_MS
    while (System.currentTimeMillis() < deadline) {
      if (
          composeTestRule
              .onAllNodesWithTag(C.Tag.scan_interests_prompt)
              .fetchSemanticsNodes()
              .isNotEmpty()
      ) {
        composeTestRule.onNodeWithTag(C.Tag.scan_interests_skip).performClick()
        interestsPromptHandled = true
        return
      }
      Thread.sleep(INTERESTS_PROMPT_POLL_INTERVAL_MS)
    }
  }

  // Under the fake, the screening stage lasts 150-470 ms, so the progress view is a transient
  // that is never asserted. Wait for the loading flow's terminal state instead: the expected
  // error text or the monument detail screen. A terminal state also proves that loading
  // started, so the interests prompt cannot appear anymore.
  private fun waitForLoadingTerminalState(vararg terminalTexts: String) {
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      val errorShown = terminalTexts.any { text ->
        composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
      }
      val monumentShown =
          composeTestRule
              .onAllNodesWithTag(C.Tag.monument_detail_screen_container)
              .fetchSemanticsNodes()
              .isNotEmpty()
      errorShown || monumentShown
    }
    interestsPromptHandled = true
  }

  private fun acceptPreciseLocationPermission() {
    // Android may already have granted precise access, in which case it skips the prompt
    // altogether. A granted fine-location permission proves the selected precision.
    if (hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
      assertPermissionGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
      return
    }

    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    val precisionSelectors = permissionControllerPackages.map {
      By.res(it, "permission_location_accuracy_radio_fine")
    }
    val precisionSelector =
        waitForPermissionSelector(device, precisionSelectors)
            ?: run {
              val hierarchy = File.createTempFile("location-permission-dialog", ".xml")
              try {
                device.dumpWindowHierarchy(hierarchy)
                error(
                    "Expected the Android precise-location choice to appear. " +
                        "Location permission state: " +
                        "coarse=${hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)}, " +
                        "fine=${hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)}. " +
                        hierarchy.readText()
                )
              } finally {
                hierarchy.delete()
              }
            }
    val fineAccuracy =
        checkNotNull(device.findObject(precisionSelector)) {
          "Location accuracy choice disappeared"
        }
    if (!fineAccuracy.isChecked) {
      fineAccuracy.click()
    }
    assertTrue(
        "Precise location must be selected in the system prompt",
        checkNotNull(device.findObject(precisionSelector)).isChecked,
    )
    acceptPermissionDialog()
  }

  // Android uses different resource IDs on different versions and devices. Match resource IDs
  // rather than labels so the test works in any system locale.
  private fun acceptPermissionDialog() {
    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    val selectors = permissionControllerPackages.flatMap { packageName ->
      allowResourceNames.map { resourceName -> By.res(packageName, resourceName) }
    }
    val selector =
        waitForPermissionSelector(device, selectors)
            ?: run {
              val hierarchy = File.createTempFile("permission-dialog", ".xml")
              try {
                device.dumpWindowHierarchy(hierarchy)
                error(
                    "Expected the Android runtime permission dialog to appear. " +
                        hierarchy.readText()
                )
              } finally {
                hierarchy.delete()
              }
            }
    checkNotNull(device.findObject(selector)) { "Permission dialog's Allow button disappeared" }
        .click()
  }

  private fun acceptPermissionDialogIfVisible() {
    // Granting location can immediately trigger Android's notification prompt, which also
    // blocks Compose UI inspection until it is dismissed. Match resource IDs because button
    // labels vary with the emulator's locale.
    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    val selectors = permissionControllerPackages.flatMap { packageName ->
      allowResourceNames.map { resourceName -> By.res(packageName, resourceName) }
    }
    waitForPermissionSelector(device, selectors, timeoutMillis = 3_000L)?.let { selector ->
      device.findObject(selector)?.click()
    }
  }

  private fun waitForPermissionSelector(
      device: UiDevice,
      selectors: List<BySelector>,
      timeoutMillis: Long = PERMISSION_DIALOG_TIMEOUT_MS,
  ): BySelector? {
    val deadline = SystemClock.uptimeMillis() + timeoutMillis
    while (SystemClock.uptimeMillis() < deadline) {
      selectors
          .firstOrNull { device.findObject(it) != null }
          ?.let {
            return it
          }
      SystemClock.sleep(SELECTOR_POLL_INTERVAL_MS)
    }
    return null
  }

  // Read permissions from Android's package manager, not from a test-only permission state.
  private fun assertPermissionGranted(permission: String) {
    assertEquals(PackageManager.PERMISSION_GRANTED, permissionResult(permission))
  }

  private fun hasPermission(permission: String): Boolean =
      permissionResult(permission) == PackageManager.PERMISSION_GRANTED

  private fun permissionResult(permission: String): Int =
      ApplicationProvider.getApplicationContext<Context>().checkSelfPermission(permission)

  private fun readCapturedPhoto(): ByteArray {
    val photo = checkNotNull(latestCapturedPhoto) { "No captured photo was recorded" }

    check(photo.isFile) { "Camera did not save a captured photo at ${photo.absolutePath}" }

    return photo.readBytes().also { check(it.isNotEmpty()) { "Captured photo is empty" } }
  }

  // The pipeline prepares the captured image before screening. Compare those bytes with the
  // bytes received by the fake screening service to check that the captured photo was sent.
  private fun assertPhotoWasScreened(
      services: FakeDiscoveryServices,
      imageIndex: Int,
      capturedBytes: ByteArray,
  ) {
    val preparedCapture = ImagePreparer().prepare(capturedBytes, "image/jpeg")
    val screenedPhoto = services.imageScreen.images[imageIndex]
    assertEquals("image/jpeg", screenedPhoto.mimeType)
    assertTrue(preparedCapture.bytes.contentEquals(screenedPhoto.bytes))
  }

  private fun assertGuideRequestIncludedPreciseLocation(
      services: FakeDiscoveryServices,
      promptIndex: Int,
  ) {
    val prompt = services.gemini.prompts[promptIndex]
    assertTrue(prompt.contains("latitude 48.858, longitude 2.294"))
  }

  private companion object {
    const val PERMISSION_CONTROLLER_PACKAGE = "com.android.permissioncontroller"
    const val PERMISSION_DIALOG_TIMEOUT_MS = 10_000L
    private const val SELECTOR_POLL_INTERVAL_MS = 100L
    private const val INTERESTS_PROMPT_POLL_MS = 2_000L
    private const val INTERESTS_PROMPT_POLL_INTERVAL_MS = 50L

    @BeforeClass
    @JvmStatic
    fun resetPermissionsBeforeActivityStarts() {
      // Start with no runtime grants and no saved location choice so Android shows real prompts.
      val context = ApplicationProvider.getApplicationContext<Context>()
      val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
      listOf(
              Manifest.permission.CAMERA,
              Manifest.permission.ACCESS_COARSE_LOCATION,
              Manifest.permission.ACCESS_FINE_LOCATION,
          )
          .forEach { permission ->
            uiAutomation.revokeRuntimePermission(context.packageName, permission)
          }
      SharedPreferencesLocationPermissionDecisionRepository(context)
          .saveDecision(LocationPermissionDecision.NOT_ASKED)
    }
  }
}

private class FakeDiscoveryServices(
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
        override suspend fun send(uri: Uri): Result<MonumentGuide> =
            if (uri.toString() == galleryImageUri?.toString()) gallerySender.send(uri)
            else cameraSender.send(uri)
      }
}

/**
 * Fake image-screening service.
 *
 * It rejects the first photo and accepts every later photo. This lets the journey test both the
 * not-a-monument message and guide generation.
 */
private class ScriptedImageScreen(private val rejectFirst: Boolean = true) : ImageScreen {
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
private class FakeLocationProvider : LocationProvider {
  private val callCount = AtomicInteger()
  val calls: Int
    get() = callCount.get()

  override suspend fun currentCoordinates(): Coordinates? {
    callCount.incrementAndGet()
    return Coordinates(48.85837, 2.29448)
  }
}

/**
 * Fake Gemini service with a fixed sequence of replies:
 * - the first call fails, to test the network error;
 * - the second call waits, to test cancellation;
 * - later calls return a guide for the Eiffel Tower.
 */
private class ScriptedGeminiClient(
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

/** Counts taps on the sign-in button without opening Google's sign-in screen. */
private class FakeFirebaseSignIn {
  var signInCalls = 0
    private set

  fun signIn() {
    signInCalls++
  }
}

/** Makes the test fail if sign-in unexpectedly calls the authentication repository. */
private class FakeAuthRepository : AuthRepository {
  override suspend fun signInWithGoogle(
      credential: androidx.credentials.Credential
  ): Result<AuthenticatedUser> =
      Result.failure(AssertionError("The fake sign-in override should handle this interaction"))

  override fun currentUser(): AuthenticatedUser? = null

  override fun currentUserFlow(): kotlinx.coroutines.flow.Flow<AuthenticatedUser?> =
      kotlinx.coroutines.flow.flowOf(null)

  override fun signOut(): Result<Unit> = Result.success(Unit)
}

/** Empty in-memory collection for the journey that only smoke-tests collection navigation. */
private class FakeSavedGuideRepository : SavedGuideRepository {
  override suspend fun addGuide(guide: Guide): Guide = guide

  override suspend fun removeGuide(guideId: String) = Unit

  override suspend fun setFavorite(guideId: String, isFavorite: Boolean) = Unit

  override suspend fun setLocation(guideId: String, location: Coordinates?) = Unit

  override suspend fun getSavedGuides(): List<Guide> = emptyList()

  override fun observeSavedGuides() = MutableStateFlow<List<Guide>>(emptyList())

  override suspend fun getGuide(guideId: String): Guide? = null
}
