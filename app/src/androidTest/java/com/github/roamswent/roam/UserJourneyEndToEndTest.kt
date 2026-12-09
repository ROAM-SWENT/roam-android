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
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.github.roamswent.roam.data.GuideCaptureSender
import com.github.roamswent.roam.data.ScanLocationSource
import com.github.roamswent.roam.model.achievement.AchievementEvaluationResult
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.AchievementProgress
import com.github.roamswent.roam.model.achievement.PendingAchievementEvaluationStore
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
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.FriendRequest as RepositoryFriendRequest
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.interests.SharedPreferencesUserInterestsRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationProvider
import com.github.roamswent.roam.model.nearby.NearbyLandmark
import com.github.roamswent.roam.model.nearby.NearbyLandmarkException
import com.github.roamswent.roam.model.nearby.NearbyLandmarkRepository
import com.github.roamswent.roam.model.notification.NotificationInstallationRepository
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import com.github.roamswent.roam.model.permission.SharedPreferencesLocationPermissionDecisionRepository
import com.github.roamswent.roam.model.profile.ProfileRepository
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.profile.UserProfile
import com.github.roamswent.roam.model.theme.ThemeMode
import com.github.roamswent.roam.model.wishlist.ResolvedWishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.repository.CaptureSender
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.authentication.SignInViewModel
import com.github.roamswent.roam.ui.explore.toExploreMonuments
import com.github.roamswent.roam.ui.navigation.Routes
import com.github.roamswent.roam.ui.permission.LocationPermissionController
import com.github.roamswent.roam.ui.permission.LocationPermissionState
import com.github.roamswent.roam.ui.profile.ProfileOverviewViewModel
import com.github.roamswent.roam.ui.settings.SettingsViewModel
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fixed position of the fake device, returned by [FakeLocationProvider]. */
private val DEVICE_LOCATION = Coordinates(48.85837, 2.29448)

/**
 * Where the fake gallery photo was taken, per its EXIF GPS metadata. It is within 1 km of the Arc
 * de Triomphe reply's monument position but differs from [DEVICE_LOCATION], so the journey can tell
 * which one a gallery scan used.
 */
private val GALLERY_PHOTO_LOCATION = Coordinates(48.8600, 2.2960)

