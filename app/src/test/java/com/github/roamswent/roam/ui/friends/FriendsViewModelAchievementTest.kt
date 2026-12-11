// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.friends

import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.achievement.AchievementEvaluationResult
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.PendingAchievementEvaluationStore
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.FriendRequest as RepositoryFriendRequest
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.leaderboard.LeaderboardRepository
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    coEvery { friendRepository.getBlockedUids() } returns emptySet()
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

        assertEquals(R.string.friends_request_accepted, viewModel.uiState.value.message)
        assertNull(viewModel.uiState.value.error)
        assertEquals(
            listOf(FriendUser("friend-1", "name-friend-1")),
            viewModel.uiState.value.friends,
        )
        assertSame(evalError, viewModel.uiState.value.achievementError)

        viewModel.clearAchievementError()
        assertNull(viewModel.uiState.value.achievementError)
        assertEquals(R.string.friends_request_accepted, viewModel.uiState.value.message)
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

        assertEquals(R.string.friends_request_accepted, viewModel.uiState.value.message)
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

  @Test
  fun acceptRequest_achievementEvaluationDoesNotBlockMutationOrFriendsRefresh() =
      runTest(dispatcher) {
        val evalDeferred = CompletableDeferred<AchievementEvaluationResult>()
        coEvery { achievementEvaluator.evaluateAndUnlock() } coAnswers { evalDeferred.await() }
        val viewModel =
            FriendsViewModel(
                friendRepository,
                publicProfileRepository,
                leaderboardRepository,
                achievementEvaluator = achievementEvaluator,
            )

        viewModel.acceptRequest(sampleRequest)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isMutating)
        assertEquals(R.string.friends_request_accepted, viewModel.uiState.value.message)
        assertEquals(
            listOf(FriendUser("friend-1", "name-friend-1")),
            viewModel.uiState.value.friends,
        )
        assertTrue(viewModel.uiState.value.newlyUnlockedAchievements.isEmpty())

        evalDeferred.complete(AchievementEvaluationResult(listOf(firstFriend), emptyList()))
        advanceUntilIdle()
        assertEquals(listOf(firstFriend), viewModel.uiState.value.newlyUnlockedAchievements)
      }

  @Test
  fun loadFriends_retriesPendingEvaluationAndClearsPendingOnSuccess() =
      runTest(dispatcher) {
        val store = FakePendingStore(initialPending = true)
        coEvery { achievementEvaluator.evaluateAndUnlock() } returnsMany
            listOf(
                AchievementEvaluationResult(listOf(firstFriend), emptyList()),
                AchievementEvaluationResult(emptyList(), emptyList()),
            )
        val viewModel =
            FriendsViewModel(
                friendRepository,
                publicProfileRepository,
                leaderboardRepository,
                achievementEvaluator = achievementEvaluator,
                pendingAchievementEvaluationStore = store,
            )

        viewModel.loadFriends()
        advanceUntilIdle()

        assertEquals(listOf(firstFriend), viewModel.uiState.value.newlyUnlockedAchievements)
        assertFalse(store.isPending())
        assertEquals(1, store.clearCalls)

        store.markPending()
        viewModel.loadFriends()
        advanceUntilIdle()

        assertFalse(store.isPending())
        assertEquals(2, store.clearCalls)
        coVerify(exactly = 2) { achievementEvaluator.evaluateAndUnlock() }
      }

  @Test
  fun loadFriends_keepsPendingFlagAndSetsAchievementErrorWhenRetryFails() =
      runTest(dispatcher) {
        val store = FakePendingStore(initialPending = true)
        val evalError = IllegalStateException("retry failed")
        coEvery { achievementEvaluator.evaluateAndUnlock() } throws evalError
        val viewModel =
            FriendsViewModel(
                friendRepository,
                publicProfileRepository,
                leaderboardRepository,
                achievementEvaluator = achievementEvaluator,
                pendingAchievementEvaluationStore = store,
            )

        viewModel.loadFriends()
        advanceUntilIdle()

        assertSame(evalError, viewModel.uiState.value.achievementError)
        assertTrue(store.isPending())
        assertEquals(0, store.clearCalls)
      }

  @Test
  fun loadFriends_skipsEvaluationWhenNoPendingRetry() =
      runTest(dispatcher) {
        val store = FakePendingStore(initialPending = false)
        val viewModel =
            FriendsViewModel(
                friendRepository,
                publicProfileRepository,
                leaderboardRepository,
                achievementEvaluator = achievementEvaluator,
                pendingAchievementEvaluationStore = store,
            )

        viewModel.loadFriends()
        advanceUntilIdle()

        coVerify(exactly = 0) { achievementEvaluator.evaluateAndUnlock() }
        assertEquals(0, store.clearCalls)
      }

  private class FakePendingStore(initialPending: Boolean = false) :
      PendingAchievementEvaluationStore {
    private var pending = initialPending
    var clearCalls = 0
      private set

    override fun isPending(): Boolean = pending

    override fun markPending() {
      pending = true
    }

    override fun clearPending() {
      pending = false
      clearCalls++
    }
  }
}
