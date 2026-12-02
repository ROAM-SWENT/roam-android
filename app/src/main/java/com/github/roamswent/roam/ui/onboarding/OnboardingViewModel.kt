/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.onboarding

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * State of the onboarding pager.
 *
 * @property page index of the slide shown, in [OnboardingPage.entries].
 * @property isFinished true once the user completed or skipped onboarding, until
 *   [OnboardingViewModel.onFinishHandled] consumes it.
 */
data class OnboardingUiState(val page: Int = 0, val isFinished: Boolean = false) {
  val pageCount: Int
    get() = OnboardingPage.entries.size

  val isLastPage: Boolean
    get() = page == pageCount - 1
}

/**
 * Drives the onboarding slides. Onboarding is shown once, right after a new account registers its
 * profile, so nothing needs to be stored.
 */
class OnboardingViewModel : ViewModel() {
  private val _uiState = MutableStateFlow(OnboardingUiState())
  val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

  private var isFinishing = false

  /** Called when the user swipes to [page]. Out-of-range pages are ignored. */
  fun onPageChanged(page: Int) {
    if (page in 0 until _uiState.value.pageCount) _uiState.update { it.copy(page = page) }
  }

  /** Shows the next slide, or finishes onboarding from the last slide. */
  fun next() {
    if (_uiState.value.isLastPage) finish() else onPageChanged(_uiState.value.page + 1)
  }

  /** Shows the previous slide. Returns false on the first slide, where there is none. */
  fun previous(): Boolean {
    if (_uiState.value.page == 0) return false
    onPageChanged(_uiState.value.page - 1)
    return true
  }

  /** Marks onboarding as finished. Only the first call has an effect. */
  fun finish() {
    if (isFinishing) return
    isFinishing = true
    _uiState.update { it.copy(isFinished = true) }
  }

  /** Called once the app has acted on [OnboardingUiState.isFinished], so it acts only once. */
  fun onFinishHandled() {
    _uiState.update { it.copy(isFinished = false) }
  }
}
