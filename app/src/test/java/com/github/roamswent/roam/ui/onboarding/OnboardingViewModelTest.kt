/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.onboarding

import androidx.lifecycle.ViewModelStore
import com.github.roamswent.roam.model.onboarding.FakeOnboardingRepository
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val store = ViewModelStore()
  private val repository = FakeOnboardingRepository()
  private lateinit var viewModel: OnboardingViewModel

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    viewModel = OnboardingViewModel(repository, USER_ID)
    store.put("onboarding", viewModel)
  }

  @After
  fun tearDown() {
    store.clear()
    Dispatchers.resetMain()
  }

  @Test
  fun startsOnFirstOfFiveSlides() {
    val state = viewModel.uiState.value
    assertEquals(0, state.page)
    assertEquals(5, state.pageCount)
    assertFalse(state.isLastPage)
    assertFalse(state.isFinished)
  }

  @Test
  fun next_advancesThroughSlidesWithoutFinishing() =
      runTest(dispatcher) {
        repeat(4) { viewModel.next() }
        runCurrent()

        assertEquals(4, viewModel.uiState.value.page)
        assertTrue(viewModel.uiState.value.isLastPage)
        assertFalse(viewModel.uiState.value.isFinished)
        assertEquals(0, repository.markCompletedCalls)
      }

  @Test
  fun next_onLastSlide_recordsCompletionAndFinishes() =
      runTest(dispatcher) {
        viewModel.onPageChanged(4)
        viewModel.next()
        runCurrent()

        assertTrue(viewModel.uiState.value.isFinished)
        assertEquals(setOf(USER_ID), repository.completedUserIds.value)
      }

  @Test
  fun finish_fromFirstSlide_recordsCompletion() =
      runTest(dispatcher) {
        viewModel.finish()
        runCurrent()

        assertTrue(viewModel.uiState.value.isFinished)
        assertEquals(setOf(USER_ID), repository.completedUserIds.value)
      }

  @Test
  fun finish_twice_recordsOnce() =
      runTest(dispatcher) {
        viewModel.finish()
        viewModel.finish()
        runCurrent()

        assertEquals(1, repository.markCompletedCalls)
      }

  @Test
  fun finish_whenStorageFails_stillLetsTheUserIn() =
      runTest(dispatcher) {
        repository.markCompletedFailure = IOException("disk full")

        viewModel.finish()
        runCurrent()

        assertTrue(viewModel.uiState.value.isFinished)
        assertTrue(repository.completedUserIds.value.isEmpty())
      }

  @Test
  fun onFinishHandled_consumesTheFinishedEvent() =
      runTest(dispatcher) {
        viewModel.finish()
        runCurrent()
        viewModel.onFinishHandled()

        assertFalse(viewModel.uiState.value.isFinished)
      }

  @Test
  fun onPageChanged_ignoresPagesOutOfRange() {
    viewModel.onPageChanged(2)
    viewModel.onPageChanged(-1)
    viewModel.onPageChanged(5)

    assertEquals(2, viewModel.uiState.value.page)
  }

  @Test
  fun previous_goesBackUntilFirstSlide() {
    viewModel.onPageChanged(1)

    assertTrue(viewModel.previous())
    assertEquals(0, viewModel.uiState.value.page)
    assertFalse(viewModel.previous())
    assertEquals(0, viewModel.uiState.value.page)
  }

  private companion object {
    const val USER_ID = "user-1"
  }
}
