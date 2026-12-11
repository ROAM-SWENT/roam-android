// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.endtoend

import android.Manifest
import android.content.Context
import androidx.activity.compose.setContent
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.roamswent.roam.R
import com.github.roamswent.roam.RoamApp
import com.github.roamswent.roam.RoamAppTestOverrides
import com.github.roamswent.roam.endtoend.support.FakeAuthRepository
import com.github.roamswent.roam.endtoend.support.FakeLocationProvider
import com.github.roamswent.roam.endtoend.support.FakeProfileRepository
import com.github.roamswent.roam.endtoend.support.GrantedLocationPermissionController
import com.github.roamswent.roam.endtoend.support.NoOpNotificationInstallationRepository
import com.github.roamswent.roam.endtoend.support.NoOpPendingAchievementEvaluationStore
import com.github.roamswent.roam.endtoend.support.RoamEndToEndTest
import com.github.roamswent.roam.endtoend.support.solidColorJpeg
import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.achievement.AchievementRepository
import com.github.roamswent.roam.model.achievement.DefaultAchievementEvaluator
import com.github.roamswent.roam.model.achievement.UnlockAchievementResult
import com.github.roamswent.roam.model.achievement.UnlockedAchievement
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.FriendRequest as RepositoryFriendRequest
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.model.guide.SharingEligibility
import com.github.roamswent.roam.model.interests.SharedPreferencesUserInterestsRepository
import com.github.roamswent.roam.model.leaderboard.LeaderboardEntry
import com.github.roamswent.roam.model.leaderboard.LeaderboardRepository
import com.github.roamswent.roam.model.leaderboard.MonumentKey
import com.github.roamswent.roam.model.leaderboard.VerifiedMonumentResult
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.NearbyLandmark
import com.github.roamswent.roam.model.nearby.NearbyLandmarkRepository
import com.github.roamswent.roam.model.profile.FriendProfileData
import com.github.roamswent.roam.model.profile.FriendProfileRepository
import com.github.roamswent.roam.model.profile.FriendShowcaseEntry
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.model.showcase.ShowcaseRepository
import com.github.roamswent.roam.model.wishlist.FriendWishlistRepository
import com.github.roamswent.roam.model.wishlist.ResolvedWishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.model.wishlist.WishlistUnavailableReason
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.authentication.SignInViewModel
import com.github.roamswent.roam.ui.explore.ExploreFilteredMap
import com.github.roamswent.roam.ui.explore.ExploreViewModel
import com.github.roamswent.roam.ui.explore.exploreViewModelKey
import com.github.roamswent.roam.ui.navigation.Routes
import com.github.roamswent.roam.ui.onboarding.OnboardingPage
import com.github.roamswent.roam.ui.profile.ProfileOverviewViewModel
import com.github.roamswent.roam.ui.settings.SettingsViewModel
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Milestone 3 journey: the features added in M3, in one user journey, with Roam's real screens,
 * navigation and ViewModels: onboarding replay, friend requests, the friends leaderboard, monuments
 * shared by friends, friend profiles, blocking, collection search, sharing and wishlist, Explore
 * filters and Nearby, achievements, the profile overview and showcase, and username editing.
 *
 * Every remote service is replaced by an in-memory fake that behaves like the Firestore one, so the
 * journey sends nothing to Firebase, Firestore, Gemini or Wikidata. Achievements are evaluated by
 * the real [DefaultAchievementEvaluator], which reads the same in-memory data as the screens.
 */
@RunWith(AndroidJUnit4::class)
class M3UserJourneyEndToEndTest : RoamEndToEndTest() {
  private val world = JourneyWorld()
  private lateinit var appNavController: NavHostController

