// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.guide

import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.achievement.AchievementEvaluationResult
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.guide.ShareAudience
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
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
class SavedGuidesViewModelAchievementTest {
  private val dispatcher = StandardTestDispatcher()
  private val savedGuideRepository = mockk<SavedGuideRepository>()
  private val sharingRepository = mockk<MonumentSharingRepository>()
  private val achievementEvaluator = mockk<AchievementEvaluator>()

  private val firstDiscovery =
      requireNotNull(AchievementCatalog.findById(AchievementCatalog.ID_FIRST_DISCOVERY))
  private val firstShare =
      requireNotNull(AchievementCatalog.findById(AchievementCatalog.ID_FIRST_SHARE))

  private val sampleGuide =
      Guide(
          id = "guide-1",
          photoBytes = byteArrayOf(1, 2, 3),
          monumentName = "Eiffel Tower",
          confidence = 0.95,
          history = "Built in 1889.",
          facts = listOf("330m tall"),
          culture = "Symbol of Paris.",
      )

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    coEvery { savedGuideRepository.getSavedGuides() } returns listOf(sampleGuide)
    every { savedGuideRepository.observeSavedGuides() } answers
        {
          flow { emit(savedGuideRepository.getSavedGuides()) }
        }
    coEvery { savedGuideRepository.addGuide(any()) } returns sampleGuide
    coEvery { sharingRepository.setShareAudience(any(), any(), any()) } returns Unit
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun saveGuideAndNonNoneShareSuccess_triggerEvaluatorAndUpdateDistinctNewlyUnlocked() =
      runTest(dispatcher) {
        coEvery { achievementEvaluator.evaluateAndUnlock() } returnsMany
            listOf(
                AchievementEvaluationResult(listOf(firstDiscovery), emptyList()),
                AchievementEvaluationResult(listOf(firstDiscovery, firstShare), emptyList()),
                AchievementEvaluationResult(emptyList(), emptyList()),
            )
        val viewModel =
            SavedGuidesViewModel(savedGuideRepository, sharingRepository, achievementEvaluator)

        viewModel.saveGuide(sampleGuide)
        advanceUntilIdle()
        assertEquals(listOf(firstDiscovery), viewModel.uiState.value.newlyUnlockedAchievements)

        viewModel.setShareAudience(sampleGuide.id, ShareAudience.ALL_FRIENDS)
        advanceUntilIdle()
        assertEquals(
            listOf(firstDiscovery, firstShare),
            viewModel.uiState.value.newlyUnlockedAchievements,
        )

        viewModel.setShareAudience(sampleGuide.id, ShareAudience.SELECTED_FRIENDS, setOf("f1"))
        advanceUntilIdle()
        assertEquals(
            listOf(firstDiscovery, firstShare),
            viewModel.uiState.value.newlyUnlockedAchievements,
        )
        coVerify(exactly = 3) { achievementEvaluator.evaluateAndUnlock() }

        // Clearing the shown error keeps the unlocked achievements.
        viewModel.clearAchievementError()
        assertEquals(
            listOf(firstDiscovery, firstShare),
            viewModel.uiState.value.newlyUnlockedAchievements,
        )
      }

  @Test
  fun unshareAndFailedSaveOrShare_doNotTriggerEvaluator() =
      runTest(dispatcher) {
        coEvery { savedGuideRepository.addGuide(any()) } throws IllegalStateException("save fail")
        val viewModel =
            SavedGuidesViewModel(savedGuideRepository, sharingRepository, achievementEvaluator)

        viewModel.saveGuide(sampleGuide)
        advanceUntilIdle()
        coVerify(exactly = 0) { achievementEvaluator.evaluateAndUnlock() }

        val sharedGuide =
            sampleGuide.copy(shareSettings = MonumentShareSettings(ShareAudience.ALL_FRIENDS))
        coEvery { savedGuideRepository.getSavedGuides() } returns listOf(sharedGuide)
        viewModel.loadSavedGuides()
        advanceUntilIdle()
        viewModel.setShareAudience(sharedGuide.id, ShareAudience.NONE)
        advanceUntilIdle()
        coVerify(exactly = 1) {
          sharingRepository.setShareAudience(sharedGuide.id, ShareAudience.NONE, emptySet())
        }
        coVerify(exactly = 0) { achievementEvaluator.evaluateAndUnlock() }

        coEvery { sharingRepository.setShareAudience(any(), any(), any()) } throws
            IllegalStateException("share fail")
        viewModel.setShareAudience(sampleGuide.id, ShareAudience.ALL_FRIENDS)
        advanceUntilIdle()
        coVerify(exactly = 0) { achievementEvaluator.evaluateAndUnlock() }
      }

