/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Codex <codex@openai.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.endtoend.support

import android.Manifest
import android.content.Context
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.github.roamswent.roam.RoamApp
import com.github.roamswent.roam.model.ai.ImagePreparer
import com.github.roamswent.roam.resources.C
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule

/** How long the journey keeps tapping the shutter before it fails. */
private const val CAPTURE_TIMEOUT_MILLIS = 30_000L

/** How long one shutter tap may take to open the photo review screen. */
private const val CAPTURE_RETRY_MILLIS = 3_000L

/**
 * Base class of Roam's end-to-end journeys. A journey extends it, shows the real [RoamApp] in
 * [composeTestRule] with fakes for every remote service, and drives it like a user would.
 *
 * Before and after each test it closes the error dialogs other apps leave on the emulator, and
 * after each test it removes what a journey leaves on the device: the saved location choice, the
 * interests and the captured photos. It also gives journeys the steps they share: waiting for the
 * UI, and opening the camera, taking a photo and validating it.
 */
abstract class RoamEndToEndTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private var latestCapturedPhoto: File? = null
  // Set once the interests prompt is answered or loading is known to have started, so later
  // validate taps skip the prompt poll.
  private var interestsPromptHandled = false

  private fun captureFiles(): List<File> {
    val directory =
        File(ApplicationProvider.getApplicationContext<Context>().cacheDir, CAPTURES_DIRECTORY)

    return directory.listFiles()?.filter {
      it.isFile && it.name.startsWith("capture_") && it.extension == "jpg"
    } ?: emptyList()
  }

  @Before
  fun dismissSystemErrorDialogsBeforeTest() {
    // A dialog left by the emulator, such as a launcher ANR, would cover the app under test.
    dismissOtherAppsErrorDialogs(UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()))
  }

  @After
  fun clearLocalState() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    // Remove saved permission data, interests and captures so they cannot affect another test.
    context
        .getSharedPreferences("location_permission", Context.MODE_PRIVATE)
        .edit()
        .clear()
        .commit()
    context
        .getSharedPreferences(USER_INTERESTS_PREFERENCES, Context.MODE_PRIVATE)
        .edit()
        .clear()
        .commit()
    File(context.cacheDir, CAPTURES_DIRECTORY).deleteRecursively()
    dismissOtherAppsErrorDialogs(UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()))
  }

  /** Waits until a node with [tag] is in the UI tree. */
  protected fun waitUntilTagExists(tag: String) {
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
  }

  /** Waits until no node with [tag] is left in the UI tree. */
  protected fun waitUntilTagAbsent(tag: String) {
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
    }
  }

  /** Waits until a node showing [text] is in the UI tree. */
  protected fun waitUntilTextExists(text: String) {
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }
  }

  /** Waits until no node shows [text] anymore. */
  protected fun waitUntilTextAbsent(text: String) {
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
    }
  }

  /** Asserts that no node with [tag] is in the UI tree right now. */
  protected fun assertTagAbsent(tag: String) {
    composeTestRule.waitForIdle()
    assertTrue(
        "Expected no node tagged $tag",
        composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty(),
    )
  }

  protected fun waitAndAssertDisplayed(tag: String) {
    // Wait for the screen to appear, then check that it is visible.
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
  }

  protected fun enterCapture() {
    // Open the camera from Home. On the first visit, accept Android's camera permission prompt.
    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()
    if (!hasPermission(Manifest.permission.CAMERA)) {
      acceptPermissionDialog()
      waitUntilPermissionGranted(Manifest.permission.CAMERA)
    }

    waitAndAssertDisplayed(C.Tag.scan_camera_screen)
  }

  protected fun capturePhoto() {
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

  protected fun readCapturedPhoto(): ByteArray {
    val photo = checkNotNull(latestCapturedPhoto) { "No captured photo was recorded" }

    check(photo.isFile) { "Camera did not save a captured photo at ${photo.absolutePath}" }

    return photo.readBytes().also { check(it.isNotEmpty()) { "Captured photo is empty" } }
  }

  // A fresh install answers the real first-run interests prompt on the first validate tap,
  // before the loading screen may start. Poll briefly and tap the prompt's Skip action when it
  // appears; when the prompt is absent the journey continues immediately without failing. Once
  // the prompt is answered, later validate taps return immediately instead of polling again.
  protected fun skipInterestsPromptIfShown() {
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
  protected fun waitForLoadingTerminalState(vararg terminalTexts: String) {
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

  // The pipeline prepares the captured image before screening. Compare those bytes with the
  // bytes received by the fake screening service to check that the captured photo was sent.
  protected fun assertPhotoWasScreened(
      services: FakeDiscoveryServices,
      imageIndex: Int,
      capturedBytes: ByteArray,
  ) {
    val preparedCapture = ImagePreparer().prepare(capturedBytes, "image/jpeg")
    val screenedPhoto = services.imageScreen.images[imageIndex]
    assertEquals("image/jpeg", screenedPhoto.mimeType)
    assertTrue(preparedCapture.bytes.contentEquals(screenedPhoto.bytes))
  }

  private companion object {
    const val USER_INTERESTS_PREFERENCES = "user_interests"
    const val CAPTURES_DIRECTORY = "captures"
    const val INTERESTS_PROMPT_POLL_MS = 2_000L
    const val INTERESTS_PROMPT_POLL_INTERVAL_MS = 50L
  }
}