  @Before
  fun prepareDevice() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    // Explore only lists Nearby landmarks with a real location grant. Granting, unlike revoking,
    // never restarts the process that hosts the instrumentation.
    InstrumentationRegistry.getInstrumentation()
        .uiAutomation
        .grantRuntimePermission(context.packageName, Manifest.permission.ACCESS_COARSE_LOCATION)
    SharedPreferencesUserInterestsRepository(context).updateInterests(emptyList())
  }

  @Test
  fun userDiscoversTheSocialExploreAndProfileFeatures() {
    launchRoam()

    signIn()
    replayOnboardingFromHomeCard()
    acceptFriendRequestAndUnlockFirstFriendAchievement()
    leaderboardRanksTheUserAmongFriends()
    wishlistAndReadAMonumentSharedByAFriend()
    wishlistFromAFriendsProfileShowcase()
    blockThenUnblockAFriend()
    searchAndShareAGuideToUnlockFirstShareAchievement()
    deleteAGuideFromTheCollection()
    openAWishlistedGuideFromTheCollection()
    filterExploreByFriendsNearbyAndWishlist()
    profileOverviewShowsStatsAndAchievements()
    editTheShowcaseFromTheProfile()
    renameUsernameThenSignOut()
  }

  /** Shows the real [RoamApp] on top of the in-memory [world], already online. */
  private fun launchRoam() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val authRepository = FakeAuthRepository()
    val notifications = NoOpNotificationInstallationRepository()
    val settingsViewModel =
        SettingsViewModel(
            authRepository = authRepository,
            profileRepository = FakeProfileRepository(),
            userInterestsRepository = SharedPreferencesUserInterestsRepository(context),
            publicProfileRepository = world.profiles,
            notificationInstallationRepository = notifications,
            pendingAchievementEvaluationStore = NoOpPendingAchievementEvaluationStore(),
        )
    val profileOverviewViewModel =
        ProfileOverviewViewModel(
            achievementEvaluator = world.evaluator,
            savedGuideRepository = world.savedGuides,
            friendRepository = world.friends,
            wishlistRepository = world.wishlist,
            publicProfileRepository = world.profiles,
            showcaseRepository = world.showcase,
        )
    val authViewModel = SignInViewModel(authRepository)

    composeTestRule.runOnUiThread {
      composeTestRule.activity.setContent {
        SampleAppTheme {
          val navController = rememberNavController().also { appNavController = it }
          RoamApp(
              authViewModel = authViewModel,
              navController = navController,
              testOverrides =
                  RoamAppTestOverrides(
                      savedGuideRepository = world.savedGuides,
                      publicProfileRepository = world.profiles,
                      friendProfileRepository = world.friendProfiles,
                      friendRepository = world.friends,
                      monumentSharingRepository = world.sharing,
                      wishlistRepository = world.wishlist,
                      friendWishlistRepository = world.friendWishlists,
                      leaderboardRepository = world.leaderboard,
                      achievementEvaluator = world.evaluator,
                      showcaseRepository = world.showcase,
                      exploreLocationProvider = FakeLocationProvider(),
                      exploreLocationPermissionController = GrantedLocationPermissionController(),
                      nearbyLandmarkRepository = world.nearby,
                      notificationInstallationRepository = notifications,
                      authRepository = authRepository,
                      settingsViewModel = settingsViewModel,
                      profileOverviewViewModel = profileOverviewViewModel,
                      isOnline = true,
                      // Skip Google sign-in and enter the real Home graph, as the other journeys.
                      onSignInClick = {
                        navController.navigate(Routes.Home) {
                          popUpTo(Routes.SignIn) { inclusive = true }
                        }
                      },
                  ),
          )
        }
      }
    }
  }

  /** Signs in and lands on Home, where the saved guides are listed as recent scans. */
  private fun signIn() {
    composeTestRule.onNodeWithText(string(R.string.sign_in_google_button)).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    waitUntilTextExists(PANTHEON.monumentName)
    assertTrue("No achievement is unlocked before the journey", world.achievements.ids().isEmpty())
  }

  /** The Home presentation card replays every onboarding slide, then returns to Home. */
  private fun replayOnboardingFromHomeCard() {
    composeTestRule.onNodeWithTag(C.Tag.home_presentation_card).performClick()
    waitAndAssertDisplayed(C.Tag.onboarding_screen)
    OnboardingPage.entries.forEach { page ->
      waitUntilTagExists(C.Tag.onboarding_illustration_prefix + page.name.lowercase(Locale.ROOT))
      composeTestRule.onNodeWithTag(C.Tag.onboarding_next).performClick()
    }
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertTagAbsent(C.Tag.onboarding_screen)
  }

  /**
   * Friends shows the pending request from Jordan. Accepting it adds Jordan to the friends list and
   * the real evaluator unlocks the first-friend achievement.
   */
  private fun acceptFriendRequestAndUnlockFirstFriendAchievement() {
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)
    waitUntilTextExists(TAYLOR_NAME)
    waitAndAssertDisplayed(C.Tag.friends_request_card)
    composeTestRule.onNodeWithTag(C.Tag.friends_request_card).assert(showsText(JORDAN_NAME))

    composeTestRule.onNodeWithTag(C.Tag.friends_accept_request).performClick()
    waitUntilTagAbsent(C.Tag.friends_request_card)
    composeTestRule.waitUntil(TIMEOUT_MILLIS) {
      composeTestRule.onAllNodesWithTag(C.Tag.friends_friend_row).fetchSemanticsNodes().size == 2
    }
    composeTestRule.onNodeWithText(JORDAN_NAME).assertIsDisplayed()
    assertEquals(listOf(JORDAN_REQUEST_ID), world.friends.acceptedRequestIds)
    composeTestRule.waitUntil(TIMEOUT_MILLIS) {
      AchievementCatalog.ID_FIRST_FRIEND in world.achievements.ids()
    }
  }

  /** The leaderboard lists both friends and highlights the signed-in user. */
  private fun leaderboardRanksTheUserAmongFriends() {
    composeTestRule.onNodeWithTag(C.Tag.friends_tab_leaderboard).performClick()
    waitAndAssertDisplayed(C.Tag.friends_leaderboard_current_user_row)
    composeTestRule
        .onNodeWithTag(C.Tag.friends_leaderboard_current_user_row)
        .assert(showsText(SELF_NAME))
    composeTestRule.waitUntil(TIMEOUT_MILLIS) {
      composeTestRule.onAllNodesWithTag(C.Tag.friends_leaderboard_row).fetchSemanticsNodes().size ==
          2
    }
    // Taylor has scanned the most monuments, so ranks first.
    composeTestRule
        .onAllNodesWithTag(C.Tag.friends_leaderboard_row)
        .onFirst()
        .assert(showsText(TAYLOR_NAME))
        .assert(showsText(string(R.string.friends_leaderboard_rank, 1)))
    composeTestRule.onNodeWithText(JORDAN_NAME).assertIsDisplayed()
  }

  /**
   * Shared with you lists Taylor's monuments, newest first. The first one is added to the wishlist
   * from its card, then its guide opens and Back returns to Friends.
   */
  private fun wishlistAndReadAMonumentSharedByAFriend() {
    composeTestRule.onNodeWithTag(C.Tag.friends_tab_shared).performClick()
    waitAndAssertDisplayed(C.Tag.friends_shared_list)
    waitUntilTextExists(NOTRE_DAME.monumentName)
    waitUntilTextExists(SAINTE_CHAPELLE.monumentName)

    val addLabel = string(R.string.collection_wishlist_add)
    composeTestRule.onAllNodesWithContentDescription(addLabel).onFirst().performClick()
    composeTestRule.waitUntil(TIMEOUT_MILLIS) {
      world.wishlist.items().any { it.sourceGuideId == NOTRE_DAME.id }
    }
    val wishlisted = world.wishlist.items().single()
    assertEquals(TAYLOR_UID, wishlisted.sourceOwnerUid)
    assertEquals(NOTRE_DAME.monumentName, wishlisted.monumentName)
    composeTestRule.waitUntil(TIMEOUT_MILLIS) {
      composeTestRule
          .onAllNodesWithContentDescription(string(R.string.collection_wishlist_remove))
          .fetchSemanticsNodes()
          .size == 1
    }

    composeTestRule
        .onAllNodesWithText(string(R.string.friends_shared_monument_read_guide))
        .onFirst()
        .performClick()
    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    waitUntilTextExists(NOTRE_DAME.history)
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_back_button).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)
  }

  /** Taylor's profile shows a showcase whose monument can be added to the wishlist. */
  private fun wishlistFromAFriendsProfileShowcase() {
    composeTestRule.onNodeWithTag(C.Tag.friends_tab_friends).performClick()
    waitUntilTextExists(TAYLOR_NAME)
    composeTestRule.onNodeWithText(TAYLOR_NAME).performClick()
    waitAndAssertDisplayed(C.Tag.friend_profile_screen)
    waitAndAssertDisplayed(C.Tag.friend_profile_showcase_card)
    composeTestRule
        .onNodeWithTag(C.Tag.friend_profile_showcase_card)
        .assert(showsText(SAINTE_CHAPELLE.monumentName))

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_wishlist_button).performClick()
    composeTestRule.waitUntil(TIMEOUT_MILLIS) {
      world.wishlist.items().any { it.sourceGuideId == SAINTE_CHAPELLE.id }
    }
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_back_button).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)
  }

  /**
   * Blocking Jordan asks for confirmation, removes the friendship and lists Jordan as blocked.
   * Unblocking empties the blocked list again.
   */
  private fun blockThenUnblockAFriend() {
    waitUntilTextExists(JORDAN_NAME)
    composeTestRule
        .onNodeWithContentDescription(
            string(R.string.friends_more_options_description, JORDAN_NAME)
        )
        .performClick()
    waitAndAssertDisplayed(C.Tag.friends_block_user)
    composeTestRule.onNodeWithTag(C.Tag.friends_block_user).performClick()
    waitUntilTagAbsent(C.Tag.friends_block_user)
    composeTestRule.onNodeWithText(string(R.string.friends_block_confirmation_title)).assertExists()
    composeTestRule.onNodeWithText(string(R.string.friends_block_user)).performClick()

    waitAndAssertDisplayed(C.Tag.friends_blocked_row)
    composeTestRule.onNodeWithTag(C.Tag.friends_blocked_row).assert(showsText(JORDAN_NAME))
    composeTestRule.onAllNodesWithTag(C.Tag.friends_friend_row).assertCountEquals(1)
    assertEquals(setOf(JORDAN_UID), world.friends.blockedUids())
    assertFalse(JORDAN_UID in world.friends.friendUids())

    composeTestRule.onNodeWithTag(C.Tag.friends_unblock_user).performClick()
    waitUntilTagAbsent(C.Tag.friends_blocked_row)
    assertTrue(world.friends.blockedUids().isEmpty())
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  /**
   * The collection search keeps only the matching guide. Sharing it with all friends saves the new
   * audience, shows it on the card, and unlocks the first-share achievement.
   */
  private fun searchAndShareAGuideToUnlockFirstShareAchievement() {
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_filter_all)
    waitUntilTextExists(PANTHEON.monumentName)
    waitUntilTextExists(SACRE_COEUR.monumentName)

    composeTestRule
        .onNodeWithTag(C.Tag.collection_search_bar)
        .performTextInput(PANTHEON.monumentName)
    waitUntilTextAbsent(SACRE_COEUR.monumentName)
    composeTestRule.onAllNodesWithTag(C.Tag.collection_card).assertCountEquals(1)
    assertFalse(AchievementCatalog.ID_FIRST_SHARE in world.achievements.ids())

    composeTestRule.onNodeWithTag(C.Tag.collection_card_share).performClick()
    waitAndAssertDisplayed(C.Tag.collection_share_dialog)
    composeTestRule.onNodeWithTag(C.Tag.collection_share_audience_all_friends).performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_confirm).performClick()
    waitUntilTagAbsent(C.Tag.collection_share_dialog)

    composeTestRule.waitUntil(TIMEOUT_MILLIS) {
      world.savedGuides.guide(PANTHEON.id)?.shareSettings?.audience == ShareAudience.ALL_FRIENDS
    }
    assertEquals(listOf(PANTHEON.id to ShareAudience.ALL_FRIENDS), world.sharing.audienceChanges)
    composeTestRule
        // The status is part of the clickable card, which merges its children.
        .onNodeWithTag(C.Tag.collection_share_status, useUnmergedTree = true)
        .assert(hasText(string(R.string.collection_share_all_friends)))
    composeTestRule.waitUntil(TIMEOUT_MILLIS) {
      AchievementCatalog.ID_FIRST_SHARE in world.achievements.ids()
    }
    composeTestRule.onNodeWithTag(C.Tag.collection_search_clear_button).performClick()
    waitUntilTextExists(SACRE_COEUR.monumentName)
  }

  /**
   * Deleting a guide asks for confirmation, then removes it from the collection; the search then
   * has no match.
   */
  private fun deleteAGuideFromTheCollection() {
    composeTestRule
        .onNodeWithTag(C.Tag.collection_search_bar)
        .performTextInput(SACRE_COEUR.monumentName)
    waitUntilTextAbsent(PANTHEON.monumentName)
    composeTestRule.onNodeWithTag(C.Tag.collection_card_delete).performClick()
    waitAndAssertDisplayed(C.Tag.collection_delete_dialog)
    composeTestRule.onNodeWithTag(C.Tag.collection_delete_confirm).performClick()

    waitAndAssertDisplayed(C.Tag.collection_search_no_matches)
    composeTestRule.waitUntil(TIMEOUT_MILLIS) { world.savedGuides.guide(SACRE_COEUR.id) == null }
    composeTestRule.onNodeWithTag(C.Tag.collection_search_clear_button).performClick()
    waitUntilTextExists(PANTHEON.monumentName)
    composeTestRule.onAllNodesWithTag(C.Tag.collection_card).assertCountEquals(1)
  }

  /**
   * The Wishlist tab lists both monuments added from Friends. Opening one shows the friend's guide,
   * and Back returns to the collection.
   */
  private fun openAWishlistedGuideFromTheCollection() {
    composeTestRule.onNodeWithTag(C.Tag.collection_filter_wishlist).performClick()
    composeTestRule.waitUntil(TIMEOUT_MILLIS) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.collection_wishlist_card)
          .fetchSemanticsNodes()
          .size == 2
    }
    composeTestRule.onNodeWithText(SAINTE_CHAPELLE.monumentName).assertIsDisplayed()
    composeTestRule.onNodeWithText(NOTRE_DAME.monumentName).performClick()

    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    waitUntilTextExists(NOTRE_DAME.history)
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_back_button).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)
    composeTestRule.onNodeWithTag(C.Tag.collection_filter_all).performClick()
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  /**
   * Explore's Friends filter offers a chip per friend and summarises their shared monuments; Nearby
   * lists the landmarks around the device; All resets both; Wishlist keeps only the wishlisted
   * pins.
   */
  private fun filterExploreByFriendsNearbyAndWishlist() {
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_map)
    composeTestRule.onNodeWithTag(EXPLORE_FILTER_ALL).assertIsSelected()

    tapExploreChip(EXPLORE_FILTER_FRIENDS)
    composeTestRule.onNodeWithTag(EXPLORE_FILTER_FRIENDS).assertIsSelected()
    composeTestRule.onNodeWithTag(EXPLORE_FILTER_ALL).assertIsNotSelected()
    waitAndAssertDisplayed(EXPLORE_FRIEND_SUMMARY)
    val sharedMonuments =
        quantityString(R.plurals.explore_summary_monuments, TAYLOR_SHARED_GUIDES.size)
    val friendCount = quantityString(R.plurals.explore_summary_friends, 1)
    composeTestRule
        .onNodeWithTag(EXPLORE_FRIEND_SUMMARY)
        .assert(showsText(sharedMonuments))
        .assert(showsText(friendCount))

    // Only accepted friends get a chip: Jordan's friendship ended with the block.
    waitAndAssertDisplayed(EXPLORE_FRIEND_CHIP_PREFIX + TAYLOR_UID)
    assertTagAbsent(EXPLORE_FRIEND_CHIP_PREFIX + JORDAN_UID)
    tapExploreChip(EXPLORE_FRIEND_CHIP_PREFIX + TAYLOR_UID)
    composeTestRule.onNodeWithTag(EXPLORE_FRIEND_CHIP_PREFIX + TAYLOR_UID).assertIsSelected()
    composeTestRule.onNodeWithTag(EXPLORE_FRIEND_EVERYONE).assertIsNotSelected()

    tapExploreChip(EXPLORE_FILTER_NEARBY)
    waitAndAssertDisplayed(EXPLORE_NEARBY_SHEET)
    waitUntilTextExists(NEARBY_LANDMARK.name)
    assertTrue(world.nearby.searches > 0)

    tapExploreChip(EXPLORE_FILTER_ALL)
    composeTestRule.onNodeWithTag(EXPLORE_FILTER_ALL).assertIsSelected()
    waitUntilTagAbsent(EXPLORE_FRIEND_SUMMARY)
    waitUntilTagAbsent(EXPLORE_NEARBY_SHEET)
    assertTagAbsent(EXPLORE_FRIEND_EVERYONE)
    // All pins the user's own Pantheon guide next to the two monuments Taylor shared.
    assertPinnedMonuments(PANTHEON, NOTRE_DAME, SAINTE_CHAPELLE)

    tapExploreChip(EXPLORE_FILTER_WISHLIST)
    composeTestRule.onNodeWithTag(EXPLORE_FILTER_WISHLIST).assertIsSelected()
    // Only the two monuments wishlisted from Taylor keep a pin: the Pantheon's is gone.
    assertPinnedMonuments(NOTRE_DAME, SAINTE_CHAPELLE)
    assertTagAbsent(EXPLORE_FILTER_EMPTY)
    tapExploreChip(EXPLORE_FILTER_ALL)

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  /**
   * The profile overview counts one monument, one friend and two wishlisted monuments, and the
   * achievements overlay lists the three achievements unlocked during the journey.
   */
  private fun profileOverviewShowsStatsAndAchievements() {
    composeTestRule.onNodeWithTag(C.Tag.home_profile_button).performClick()
    waitAndAssertDisplayed(C.Tag.settings_screen_container)
    waitUntilTagExists(C.Tag.profile_stats_card)
    assertStat(C.Tag.profile_stat_monuments, 1)
    assertStat(C.Tag.profile_stat_friends, 1)
    assertStat(C.Tag.profile_stat_wishlist, 2)

    val unlocked =
        listOf(
            AchievementCatalog.ID_FIRST_DISCOVERY,
            AchievementCatalog.ID_FIRST_FRIEND,
            AchievementCatalog.ID_FIRST_SHARE,
        )
    assertTrue(world.achievements.ids().containsAll(unlocked))
    // The whole card opens the overlay; its "See all" label is merged into it.
    composeTestRule.onNodeWithTag(C.Tag.profile_achievements_card).performScrollTo()
    composeTestRule.onNodeWithTag(C.Tag.profile_achievements_card).performClick()
    waitAndAssertDisplayed(C.Tag.profile_achievements_overlay_card)
    unlocked.forEach { id ->
      waitUntilTagExists(C.Tag.profile_achievement_obtained_item_prefix + id)
    }
    composeTestRule.onNodeWithTag(C.Tag.profile_achievements_overlay_close).performClick()
    waitUntilTagAbsent(C.Tag.profile_achievements_overlay_card)
  }

  /** Choosing the remaining guide as showcase saves it and shows it on the overview. */
  private fun editTheShowcaseFromTheProfile() {
    waitUntilTagExists(C.Tag.profile_showcase_empty)
    composeTestRule.onNodeWithTag(C.Tag.profile_showcase_edit).performScrollTo()
    composeTestRule.onNodeWithTag(C.Tag.profile_showcase_edit).performClick()
    waitAndAssertDisplayed(C.Tag.edit_showcase_screen)
    waitUntilTagExists(C.Tag.edit_showcase_monument_prefix + PANTHEON.id)
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_monument_prefix + PANTHEON.id).performClick()
    waitUntilTagExists(C.Tag.edit_showcase_selected_monument_prefix + PANTHEON.id)
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_save_button).performClick()

    waitAndAssertDisplayed(C.Tag.settings_screen_container)
    assertEquals(listOf(PANTHEON.id), world.showcase.selectedIds())
    waitUntilTagExists(C.Tag.profile_showcase_item + PANTHEON.id)
  }

  /** A new username is saved from Settings, then signing out returns to the sign-in screen. */
  private fun renameUsernameThenSignOut() {
    // The profile is still scrolled down to the showcase, above which the tabs sit.
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_settings).performScrollTo()
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_settings).performClick()
    waitUntilTagExists(C.Tag.settings_username_field)
    composeTestRule.onNodeWithTag(C.Tag.settings_username_field).performScrollTo()
    composeTestRule.onNodeWithTag(C.Tag.settings_username_field).performTextReplacement(NEW_NAME)
    composeTestRule.onNodeWithTag(C.Tag.settings_username_save).performClick()
    composeTestRule.waitUntil(TIMEOUT_MILLIS) { world.profiles.currentName() == NEW_NAME }

    composeTestRule.onNodeWithTag(C.Tag.settings_sign_out_button).performScrollTo()
    composeTestRule.onNodeWithTag(C.Tag.settings_sign_out_button).performClick()
    waitUntilTextExists(string(R.string.sign_in_google_button))
    assertTagAbsent(C.Tag.settings_screen_container)
  }

  /** Checks the number shown by a profile statistic tile. */
  private fun assertStat(tag: String, value: Int) {
    composeTestRule.waitUntil(TIMEOUT_MILLIS) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() &&
          runCatching {
            composeTestRule.onNodeWithTag(tag).assert(showsText("$value"))
          }
              .isSuccess
    }
  }

  /**
   * Asserts that Explore pins exactly the monuments of [guides] on the map. Maps markers have no
   * Compose semantics, so this reads the filtered pins the Explore screen draws its markers from,
   * as the M2 journey checks its marker data.
   */
  private fun assertPinnedMonuments(vararg guides: Guide) {
    val expected = guides.mapTo(hashSetOf()) { it.monumentName }
    // The pins update asynchronously after a chip is tapped; on timeout, report the difference.
    runCatching { composeTestRule.waitUntil(TIMEOUT_MILLIS) { pinnedMonumentNames() == expected } }
    assertEquals(expected, pinnedMonumentNames())
  }

  /** Names of the scans, friend shares and Wishlist pins Explore draws on the map. */
  private fun pinnedMonumentNames(): Set<String> {
    lateinit var map: ExploreFilteredMap
    composeTestRule.runOnIdle {
      val home = appNavController.getBackStackEntry(Routes.Home)
      map =
          ViewModelProvider(home)[exploreViewModelKey(null), ExploreViewModel::class.java]
              .filteredMap
              .value
    }
    return buildSet {
      map.personal.forEach { add(it.name) }
      map.monumentGroups.forEach { group -> group.pins.forEach { add(it.monument.name) } }
      map.wishlist.forEach { add(it.monument.name) }
    }
  }

  /**
   * Scrolls the Explore filter row to the chip tagged [tag], which may be off-screen, and taps it.
   */
  private fun tapExploreChip(tag: String) {
    composeTestRule.onNodeWithTag(tag).performScrollTo()
    composeTestRule.onNodeWithTag(tag).performClick()
  }

  /** Matches a node showing [text], whether its children are merged into it or not. */
  private fun showsText(text: String): SemanticsMatcher =
      hasText(text) or hasAnyDescendant(hasText(text))

  private fun string(id: Int, vararg args: Any): String =
      composeTestRule.activity.getString(id, *args)

  private fun quantityString(id: Int, count: Int): String =
      composeTestRule.activity.resources.getQuantityString(id, count, count)

  private companion object {
    const val TIMEOUT_MILLIS = 10_000L
    const val NEW_NAME = "RoamExplorer"

    // Explore filter chips are tagged in ExploreFilterControls and ExploreScreen.
    const val EXPLORE_FILTER_ALL = "explore_filter_all"
    const val EXPLORE_FILTER_FRIENDS = "explore_filter_friends"
    const val EXPLORE_FILTER_NEARBY = "explore_filter_nearby"
    const val EXPLORE_FILTER_WISHLIST = "explore_filter_wishlist"
    const val EXPLORE_FRIEND_EVERYONE = "explore_friend_everyone"
    const val EXPLORE_FRIEND_CHIP_PREFIX = "explore_filter_friend_"
    const val EXPLORE_FRIEND_SUMMARY = "explore_friend_summary"
    const val EXPLORE_NEARBY_SHEET = "explore_nearby_sheet"
    const val EXPLORE_FILTER_EMPTY = "explore_filter_empty"
  }
}

