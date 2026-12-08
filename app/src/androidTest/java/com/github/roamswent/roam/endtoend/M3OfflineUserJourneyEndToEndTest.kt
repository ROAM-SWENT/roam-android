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
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.roamswent.roam.R
import com.github.roamswent.roam.RoamApp
import com.github.roamswent.roam.RoamAppTestOverrides
import com.github.roamswent.roam.endtoend.support.DEVICE_LOCATION
import com.github.roamswent.roam.endtoend.support.FakeAuthRepository
import com.github.roamswent.roam.endtoend.support.FakeDiscoveryServices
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
import com.github.roamswent.roam.model.achievement.AchievementEvaluationResult
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.AchievementProgress
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.interests.SharedPreferencesUserInterestsRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.NearbyLandmark
import com.github.roamswent.roam.model.nearby.NearbyLandmarkException
import com.github.roamswent.roam.model.nearby.NearbyLandmarkRepository
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.wishlist.ResolvedWishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.authentication.SignInViewModel
import com.github.roamswent.roam.ui.explore.toExploreMonuments
import com.github.roamswent.roam.ui.navigation.Routes
import com.github.roamswent.roam.ui.profile.ProfileOverviewViewModel
import com.github.roamswent.roam.ui.settings.SettingsViewModel
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Milestone 3 offline journey: using Roam without a connection, then recovering when it returns.
 * The test switches the connection on and off; see
 * [userKeepsUsingRoamOfflineAndRecoversWhenConnectionReturns] for what it checks.
 */
@RunWith(AndroidJUnit4::class)
class M3OfflineUserJourneyEndToEndTest : RoamEndToEndTest() {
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