/** EXIF stores coordinates as rationals, so a round trip is only this precise. */
private const val EXIF_TOLERANCE_METERS = 1.0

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
  private var galleryImageFile: File? = null
  private val permissionControllerPackages =
      listOf(
          PERMISSION_CONTROLLER_PACKAGE,
          "com.google.android.permissioncontroller",
          "com.android.packageinstaller",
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
  fun clearLocationPermissionDecision() {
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
    galleryImageFile?.delete()
    galleryImageFile = null
    dismissOtherAppsErrorDialogs(UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()))
  }

  @Test
  fun userCanExploreAllScreensAndManageGuidesInM2Journey() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    InstrumentationRegistry.getInstrumentation()
        .uiAutomation
        .grantRuntimePermission(context.packageName, Manifest.permission.ACCESS_COARSE_LOCATION)
    val (galleryImageUri, galleryImageBytes) = createGalleryImage(context)
    val interestsRepository = SharedPreferencesUserInterestsRepository(context)
    interestsRepository.updateInterests(emptyList())
    val services =
        FakeDiscoveryServices(
            gemini =
                ScriptedGeminiClient(
                    failFirstCall = false,
                    cancelSecondCall = false,
                    // Every reply places its monument within 1 km of the fake device position
                    // (48.85837, 2.29448), so the Explore switch is offered for each scan. The
                    // Louvre and Arc de Triomphe positions are test values, not their real ones.
                    guideReplies =
                        listOf(
                            """{"monumentName":"Eiffel Tower","confidence":0.92,"history":"Built in 1889.","facts":["It grew taller in summer."],"culture":"A symbol of Paris.","language":"en","monumentLatitude":48.8584,"monumentLongitude":2.2945}""",
                            """{"monumentName":"Louvre Museum","confidence":0.91,"history":"Opened as a museum in 1793.","facts":["It is the world's largest art museum."],"culture":"A landmark of Paris.","language":"en","monumentLatitude":48.8590,"monumentLongitude":2.2950}""",
                            """{"monumentName":"Arc de Triomphe","confidence":0.9,"history":"Completed in 1836.","facts":["It honors those who fought for France."],"culture":"A Parisian landmark.","language":"en","monumentLatitude":48.8580,"monumentLongitude":2.2940}""",
                        ),
                ),
            imageScreen = ScriptedImageScreen(rejectFirst = false),
            galleryImageUri = galleryImageUri,
        )
    val savedGuides = InMemorySavedGuideRepository()
    val fakeProfiles = FakePublicProfileRepository()
    val fakeFriends = FakeFriendRepository()
    val auth = FakeFirebaseSignIn()
    val authViewModel = SignInViewModel(FakeAuthRepository())
    val settingsViewModel =
        SettingsViewModel(
            authRepository = FakeAuthRepository(),
            profileRepository = FakeProfileRepository(),
            userInterestsRepository = interestsRepository,
            notificationInstallationRepository = NoOpNotificationInstallationRepository(),
            pendingAchievementEvaluationStore = NoOpPendingAchievementEvaluationStore(),
        )

    composeTestRule.runOnUiThread {
      composeTestRule.activity.setContent {
        var selectedThemeMode by remember { mutableStateOf(ThemeMode.LIGHT) }
        SampleAppTheme(darkTheme = selectedThemeMode == ThemeMode.DARK) {
          val navController = androidx.navigation.compose.rememberNavController()
          RoamApp(
              authViewModel = authViewModel,
              navController = navController,
              themeMode = selectedThemeMode,
              onThemeModeSelected = { selectedThemeMode = it },
              testOverrides =
                  RoamAppTestOverrides(
                      captureSender = services.captureSender,
                      galleryImageUri = galleryImageUri,
                      savedGuideRepository = savedGuides,
                      publicProfileRepository = fakeProfiles,
                      friendRepository = fakeFriends,
                      exploreLocationProvider = services.locationProvider,
                      exploreLocationPermissionController = GrantedLocationPermissionController(),
                      settingsViewModel = settingsViewModel,
                      isOnline = true,
                      // The M2 journey skips Firebase authentication and enters the real Home
                      // graph.
                      onSignInClick = {
                        auth.signIn()
                        navController.navigate(Routes.Home) {
                          popUpTo(Routes.SignIn) { inclusive = true }
                        }
                      },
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
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    // Save the first fake guide, show its scan location on Explore, and favourite it.
    enterCapture()
    capturePhoto()
    composeTestRule.onNodeWithTag(C.Tag.scan_validate_button).performClick()
    skipInterestsPromptIfShown()
    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    composeTestRule.onNodeWithText("Eiffel Tower").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_show_in_explore).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      savedGuides.guides.singleOrNull()?.location == Coordinates(48.85837, 2.29448)
    }
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_back_button).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_filter_all)
    composeTestRule.onNodeWithText("Eiffel Tower").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.collection_card_favorite).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      savedGuides.guides.singleOrNull()?.isFavorite == true
    }
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    // Update an interest, switch to dark mode and back to light mode in Profile.
    composeTestRule.onNodeWithTag(C.Tag.home_profile_button).performClick()
    waitAndAssertDisplayed(C.Tag.settings_screen_container)
    // Profile opens on its Overview tab; interests and theme are on the Settings tab.
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_settings).performClick()
    composeTestRule.onNodeWithTag(C.Tag.settings_interests_card).performScrollTo()
    composeTestRule.onNodeWithTag(C.Tag.settings_add_interest_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.settings_interest_option_prefix + "History").performClick()
    // The chip shows the translated label, so read it in the emulator's locale.
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.interest_history))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_card).performScrollTo()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_dark).performClick()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_dark).assertIsSelected()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_light).performClick()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_light).assertIsSelected()
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    // Discover a second fake guide and add its scan location to Explore as well.
    enterCapture()
    capturePhoto()
    composeTestRule.onNodeWithTag(C.Tag.scan_validate_button).performClick()
    skipInterestsPromptIfShown()
    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    composeTestRule.onNodeWithText("Louvre Museum").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_show_in_explore).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      savedGuides.guides.size == 2 && savedGuides.guides.all { it.location != null }
    }
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_back_button).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    // Send a synthetic gallery photo through the bottom-left picker button.
    enterCapture()
    composeTestRule.onNodeWithTag(C.Tag.scan_gallery_button).performClick()
    waitAndAssertDisplayed(C.Tag.scan_review_screen)
    composeTestRule.onNodeWithTag(C.Tag.scan_validate_button).performClick()
    skipInterestsPromptIfShown()
    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    composeTestRule.onNodeWithText("Arc de Triomphe").assertIsDisplayed()
    assertPhotoWasScreened(services, 2, galleryImageBytes)
    // The gallery photo is checked and pinned at its own EXIF location, never the device's.
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_show_in_explore).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      savedGuides.guides.size == 3 && savedGuides.guides.all { it.location != null }
    }
    val galleryPin =
        checkNotNull(savedGuides.guides.single { it.monumentName == "Arc de Triomphe" }.location)
    assertTrue(galleryPin.distanceTo(GALLERY_PHOTO_LOCATION) < EXIF_TOLERANCE_METERS)
    assertTrue(galleryPin != DEVICE_LOCATION)
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_back_button).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    // All shows three guides; Favourites shows only the first guide.
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_filter_all)
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText("Eiffel Tower").fetchSemanticsNodes().isNotEmpty() &&
          composeTestRule.onAllNodesWithText("Louvre Museum").fetchSemanticsNodes().isNotEmpty() &&
          composeTestRule.onAllNodesWithText("Arc de Triomphe").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag(C.Tag.collection_filter_favorites).performClick()
    composeTestRule.onNodeWithText("Eiffel Tower").assertIsDisplayed()
    assertTrue(composeTestRule.onAllNodesWithText("Louvre Museum").fetchSemanticsNodes().isEmpty())
    assertTrue(
        composeTestRule.onAllNodesWithText("Arc de Triomphe").fetchSemanticsNodes().isEmpty()
    )
    composeTestRule.onNodeWithTag(C.Tag.collection_filter_all).performClick()
    composeTestRule.onNodeWithText("Eiffel Tower").assertIsDisplayed()
    composeTestRule.onNodeWithText("Louvre Museum").assertIsDisplayed()
    composeTestRule.onNodeWithText("Arc de Triomphe").assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_map)
    // The two camera scans are pinned at the device, the gallery photo where it was taken.
    assertEquals(2, savedGuides.guides.count { it.location == DEVICE_LOCATION })
    // Maps Compose markers have no Compose semantics, so verify the marker data used by the map.
    val mapMonuments = savedGuides.guides.toExploreMonuments()
    assertEquals(3, mapMonuments.size)
    assertEquals(
        setOf("Eiffel Tower", "Louvre Museum", "Arc de Triomphe"),
        mapMonuments.map { it.name }.toSet(),
    )
    val markersByTitle = mapMonuments.associateBy { it.name }
    assertEquals(DEVICE_LOCATION, markersByTitle.getValue("Eiffel Tower").coordinates)
    assertEquals(DEVICE_LOCATION, markersByTitle.getValue("Louvre Museum").coordinates)
    assertTrue(
        markersByTitle.getValue("Arc de Triomphe").coordinates.distanceTo(GALLERY_PHOTO_LOCATION) <
            EXIF_TOLERANCE_METERS
    )

    // Search for Micheal Jordan without opening his profile or sending a request.
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText("Taylor Reed").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("Taylor Reed").assertIsDisplayed()

    // The existing friendship is loaded independently of profile search.
    composeTestRule.onNodeWithTag(C.Tag.friends_add_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.friends_user_search).performTextInput("Mich")
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText("Micheal Jordan").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("Micheal Jordan").assertIsDisplayed()

    // Send to a synthetic profile; the fake repository records the request without contacting
    // anyone.
    composeTestRule.onNodeWithTag(C.Tag.friends_user_search).performTextReplacement("Journey")
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText("Journey Test User").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag(C.Tag.friends_add_user_button).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.friends_cancel_request)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    assertEquals("journey-request-target", fakeFriends.sentRequests.single().recipientUid)

    composeTestRule.onNodeWithTag(C.Tag.friends_add_dismiss).performClick()
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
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
    acceptPermissionDialogsUntilHomeIsShown()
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

  /**
   * Checks everything Roam's offline mode promises, with the real screens and navigation and a
   * connection the test switches on and off:
   * - Home warns about the missing connection and keeps showing the saved recent scans;
   * - actions that need the internet (scan, Friends, starting a discovery) are blocked by the
   *   offline dialog, and nothing is sent to the AI services;
   * - the collection, favourites, saved guides, Explore and Profile keep working from local data;
   * - when the connection returns, Home and Profile update by themselves, Explore lets the user
   *   retry Nearby manually, and the blocked actions work again.
   *
   * Every remote service is a fake: no photo or prompt ever reaches Gemini.
   */
  @Test
  fun userKeepsUsingRoamOfflineAndRecoversWhenConnectionReturns() {
    val journey = launchRoamWithSwitchableConnection(initiallyOnline = false)

    signInWhileOffline()
    assertHomeWarnsThatTheDeviceIsOffline()
    assertRecentScansStayVisibleOffline()
    assertScanIsBlockedByOfflineDialog()
    assertFriendsTabIsBlockedByOfflineDialog()
    assertSavedGuideOpensOfflineFromRecentScans()
    assertCollectionAndFavouritesWorkOffline(journey)
    assertProfileShowsOfflineStatsAndRefreshesWhenOnline(journey)
    assertExploreWorksOfflineAndNearbyCanBeRetriedOnline(journey)
    assertHomeOfflineNoticeFollowsTheConnection(journey)
    assertDiscoveryIsBlockedWhenConnectionDropsDuringReview(journey)
    assertFriendsTabOpensOnceOnline()
  }

  /**
   * Shows the real [RoamApp] with fake services and a connection controlled by the test. Every
   * dependency that would reach the network (Firestore, Gemini, Wikidata) is replaced, so the
   * journey cannot leak data even when the emulator is online.
   *
   * @param initiallyOnline Whether the app starts with an internet connection.
   * @return The fakes the journey inspects and the switch that changes the connection.
   */
  private fun launchRoamWithSwitchableConnection(initiallyOnline: Boolean): OfflineJourney {
    val context = ApplicationProvider.getApplicationContext<Context>()
    // Explore only searches Nearby with a real location grant.
    InstrumentationRegistry.getInstrumentation()
        .uiAutomation
        .grantRuntimePermission(context.packageName, Manifest.permission.ACCESS_COARSE_LOCATION)
    val interestsRepository = SharedPreferencesUserInterestsRepository(context)
    interestsRepository.updateInterests(emptyList())

    val journey =
        OfflineJourney(
            connection = SwitchableConnection(initiallyOnline),
            services =
                FakeDiscoveryServices(
                    gemini = ScriptedGeminiClient(failFirstCall = false, cancelSecondCall = false),
                    imageScreen = ScriptedImageScreen(rejectFirst = false),
                ),
            savedGuides = InMemorySavedGuideRepository(),
            friends = FakeFriendRepository(),
            achievements = CountingAchievementEvaluator(),
        )
    journey.nearby = ConnectionAwareNearbyLandmarkRepository(journey.connection)
    seedSavedGuideTakenBeforeGoingOffline(journey.savedGuides)

    val profiles = FakePublicProfileRepository()
    val wishlist = EmptyWishlistRepository()
    val notifications = NoOpNotificationInstallationRepository()
    val settingsViewModel =
        SettingsViewModel(
            authRepository = FakeAuthRepository(),
            profileRepository = FakeProfileRepository(),
            userInterestsRepository = interestsRepository,
            publicProfileRepository = profiles,
            notificationInstallationRepository = notifications,
            pendingAchievementEvaluationStore = NoOpPendingAchievementEvaluationStore(),
        )
    val profileOverviewViewModel =
        ProfileOverviewViewModel(
            achievementEvaluator = journey.achievements,
            savedGuideRepository = journey.savedGuides,
            friendRepository = journey.friends,
            wishlistRepository = wishlist,
        )
    val authViewModel = SignInViewModel(FakeAuthRepository())

    composeTestRule.runOnUiThread {
      composeTestRule.activity.setContent {
        SampleAppTheme {
          val navController = androidx.navigation.compose.rememberNavController()
          val overrides = remember {
            RoamAppTestOverrides(
                captureSender = journey.services.captureSender,
                savedGuideRepository = journey.savedGuides,
                publicProfileRepository = profiles,
                friendRepository = journey.friends,
                wishlistRepository = wishlist,
                exploreLocationProvider = journey.services.locationProvider,
                exploreLocationPermissionController = GrantedLocationPermissionController(),
                nearbyLandmarkRepository = journey.nearby,
                notificationInstallationRepository = notifications,
                settingsViewModel = settingsViewModel,
                profileOverviewViewModel = profileOverviewViewModel,
                // Skip Google sign-in and enter the real Home graph, as in the M2 journey.
                onSignInClick = {
                  navController.navigate(Routes.Home) {
                    popUpTo(Routes.SignIn) { inclusive = true }
                  }
                },
            )
          }
          // Reading the switch here recomposes the whole app when the connection changes, as
          // Android's connectivity callback does in production.
          RoamApp(
              authViewModel = authViewModel,
              navController = navController,
              testOverrides = overrides.copy(isOnline = journey.connection.isOnline),
          )
        }
      }
    }
    return journey
  }

  /**
   * Stores a guide discovered before the journey, as the Firestore cache would hold it offline.
   *
   * @param savedGuides The in-memory collection the app reads.
   */
  private fun seedSavedGuideTakenBeforeGoingOffline(savedGuides: InMemorySavedGuideRepository) {
    kotlinx.coroutines.runBlocking { savedGuides.addGuide(OFFLINE_SAVED_GUIDE) }
  }

  /** Signs in without a connection; Firebase restores the cached user locally in production. */
  private fun signInWhileOffline() {
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.sign_in_google_button))
        .performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  /** Home shows the offline notice card, with its icon and message. */
  private fun assertHomeWarnsThatTheDeviceIsOffline() {
    waitAndAssertDisplayed(C.Tag.home_offline_card)
    composeTestRule.onNodeWithTag(C.Tag.home_offline_card_icon).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.home_offline_card_message))
        .assertIsDisplayed()
  }

  /** Recent scans are read from the local collection, so they stay on Home without a network. */
  private fun assertRecentScansStayVisibleOffline() {
    waitUntilTextExists(OFFLINE_SAVED_GUIDE.monumentName)
    composeTestRule.onNodeWithTag(C.Tag.home_recent_scan_card).assertIsDisplayed()
    assertTagAbsent(C.Tag.home_recent_scans_error)
  }

  /**
   * Tapping the scan button offline opens the offline dialog instead of the camera. The dialog's
   * button closes it and leaves the user on Home.
   */
  private fun assertScanIsBlockedByOfflineDialog() {
    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()
    assertOfflineDialogShownThenDismiss()
    assertTagAbsent(C.Tag.scan_camera_screen)
    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  /** Friends needs the server, so its dock tab is blocked by the offline dialog too. */
  private fun assertFriendsTabIsBlockedByOfflineDialog() {
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    assertOfflineDialogShownThenDismiss()
    assertTagAbsent(C.Tag.friends_screen_container)
    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  /** A saved guide opens offline from Home, with its full content, and Back returns to Home. */
  private fun assertSavedGuideOpensOfflineFromRecentScans() {
    composeTestRule.onNodeWithTag(C.Tag.home_recent_scan_card).performClick()
    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    composeTestRule.onNodeWithText(OFFLINE_SAVED_GUIDE.monumentName).assertIsDisplayed()
    waitUntilTextExists(OFFLINE_SAVED_GUIDE.history)
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_back_button).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  /**
   * The collection opens offline, lists the saved guide, and marking it as a favourite works and
   * shows up under the Favourites filter.
   */
  private fun assertCollectionAndFavouritesWorkOffline(journey: OfflineJourney) {
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_filter_all)
    waitUntilTextExists(OFFLINE_SAVED_GUIDE.monumentName)

    composeTestRule.onNodeWithTag(C.Tag.collection_card_favorite).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      journey.savedGuides.guides.single().isFavorite
    }
    composeTestRule.onNodeWithTag(C.Tag.collection_filter_favorites).performClick()
    composeTestRule.onNodeWithText(OFFLINE_SAVED_GUIDE.monumentName).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.collection_filter_all).performClick()

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  /**
   * Profile opens offline and its stats warn that they may be out of date; only cached progress is
   * read, nothing is unlocked. When the connection returns, the notice goes away and the stats
   * reload by themselves, without the user doing anything.
   */
  private fun assertProfileShowsOfflineStatsAndRefreshesWhenOnline(journey: OfflineJourney) {
    composeTestRule.onNodeWithTag(C.Tag.home_profile_button).performClick()
    waitAndAssertDisplayed(C.Tag.settings_screen_container)
    waitUntilTagExists(C.Tag.profile_overview_offline_notice)
    composeTestRule.onNodeWithTag(C.Tag.profile_overview_offline_notice).performScrollTo()
    composeTestRule.onNodeWithTag(C.Tag.profile_overview_offline_notice).assertIsDisplayed()
    composeTestRule.waitUntil(timeoutMillis = 5_000) { journey.achievements.progressReads > 0 }
    assertEquals(0, journey.achievements.evaluations)

    setConnection(journey, online = true)
    waitUntilTagAbsent(C.Tag.profile_overview_offline_notice)
    composeTestRule.waitUntil(timeoutMillis = 5_000) { journey.achievements.evaluations > 0 }

    setConnection(journey, online = false)
    waitUntilTagExists(C.Tag.profile_overview_offline_notice)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  /**
   * Explore stays available offline: the map opens with the saved monument pinned, and Nearby
   * explains that it cannot refresh, with no retry button. Once back online, the screen offers a
   * retry, and the user's manual retry loads the nearby landmarks.
   */
  private fun assertExploreWorksOfflineAndNearbyCanBeRetriedOnline(journey: OfflineJourney) {
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    assertTagAbsent(C.Tag.offline_action_dialog)
    waitAndAssertDisplayed(C.Tag.explore_map)
    // Maps Compose markers have no semantics, so check the pin data the map draws.
    assertEquals(
        listOf(OFFLINE_SAVED_GUIDE.monumentName),
        journey.savedGuides.guides.toExploreMonuments().map { it.name },
    )

    waitUntilTextExists(composeTestRule.activity.getString(R.string.explore_nearby_offline))
    assertTagAbsent(C.Tag.explore_nearby_retry)
    assertEquals(0, journey.nearby.successfulSearches)

    setConnection(journey, online = true)
    waitUntilTagExists(C.Tag.explore_nearby_retry)
    waitUntilTextAbsent(composeTestRule.activity.getString(R.string.explore_nearby_offline))
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_retry).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) { journey.nearby.successfulSearches == 1 }
    waitUntilTagAbsent(C.Tag.explore_nearby_retry)

    setConnection(journey, online = false)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  /** The Home notice follows the connection live: it goes when online, and comes back offline. */
  private fun assertHomeOfflineNoticeFollowsTheConnection(journey: OfflineJourney) {
    waitAndAssertDisplayed(C.Tag.home_offline_card)
    setConnection(journey, online = true)
    waitUntilTagAbsent(C.Tag.home_offline_card)
    setConnection(journey, online = false)
    waitAndAssertDisplayed(C.Tag.home_offline_card)
  }

  /**
   * The connection drops after a photo was taken: validating it shows the offline dialog, keeps the
   * photo on the review screen and sends nothing to screening or Gemini. Once the connection
   * returns, the same photo is validated and its guide is saved, without retaking it.
   */
  private fun assertDiscoveryIsBlockedWhenConnectionDropsDuringReview(journey: OfflineJourney) {
    setConnection(journey, online = true)
    enterCapture()
    capturePhoto()

    setConnection(journey, online = false)
    composeTestRule.onNodeWithTag(C.Tag.scan_validate_button).performClick()
    assertOfflineDialogShownThenDismiss()
    waitAndAssertDisplayed(C.Tag.scan_review_screen)
    assertNothingWasSentToAiServices(journey)

    setConnection(journey, online = true)
    composeTestRule.onNodeWithTag(C.Tag.scan_validate_button).performClick()
    skipInterestsPromptIfShown()
    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    composeTestRule.onNodeWithText("Eiffel Tower").assertIsDisplayed()
    assertEquals(1, journey.services.imageScreen.calls)
    assertEquals(1, journey.services.gemini.calls)
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      journey.savedGuides.guides.any { it.monumentName == "Eiffel Tower" }
    }
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_back_button).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertTagAbsent(C.Tag.home_offline_card)
  }

  /** Friends, blocked earlier, opens normally once the connection is back. */
  private fun assertFriendsTabOpensOnceOnline() {
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    assertTagAbsent(C.Tag.offline_action_dialog)
    waitAndAssertDisplayed(C.Tag.friends_screen_container)
  }

  /**
   * Checks that the offline dialog is shown with its title and message, then closes it with its
   * button.
   */
  private fun assertOfflineDialogShownThenDismiss() {
    waitAndAssertDisplayed(C.Tag.offline_action_dialog)
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.offline_action_required_title))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(
            composeTestRule.activity.getString(R.string.offline_action_required_message)
        )
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog_dismiss).performClick()
    waitUntilTagAbsent(C.Tag.offline_action_dialog)
  }

  /** No photo reached image screening and no prompt reached Gemini. */
  private fun assertNothingWasSentToAiServices(journey: OfflineJourney) {
    assertEquals(0, journey.services.imageScreen.calls)
    assertEquals(0, journey.services.gemini.calls)
  }

  /**
   * Switches the connection the app sees and waits for the screens to recompose.
   *
   * @param online Whether the device has an internet connection from now on.
   */
  private fun setConnection(journey: OfflineJourney, online: Boolean) {
    composeTestRule.runOnUiThread { journey.connection.isOnline = online }
    composeTestRule.waitForIdle()
  }

  /** Waits until a node with [tag] is in the UI tree. */
  private fun waitUntilTagExists(tag: String) {
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
  }

  /** Waits until no node with [tag] is left in the UI tree. */
  private fun waitUntilTagAbsent(tag: String) {
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
    }
  }

  /** Waits until a node showing [text] is in the UI tree. */
  private fun waitUntilTextExists(text: String) {
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }
  }

  /** Waits until no node shows [text] anymore. */
  private fun waitUntilTextAbsent(text: String) {
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
    }
  }

  /** Asserts that no node with [tag] is in the UI tree right now. */
  private fun assertTagAbsent(tag: String) {
    composeTestRule.waitForIdle()
    assertTrue(
        "Expected no node tagged $tag",
        composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty(),
    )
  }

  private fun enterCapture() {
    // Open the camera from Home. On the first visit, accept Android's camera permission prompt.
    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()
    if (!hasPermission(Manifest.permission.CAMERA)) {
      acceptPermissionDialog()
      waitUntilPermissionGranted(Manifest.permission.CAMERA)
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

  private fun createGalleryImage(context: Context): Pair<Uri, ByteArray> {
    val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    try {
      bitmap.eraseColor(0xFF3F7CAC.toInt())
      val file = File.createTempFile("journey-gallery-", ".jpg", context.cacheDir)
      file.outputStream().use { output ->
        check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)) {
          "Could not encode the fake gallery image"
        }
      }
      // Like a real camera photo, the gallery image records where it was taken.
      ExifInterface(file).apply {
        setLatLong(GALLERY_PHOTO_LOCATION.latitude, GALLERY_PHOTO_LOCATION.longitude)
        saveAttributes()
      }
      galleryImageFile = file
      return Uri.fromFile(file) to file.readBytes()
    } finally {
      bitmap.recycle()
    }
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
    // An earlier test of this class, or an earlier run on this device, may have granted
    // approximate location. Android then skips the prompt, so only wait briefly for it.
    val approximateAlreadyGranted = hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
    val promptTimeout =
        if (approximateAlreadyGranted) ALREADY_GRANTED_PROMPT_TIMEOUT_MS
        else PERMISSION_DIALOG_TIMEOUT_MS
    val shownPrecisionSelector =
        waitForPermissionSelector(device, precisionSelectors, promptTimeout)
    if (shownPrecisionSelector == null && approximateAlreadyGranted) {
      // No prompt to answer: record the precise choice the prompt would have given. Granting,
      // unlike revoking, does not restart the app's process.
      InstrumentationRegistry.getInstrumentation()
          .uiAutomation
          .grantRuntimePermission(
              ApplicationProvider.getApplicationContext<Context>().packageName,
              Manifest.permission.ACCESS_FINE_LOCATION,
          )
      return
    }
    val precisionSelector =
        shownPrecisionSelector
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

  /**
   * Answers Android's permission prompts until Home opens. After location, the app asks for
   * notifications and only opens Home once that prompt is answered, or at once if it was answered
   * in an earlier run. The prompt can take several seconds to appear, so wait for Home rather than
   * for a fixed time: a prompt left open would cover the camera prompt and the scan screen later.
   * Resource IDs are matched because button labels vary with the emulator's locale.
   */
  private fun acceptPermissionDialogsUntilHomeIsShown() {
    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    val selectors = permissionControllerPackages.flatMap { packageName ->
      allowResourceNames.map { resourceName -> By.res(packageName, resourceName) }
    }
    val deadline = SystemClock.uptimeMillis() + POST_SIGN_IN_PROMPTS_TIMEOUT_MS
    while (SystemClock.uptimeMillis() < deadline) {
      dismissOtherAppsErrorDialogs(device)
      val allowButton = selectors.firstNotNullOfOrNull { device.findObject(it) }
      if (allowButton != null) {
        allowButton.click()
      } else if (
          // A prompt blocks Compose inspection, so look for Home only once none is shown.
          permissionControllerPackages.none { device.hasObject(By.pkg(it)) } && isHomeShown()
      ) {
        return
      }
      SystemClock.sleep(SELECTOR_POLL_INTERVAL_MS)
    }
    val hierarchy = File.createTempFile("post-sign-in-prompts", ".xml")
    try {
      device.dumpWindowHierarchy(hierarchy)
      error("Expected Home to open after the permission prompts. " + hierarchy.readText())
    } finally {
      hierarchy.delete()
    }
  }

  private fun waitForPermissionSelector(
      device: UiDevice,
      selectors: List<BySelector>,
      timeoutMillis: Long = PERMISSION_DIALOG_TIMEOUT_MS,
  ): BySelector? {
    val deadline = SystemClock.uptimeMillis() + timeoutMillis
    while (SystemClock.uptimeMillis() < deadline) {
      dismissOtherAppsErrorDialogs(device)
      selectors
          .firstOrNull { device.findObject(it) != null }
          ?.let {
            return it
          }
      SystemClock.sleep(SELECTOR_POLL_INTERVAL_MS)
    }
    return null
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

  /**
   * Closes the ANR or crash dialog of another app, such as "Pixel Launcher isn't responding" on a
   * cold CI emulator. The dialog is modal and would cover the app under test. A dialog about Roam
   * itself is a real failure, so the test fails with the window hierarchy instead.
   */
  private fun dismissOtherAppsErrorDialogs(device: UiDevice) {
    repeat(MAX_ERROR_DIALOGS_TO_DISMISS) {
      val closeButton = device.findObject(By.res(ANDROID_PACKAGE, "aerr_close")) ?: return
      val title = device.findObject(By.res(ANDROID_PACKAGE, "alertTitle"))?.text.orEmpty()
      val context = ApplicationProvider.getApplicationContext<Context>()
      val roamLabel = context.applicationInfo.loadLabel(context.packageManager).toString()
      if (title.contains(roamLabel, ignoreCase = true)) {
        val hierarchy = File.createTempFile("roam-error-dialog", ".xml")
        try {
          device.dumpWindowHierarchy(hierarchy)
          error("Roam stopped responding or crashed: \"$title\". " + hierarchy.readText())
        } finally {
          hierarchy.delete()
        }
      }
      closeButton.click()
      device.wait(Until.gone(By.res(ANDROID_PACKAGE, "aerr_close")), ERROR_DIALOG_GONE_TIMEOUT_MS)
    }
  }

  // Read permissions from Android's package manager, not from a test-only permission state.
  private fun assertPermissionGranted(permission: String) {
    assertEquals(PackageManager.PERMISSION_GRANTED, permissionResult(permission))
  }

  /**
   * Waits until Android records [permission] as granted, then asserts it. The permission dialog
   * applies the grant shortly after its button is tapped, so a check made right after the tap can
   * still read it as denied.
   */
  private fun waitUntilPermissionGranted(permission: String) {
    val deadline = SystemClock.uptimeMillis() + PERMISSION_GRANT_TIMEOUT_MS
    while (!hasPermission(permission) && SystemClock.uptimeMillis() < deadline) {
      SystemClock.sleep(SELECTOR_POLL_INTERVAL_MS)
    }
    assertPermissionGranted(permission)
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
    const val ANDROID_PACKAGE = "android"
    const val USER_INTERESTS_PREFERENCES = "user_interests"
    const val CAPTURES_DIRECTORY = "captures"
    const val NO_COMPOSE_HIERARCHIES_MESSAGE = "No compose hierarchies found"
    const val MAX_ERROR_DIALOGS_TO_DISMISS = 3
    const val ERROR_DIALOG_GONE_TIMEOUT_MS = 2_000L
    const val PERMISSION_DIALOG_TIMEOUT_MS = 10_000L
    private const val PERMISSION_GRANT_TIMEOUT_MS = 5_000L
    private const val SELECTOR_POLL_INTERVAL_MS = 100L
    private const val POST_SIGN_IN_PROMPTS_TIMEOUT_MS = 20_000L
    private const val ALREADY_GRANTED_PROMPT_TIMEOUT_MS = 3_000L
    private const val INTERESTS_PROMPT_POLL_MS = 2_000L
    private const val INTERESTS_PROMPT_POLL_INTERVAL_MS = 50L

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

private class GrantedLocationPermissionController : LocationPermissionController {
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

private class FakeProfileRepository : ProfileRepository {
  override suspend fun loadProfile(): Result<UserProfile> =
      Result.success(UserProfile("Roam User", "roam@example.com", "Google"))
}

private class FakePublicProfileRepository : PublicProfileRepository {
  private val currentUser = PublicProfile("journey-user", "RoamUser")
  private val existingFriend = PublicProfile("existing-friend", "Taylor Reed")
  private val searchUser = PublicProfile("micheal-jordan", "Micheal Jordan")
  private val requestTarget = PublicProfile("journey-request-target", "Journey Test User")

  override suspend fun getCurrentProfile(): PublicProfile = currentUser

  override suspend fun getProfile(uid: String): PublicProfile? =
      listOf(currentUser, existingFriend, searchUser, requestTarget).firstOrNull { it.uid == uid }

  override suspend fun registerUsername(username: String): PublicProfile =
      currentUser.copy(username = username)

  override suspend fun renameUsername(username: String): PublicProfile =
      currentUser.copy(username = username)

  override suspend fun uploadAvatar(imageBytes: ByteArray): PublicProfile =
      currentUser.copy(avatarBytes = imageBytes)

  override suspend fun removeAvatar(): PublicProfile = currentUser

  override suspend fun searchProfiles(prefix: String): List<PublicProfile> =
      listOf(searchUser, requestTarget).filter { it.username.startsWith(prefix, ignoreCase = true) }

  override suspend fun updatePrivacySettings(
      isPublic: Boolean,
      allowFriendRequests: Boolean,
  ): PublicProfile =
      currentUser.copy(isPublic = isPublic, allowFriendRequests = allowFriendRequests)
}

private class FakeFriendRepository : FriendRepository {
  private val outgoingRequests = mutableListOf<RepositoryFriendRequest>()
  val sentRequests: List<RepositoryFriendRequest>
    get() = outgoingRequests.toList()

  override suspend fun sendFriendRequest(toUid: String): RepositoryFriendRequest =
      RepositoryFriendRequest("journey-request-$toUid", "journey-user", toUid).also {
        outgoingRequests.add(it)
      }

  override suspend fun acceptFriendRequest(requestId: String) = Unit

  override suspend fun rejectFriendRequest(requestId: String, blacklist: Boolean) = Unit

  override suspend fun cancelFriendRequest(requestId: String) {
    outgoingRequests.removeAll { it.id == requestId }
  }

  override suspend fun getIncomingRequests(): List<RepositoryFriendRequest> = emptyList()

  override suspend fun getOutgoingRequests(): List<RepositoryFriendRequest> =
      outgoingRequests.toList()

  override suspend fun getFriends(): List<Friendship> =
      listOf(Friendship("existing-friendship", "existing-friend"))

  override suspend fun removeFriend(friendUid: String, blacklist: Boolean) = Unit

  override suspend fun blockUser(blockedUid: String) = Unit

  override suspend fun unblockUser(blockedUid: String) = Unit

  override suspend fun getBlockedUids(): Set<String> = emptySet()
}

/** In-memory collection used by the M2 journey instead of Firestore. */
private class InMemorySavedGuideRepository : SavedGuideRepository {
  private val _guides = MutableStateFlow<List<Guide>>(emptyList())
  val guides: List<Guide>
    get() = _guides.value

  override suspend fun addGuide(guide: Guide): Guide {
    _guides.update { current -> listOf(guide) + current.filterNot { it.id == guide.id } }
    return guide
  }

  override suspend fun removeGuide(guideId: String) {
    _guides.update { guides -> guides.filterNot { it.id == guideId } }
  }

  override suspend fun setFavorite(guideId: String, isFavorite: Boolean) {
    _guides.update { guides ->
      guides.map { guide ->
        if (guide.id == guideId) guide.copy(isFavorite = isFavorite) else guide
      }
    }
  }

  override suspend fun setLocation(guideId: String, location: Coordinates?) {
    _guides.update { guides ->
      guides.map { guide -> if (guide.id == guideId) guide.copy(location = location) else guide }
    }
  }

  override suspend fun getSavedGuides(): List<Guide> = _guides.value

  override fun observeSavedGuides() = _guides

  override suspend fun getGuide(guideId: String): Guide? =
      _guides.value.firstOrNull { it.id == guideId }
}

/**
 * A guide saved before the offline journey starts, with a real JPEG photo so the collection and the
 * guide screen can draw it.
 */
private val OFFLINE_SAVED_GUIDE =
    Guide(
        id = "offline-pantheon",
        photoBytes = solidColorJpeg(),
        monumentName = "Pantheon",
        confidence = 0.93,
        history = "Completed in 1790.",
        facts = listOf("It holds Foucault's pendulum."),
        culture = "A resting place of French notables.",
        location = DEVICE_LOCATION,
    )

/** Encodes a small single-colour JPEG, standing in for a monument photo. */
private fun solidColorJpeg(): ByteArray {
  val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
  return try {
    bitmap.eraseColor(0xFF6B8E23.toInt())
    java.io.ByteArrayOutputStream().use { output ->
      check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)) {
        "Could not encode the saved guide photo"
      }
      output.toByteArray()
    }
  } finally {
    bitmap.recycle()
  }
}

/** The fakes the offline journey inspects, and the switch that changes the connection. */
private class OfflineJourney(
    val connection: SwitchableConnection,
    val services: FakeDiscoveryServices,
    val savedGuides: InMemorySavedGuideRepository,
    val friends: FakeFriendRepository,
    val achievements: CountingAchievementEvaluator,
) {
  lateinit var nearby: ConnectionAwareNearbyLandmarkRepository
}

/**
 * The connection state the app sees. It is Compose state, so changing it recomposes the app like
 * Android's connectivity callback does.
 */
private class SwitchableConnection(initiallyOnline: Boolean) {
  var isOnline by mutableStateOf(initiallyOnline)
}

/**
 * Fake Wikidata search that behaves like the real one: it fails with a network error while
 * [connection] is offline, and returns one landmark near the fake device once online.
 */
private class ConnectionAwareNearbyLandmarkRepository(
    private val connection: SwitchableConnection
) : NearbyLandmarkRepository {
  private val successCount = AtomicInteger()

  /** Number of searches that returned landmarks. */
  val successfulSearches: Int
    get() = successCount.get()

  override suspend fun landmarksAround(center: Coordinates): List<NearbyLandmark> {
    if (!connection.isOnline) throw NearbyLandmarkException.Network()
    successCount.incrementAndGet()
    return listOf(NearbyLandmark(id = "Q243", name = "Champ de Mars", coordinates = center))
  }
}

/**
 * Fake achievement evaluator that counts cached reads and online evaluations, so the journey can
 * check that nothing is unlocked while offline.
 */
private class CountingAchievementEvaluator : AchievementEvaluator {
  private val progressCount = AtomicInteger()
  private val evaluationCount = AtomicInteger()

  /** Number of cached progress reads, the only kind made offline. */
  val progressReads: Int
    get() = progressCount.get()

  /** Number of evaluations, which write unlocks and so need the server. */
  val evaluations: Int
    get() = evaluationCount.get()

  override suspend fun getProgress(): List<AchievementProgress> {
    progressCount.incrementAndGet()
    return emptyList()
  }

  override suspend fun evaluateAndUnlock(): AchievementEvaluationResult {
    evaluationCount.incrementAndGet()
    return AchievementEvaluationResult(newlyUnlocked = emptyList(), progress = emptyList())
  }
}

/** Empty wishlist that keeps the collection and Profile away from Firestore. */
private class EmptyWishlistRepository : WishlistRepository {
  override suspend fun addToWishlist(item: WishlistItem): WishlistItem = item

  override suspend fun removeFromWishlist(monumentKey: String) = Unit

  override suspend fun isWishlisted(monumentKey: String): Boolean = false

  override suspend fun getWishlist(): List<WishlistItem> = emptyList()

  override fun observeWishlist(): kotlinx.coroutines.flow.Flow<List<WishlistItem>> =
      kotlinx.coroutines.flow.flowOf(emptyList())

  override suspend fun getResolvedWishlist(): List<ResolvedWishlistItem> = emptyList()

  override suspend fun getFriendsWhoWishlisted(
      monumentKey: String,
      alternateKeys: Set<String>,
  ): List<PublicProfile> = emptyList()

  override suspend fun getUsersWhoWishlisted(
      monumentKey: String,
      candidateUids: Set<String>,
      alternateKeys: Set<String>,
  ): List<PublicProfile> = emptyList()
}

/** Notification registration that does nothing, so no installation is written to Firestore. */
private class NoOpNotificationInstallationRepository : NotificationInstallationRepository {
  override suspend fun synchronizeCurrentInstallation() = Unit

  override suspend fun saveInstallationId(installationId: String) = Unit

  override suspend fun removeCurrentInstallation() = Unit
}

/** Achievement retry store that never has a pending evaluation, so no preferences are written. */
private class NoOpPendingAchievementEvaluationStore : PendingAchievementEvaluationStore {
  override fun isPending(): Boolean = false

  override fun markPending() = Unit

  override fun clearPending() = Unit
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