private const val SELF_UID = "journey-user"
private const val SELF_NAME = "RoamUser"
private const val TAYLOR_UID = "existing-friend"
private const val TAYLOR_NAME = "Taylor Reed"
private const val JORDAN_UID = "jordan-lee"
private const val JORDAN_NAME = "Jordan Lee"
private const val JORDAN_REQUEST_ID = "jordan-request"

private val NOW_MILLIS = System.currentTimeMillis()

private val PANTHEON =
    journeyGuide(
        id = "pantheon",
        name = "Pantheon",
        history = "Completed in 1790.",
        location = Coordinates(48.8462, 2.3464),
        discoveredDaysAgo = 1,
    )

private val SACRE_COEUR =
    journeyGuide(
        id = "sacre-coeur",
        name = "Sacre-Coeur",
        history = "Consecrated in 1919.",
        location = Coordinates(48.8867, 2.3431),
        discoveredDaysAgo = 3,
    )

/** Shared by Taylor an hour ago, so it is listed first in Shared with you. */
private val NOTRE_DAME =
    journeyGuide(
            id = "taylor-notre-dame",
            name = "Notre-Dame",
            history = "Built between 1163 and 1345.",
            location = Coordinates(48.8530, 2.3499),
            discoveredDaysAgo = 5,
        )
        .copy(
            shareSettings =
                MonumentShareSettings(
                    audience = ShareAudience.ALL_FRIENDS,
                    sharedAtMillis = NOW_MILLIS - TimeUnit.HOURS.toMillis(1),
                )
        )

