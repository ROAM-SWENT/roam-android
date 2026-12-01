// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.friends

import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.achievement.AchievementEvaluationResult
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.FriendRequest as RepositoryFriendRequest
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.leaderboard.LeaderboardRepository
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FriendsViewModelAchievementTest {
  private val dispatcher = StandardTestDispatcher()
  private val friendRepository = mockk<FriendRepository>()
  private val publicProfileRepository = mockk<PublicProfileRepository>()
  private val leaderboardRepository = mockk<LeaderboardRepository>()
  private val achievementEvaluator = mockk<AchievementEvaluator>()

  private val firstFriend =
      requireNotNull(AchievementCatalog.findById(AchievementCatalog.ID_FIRST_FRIEND))
  private val friends5 =
      requireNotNull(AchievementCatalog.findById(AchievementCatalog.ID_FRIENDS_5))

  private val sampleUser = FriendUser("friend-1", "Alice")
  private val sampleRequest = FriendRequest(sampleUser, id = "req-1")

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    coEvery { publicProfileRepository.getCurrentProfile() } returns PublicProfile("self", "Me")
    coEvery { publicProfileRepository.getProfile(any()) } coAnswers
        {
          val uid = firstArg<String>()
          PublicProfile(uid, "name-$uid")
        }
    coEvery { friendRepository.getFriends() } returns listOf(Friendship("pair-1", "friend-1"))
    coEvery { friendRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendRepository.acceptFriendRequest(any()) } returns Unit
    coEvery { friendRepository.rejectFriendRequest(any()) } returns Unit
    coEvery { friendRepository.removeFriend(any()) } returns Unit
    coEvery { friendRepository.sendFriendRequest(any()) } returns
        RepositoryFriendRequest("out-1", "self", "friend-1")
    coEvery { friendRepository.cancelFriendRequest(any()) } returns Unit
    coEvery { leaderboardRepository.getFriendsLeaderboard() } returns emptyList()
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun acceptRequest_triggersEvaluatorPopulatesUnlocksAndClearFeedbackResetsBoth() =
      runTest(dispatcher) {
        coEvery { achievementEvaluator.evaluateAndUnlock() } returnsMany
            listOf(
                AchievementEvaluationResult(listOf(firstFriend), emptyList()),
                AchievementEvaluationResult(listOf(firstFriend, friends5), emptyList()),
                AchievementEvaluationResult(emptyList(), emptyList()),
            )
        val viewModel =
            FriendsViewModel(
                friendRepository,
                publicProfileRepository,
                leaderboardRepository,
                achievementEvaluator = achievementEvaluator,
            )

        viewModel.acceptRequest(sampleRequest)
        advanceUntilIdle()
        assertEquals(listOf(firstFriend), viewModel.uiState.value.newlyUnlockedAchievements)
        assertNull(viewModel.uiState.value.achievementError)

        viewModel.acceptRequest(sampleRequest)
        advanceUntilIdle()
        assertEquals(
            listOf(firstFriend, friends5),
            viewModel.uiState.value.newlyUnlockedAchievements,
        )

        viewModel.acceptRequest(sampleRequest)
        advanceUntilIdle()
        coVerify(exactly = 3) { achievementEvaluator.evaluateAndUnlock() }

        viewModel.clearAchievementFeedback()
        assertTrue(viewModel.uiState.value.newlyUnlockedAchievements.isEmpty())
        assertNull(viewModel.uiState.value.achievementError)
      }

  @Test
  fun nonAcceptFriendMutations_doNotTriggerEvaluator() =
      runTest(dispatcher) {
        val viewModel =
            FriendsViewModel(
                friendRepository,
                publicProfileRepository,
                leaderboardRepository,
                achievementEvaluator = achievementEvaluator,
            )

        viewModel.rejectRequest(sampleRequest)
        advanceUntilIdle()
        viewModel.removeFriend(sampleUser)
        advanceUntilIdle()
        viewModel.sendRequest(sampleUser)
        advanceUntilIdle()
        viewModel.cancelRequest(sampleRequest)
        advanceUntilIdle()

        coVerify(exactly = 0) { achievementEvaluator.evaluateAndUnlock() }
      }

  @Test
  fun evaluatorFailure_setsAchievementErrorWhilePreservingMessageAndRefreshedFriends() =
      runTest(dispatcher) {
        val evalError = IllegalStateException("achievement eval failed")
        coEvery { achievementEvaluator.evaluateAndUnlock() } throws evalError
        val viewModel =
            FriendsViewModel(
                friendRepository,
                publicProfileRepository,
                leaderboardRepository,
                achievementEvaluator = achievementEvaluator,
            )

        viewModel.acceptRequest(sampleRequest)
        advanceUntilIdle()

        assertEquals("Friend request accepted.", viewModel.uiState.value.message)
        assertNull(viewModel.uiState.value.error)
        assertEquals(
            listOf(FriendUser("friend-1", "name-friend-1")),
            viewModel.uiState.value.friends,
        )
        assertSame(evalError, viewModel.uiState.value.achievementError)

        viewModel.clearAchievementFeedback()
        assertNull(viewModel.uiState.value.achievementError)
      }

  @Test
  fun nullAchievementEvaluator_isSafeNoOpOnAccept() =
      runTest(dispatcher) {
        val viewModel =
            FriendsViewModel(
                friendRepository,
                publicProfileRepository,
                leaderboardRepository,
                achievementEvaluator = null,
            )

        viewModel.acceptRequest(sampleRequest)
        advanceUntilIdle()

        assertEquals("Friend request accepted.", viewModel.uiState.value.message)
        assertTrue(viewModel.uiState.value.newlyUnlockedAchievements.isEmpty())
        assertNull(viewModel.uiState.value.achievementError)
      }

  @Test
  fun evaluatorCancellation_isRethrownAndDoesNotSetAchievementError() =
      runTest(dispatcher) {
        coEvery { achievementEvaluator.evaluateAndUnlock() } throws
            kotlinx.coroutines.CancellationException("cancelled")
        val viewModel =
            FriendsViewModel(
                friendRepository,
                publicProfileRepository,
                leaderboardRepository,
                achievementEvaluator = achievementEvaluator,
            )

        viewModel.acceptRequest(sampleRequest)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.achievementError)
      }
}
