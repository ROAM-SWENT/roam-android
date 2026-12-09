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
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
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
import com.github.roamswent.roam.R
import com.github.roamswent.roam.RoamApp
import com.github.roamswent.roam.RoamAppTestOverrides
import com.github.roamswent.roam.endtoend.support.DEVICE_LOCATION
import com.github.roamswent.roam.endtoend.support.FakeAuthRepository
import com.github.roamswent.roam.endtoend.support.FakeDiscoveryServices
import com.github.roamswent.roam.endtoend.support.FakeFirebaseSignIn
import com.github.roamswent.roam.endtoend.support.FakeFriendRepository
import com.github.roamswent.roam.endtoend.support.FakeProfileRepository
import com.github.roamswent.roam.endtoend.support.FakePublicProfileRepository
import com.github.roamswent.roam.endtoend.support.GrantedLocationPermissionController
import com.github.roamswent.roam.endtoend.support.InMemorySavedGuideRepository
import com.github.roamswent.roam.endtoend.support.NoOpNotificationInstallationRepository
import com.github.roamswent.roam.endtoend.support.NoOpPendingAchievementEvaluationStore
import com.github.roamswent.roam.endtoend.support.RoamEndToEndTest
import com.github.roamswent.roam.endtoend.support.ScriptedGeminiClient
import com.github.roamswent.roam.endtoend.support.ScriptedImageScreen
import com.github.roamswent.roam.model.interests.SharedPreferencesUserInterestsRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.theme.ThemeMode
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.authentication.SignInViewModel
import com.github.roamswent.roam.ui.explore.toExploreMonuments
import com.github.roamswent.roam.ui.navigation.Routes
import com.github.roamswent.roam.ui.settings.SettingsViewModel
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Where the fake gallery photo was taken, per its EXIF GPS metadata. It is within 1 km of the Arc
 * de Triomphe reply's monument position but differs from [DEVICE_LOCATION], so the journey can tell
 * which one a gallery scan used.
 */
private val GALLERY_PHOTO_LOCATION = Coordinates(48.8600, 2.2960)

/** EXIF stores coordinates as rationals, so a round trip is only this precise. */
private const val EXIF_TOLERANCE_METERS = 1.0

/**
 * Milestone 2 journey: building a collection and using every screen of the dock, with fake sign-in,
 * AI services and Firestore.
 *
 * It discovers three monuments, two with the camera and one from a gallery photo located by its
 * EXIF metadata, pins them on Explore and favourites one, then checks the collection's filters and
 * the pins Explore draws. In Profile it adds an interest and switches to dark mode and back. In
 * Friends it finds the existing friend, searches profiles and sends a friend request.
 */
@RunWith(AndroidJUnit4::class)
class M2UserJourneyEndToEndTest : RoamEndToEndTest() {
  private var galleryImageFile: File? = null

  @After
  fun deleteGalleryImage() {
    galleryImageFile?.delete()
    galleryImageFile = null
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
                    // Every reply places its monument within 1 km of [DEVICE_LOCATION], so the
                    // Explore switch is offered for each scan. The Louvre and Arc de Triomphe
                    // positions are test values, not their real ones.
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
      savedGuides.guides.singleOrNull()?.location == DEVICE_LOCATION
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
}
