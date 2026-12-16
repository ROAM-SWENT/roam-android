// Co-authored-by: Gemini 4 Neon <noreply@google.com>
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
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.model.interests.UserInterestsRepository
import com.github.roamswent.roam.model.interests.UserInterestsState
import com.github.roamswent.roam.model.leaderboard.LeaderboardEntry
import com.github.roamswent.roam.model.leaderboard.LeaderboardRepository
import com.github.roamswent.roam.model.leaderboard.MonumentKey
import com.github.roamswent.roam.model.leaderboard.VerifiedMonumentResult
import com.github.roamswent.roam.model.location.Coordinates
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LoadingViewModelAchievementTest {
  private val dispatcher = StandardTestDispatcher()
  private val guideRepository = mockk<MonumentGuideRepository>()
  private val sharingRepository = mockk<MonumentSharingRepository>()
  private val achievementEvaluator = mockk<AchievementEvaluator>()
  private val uri = Uri.parse("content://capture/photo.jpg")
  private val image = ImagePayload(byteArrayOf(1), "image/jpeg")
  private val request = DiscoveryRequest(image, null, UserPreferences("en-US"))

  private val firstDiscovery =
      requireNotNull(AchievementCatalog.findById(AchievementCatalog.ID_FIRST_DISCOVERY))
  private val firstShare =
      requireNotNull(AchievementCatalog.findById(AchievementCatalog.ID_FIRST_SHARE))
  private val cities3 = requireNotNull(AchievementCatalog.findById(AchievementCatalog.ID_CITIES_3))

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    coEvery { guideRepository.guideFor(request) } returns sampleMonumentGuide()
    coEvery { sharingRepository.setShareAudience(any(), any(), any()) } returns Unit
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun scanSaveSuccess_triggersEvaluatorSurfacesUnlocksAndClearFeedbackResetsState() =
      runTest(dispatcher) {
        coEvery { achievementEvaluator.evaluateAndUnlock() } returns
            AchievementEvaluationResult(listOf(firstDiscovery), emptyList())
        val viewModel = createViewModel(achievementEvaluator = achievementEvaluator)

        advanceUntilIdle()

        assertEquals(GUIDE_ID, viewModel.savedGuideId.value)
        assertEquals(listOf(firstDiscovery), viewModel.newlyUnlockedAchievements.value)
        assertNull(viewModel.achievementError.value)
        coVerify(exactly = 1) { achievementEvaluator.evaluateAndUnlock() }

        viewModel.clearAchievementFeedback()
        assertTrue(viewModel.newlyUnlockedAchievements.value.isEmpty())
        assertNull(viewModel.achievementError.value)
      }

  @Test
  fun scanSaveFailure_doesNotTriggerEvaluator() =
      runTest(dispatcher) {
        val failingSavedGuides = mockk<SavedGuideRepository>()
        coEvery { failingSavedGuides.addGuide(any()) } throws IllegalStateException("save failed")
        val viewModel =
            createViewModel(
                savedGuideRepository = failingSavedGuides,
                achievementEvaluator = achievementEvaluator,
            )

        advanceUntilIdle()

        assertNull(viewModel.savedGuideId.value)
        coVerify(exactly = 0) { achievementEvaluator.evaluateAndUnlock() }
      }

  @Test
  fun shareSuccess_triggersEvaluatorForSharedAudiencesAppendsDistinctAndSkipsNone() =
      runTest(dispatcher) {
        coEvery { achievementEvaluator.evaluateAndUnlock() } returnsMany
            listOf(
                AchievementEvaluationResult(listOf(firstDiscovery), emptyList()),
                AchievementEvaluationResult(listOf(firstDiscovery, firstShare), emptyList()),
                AchievementEvaluationResult(emptyList(), emptyList()),
            )
        val viewModel = createViewModel(achievementEvaluator = achievementEvaluator)
        advanceUntilIdle()

        viewModel.setShareAudience(ShareAudience.ALL_FRIENDS)
        advanceUntilIdle()
        assertEquals(listOf(firstDiscovery, firstShare), viewModel.newlyUnlockedAchievements.value)

        viewModel.setShareAudience(ShareAudience.SELECTED_FRIENDS, setOf("friend-1"))
        advanceUntilIdle()
        assertEquals(listOf(firstDiscovery, firstShare), viewModel.newlyUnlockedAchievements.value)
        coVerify(exactly = 3) { achievementEvaluator.evaluateAndUnlock() }

        viewModel.setShareAudience(ShareAudience.NONE)
        advanceUntilIdle()
        coVerify(exactly = 3) { achievementEvaluator.evaluateAndUnlock() }
      }

  @Test
  fun evaluatorFailure_setsAchievementErrorWithoutCorruptingSaveOrShareState() =
      runTest(dispatcher) {
        val saveEvalFailure = IllegalStateException("eval failed on save")
        val shareEvalFailure = IllegalStateException("eval failed on share")
        coEvery { achievementEvaluator.evaluateAndUnlock() } throws saveEvalFailure
        val viewModel = createViewModel(achievementEvaluator = achievementEvaluator)

        advanceUntilIdle()

        assertEquals(GUIDE_ID, viewModel.savedGuideId.value)
        assertNull(viewModel.saveError.value)
        assertSame(saveEvalFailure, viewModel.achievementError.value)

        coEvery { achievementEvaluator.evaluateAndUnlock() } throws shareEvalFailure
        viewModel.setShareAudience(ShareAudience.ALL_FRIENDS)
        advanceUntilIdle()

        assertEquals(
            MonumentShareSettings(ShareAudience.ALL_FRIENDS),
            viewModel.shareSettings.value,
        )
        assertNull(viewModel.sharingError.value)
        assertSame(shareEvalFailure, viewModel.achievementError.value)

        viewModel.clearAchievementError()
        assertNull(viewModel.achievementError.value)

        viewModel.clearAchievementFeedback()
        assertNull(viewModel.achievementError.value)
      }

  @Test
  fun nullAchievementEvaluator_isSafeNoOpAcrossSaveAndShare() =
      runTest(dispatcher) {
        val viewModel = createViewModel(achievementEvaluator = null)

        advanceUntilIdle()
        viewModel.setShareAudience(ShareAudience.ALL_FRIENDS)
        advanceUntilIdle()

        assertEquals(GUIDE_ID, viewModel.savedGuideId.value)
        assertEquals(
            MonumentShareSettings(ShareAudience.ALL_FRIENDS),
            viewModel.shareSettings.value,
        )
        assertTrue(viewModel.newlyUnlockedAchievements.value.isEmpty())
        assertNull(viewModel.achievementError.value)
      }

  @Test
  fun evaluatorCancellation_isRethrownAndDoesNotSetAchievementError() =
      runTest(dispatcher) {
        coEvery { achievementEvaluator.evaluateAndUnlock() } throws
            kotlinx.coroutines.CancellationException("cancelled")
        val viewModel = createViewModel(achievementEvaluator = achievementEvaluator)

        advanceUntilIdle()

        assertEquals(GUIDE_ID, viewModel.savedGuideId.value)
        assertNull(viewModel.achievementError.value)
      }

  @Test
  fun achievementEvaluation_doesNotBlockSaveOrShareCompletion() =
      runTest(dispatcher) {
        val saveEvalDeferred = CompletableDeferred<AchievementEvaluationResult>()
        coEvery { achievementEvaluator.evaluateAndUnlock() } coAnswers { saveEvalDeferred.await() }
        val viewModel = createViewModel(achievementEvaluator = achievementEvaluator)

        advanceUntilIdle()

        assertEquals(GUIDE_ID, viewModel.savedGuideId.value)
        assertTrue(viewModel.newlyUnlockedAchievements.value.isEmpty())

        saveEvalDeferred.complete(AchievementEvaluationResult(listOf(firstDiscovery), emptyList()))
        advanceUntilIdle()
        assertEquals(listOf(firstDiscovery), viewModel.newlyUnlockedAchievements.value)

        val shareEvalDeferred = CompletableDeferred<AchievementEvaluationResult>()
        coEvery { achievementEvaluator.evaluateAndUnlock() } coAnswers { shareEvalDeferred.await() }
        viewModel.setShareAudience(ShareAudience.ALL_FRIENDS)

        advanceUntilIdle()

        assertFalse(viewModel.isSharing.value)
        assertEquals(
            MonumentShareSettings(ShareAudience.ALL_FRIENDS),
            viewModel.shareSettings.value,
        )
        assertEquals(listOf(firstDiscovery), viewModel.newlyUnlockedAchievements.value)

        shareEvalDeferred.complete(AchievementEvaluationResult(listOf(firstShare), emptyList()))
        advanceUntilIdle()
        assertEquals(listOf(firstDiscovery, firstShare), viewModel.newlyUnlockedAchievements.value)
      }

  @Test
  fun setShownInExplore_optInTriggersEvaluatorAndSurfacesUnlocksWhileOptOutSkipsEvaluation() =
      runTest(dispatcher) {
        val near = Coordinates(41.8902, 12.4922)
        coEvery { guideRepository.guideFor(request) } returns
            sampleMonumentGuide(location = near, monumentLocation = near)
        coEvery { achievementEvaluator.evaluateAndUnlock() } returnsMany
            listOf(
                AchievementEvaluationResult(listOf(firstDiscovery), emptyList()),
                AchievementEvaluationResult(listOf(cities3), emptyList()),
            )
        val viewModel = createViewModel(achievementEvaluator = achievementEvaluator)
        advanceUntilIdle()

        viewModel.setShownInExplore(true)
        advanceUntilIdle()
        assertEquals(listOf(firstDiscovery, cities3), viewModel.newlyUnlockedAchievements.value)
        coVerify(exactly = 2) { achievementEvaluator.evaluateAndUnlock() }

        viewModel.setShownInExplore(false)
        advanceUntilIdle()
        coVerify(exactly = 2) { achievementEvaluator.evaluateAndUnlock() }
      }

  @Test
  fun setShownInExplore_supersededOptInDoesNotTriggerEvaluator() =
      runTest(dispatcher) {
        val near = Coordinates(41.8902, 12.4922)
        val optInDeferred = CompletableDeferred<Unit>()
        val savedGuides = mockk<SavedGuideRepository>()
        coEvery { savedGuides.addGuide(any()) } answers { firstArg() }
        coEvery { savedGuides.setLocation(GUIDE_ID, near) } coAnswers { optInDeferred.await() }
        coEvery { savedGuides.setLocation(GUIDE_ID, null) } returns Unit
        coEvery { guideRepository.guideFor(request) } returns
            sampleMonumentGuide(location = near, monumentLocation = near)
        coEvery { achievementEvaluator.evaluateAndUnlock() } returns
            AchievementEvaluationResult(emptyList(), emptyList())

        val viewModel =
            createViewModel(
                savedGuideRepository = savedGuides,
                achievementEvaluator = achievementEvaluator,
            )
        advanceUntilIdle()
        coVerify(exactly = 1) { achievementEvaluator.evaluateAndUnlock() }

        viewModel.setShownInExplore(true)
        viewModel.setShownInExplore(false)
        optInDeferred.complete(Unit)
        advanceUntilIdle()

        coVerify(exactly = 1) { achievementEvaluator.evaluateAndUnlock() }
      }

  private fun createViewModel(
      savedGuideRepository: SavedGuideRepository = FakeSavedGuideRepository(),
      achievementEvaluator: AchievementEvaluator? = null,
  ): LoadingViewModel =
      LoadingViewModel(
              repository = guideRepository,
              readImage = { image },
              imageUri = uri,
              language = "en-US",
              userInterestsRepository = NoOpInterestsRepository(),
              savedGuideRepository = savedGuideRepository,
              leaderboardRepository = NoOpLeaderboardRepository(),
              sharingRepository = sharingRepository,
              clock = { 1_700_000_000_000L },
              newGuideId = { GUIDE_ID },
              achievementEvaluator = achievementEvaluator,
          )
          .also { it.startDiscovery() }

  private fun sampleMonumentGuide(
      location: Coordinates? = null,
      monumentLocation: Coordinates? = null,
  ) =
      MonumentGuide(
          monumentName = "The Colosseum",
          confidence = 0.98,
          history = "Built in ancient Rome.",
          facts = listOf("Iconic amphitheatre"),
          culture = "Symbol of Rome.",
          language = "en",
          photo = ImagePayload(byteArrayOf(9, 8, 7), "image/jpeg"),
          location = location,
          monumentLocation = monumentLocation,
      )

  private class NoOpInterestsRepository : UserInterestsRepository {
    override fun getUserInterests() = UserInterestsState(true, emptyList())

    override fun updateInterests(interests: List<String>) = Unit

    override fun saveInterests(interests: List<String>) = Unit

    override fun skipInterests() = Unit
  }

  private class NoOpLeaderboardRepository : LeaderboardRepository {
    override suspend fun recordVerifiedMonument(monument: MonumentKey): VerifiedMonumentResult =
        VerifiedMonumentResult.Counted(1)

    override suspend fun getFriendsLeaderboard(): List<LeaderboardEntry> = emptyList()
  }

  private companion object {
    const val GUIDE_ID = "scan-guide-id"
  }
}
