/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.friends

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.roamswent.roam.model.achievement.AchievementEvaluationResult
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.AchievementProgress
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.FriendRequest as RepositoryFriendRequest
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.leaderboard.LeaderboardEntry
import com.github.roamswent.roam.model.leaderboard.LeaderboardException
import com.github.roamswent.roam.model.leaderboard.LeaderboardRepository
import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class FriendsRouteTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val leaderboardRepository =
      mockk<LeaderboardRepository> { coEvery { getFriendsLeaderboard() } returns emptyList() }

  @Test
  fun routeLoadsRepositoriesAndConnectsFriendActions() {
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    coEvery { profilesRepository.getCurrentProfile() } returns PublicProfile("self", "Traveler")
    coEvery { profilesRepository.getProfile("friend") } returns PublicProfile("friend", "Ada")
    coEvery { profilesRepository.getProfile("requester") } returns
        PublicProfile("requester", "Grace")
    coEvery { friendsRepository.getFriends() } returns listOf(Friendship("friendship", "friend"))
    coEvery { friendsRepository.getIncomingRequests() } returns
        listOf(RepositoryFriendRequest("request-id", "requester", "self"))
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()
    coEvery { friendsRepository.acceptFriendRequest("request-id") } returns Unit
    coEvery { friendsRepository.removeFriend("friend") } returns Unit
    var profileClicked = false
    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            profileName = "Traveler",
            onProfileClicked = { profileClicked = true },
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Ada").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friends_accept_request).performClick()
    composeTestRule.onNodeWithContentDescription("Open profile").performClick()
    composeTestRule.onNodeWithContentDescription("More options for Ada").performClick()
    composeTestRule.onNodeWithTag(C.Tag.friends_remove_friend).performClick()
    composeTestRule.onNodeWithText("Delete friend").performClick()
    composeTestRule.waitForIdle()

    coVerify { friendsRepository.acceptFriendRequest("request-id") }
    coVerify { friendsRepository.removeFriend("friend") }
    assert(profileClicked)
    // The Leaderboard segment was never opened, so the leaderboard was never loaded.
    coVerify(exactly = 0) { leaderboardRepository.getFriendsLeaderboard() }
  }

  @Test
  fun acceptingARequestOfflineShowsTheOfflineDialogAndSendsNothing() {
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    coEvery { profilesRepository.getCurrentProfile() } returns PublicProfile("self", "Traveler")
    coEvery { profilesRepository.getProfile("requester") } returns
        PublicProfile("requester", "Grace")
    coEvery { friendsRepository.getFriends() } returns emptyList()
    coEvery { friendsRepository.getIncomingRequests() } returns
        listOf(RepositoryFriendRequest("request-id", "requester", "self"))
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()
    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
            networkStatus = NetworkStatus { false },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.friends_accept_request).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog).assertIsDisplayed()
    coVerify(exactly = 0) { friendsRepository.acceptFriendRequest(any()) }

    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog_dismiss).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(C.Tag.offline_action_dialog).assertCountEquals(0)
    // The request is still there, so it can be accepted once back online.
    composeTestRule.onNodeWithTag(C.Tag.friends_accept_request).assertIsDisplayed()
  }

  @Test
  fun acceptingARequestEvaluatesAchievementsWithTheInjectedEvaluator() {
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    coEvery { profilesRepository.getCurrentProfile() } returns PublicProfile("self", "Traveler")
    coEvery { profilesRepository.getProfile("requester") } returns
        PublicProfile("requester", "Grace")
    coEvery { friendsRepository.getFriends() } returns emptyList()
    coEvery { friendsRepository.getIncomingRequests() } returns
        listOf(RepositoryFriendRequest("request-id", "requester", "self"))
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()
    coEvery { friendsRepository.acceptFriendRequest("request-id") } returns Unit
    val evaluator = CountingAchievementEvaluator()
    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
            achievementEvaluator = evaluator,
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(C.Tag.friends_accept_request).performClick()

    composeTestRule.waitUntil { evaluator.evaluations == 1 }
    coVerify { friendsRepository.acceptFriendRequest("request-id") }
  }

  @Test
  fun achievementFailureAfterAcceptingIsShownAfterTheConfirmation() {
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    coEvery { profilesRepository.getCurrentProfile() } returns PublicProfile("self", "Traveler")
    coEvery { profilesRepository.getProfile("requester") } returns
        PublicProfile("requester", "Grace")
    coEvery { friendsRepository.getFriends() } returns emptyList()
    coEvery { friendsRepository.getIncomingRequests() } returns
        listOf(RepositoryFriendRequest("request-id", "requester", "self"))
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()
    coEvery { friendsRepository.acceptFriendRequest("request-id") } returns Unit
    val evaluator = mockk<AchievementEvaluator>()
    coEvery { evaluator.evaluateAndUnlock() } throws IllegalStateException("offline")
    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
            achievementEvaluator = evaluator,
        )
      }
    }
    val achievementMessage = "Couldn’t update your achievements. They’ll be checked again later."

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(C.Tag.friends_accept_request).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithText("Friend request accepted.")
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithText("Dismiss").performClick()

    composeTestRule.onNodeWithText(achievementMessage).assertIsDisplayed()
    composeTestRule.onNodeWithText("Dismiss").performClick()
    composeTestRule.onAllNodesWithText(achievementMessage).assertCountEquals(0)
  }

  @Test
  fun sharedTabReportsFriendsWhoseMonumentsCouldNotBeLoaded() {
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    coEvery { profilesRepository.getCurrentProfile() } returns PublicProfile("self", "Traveler")
    coEvery { profilesRepository.getProfile(any()) } answers
        {
          PublicProfile(firstArg(), firstArg())
        }
    coEvery { friendsRepository.getFriends() } returns
        listOf(Friendship("f1", "ada"), Friendship("f2", "grace"))
    coEvery { friendsRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()
    val sharing = mockk<MonumentSharingRepository>()
    coEvery { sharing.getSharedGuidesFrom("ada") } throws IllegalStateException("denied")
    coEvery { sharing.getSharedGuidesFrom("grace") } returns
        listOf(
            Guide(
                id = "guide-1",
                photoBytes = byteArrayOf(1),
                monumentName = "Panthéon",
                confidence = 1.0,
                history = "",
                facts = emptyList(),
                culture = "",
            )
        )
    val wishlist = mockk<WishlistRepository>()
    every { wishlist.observeWishlist() } returns flowOf(emptyList())
    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
            monumentSharingRepository = sharing,
            wishlistRepository = wishlist,
        )
      }
    }
    val partialMessage = "Some shared monuments couldn’t be loaded. Pull down to try again."

    composeTestRule.onNodeWithTag(C.Tag.friends_tab_shared).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText(partialMessage).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("Panthéon").assertIsDisplayed()

    composeTestRule.onNodeWithText("Dismiss").performClick()
    composeTestRule.onAllNodesWithText(partialMessage).assertCountEquals(0)
  }

  @Test
  fun routeSupportsDefaultNavigationAndProfileArguments() {
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    coEvery { profilesRepository.getCurrentProfile() } returns null
    coEvery { profilesRepository.getProfile("friend") } returns PublicProfile("friend", "Ada")
    coEvery { friendsRepository.getFriends() } returns listOf(Friendship("friendship", "friend"))
    coEvery { friendsRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()
    var profileName by mutableStateOf<String?>(null)

    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            profileName = profileName,
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { profileName = "Ada" }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(C.Tag.home_profile_button).assertIsDisplayed()
    composeTestRule.onNodeWithText("Ada").assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Open profile").performClick()
    composeTestRule.onNodeWithTag(C.Tag.friends_friend_row).performClick()
  }

  @Test
  fun routeBuildsDefaultRepositoriesAndShowsTheirAuthenticationError() {
    val firestore = mockk<FirebaseFirestore>()
    val auth = mockk<FirebaseAuth>()
    mockkStatic(FirebaseFirestore::class)
    mockkStatic(FirebaseAuth::class)
    try {
      every { FirebaseFirestore.getInstance() } returns firestore
      every { firestore.firestoreSettings = any() } just Runs
      every { FirebaseAuth.getInstance() } returns auth
      every { auth.currentUser } returns null

      composeTestRule.setContent {
        SampleAppTheme { FriendsRoute(networkStatus = NetworkStatus.AlwaysOnline) }
      }
      composeTestRule.waitUntil(timeoutMillis = 5_000) {
        composeTestRule
            .onAllNodesWithText("Something went wrong. Please try again.")
            .fetchSemanticsNodes()
            .isNotEmpty()
      }

      composeTestRule.onNodeWithText("Something went wrong. Please try again.").assertIsDisplayed()
      composeTestRule.onNodeWithContentDescription("Open profile").performClick()
      composeTestRule.onNodeWithTag(C.Tag.friends_tab_leaderboard).performClick()
      composeTestRule.onNodeWithTag(C.Tag.friends_leaderboard_error).assertIsDisplayed()
    } finally {
      unmockkStatic(FirebaseAuth::class)
      unmockkStatic(FirebaseFirestore::class)
    }
  }

  @Test
  fun routeBuildsDefaultFriendRepositoryWhenProfileRepositoryIsInjected() {
    val firestore = mockk<FirebaseFirestore>()
    val auth = mockk<FirebaseAuth>()
    val profilesRepository = mockk<PublicProfileRepository>()
    mockkStatic(FirebaseFirestore::class)
    mockkStatic(FirebaseAuth::class)
    try {
      every { FirebaseFirestore.getInstance() } returns firestore
      every { firestore.firestoreSettings = any() } just Runs
      every { FirebaseAuth.getInstance() } returns auth
      every { auth.currentUser } returns null
      coEvery { profilesRepository.getCurrentProfile() } returns null

      composeTestRule.setContent {
        SampleAppTheme {
          FriendsRoute(
              publicProfileRepository = profilesRepository,
              networkStatus = NetworkStatus.AlwaysOnline,
          )
        }
      }
      composeTestRule.waitUntil(timeoutMillis = 5_000) {
        composeTestRule
            .onAllNodesWithText("Something went wrong. Please try again.")
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
    } finally {
      unmockkStatic(FirebaseAuth::class)
      unmockkStatic(FirebaseFirestore::class)
    }
  }

  @Test
  fun routeBuildsDefaultProfileRepositoryWhenFriendRepositoryIsInjected() {
    val firestore = mockk<FirebaseFirestore>()
    val auth = mockk<FirebaseAuth>()
    val friendsRepository = mockk<FriendRepository>()
    mockkStatic(FirebaseFirestore::class)
    mockkStatic(FirebaseAuth::class)
    try {
      every { FirebaseFirestore.getInstance() } returns firestore
      every { firestore.firestoreSettings = any() } just Runs
      every { FirebaseAuth.getInstance() } returns auth
      every { auth.currentUser } returns null

      composeTestRule.setContent {
        SampleAppTheme {
          FriendsRoute(
              friendRepository = friendsRepository,
              networkStatus = NetworkStatus.AlwaysOnline,
          )
        }
      }
      composeTestRule.waitUntil(timeoutMillis = 5_000) {
        composeTestRule
            .onAllNodesWithText("Something went wrong. Please try again.")
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
    } finally {
      unmockkStatic(FirebaseAuth::class)
      unmockkStatic(FirebaseFirestore::class)
    }
  }

  @Test
  fun routeRecomposesWhenItsPresentationArgumentsChange() {
    val initialFriendsRepository = mockk<FriendRepository>()
    val initialProfilesRepository = mockk<PublicProfileRepository>()
    val replacementFriendsRepository = mockk<FriendRepository>()
    val replacementProfilesRepository = mockk<PublicProfileRepository>()
    coEvery { initialProfilesRepository.getCurrentProfile() } returns null
    coEvery { initialFriendsRepository.getFriends() } returns emptyList()
    coEvery { initialFriendsRepository.getIncomingRequests() } returns emptyList()
    coEvery { initialFriendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { initialFriendsRepository.getBlockedUids() } returns emptySet()
    coEvery { replacementProfilesRepository.getCurrentProfile() } returns null
    coEvery { replacementFriendsRepository.getFriends() } returns emptyList()
    coEvery { replacementFriendsRepository.getIncomingRequests() } returns emptyList()
    coEvery { replacementFriendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { replacementFriendsRepository.getBlockedUids() } returns emptySet()
    var profileClicks = 0
    var profileName by mutableStateOf("Traveler")
    var friendRepository by mutableStateOf(initialFriendsRepository)
    var profilesRepository by mutableStateOf(initialProfilesRepository)
    var profileClickAction by mutableStateOf<() -> Unit>({ profileClicks++ })

    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            profileName = profileName,
            onProfileClicked = profileClickAction,
            friendRepository = friendRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle {
      profileName = "Ada"
      friendRepository = replacementFriendsRepository
      profilesRepository = replacementProfilesRepository
      profileClickAction = { profileClicks += 2 }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(C.Tag.home_profile_button).assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Open profile").performClick()
    assertEquals(2, profileClicks)
  }

  @Test
  fun routeSupportsExplicitNoOpNavigationCallbacks() {
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    coEvery { profilesRepository.getCurrentProfile() } returns null
    coEvery { profilesRepository.getProfile("friend") } returns PublicProfile("friend", "Ada")
    coEvery { friendsRepository.getFriends() } returns listOf(Friendship("friendship", "friend"))
    coEvery { friendsRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()

    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            modifier = Modifier,
            profileName = null,
            onProfileClicked = {},
            onFriendClicked = {},
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithContentDescription("Open profile").performClick()
    composeTestRule.onNodeWithTag(C.Tag.friends_friend_row).performClick()
  }

  private fun friendsWithAda(): Pair<FriendRepository, PublicProfileRepository> {
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    coEvery { profilesRepository.getCurrentProfile() } returns PublicProfile("self", "Traveler")
    coEvery { profilesRepository.getProfile("self") } returns
        PublicProfile("self", "Traveler", verifiedMonumentCount = 2)
    coEvery { profilesRepository.getProfile("friend") } returns
        PublicProfile("friend", "Ada", verifiedMonumentCount = 5)
    coEvery { friendsRepository.getFriends() } returns listOf(Friendship("friendship", "friend"))
    coEvery { friendsRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()
    return friendsRepository to profilesRepository
  }

  @Test
  fun routePassesInjectedLeaderboardToScreenAndHighlightsCurrentUser() {
    val (friendsRepository, profilesRepository) = friendsWithAda()
    coEvery { leaderboardRepository.getFriendsLeaderboard() } returns
        listOf(
            LeaderboardEntry("friend", "Ada", verifiedMonumentCount = 5, rank = 1),
            LeaderboardEntry("self", "Traveler", verifiedMonumentCount = 2, rank = 2),
        )
    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(C.Tag.friends_tab_leaderboard).performClick()

    composeTestRule
        .onNodeWithTag(C.Tag.friends_leaderboard_row)
        .assert(hasText("#1"))
        .assert(hasText("Ada"))
        .assert(hasText("5 monuments"))
    composeTestRule
        .onNodeWithTag(C.Tag.friends_leaderboard_current_user_row)
        .assert(hasText("#2"))
        .assert(hasText("Traveler"))
        .assert(hasText("You"))
    composeTestRule.onAllNodesWithTag(C.Tag.friends_leaderboard_empty).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.friends_leaderboard_error).assertCountEquals(0)
    coVerify(exactly = 1) { leaderboardRepository.getFriendsLeaderboard() }
  }

  @Test
  fun routeShowsLeaderboardFailureAndKeepsFriendsUsable() {
    val (friendsRepository, profilesRepository) = friendsWithAda()
    coEvery { leaderboardRepository.getFriendsLeaderboard() } throws
        LeaderboardException.FirestoreFailure(IllegalStateException("offline"))
    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(C.Tag.friends_friend_row).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friends_tab_leaderboard).performClick()

    composeTestRule.onNodeWithTag(C.Tag.friends_leaderboard_error).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.friends_leaderboard_empty).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.friends_tab_friends).performClick()
    composeTestRule.onNodeWithTag(C.Tag.friends_friend_row).assertIsDisplayed()
  }

  @Test
  fun routeBuildsDefaultLeaderboardFromItsFriendAndProfileRepositories() {
    val (friendsRepository, profilesRepository) = friendsWithAda()
    val firestore = mockk<FirebaseFirestore>()
    val auth = mockk<FirebaseAuth>()
    val user = mockk<FirebaseUser> { every { uid } returns "self" }
    mockkStatic(FirebaseFirestore::class)
    mockkStatic(FirebaseAuth::class)
    try {
      every { FirebaseFirestore.getInstance() } returns firestore
      every { firestore.firestoreSettings = any() } just Runs
      every { FirebaseAuth.getInstance() } returns auth
      every { auth.currentUser } returns user

      composeTestRule.setContent {
        SampleAppTheme {
          FriendsRoute(
              networkStatus = NetworkStatus.AlwaysOnline,
              friendRepository = friendsRepository,
              publicProfileRepository = profilesRepository,
          )
        }
      }
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag(C.Tag.friends_tab_leaderboard).performClick()

      // Ranked from the injected repositories' data: the default leaderboard reused them.
      composeTestRule
          .onNodeWithTag(C.Tag.friends_leaderboard_row)
          .assert(hasText("#1"))
          .assert(hasText("Ada"))
      composeTestRule
          .onNodeWithTag(C.Tag.friends_leaderboard_current_user_row)
          .assert(hasText("#2"))
          .assert(hasText("Traveler"))
      // Once for the friends list and once for the leaderboard.
      coVerify(exactly = 2) { friendsRepository.getFriends() }
      coVerify { profilesRepository.getProfile("self") }
    } finally {
      unmockkStatic(FirebaseAuth::class)
      unmockkStatic(FirebaseFirestore::class)
    }
  }

  @Test
  fun sharedTabLoadsMonumentsOnFirstShowAndConnectsActions() {
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    val sharing = mockk<MonumentSharingRepository>()
    val wishlist = mockk<WishlistRepository>(relaxed = true)
    coEvery { profilesRepository.getCurrentProfile() } returns PublicProfile("self", "Traveler")
    coEvery { profilesRepository.getProfile("friend") } returns PublicProfile("friend", "Ada")
    coEvery { friendsRepository.getFriends() } returns listOf(Friendship("friendship", "friend"))
    coEvery { friendsRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()
    coEvery { sharing.getSharedGuidesFrom("friend") } returns
        listOf(
            Guide(
                id = "guide-1",
                photoBytes = byteArrayOf(1),
                monumentName = "Panthéon",
                confidence = 1.0,
                history = "",
                facts = emptyList(),
                culture = "",
                discoveryDate = 1_000L,
            )
        )
    every { wishlist.observeWishlist() } returns flowOf(emptyList())
    coEvery { wishlist.addToWishlist(any()) } answers { firstArg() }
    var opened: Pair<String, String>? = null

    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
            monumentSharingRepository = sharing,
            wishlistRepository = wishlist,
            onSharedGuideClicked = { owner, guide -> opened = owner to guide },
        )
      }
    }
    composeTestRule.waitForIdle()
    coVerify(exactly = 0) { sharing.getSharedGuidesFrom(any()) }

    composeTestRule.onNodeWithTag(C.Tag.friends_tab_shared).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText("Panthéon").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("Ada").assertIsDisplayed()

    composeTestRule.onNodeWithText("Read the guide").performClick()
    composeTestRule.onNodeWithContentDescription("Add to wishlist").performClick()
    composeTestRule.waitForIdle()

    assertEquals("friend" to "guide-1", opened)
    coVerify { wishlist.addToWishlist(any()) }
  }

  @Test
  fun sharedTabShowsWishlistFailureAsMessage() {
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    val sharing = mockk<MonumentSharingRepository>()
    val wishlist = mockk<WishlistRepository>(relaxed = true)
    coEvery { profilesRepository.getCurrentProfile() } returns PublicProfile("self", "Traveler")
    coEvery { profilesRepository.getProfile(any()) } returns PublicProfile("friend", "Ada")
    coEvery { friendsRepository.getFriends() } returns listOf(Friendship("friendship", "friend"))
    coEvery { friendsRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()
    coEvery { sharing.getSharedGuidesFrom("friend") } returns
        listOf(
            Guide(
                id = "guide-1",
                photoBytes = byteArrayOf(1),
                monumentName = "Panthéon",
                confidence = 1.0,
                history = "",
                facts = emptyList(),
                culture = "",
                discoveryDate = 1_000L,
            )
        )
    every { wishlist.observeWishlist() } returns flowOf(emptyList())
    coEvery { wishlist.addToWishlist(any()) } throws IllegalStateException("offline")

    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
            monumentSharingRepository = sharing,
            wishlistRepository = wishlist,
        )
      }
    }
    composeTestRule.onNodeWithTag(C.Tag.friends_tab_shared).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText("Panthéon").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithContentDescription("Add to wishlist").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithText("Couldn’t update your wishlist. Try again.")
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.onNodeWithText("Dismiss").performClick()
    composeTestRule.onNodeWithText("Couldn’t update your wishlist. Try again.").assertDoesNotExist()
  }

  @Test
  fun dismissingFriendFeedbackPreservesPendingWishlistFailure() {
    val (friendsRepository, profilesRepository) = friendsWithAda()
    val sharing = mockk<MonumentSharingRepository>()
    val wishlist = mockk<WishlistRepository>()
    coEvery { friendsRepository.sendFriendRequest("other") } returns
        RepositoryFriendRequest("request-id", "self", "other")
    coEvery { profilesRepository.searchProfiles("bad") } throws
        IllegalStateException("profile search failed")
    coEvery { sharing.getSharedGuidesFrom("friend") } returns
        listOf(
            Guide(
                id = "guide-1",
                photoBytes = byteArrayOf(1),
                monumentName = "Panthéon",
                confidence = 1.0,
                history = "",
                facts = emptyList(),
                culture = "",
                discoveryDate = 1_000L,
            )
        )
    every { wishlist.observeWishlist() } returns flowOf(emptyList())
    coEvery { wishlist.addToWishlist(any()) } throws IllegalStateException("offline")
    lateinit var friendsViewModel: FriendsViewModel

    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
            monumentSharingRepository = sharing,
            wishlistRepository = wishlist,
        )
        friendsViewModel = viewModel()
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { friendsViewModel.sendRequest(FriendUser("other", "Other")) }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText("Friend request sent.").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag(C.Tag.friends_tab_shared).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText("Panthéon").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithContentDescription("Add to wishlist").performClick()
    composeTestRule.waitForIdle()
    coVerify { wishlist.addToWishlist(any()) }
    composeTestRule.onNodeWithText("Friend request sent.").assertIsDisplayed()
    composeTestRule.runOnIdle { friendsViewModel.searchUsers("bad") }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithText("Something went wrong. Please try again.")
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.onNodeWithText("Dismiss").performClick()
    composeTestRule.onNodeWithText("Friend request sent.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Dismiss").performClick()
    composeTestRule.onNodeWithText("Couldn’t update your wishlist. Try again.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Dismiss").performClick()
    composeTestRule.onNodeWithText("Couldn’t update your wishlist. Try again.").assertDoesNotExist()
  }

  @Test
  fun sharedTabPagesAndReloadsThroughItsViewModel() {
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    val sharing = mockk<MonumentSharingRepository>()
    val wishlist = mockk<WishlistRepository>(relaxed = true)
    coEvery { profilesRepository.getCurrentProfile() } returns PublicProfile("self", "Traveler")
    coEvery { profilesRepository.getProfile(any()) } returns PublicProfile("friend", "Ada")
    coEvery { friendsRepository.getFriends() } returns listOf(Friendship("friendship", "friend"))
    coEvery { friendsRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()
    coEvery { sharing.getSharedGuidesFrom("friend") } returns
        (1..11).map { index ->
          Guide(
              id = "guide-$index",
              photoBytes = byteArrayOf(1),
              monumentName = "Monument $index",
              confidence = 1.0,
              history = "",
              facts = emptyList(),
              culture = "",
              discoveryDate = index.toLong(),
          )
        }
    every { wishlist.observeWishlist() } returns flowOf(emptyList())

    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
            monumentSharingRepository = sharing,
            wishlistRepository = wishlist,
        )
      }
    }
    composeTestRule.onNodeWithTag(C.Tag.friends_tab_shared).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.friends_shared_pager)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.onNodeWithContentDescription("Page 2 of 2").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithContentDescription("Page 2 of 2").assertIsSelected()

    composeTestRule.onNodeWithTag(C.Tag.friends_shared_list).performTouchInput { swipeDown() }
    composeTestRule.waitForIdle()
    coVerify(atLeast = 2) { sharing.getSharedGuidesFrom("friend") }
  }

  @Test
  fun failureWithoutMessageStillShowsTranslatedError() {
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    coEvery { profilesRepository.getCurrentProfile() } returns PublicProfile("self", "Traveler")
    coEvery { profilesRepository.getProfile("friend") } returns PublicProfile("friend", "Ada")
    coEvery { friendsRepository.getFriends() } returns listOf(Friendship("friendship", "friend"))
    coEvery { friendsRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()
    coEvery { friendsRepository.removeFriend("friend") } throws IllegalStateException()

    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithContentDescription("More options for Ada").performClick()
    composeTestRule.onNodeWithTag(C.Tag.friends_remove_friend).performClick()
    composeTestRule.onNodeWithText("Delete friend").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithText("Something went wrong. Please try again.")
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.onNodeWithText("Dismiss").performClick()
    composeTestRule
        .onAllNodesWithText("Something went wrong. Please try again.")
        .assertCountEquals(0)
  }

  @Test
  fun dismissingAFriendsMessageBeforeOpeningSharedTabIsSupported() {
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    coEvery { profilesRepository.getCurrentProfile() } returns PublicProfile("self", "Traveler")
    coEvery { profilesRepository.getProfile("friend") } returns PublicProfile("friend", "Ada")
    coEvery { friendsRepository.getFriends() } returns listOf(Friendship("friendship", "friend"))
    coEvery { friendsRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()
    coEvery { friendsRepository.removeFriend("friend") } throws IllegalStateException("offline")

    composeTestRule.setContent {
      SampleAppTheme {
        FriendsRoute(
            networkStatus = NetworkStatus.AlwaysOnline,
            friendRepository = friendsRepository,
            publicProfileRepository = profilesRepository,
            leaderboardRepository = leaderboardRepository,
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithContentDescription("More options for Ada").performClick()
    composeTestRule.onNodeWithTag(C.Tag.friends_remove_friend).performClick()
    composeTestRule.onNodeWithText("Delete friend").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText("Dismiss").fetchSemanticsNodes().isNotEmpty()
    }

    composeTestRule.onNodeWithText("Dismiss").performClick()
    composeTestRule.onAllNodesWithText("Dismiss").assertCountEquals(0)
  }

  @Test
  fun sharedTabBuildsDefaultSharingRepositoryAndShowsEmptyState() {
    val firestore = mockk<FirebaseFirestore>()
    val auth = mockk<FirebaseAuth>()
    val friendsRepository = mockk<FriendRepository>()
    val profilesRepository = mockk<PublicProfileRepository>()
    val wishlist = mockk<WishlistRepository>(relaxed = true)
    every { wishlist.observeWishlist() } returns flowOf(emptyList())
    coEvery { profilesRepository.getCurrentProfile() } returns PublicProfile("self", "Traveler")
    coEvery { friendsRepository.getFriends() } returns emptyList()
    coEvery { friendsRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendsRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendsRepository.getBlockedUids() } returns emptySet()
    mockkStatic(FirebaseFirestore::class)
    mockkStatic(FirebaseAuth::class)
    try {
      every { FirebaseFirestore.getInstance() } returns firestore
      every { firestore.firestoreSettings = any() } just Runs
      every { FirebaseAuth.getInstance() } returns auth
      every { auth.currentUser } returns null

      composeTestRule.setContent {
        SampleAppTheme {
          FriendsRoute(
              networkStatus = NetworkStatus.AlwaysOnline,
              friendRepository = friendsRepository,
              publicProfileRepository = profilesRepository,
              leaderboardRepository = leaderboardRepository,
              wishlistRepository = wishlist,
          )
        }
      }
      composeTestRule.onNodeWithTag(C.Tag.friends_tab_shared).performClick()
      composeTestRule.waitUntil(timeoutMillis = 5_000) {
        composeTestRule
            .onAllNodesWithTag(C.Tag.friends_shared_empty)
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
    } finally {
      unmockkStatic(FirebaseAuth::class)
      unmockkStatic(FirebaseFirestore::class)
    }
  }
}

/** Counts the evaluations a route asks for, without reading or unlocking anything. */
private class CountingAchievementEvaluator : AchievementEvaluator {
  @Volatile
  var evaluations = 0
    private set

  override suspend fun getProgress(): List<AchievementProgress> = emptyList()

  override suspend fun evaluateAndUnlock(): AchievementEvaluationResult {
    evaluations++
    return AchievementEvaluationResult(newlyUnlocked = emptyList(), progress = emptyList())
  }
}
