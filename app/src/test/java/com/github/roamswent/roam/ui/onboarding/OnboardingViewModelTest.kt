/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingViewModelTest {
  private val viewModel = OnboardingViewModel()

  @Test
  fun startsOnFirstOfFiveSlides() {
    val state = viewModel.uiState.value
    assertEquals(0, state.page)
    assertEquals(5, state.pageCount)
    assertFalse(state.isLastPage)
    assertFalse(state.isFinished)
  }

  @Test
  fun next_advancesThroughSlidesWithoutFinishing() {
    repeat(4) { viewModel.next() }

    assertEquals(4, viewModel.uiState.value.page)
    assertTrue(viewModel.uiState.value.isLastPage)
    assertFalse(viewModel.uiState.value.isFinished)
  }

  @Test
  fun next_onLastSlide_finishes() {
    viewModel.onPageChanged(4)
    viewModel.next()

    assertTrue(viewModel.uiState.value.isFinished)
  }

  @Test
  fun finish_fromFirstSlide_finishes() {
    viewModel.finish()

    assertTrue(viewModel.uiState.value.isFinished)
  }

  @Test
  fun finish_afterBeingHandled_doesNotFinishAgain() {
    viewModel.finish()
    viewModel.onFinishHandled()
    viewModel.finish()

    assertFalse(viewModel.uiState.value.isFinished)
  }

  @Test
  fun onFinishHandled_consumesTheFinishedEvent() {
    viewModel.finish()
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
}