  @Test
  fun evaluatorFailure_setsAchievementErrorWithoutRollbackAndClearResetsBothFields() =
      runTest(dispatcher) {
        val evalError = IllegalStateException("evaluator down")
        coEvery { achievementEvaluator.evaluateAndUnlock() } throws evalError
        val viewModel =
            SavedGuidesViewModel(savedGuideRepository, sharingRepository, achievementEvaluator)

        viewModel.saveGuide(sampleGuide)
        advanceUntilIdle()

        assertEquals(sampleGuide.id, viewModel.uiState.value.savedGuideId)
        assertNull(viewModel.uiState.value.saveError)
        assertSame(evalError, viewModel.uiState.value.achievementError)

        viewModel.setShareAudience(sampleGuide.id, ShareAudience.ALL_FRIENDS)
        advanceUntilIdle()

        assertEquals(
            MonumentShareSettings(ShareAudience.ALL_FRIENDS),
            viewModel.uiState.value.guides.single().shareSettings,
        )
        assertNull(viewModel.uiState.value.sharingError)
        assertSame(evalError, viewModel.uiState.value.achievementError)

        viewModel.clearAchievementError()
        assertNull(viewModel.uiState.value.achievementError)

        viewModel.clearAchievementFeedback()
        assertTrue(viewModel.uiState.value.newlyUnlockedAchievements.isEmpty())
        assertNull(viewModel.uiState.value.achievementError)
      }

  @Test
  fun nullAchievementEvaluator_isSafeNoOp() =
      runTest(dispatcher) {
        val viewModel = SavedGuidesViewModel(savedGuideRepository, sharingRepository)

        viewModel.saveGuide(sampleGuide)
        advanceUntilIdle()
        viewModel.setShareAudience(sampleGuide.id, ShareAudience.ALL_FRIENDS)
        advanceUntilIdle()

        assertEquals(sampleGuide.id, viewModel.uiState.value.savedGuideId)
        assertTrue(viewModel.uiState.value.newlyUnlockedAchievements.isEmpty())
        assertNull(viewModel.uiState.value.achievementError)
      }

  @Test
  fun evaluatorCancellation_isRethrownAndDoesNotSetAchievementError() =
      runTest(dispatcher) {
        coEvery { achievementEvaluator.evaluateAndUnlock() } throws
            kotlinx.coroutines.CancellationException("cancelled")
        val viewModel =
            SavedGuidesViewModel(savedGuideRepository, sharingRepository, achievementEvaluator)

        viewModel.saveGuide(sampleGuide)
        advanceUntilIdle()

        assertEquals(sampleGuide.id, viewModel.uiState.value.savedGuideId)
        assertNull(viewModel.uiState.value.achievementError)
      }

  @Test
  fun achievementEvaluation_doesNotBlockSaveOrShareCompletion() =
      runTest(dispatcher) {
        val saveEvalDeferred = CompletableDeferred<AchievementEvaluationResult>()
        coEvery { achievementEvaluator.evaluateAndUnlock() } coAnswers { saveEvalDeferred.await() }
        val viewModel =
            SavedGuidesViewModel(savedGuideRepository, sharingRepository, achievementEvaluator)

        viewModel.saveGuide(sampleGuide)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isSavingGuide)
        assertEquals(sampleGuide.id, viewModel.uiState.value.savedGuideId)
        assertTrue(viewModel.uiState.value.newlyUnlockedAchievements.isEmpty())

        saveEvalDeferred.complete(AchievementEvaluationResult(listOf(firstDiscovery), emptyList()))
        advanceUntilIdle()
        assertEquals(listOf(firstDiscovery), viewModel.uiState.value.newlyUnlockedAchievements)

        val shareEvalDeferred = CompletableDeferred<AchievementEvaluationResult>()
        coEvery { achievementEvaluator.evaluateAndUnlock() } coAnswers { shareEvalDeferred.await() }
        viewModel.setShareAudience(sampleGuide.id, ShareAudience.ALL_FRIENDS)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.sharingGuideIds.isEmpty())
        assertEquals(
            MonumentShareSettings(ShareAudience.ALL_FRIENDS),
            viewModel.uiState.value.guides.single().shareSettings,
        )
        assertEquals(listOf(firstDiscovery), viewModel.uiState.value.newlyUnlockedAchievements)

        shareEvalDeferred.complete(AchievementEvaluationResult(listOf(firstShare), emptyList()))
        advanceUntilIdle()
        assertEquals(
            listOf(firstDiscovery, firstShare),
            viewModel.uiState.value.newlyUnlockedAchievements,
        )
      }
}