/** Shared by Taylor two days ago and shown in Taylor's profile showcase. */
private val SAINTE_CHAPELLE =
    journeyGuide(
            id = "taylor-sainte-chapelle",
            name = "Sainte-Chapelle",
            history = "Consecrated in 1248.",
            location = Coordinates(48.8554, 2.3450),
            discoveredDaysAgo = 6,
        )
        .copy(
            shareSettings =
                MonumentShareSettings(
                    audience = ShareAudience.ALL_FRIENDS,
                    sharedAtMillis = NOW_MILLIS - TimeUnit.DAYS.toMillis(2),
                )
        )

private val TAYLOR_SHARED_GUIDES = listOf(NOTRE_DAME, SAINTE_CHAPELLE)

private val NEARBY_LANDMARK =
    NearbyLandmark(
        id = "Q216046",
        name = "Champ de Mars",
        coordinates = Coordinates(48.8556, 2.2986),
    )

private fun journeyGuide(
    id: String,
    name: String,
    history: String,
    location: Coordinates,
    discoveredDaysAgo: Long,
): Guide =
    Guide(
        id = id,
        photoBytes = solidColorJpeg(),
        monumentName = name,
        confidence = 0.92,
        history = history,
        // Neutral text: the collection search also matches guide text, with typo tolerance.
        facts = listOf("$name is worth a visit."),
        culture = "Loved by visitors.",
        location = location,
        discoveryDate = NOW_MILLIS - TimeUnit.DAYS.toMillis(discoveredDaysAgo),
        sharingEligibility = SharingEligibility.ALLOWED,
        language = "en",
    )

