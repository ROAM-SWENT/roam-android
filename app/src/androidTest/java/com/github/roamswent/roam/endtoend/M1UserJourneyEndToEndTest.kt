/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Codex <codex@openai.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.endtoend

import android.Manifest
import android.content.Context
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.roamswent.roam.R
import com.github.roamswent.roam.RoamApp
import com.github.roamswent.roam.RoamAppTestOverrides
import com.github.roamswent.roam.endtoend.support.FakeAuthRepository
import com.github.roamswent.roam.endtoend.support.FakeDiscoveryServices
import com.github.roamswent.roam.endtoend.support.FakeFirebaseSignIn
import com.github.roamswent.roam.endtoend.support.RoamEndToEndTest
import com.github.roamswent.roam.endtoend.support.acceptPermissionDialogsUntilHomeIsShown
import com.github.roamswent.roam.endtoend.support.acceptPreciseLocationPermission
import com.github.roamswent.roam.endtoend.support.assertPermissionGranted
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import com.github.roamswent.roam.model.permission.SharedPreferencesLocationPermissionDecisionRepository
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.authentication.SignInViewModel
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Milestone 1 journey: signing in and discovering a monument with the camera, through Android's
 * real permission prompts and with fake sign-in and AI services.
 *
 * It accepts the precise location and camera prompts, closes the camera with its button and with
 * Back, and retakes a photo. It then goes through every outcome of a scan: a photo screening
 * rejects, a network error, a guide request the user cancels, and two guides, checking each time
 * the photo, the location and the calls sent to the services. It ends by visiting the dock's tabs
 * and closing the app with Back from Home.
 */
@RunWith(AndroidJUnit4::class)
class M1UserJourneyEndToEndTest : RoamEndToEndTest() {
  // Roam saves the result of the location permission prompt here.
  private val locationPermissionDecisions =
      SharedPreferencesLocationPermissionDecisionRepository(
          ApplicationProvider.getApplicationContext()
      )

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
                      // Scan is blocked offline, and the CI emulator may have no network.
                      isOnline = true,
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
    acceptPermissionDialogsUntilHomeIsShown(::isHomeShown)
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
    // sure no guide request was made. Cancel should return to the camera.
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
    // The location is fetched during the screening, so a rejected photo may already have asked for
    // it. Later checks count from here.
    val rejectedLookups = services.locationProvider.calls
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
    assertEquals(rejectedLookups + 1, services.locationProvider.calls)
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
    assertEquals(rejectedLookups + 3, services.locationProvider.calls)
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
    assertEquals(rejectedLookups + 4, services.locationProvider.calls)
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

  private fun pressSystemBack() {
    // Send Android Back through the Activity so the current screen handles it.
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()
  }

  /**
   * Whether Home is shown. While the activity resumes after a system dialog, Compose briefly has no
   * hierarchy to inspect; that counts as Home not shown yet, so the caller polls again.
   */
  private fun isHomeShown(): Boolean =
      try {
        composeTestRule
            .onAllNodesWithTag(C.Tag.home_screen_container)
            .fetchSemanticsNodes()
            .isNotEmpty()
      } catch (e: IllegalStateException) {
        if (e.message?.contains(NO_COMPOSE_HIERARCHIES_MESSAGE) != true) throw e
        false
      }

  private fun assertGuideRequestIncludedPreciseLocation(
      services: FakeDiscoveryServices,
      promptIndex: Int,
  ) {
    val prompt = services.gemini.prompts[promptIndex]
    assertTrue(prompt.contains("latitude 48.858, longitude 2.294"))
  }

  private companion object {
    const val NO_COMPOSE_HIERARCHIES_MESSAGE = "No compose hierarchies found"

    @BeforeClass
    @JvmStatic
    fun resetPermissionsBeforeActivityStarts() {
      // Start with no saved location choice so the app asks again. A fresh install, as on CI,
      // has no runtime grant, so Android shows its real prompts. Grants left by an earlier run
      // are kept: revoking a granted permission makes Android kill the app's process, which
      // hosts this instrumentation, so the whole run would crash before any test. The prompt
      // helpers accept permissions that are already granted.
      val context = ApplicationProvider.getApplicationContext<Context>()
      SharedPreferencesLocationPermissionDecisionRepository(context)
          .saveDecision(LocationPermissionDecision.NOT_ASKED)
    }
  }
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
