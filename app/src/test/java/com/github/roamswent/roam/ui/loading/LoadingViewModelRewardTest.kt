// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.loading

import android.net.Uri
import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.achievement.AchievementEvaluationResult
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.ai.DiscoveryRequest
import com.github.roamswent.roam.model.ai.ImagePayload
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.ai.MonumentGuideRepository
import com.github.roamswent.roam.model.ai.UserPreferences
import com.github.roamswent.roam.model.guide.FakeSavedGuideRepository
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.interests.UserInterestsRepository
import com.github.roamswent.roam.model.interests.UserInterestsState
import com.github.roamswent.roam.model.leaderboard.LeaderboardEntry
import com.github.roamswent.roam.model.leaderboard.LeaderboardRepository
import com.github.roamswent.roam.model.leaderboard.MonumentKey
import com.github.roamswent.roam.model.leaderboard.VerifiedMonumentResult
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.wishlist.WishlistScanCleaner
import com.github.roamswent.roam.model.xp.UserXp
import com.github.roamswent.roam.model.xp.XpRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LoadingViewModelRewardTest {
  private val dispatcher = StandardTestDispatcher()
  private val guideRepository = mockk<MonumentGuideRepository>()
  private val achievementEvaluator = mockk<AchievementEvaluator>()
  private val xpRepository = mockk<XpRepository>()
  private val leaderboard = FakeLeaderboard()
  private val uri = Uri.parse("content://capture/photo.jpg")
  private val image = ImagePayload(byteArrayOf(1), "image/jpeg")
  private val request = DiscoveryRequest(image, null, UserPreferences("en-US"))
  private val firstDiscovery =
      requireNotNull(AchievementCatalog.findById(AchievementCatalog.ID_FIRST_DISCOVERY))

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    coEvery { guideRepository.guideFor(request) } returns nearGuide()
    coEvery { xpRepository.getXp() } returns UserXp(330)
    every { xpRepository.observeXp() } returns emptyFlow()
    coEvery { achievementEvaluator.evaluateAndUnlock() } returns
        AchievementEvaluationResult(emptyList(), emptyList())
    coEvery { achievementEvaluator.warmUp() } returns Unit
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun newVerifiedMonumentWithABadgeIsCelebrated() =
      runTest(dispatcher) {
        coEvery { achievementEvaluator.evaluateAndUnlock() } returns
            AchievementEvaluationResult(listOf(firstDiscovery), emptyList())
        val viewModel = createViewModel()

        advanceUntilIdle()

        val reward = (viewModel.scanReward.value as ScanRewardState.Ready).reward
        assertEquals(330L, reward.xpBefore)
        assertEquals(120L, reward.xpGained)
        assertEquals(listOf(firstDiscovery), reward.newAchievements)
        assertNull(reward.leaderboard)
        assertFalse(viewModel.rewardUnavailable.value)
      }

  @Test
  fun alreadyCountedMonumentWithoutBadgeIsNotCelebrated() =
      runTest(dispatcher) {
        leaderboard.result = VerifiedMonumentResult.AlreadyCounted(4)
        val viewModel = createViewModel()

        advanceUntilIdle()

        assertEquals(ScanRewardState.None, viewModel.scanReward.value)
        // Earning nothing is a known reward, not one that could not be computed.
        assertFalse(viewModel.rewardUnavailable.value)
      }

  @Test
  fun unverifiedVisitEarnsOnlyItsBadges() =
      runTest(dispatcher) {
        coEvery { guideRepository.guideFor(request) } returns nearGuide().copy(location = null)
        coEvery { achievementEvaluator.evaluateAndUnlock() } returns
            AchievementEvaluationResult(listOf(firstDiscovery), emptyList())
        val viewModel = createViewModel()

        advanceUntilIdle()

        val reward = (viewModel.scanReward.value as ScanRewardState.Ready).reward
        assertEquals(100L, reward.xpGained)
        assertTrue(leaderboard.recorded.isEmpty())
      }

  @Test
  fun unknownXpIsNotCelebrated() =
      runTest(dispatcher) {
        coEvery { xpRepository.getXp() } throws IllegalStateException("offline")
        val viewModel = createViewModel()

        advanceUntilIdle()

        assertEquals(ScanRewardState.None, viewModel.scanReward.value)
        assertTrue(viewModel.rewardUnavailable.value)
      }

  @Test
  fun failedSaveIsNotCelebrated() =
      runTest(dispatcher) {
        val failing = mockk<SavedGuideRepository>()
        coEvery { failing.addGuide(any()) } throws IllegalStateException("save failed")
        val viewModel = createViewModel(savedGuideRepository = failing)

        advanceUntilIdle()

        assertEquals(ScanRewardState.None, viewModel.scanReward.value)
        // Without a saved guide the scan earns nothing, so there is no XP to explain.
        assertFalse(viewModel.rewardUnavailable.value)
      }

  @Test
  fun rewardIsPendingUntilKnownAndGivesUpAfterTheTimeout() =
      runTest(dispatcher) {
        val evaluation = CompletableDeferred<AchievementEvaluationResult>()
        coEvery { achievementEvaluator.evaluateAndUnlock() } coAnswers { evaluation.await() }
        val viewModel = createViewModel()

        runCurrent()
        assertEquals(ScanRewardState.Pending, viewModel.scanReward.value)
        assertFalse(viewModel.rewardUnavailable.value)

        advanceTimeBy(LoadingViewModel.REWARD_TIMEOUT_MILLIS + 1)
        assertEquals(ScanRewardState.None, viewModel.scanReward.value)
        assertTrue(viewModel.rewardUnavailable.value)

        // A late result never brings the reward back once the guide is shown.
        evaluation.complete(AchievementEvaluationResult(listOf(firstDiscovery), emptyList()))
        advanceUntilIdle()
        assertEquals(ScanRewardState.None, viewModel.scanReward.value)
      }

  @Test
  fun slowAchievementsAfterTheSaveAreStillCelebrated() =
      runTest(dispatcher) {
        val evaluation = CompletableDeferred<AchievementEvaluationResult>()
        coEvery { achievementEvaluator.evaluateAndUnlock() } coAnswers { evaluation.await() }
        val viewModel = createViewModel()

        advanceTimeBy(LoadingViewModel.REWARD_TIMEOUT_MILLIS - 1)
        assertEquals(ScanRewardState.Pending, viewModel.scanReward.value)

        evaluation.complete(AchievementEvaluationResult(listOf(firstDiscovery), emptyList()))
        advanceUntilIdle()
        val reward = (viewModel.scanReward.value as ScanRewardState.Ready).reward
        assertEquals(120L, reward.xpGained)
      }

  @Test
  fun unconfirmedSaveGivesUpAfterTheTimeout() =
      runTest(dispatcher) {
        val save = CompletableDeferred<Unit>()
        val saves = mockk<SavedGuideRepository>()
        coEvery { saves.addGuide(any()) } coAnswers
            {
              save.await()
              firstArg()
            }
        val viewModel = createViewModel(savedGuideRepository = saves)

        advanceTimeBy(LoadingViewModel.REWARD_TIMEOUT_MILLIS - 1)
        assertEquals(ScanRewardState.Pending, viewModel.scanReward.value)

        advanceTimeBy(2)
        assertEquals(ScanRewardState.None, viewModel.scanReward.value)

        // A save confirmed later never brings the reward back once the guide is shown.
        save.complete(Unit)
        advanceUntilIdle()
        assertEquals(ScanRewardState.None, viewModel.scanReward.value)
      }

  @Test
  fun verifiedVisitIsRecordedWhileTheAchievementsAreEvaluated() =
      runTest(dispatcher) {
        val record = CompletableDeferred<Unit>()
        leaderboard.recordGate = record
        val evaluation = CompletableDeferred<AchievementEvaluationResult>()
        coEvery { achievementEvaluator.evaluateAndUnlock() } coAnswers { evaluation.await() }
        val viewModel = createViewModel()

        runCurrent()
        // Both calls are in flight at once: neither waits for the other to finish.
        assertEquals(1, leaderboard.recorded.size)
        coVerify(exactly = 1) { achievementEvaluator.evaluateAndUnlock() }

        evaluation.complete(AchievementEvaluationResult(listOf(firstDiscovery), emptyList()))
        runCurrent()
        assertEquals(ScanRewardState.Pending, viewModel.scanReward.value)

        record.complete(Unit)
        advanceUntilIdle()
        assertEquals(120L, (viewModel.scanReward.value as ScanRewardState.Ready).reward.xpGained)
      }

  @Test
  fun slowWishlistCleanupDoesNotDelayTheReward() =
      runTest(dispatcher) {
        val cleaner = mockk<WishlistScanCleaner>()
        coEvery { cleaner.removeScanned(any(), any()) } coAnswers
            {
              CompletableDeferred<Int>().await()
            }
        val viewModel = createViewModel(wishlistScanCleaner = cleaner)

        runCurrent()

        coVerify(exactly = 1) { cleaner.removeScanned(any(), any()) }
        assertEquals(20L, (viewModel.scanReward.value as ScanRewardState.Ready).reward.xpGained)
      }

  @Test
  fun unavailableRewardIsClearedOnceShown() =
      runTest(dispatcher) {
        coEvery { xpRepository.getXp() } throws IllegalStateException("offline")
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertTrue(viewModel.rewardUnavailable.value)

        viewModel.clearRewardUnavailable()

        assertFalse(viewModel.rewardUnavailable.value)
      }

  @Test
  fun nextScanClearsAnUnavailableReward() =
      runTest(dispatcher) {
        val evaluation = CompletableDeferred<AchievementEvaluationResult>()
        var evaluations = 0
        coEvery { achievementEvaluator.evaluateAndUnlock() } coAnswers
            {
              if (evaluations++ == 0) evaluation.await()
              else AchievementEvaluationResult(emptyList(), emptyList())
            }
        val viewModel = createViewModel()
        advanceTimeBy(LoadingViewModel.REWARD_TIMEOUT_MILLIS + 1)
        assertTrue(viewModel.rewardUnavailable.value)

        viewModel.startDiscovery()
        runCurrent()

        assertFalse(viewModel.rewardUnavailable.value)
      }

  @Test
  fun achievementUnlocksAreWarmedUpWhileTheGuideIsGenerated() =
      runTest(dispatcher) {
        val generated = CompletableDeferred<MonumentGuide>()
        coEvery { guideRepository.guideFor(request) } coAnswers { generated.await() }
        val viewModel = createViewModel()

        runCurrent()

        coVerify(exactly = 1) { achievementEvaluator.warmUp() }
        coVerify(exactly = 0) { achievementEvaluator.evaluateAndUnlock() }
        generated.complete(nearGuide())
        advanceUntilIdle()
        assertTrue(viewModel.scanReward.value is ScanRewardState.Ready)
      }

  @Test
  fun failedWarmUpDoesNotAffectTheScan() =
      runTest(dispatcher) {
        coEvery { achievementEvaluator.warmUp() } throws IllegalStateException("cold")
        coEvery { achievementEvaluator.evaluateAndUnlock() } returns
            AchievementEvaluationResult(listOf(firstDiscovery), emptyList())
        val viewModel = createViewModel()

        advanceUntilIdle()

        assertEquals(120L, (viewModel.scanReward.value as ScanRewardState.Ready).reward.xpGained)
        assertFalse(viewModel.rewardUnavailable.value)
      }

  @Test
  fun cancelledWarmUpDoesNotAffectTheScan() =
      runTest(dispatcher) {
        coEvery { achievementEvaluator.warmUp() } throws CancellationException("cancelled")
        coEvery { achievementEvaluator.evaluateAndUnlock() } returns
            AchievementEvaluationResult(listOf(firstDiscovery), emptyList())
        val viewModel = createViewModel()

        advanceUntilIdle()

        assertEquals(120L, (viewModel.scanReward.value as ScanRewardState.Ready).reward.xpGained)
      }

  @Test
  fun overtakingAFriendIsPartOfTheReward() =
      runTest(dispatcher) {
        leaderboard.entries =
            listOf(
                LeaderboardEntry("ada", "Ada", 42, rank = 1, level = 4),
                LeaderboardEntry("grace", "Grace", 5, rank = 2, level = 3),
                LeaderboardEntry("me", "Victor", 5, rank = 3, level = 3),
            )
        leaderboard.result = VerifiedMonumentResult.Counted(6)
        val viewModel = createViewModel(currentUserUid = "me")

        advanceUntilIdle()

        val move = (viewModel.scanReward.value as ScanRewardState.Ready).reward.leaderboard
        assertEquals(3, move?.rankBefore)
        assertEquals(2, move?.rankAfter)
        assertEquals(listOf("ada", "me", "grace"), move?.after?.map { it.uid })
      }

  @Test
  fun noMoveOrNoFriendsLeavesTheLeaderboardOut() =
      runTest(dispatcher) {
        leaderboard.entries =
            listOf(
                LeaderboardEntry("ada", "Ada", 42, rank = 1, level = 4),
                LeaderboardEntry("me", "Victor", 5, rank = 2, level = 3),
            )
        val viewModel = createViewModel(currentUserUid = "me")

        advanceUntilIdle()

        assertNull((viewModel.scanReward.value as ScanRewardState.Ready).reward.leaderboard)
      }

  @Test
  fun continueShowsTheGuide() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertTrue(viewModel.scanReward.value is ScanRewardState.Ready)

        viewModel.onRewardContinue()

        assertEquals(ScanRewardState.None, viewModel.scanReward.value)
      }

  @Test
  fun aloneOnTheLeaderboardLeavesItOut() =
      runTest(dispatcher) {
        leaderboard.entries = listOf(LeaderboardEntry("me", "Victor", 5, rank = 1, level = 3))
        val viewModel = createViewModel(currentUserUid = "me")

        advanceUntilIdle()

        assertNull((viewModel.scanReward.value as ScanRewardState.Ready).reward.leaderboard)
      }

  @Test
  fun userMissingFromTheLeaderboardLeavesItOut() =
      runTest(dispatcher) {
        leaderboard.entries =
            listOf(
                LeaderboardEntry("ada", "Ada", 42, rank = 1, level = 4),
                LeaderboardEntry("grace", "Grace", 5, rank = 2, level = 3),
            )
        val viewModel = createViewModel(currentUserUid = "me")

        advanceUntilIdle()

        assertNull((viewModel.scanReward.value as ScanRewardState.Ready).reward.leaderboard)
      }

  @Test
  fun unverifiedBadgeLevelUpStillMovesUpTheLeaderboard() =
      runTest(dispatcher) {
        coEvery { xpRepository.getXp() } returns UserXp(580)
        coEvery { guideRepository.guideFor(request) } returns nearGuide().copy(location = null)
        coEvery { achievementEvaluator.evaluateAndUnlock() } returns
            AchievementEvaluationResult(listOf(firstDiscovery), emptyList())
        leaderboard.entries =
            listOf(
                LeaderboardEntry("ada", "Ada", 42, rank = 1, level = 4),
                LeaderboardEntry("grace", "Grace", 1, rank = 2, level = 4),
                LeaderboardEntry("me", "Victor", 5, rank = 3, level = 3),
            )
        val viewModel = createViewModel(currentUserUid = "me")

        advanceUntilIdle()

        val move = (viewModel.scanReward.value as ScanRewardState.Ready).reward.leaderboard
        assertEquals(2, move?.rankAfter)
      }

  @Test
  fun slowEarlierSaveDoesNotEndTheRewardOfALaterScan() =
      runTest(dispatcher) {
        val firstSave = CompletableDeferred<Unit>()
        val evaluation = CompletableDeferred<AchievementEvaluationResult>()
        val saves = mockk<SavedGuideRepository>()
        var calls = 0
        coEvery { saves.addGuide(any()) } coAnswers
            {
              if (calls++ == 0) firstSave.await()
              firstArg()
            }
        coEvery { achievementEvaluator.evaluateAndUnlock() } coAnswers { evaluation.await() }
        val viewModel = createViewModel(savedGuideRepository = saves)
        runCurrent()

        viewModel.startDiscovery()
        runCurrent()
        assertEquals(ScanRewardState.Pending, viewModel.scanReward.value)

        firstSave.completeExceptionally(IllegalStateException("save failed"))
        runCurrent()
        assertEquals(ScanRewardState.Pending, viewModel.scanReward.value)

        evaluation.complete(AchievementEvaluationResult(listOf(firstDiscovery), emptyList()))
        advanceUntilIdle()
        val reward = (viewModel.scanReward.value as ScanRewardState.Ready).reward
        assertEquals(120L, reward.xpGained)
      }

  @Test
  fun defaultUserUidLeavesTheLeaderboardOut() =
      runTest(dispatcher) {
        val viewModel =
            LoadingViewModel(
                repository = guideRepository,
                readImage = { image },
                imageUri = uri,
                language = "en-US",
                userInterestsRepository = NoOpInterestsRepository(),
                savedGuideRepository = FakeSavedGuideRepository(),
                leaderboardRepository = leaderboard,
                clock = { 1_700_000_000_000L },
                newGuideId = { "guide-id" },
                achievementEvaluator = achievementEvaluator,
                xpRepository = xpRepository,
            )
        viewModel.startDiscovery()

        advanceUntilIdle()

        assertNull((viewModel.scanReward.value as ScanRewardState.Ready).reward.leaderboard)
      }

  @Test
  fun unreadableLeaderboardStillCelebratesTheXp() =
      runTest(dispatcher) {
        leaderboard.readFails = true
        val viewModel = createViewModel(currentUserUid = "me")

        advanceUntilIdle()

        val reward = (viewModel.scanReward.value as ScanRewardState.Ready).reward
        assertNull(reward.leaderboard)
        assertEquals(20L, reward.xpGained)
      }

  @Test
  fun unknownXpEndsTheWaitWithoutWaitingForTheAchievements() =
      runTest(dispatcher) {
        coEvery { xpRepository.getXp() } throws IllegalStateException("offline")
        coEvery { achievementEvaluator.evaluateAndUnlock() } coAnswers
            {
              CompletableDeferred<AchievementEvaluationResult>().await()
            }
        val viewModel = createViewModel()

        runCurrent()

        assertEquals(ScanRewardState.None, viewModel.scanReward.value)
      }

  @Test
  fun cancelledXpReadLeavesTheGuideToTheTimeout() =
      runTest(dispatcher) {
        coEvery { xpRepository.getXp() } throws CancellationException("cancelled")
        val viewModel = createViewModel()

        advanceTimeBy(LoadingViewModel.REWARD_TIMEOUT_MILLIS + 1)

        assertEquals(ScanRewardState.None, viewModel.scanReward.value)
      }

  @Test
  fun lateSaveOfAnEarlierScanDoesNotPublishIntoALaterScan() =
      runTest(dispatcher) {
        val firstSave = CompletableDeferred<Unit>()
        val evaluation = CompletableDeferred<AchievementEvaluationResult>()
        val saves = mockk<SavedGuideRepository>()
        var calls = 0
        coEvery { saves.addGuide(any()) } coAnswers
            {
              if (calls++ == 0) firstSave.await()
              firstArg()
            }
        var evaluations = 0
        coEvery { achievementEvaluator.evaluateAndUnlock() } coAnswers
            {
              if (evaluations++ == 0) evaluation.await()
              else AchievementEvaluationResult(listOf(firstDiscovery), emptyList())
            }
        val viewModel = createViewModel(savedGuideRepository = saves)
        runCurrent()
        viewModel.startDiscovery()
        runCurrent()

        firstSave.complete(Unit)
        runCurrent()
        assertEquals(ScanRewardState.Pending, viewModel.scanReward.value)

        evaluation.complete(AchievementEvaluationResult(emptyList(), emptyList()))
        advanceUntilIdle()
        assertEquals(20L, (viewModel.scanReward.value as ScanRewardState.Ready).reward.xpGained)
      }

  @Test
  fun rewardArrivingAfterTheTimeoutWhileWaitingForTheXpIsDropped() =
      runTest(dispatcher) {
        val xp = CompletableDeferred<UserXp>()
        coEvery { xpRepository.getXp() } coAnswers { xp.await() }
        val viewModel = createViewModel()

        advanceTimeBy(LoadingViewModel.REWARD_TIMEOUT_MILLIS + 1)
        assertEquals(ScanRewardState.None, viewModel.scanReward.value)

        xp.complete(UserXp(330))
        advanceUntilIdle()
        assertEquals(ScanRewardState.None, viewModel.scanReward.value)
      }

  @Test
  fun withoutXpRepositoryThereIsNeverAReward() =
      runTest(dispatcher) {
        val viewModel = createViewModel(withXp = false)

        advanceUntilIdle()

        assertEquals(ScanRewardState.None, viewModel.scanReward.value)
        assertFalse(viewModel.rewardUnavailable.value)
      }

  private fun createViewModel(
      savedGuideRepository: SavedGuideRepository = FakeSavedGuideRepository(),
      currentUserUid: String? = null,
      withXp: Boolean = true,
      wishlistScanCleaner: WishlistScanCleaner? = null,
  ): LoadingViewModel =
      LoadingViewModel(
              repository = guideRepository,
              readImage = { image },
              imageUri = uri,
              language = "en-US",
              userInterestsRepository = NoOpInterestsRepository(),
              savedGuideRepository = savedGuideRepository,
              leaderboardRepository = leaderboard,
              clock = { 1_700_000_000_000L },
              newGuideId = { "guide-id" },
              achievementEvaluator = achievementEvaluator,
              xpRepository = if (withXp) xpRepository else null,
              currentUserUid = { currentUserUid },
              wishlistScanCleaner = wishlistScanCleaner,
          )
          .also { it.startDiscovery() }

  private fun nearGuide() =
      MonumentGuide(
          monumentName = "The Colosseum",
          confidence = 0.98,
          history = "Built in ancient Rome.",
          facts = listOf("Iconic amphitheatre"),
          culture = "Symbol of Rome.",
          language = "en",
          photo = ImagePayload(byteArrayOf(9, 8, 7), "image/jpeg"),
          location = Coordinates(41.8902, 12.4922),
          monumentLocation = Coordinates(41.8899, 12.4925),
      )

  private class NoOpInterestsRepository : UserInterestsRepository {
    override fun getUserInterests() = UserInterestsState(true, emptyList())

    override fun updateInterests(interests: List<String>) = Unit

    override fun saveInterests(interests: List<String>) = Unit

    override fun skipInterests() = Unit
  }

  private class FakeLeaderboard : LeaderboardRepository {
    var result: VerifiedMonumentResult = VerifiedMonumentResult.Counted(1)
    var entries: List<LeaderboardEntry> = emptyList()
    var readFails = false
    /** When set, recording waits for it, so a test can hold the call in flight. */
    var recordGate: CompletableDeferred<Unit>? = null
    val recorded = mutableListOf<MonumentKey>()

    override suspend fun recordVerifiedMonument(monument: MonumentKey): VerifiedMonumentResult {
      recorded += monument
      recordGate?.await()
      return result
    }

    override suspend fun getFriendsLeaderboard(): List<LeaderboardEntry> {
      if (readFails) throw IllegalStateException("leaderboard offline")
      return entries
    }
  }
}