/**
 * The in-memory backend of the journey. The fakes read each other's data as the Firestore
 * repositories read the same database, so a change made on one screen shows up on the others.
 */
private class JourneyWorld {
  val savedGuides = JourneySavedGuideRepository(listOf(PANTHEON, SACRE_COEUR))
  val friends = InMemoryFriendRepository()
  val profiles = InMemoryPublicProfileRepository()
  val sharing = InMemoryMonumentSharingRepository(savedGuides)
  val wishlist = InMemoryWishlistRepository(sharing)
  val friendWishlists = EmptyFriendWishlistRepository()
  val achievements = InMemoryAchievementRepository()
  val evaluator = DefaultAchievementEvaluator(achievements, savedGuides, friends)
  val leaderboard = InMemoryLeaderboardRepository(friends, profiles)
  val friendProfiles = InMemoryFriendProfileRepository(profiles, wishlist)
  val showcase = InMemoryShowcaseRepository(savedGuides)
  val nearby = CountingNearbyLandmarkRepository()
}

/** The signed-in user's saved guides, as the Firestore collection would hold them. */
private class JourneySavedGuideRepository(initialGuides: List<Guide>) : SavedGuideRepository {
  private val guides = MutableStateFlow(initialGuides)

  fun guide(guideId: String): Guide? = guides.value.firstOrNull { it.id == guideId }

