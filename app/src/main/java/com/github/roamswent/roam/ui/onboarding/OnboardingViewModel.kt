/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.onboarding.OnboardingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State of the onboarding pager.
 *
 * @property page index of the slide shown, in [OnboardingPage.entries].
 * @property isFinished true once the user completed or skipped onboarding and it was recorded,
 *   until [OnboardingViewModel.onFinishHandled] consumes it.
 */
data class OnboardingUiState(val page: Int = 0, val isFinished: Boolean = false) {
  val pageCount: Int
    get() = OnboardingPage.entries.size

  val isLastPage: Boolean
    get() = page == pageCount - 1
}

/** Drives the onboarding slides and records completion for the user identified by [userId]. */
class OnboardingViewModel(
    private val repository: OnboardingRepository,
    private val userId: String,
) : ViewModel() {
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

  /**
   * Records completion, then marks the state as finished. A storage failure still lets the user
   * into the app: onboarding would then show again on the next launch, which is harmless.
   */
  fun finish() {
    if (isFinishing) return
    isFinishing = true
    viewModelScope.launch {
      try {
        repository.markCompleted(userId)
      } catch (exception: CancellationException) {
        throw exception
      } catch (_: Exception) {
        // Not recorded: the user sees onboarding again next time instead of being blocked now.
      }
      _uiState.update { it.copy(isFinished = true) }
    }
  }

  /** Called once the app has acted on [OnboardingUiState.isFinished], so it acts only once. */
  fun onFinishHandled() {
    _uiState.update { it.copy(isFinished = false) }
  }
}