  fun updateShareSettings(guideId: String, settings: MonumentShareSettings) {
    guides.update { current ->
      current.map { if (it.id == guideId) it.copy(shareSettings = settings) else it }
    }
  }

  override suspend fun addGuide(guide: Guide): Guide {
    guides.update { current -> listOf(guide) + current.filterNot { it.id == guide.id } }
    return guide
  }

  override suspend fun removeGuide(guideId: String) {
    guides.update { current -> current.filterNot { it.id == guideId } }
  }

  override suspend fun setFavorite(guideId: String, isFavorite: Boolean) {
    guides.update { current ->
      current.map { if (it.id == guideId) it.copy(isFavorite = isFavorite) else it }
    }
  }

  override suspend fun setLocation(guideId: String, location: Coordinates?) {
    guides.update { current ->
      current.map { if (it.id == guideId) it.copy(location = location) else it }
    }
  }

  override suspend fun getSavedGuides(): List<Guide> = guides.value

  override fun observeSavedGuides(): Flow<List<Guide>> = guides

  override suspend fun getGuide(guideId: String): Guide? = guide(guideId)
}

/** Friendships and requests: Taylor is a friend, Jordan has sent a request. */
private class InMemoryFriendRepository : FriendRepository {
  private val friendships =
      CopyOnWriteArrayList(listOf(Friendship("taylor-friendship", TAYLOR_UID)))
  private val incoming =
      CopyOnWriteArrayList(listOf(RepositoryFriendRequest(JORDAN_REQUEST_ID, JORDAN_UID, SELF_UID)))
  private val outgoing = CopyOnWriteArrayList<RepositoryFriendRequest>()
  private val blocked = CopyOnWriteArrayList<String>()

  /** Requests accepted by the user, in order. */
  val acceptedRequestIds = CopyOnWriteArrayList<String>()

  fun friendUids(): Set<String> = friendships.map { it.friendUid }.toSet()

  fun blockedUids(): Set<String> = blocked.toSet()

  override suspend fun sendFriendRequest(toUid: String): RepositoryFriendRequest =
      RepositoryFriendRequest("request-$toUid", SELF_UID, toUid).also { outgoing += it }

  override suspend fun acceptFriendRequest(requestId: String) {
    val request = incoming.first { it.id == requestId }
    incoming.remove(request)
    friendships += Friendship("friendship-${request.requesterUid}", request.requesterUid)
    acceptedRequestIds += requestId
  }

  override suspend fun rejectFriendRequest(requestId: String, blacklist: Boolean) {
    incoming.removeAll { it.id == requestId }
  }

  override suspend fun cancelFriendRequest(requestId: String) {
    outgoing.removeAll { it.id == requestId }
  }

  override suspend fun getIncomingRequests(): List<RepositoryFriendRequest> = incoming.toList()

  override suspend fun getOutgoingRequests(): List<RepositoryFriendRequest> = outgoing.toList()

  override suspend fun getFriends(): List<Friendship> = friendships.toList()

  override suspend fun removeFriend(friendUid: String, blacklist: Boolean) {
    friendships.removeAll { it.friendUid == friendUid }
  }

  // Like the Firestore repository, blocking also ends the friendship and pending requests.
  override suspend fun blockUser(blockedUid: String) {
    friendships.removeAll { it.friendUid == blockedUid }
    incoming.removeAll { it.requesterUid == blockedUid }
    outgoing.removeAll { it.recipientUid == blockedUid }
    if (blockedUid !in blocked) blocked += blockedUid
  }

  override suspend fun unblockUser(blockedUid: String) {
    blocked.remove(blockedUid)
  }

  override suspend fun getBlockedUids(): Set<String> = blocked.toSet()
}

/** Public profiles of the user, Taylor and Jordan. */
private class InMemoryPublicProfileRepository : PublicProfileRepository {
  private val currentUser = MutableStateFlow(PublicProfile(SELF_UID, SELF_NAME, 2))
  private val others =
      listOf(PublicProfile(TAYLOR_UID, TAYLOR_NAME, 7), PublicProfile(JORDAN_UID, JORDAN_NAME, 3))

  fun currentName(): String = currentUser.value.username

  override suspend fun getCurrentProfile(): PublicProfile = currentUser.value

  override suspend fun getProfile(uid: String): PublicProfile? =
      (others + currentUser.value).firstOrNull { it.uid == uid }

  override suspend fun registerUsername(username: String): PublicProfile =
      currentUser.updateAndGet {
        it.copy(username = username)
      }

  override suspend fun renameUsername(username: String): PublicProfile = currentUser.updateAndGet {
    it.copy(username = username)
  }

  override suspend fun uploadAvatar(imageBytes: ByteArray): PublicProfile =
      currentUser.updateAndGet {
        it.copy(avatarBytes = imageBytes)
      }

  override suspend fun removeAvatar(): PublicProfile = currentUser.updateAndGet {
    it.copy(avatarBytes = null)
  }

  override suspend fun searchProfiles(prefix: String): List<PublicProfile> = others.filter {
    it.username.startsWith(prefix, ignoreCase = true)
  }

  override suspend fun updatePrivacySettings(
      isPublic: Boolean,
      allowFriendRequests: Boolean,
  ): PublicProfile = currentUser.updateAndGet {
    it.copy(isPublic = isPublic, allowFriendRequests = allowFriendRequests)
  }

  private fun MutableStateFlow<PublicProfile>.updateAndGet(
      transform: (PublicProfile) -> PublicProfile
  ): PublicProfile {
    update(transform)
    return value
  }
}

/**
 * Taylor's shared guides, and the sharing settings of the user's own guides, which it writes to the
 * saved guides as Firestore stores them on the guide document.
 */
private class InMemoryMonumentSharingRepository(
    private val savedGuides: JourneySavedGuideRepository
) : MonumentSharingRepository {
  private val sharedByOwner = MutableStateFlow(mapOf(TAYLOR_UID to TAYLOR_SHARED_GUIDES))

  /** Every audience the user set, as guide ID and audience. */
  val audienceChanges = CopyOnWriteArrayList<Pair<String, ShareAudience>>()

  override suspend fun setShareAudience(
      guideId: String,
      audience: ShareAudience,
      recipientUids: Set<String>,
  ) {
    audienceChanges += guideId to audience
    savedGuides.updateShareSettings(
        guideId,
        MonumentShareSettings(
            audience = audience,
            sharedWithUids = recipientUids,
            sharedAtMillis =
                if (audience == ShareAudience.NONE) null else System.currentTimeMillis(),
        ),
    )
  }

  override suspend fun grantAccess(guideId: String, recipientUids: Set<String>) = Unit

  override suspend fun revokeAccess(guideId: String, recipientUids: Set<String>) = Unit

  override suspend fun dismissSharedGuide(ownerUid: String, guideId: String) = Unit

  override suspend fun getShareSettings(guideId: String): MonumentShareSettings =
      savedGuides.guide(guideId)?.shareSettings ?: MonumentShareSettings()

  override suspend fun getSharedGuideFrom(ownerUid: String, guideId: String): Guide? =
      sharedByOwner.value[ownerUid]?.firstOrNull { it.id == guideId }

  override suspend fun getSharedGuidesFrom(ownerUid: String): List<Guide> =
      sharedByOwner.value[ownerUid].orEmpty()

  override fun observeSharedGuidesFrom(ownerUid: String): Flow<List<Guide>> = sharedByOwner.map {
    it[ownerUid].orEmpty()
  }
}

/** The user's wishlist. Entries resolve to the friend guide they point to. */
private class InMemoryWishlistRepository(private val sharing: MonumentSharingRepository) :
    WishlistRepository {
  private val entries = MutableStateFlow<List<WishlistItem>>(emptyList())

  fun items(): List<WishlistItem> = entries.value

  override suspend fun addToWishlist(item: WishlistItem): WishlistItem {
    entries.update { current -> current.filterNot { it.monumentKey == item.monumentKey } + item }
    return item
  }

  override suspend fun removeFromWishlist(monumentKey: String) {
    entries.update { current -> current.filterNot { it.monumentKey == monumentKey } }
  }

  override suspend fun isWishlisted(monumentKey: String): Boolean =
      entries.value.any { it.monumentKey == monumentKey }

  override suspend fun getWishlist(): List<WishlistItem> = entries.value

  override fun observeWishlist(): Flow<List<WishlistItem>> = entries

  override suspend fun getResolvedWishlist(): List<ResolvedWishlistItem> =
      entries.value.map { item ->
        val guide = sharing.getSharedGuideFrom(item.sourceOwnerUid, item.sourceGuideId)
        if (guide != null) ResolvedWishlistItem.Available(item, guide)
        else ResolvedWishlistItem.Unavailable(item, WishlistUnavailableReason.GUIDE_DELETED)
      }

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

/** Friends have wishlisted nothing. The flow stays open, like a Firestore listener. */
private class EmptyFriendWishlistRepository : FriendWishlistRepository {
  override fun observeWishlistedMonumentNames(friendUid: String): Flow<List<String>> =
      MutableStateFlow(emptyList())
}

/** Unlocked achievements, written by the real evaluator. */
private class InMemoryAchievementRepository : AchievementRepository {
  private val unlocked = MutableStateFlow<List<UnlockedAchievement>>(emptyList())

  fun ids(): Set<String> = unlocked.value.map { it.achievementId }.toSet()

  override suspend fun unlockAchievement(achievementId: String): UnlockAchievementResult {
    if (achievementId in ids()) return UnlockAchievementResult.ALREADY_UNLOCKED
    unlocked.update { it + UnlockedAchievement(achievementId, System.currentTimeMillis()) }
    return UnlockAchievementResult.UNLOCKED
  }

  override suspend fun getUnlockedAchievements(): List<UnlockedAchievement> = unlocked.value

  override fun observeUnlockedAchievements(): Flow<List<UnlockedAchievement>> = unlocked

  override suspend fun getUnlockedAchievementsForUser(userUid: String): List<UnlockedAchievement> =
      emptyList()
}

/** Ranks the user and their current friends by verified monuments, like the Firestore one. */
private class InMemoryLeaderboardRepository(
    private val friends: InMemoryFriendRepository,
    private val profiles: InMemoryPublicProfileRepository,
) : LeaderboardRepository {
  override suspend fun recordVerifiedMonument(monument: MonumentKey): VerifiedMonumentResult =
      VerifiedMonumentResult.AlreadyCounted(profiles.getCurrentProfile().verifiedMonumentCount)

  override suspend fun getFriendsLeaderboard(): List<LeaderboardEntry> =
      (listOf(profiles.getCurrentProfile()) +
              friends.friendUids().mapNotNull { profiles.getProfile(it) })
          .sortedByDescending { it.verifiedMonumentCount }
          .mapIndexed { index, profile ->
            LeaderboardEntry(
                uid = profile.uid,
                username = profile.username,
                verifiedMonumentCount = profile.verifiedMonumentCount,
                rank = index + 1,
            )
          }
}

/** Taylor's profile, whose showcase holds and shows the Sainte-Chapelle guide. */
private class InMemoryFriendProfileRepository(
    private val profiles: InMemoryPublicProfileRepository,
    private val wishlist: InMemoryWishlistRepository,
) : FriendProfileRepository {
  override suspend fun getFriendProfile(friendUid: String): FriendProfileData? {
    val profile = profiles.getProfile(friendUid) ?: return null
    if (friendUid != TAYLOR_UID) return FriendProfileData(profile)
    val key = WishlistMonumentKey.forSharedGuide(TAYLOR_UID, SAINTE_CHAPELLE)
    return FriendProfileData(
        profile = profile,
        showcase =
            listOf(
                FriendShowcaseEntry(
                    id = SAINTE_CHAPELLE.id,
                    title = SAINTE_CHAPELLE.monumentName,
                    location = "Paris, France",
                    photoBytes = SAINTE_CHAPELLE.photoBytes,
                    wishlistKey = key,
                    isWishlisted = wishlist.isWishlisted(key),
                )
            ),
    )
  }

  override suspend fun getShowcasedGuide(friendUid: String, guideId: String): Guide? =
      SAINTE_CHAPELLE.takeIf {
        friendUid == TAYLOR_UID && guideId == SAINTE_CHAPELLE.id
      }
}

/** Offers the user's saved guides for the showcase and stores the chosen ones. */
private class InMemoryShowcaseRepository(private val savedGuides: JourneySavedGuideRepository) :
    ShowcaseRepository {
  private val selected = MutableStateFlow<List<String>>(emptyList())
  private var sharesGuides = false

  fun selectedIds(): List<String> = selected.value

  override suspend fun getAvailableMonuments(): List<ShowcaseMonument> =
      savedGuides.getSavedGuides().map {
        ShowcaseMonument(it.id, it.monumentName, "Paris, France", photoBytes = it.photoBytes)
      }

  override suspend fun getSelectedMonumentIds(): List<String> = selected.value

  override suspend fun isSharingGuides(): Boolean = sharesGuides

  override suspend fun saveSelectedMonumentIds(monumentIds: List<String>, shareGuides: Boolean) {
    selected.value = monumentIds
    sharesGuides = shareGuides
  }
}

/** Stands in for Wikidata: one landmark near the device. */
private class CountingNearbyLandmarkRepository : NearbyLandmarkRepository {
  @Volatile
  var searches = 0
    private set

  override suspend fun landmarksAround(center: Coordinates): List<NearbyLandmark> {
    searches++
    return listOf(NEARBY_LANDMARK)
  }
}
