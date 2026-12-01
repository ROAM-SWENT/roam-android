/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Maximum number of monuments shown in the Home "Recently scanned" row. */
const val RECENT_SCANS_LIMIT = 10

/**
 * State of the Home "Recently scanned" row.
 *
 * @property isLoading true until the collection was received for the first time.
 * @property guides the most recently scanned guides, newest first, at most [RECENT_SCANS_LIMIT].
 * @property hasError true when the collection could not be observed; [guides] keeps the last
 *   received list.
 */
data class RecentScansUiState(
    val isLoading: Boolean = true,
    val guides: List<Guide> = emptyList(),
    val hasError: Boolean = false,
)

/**
 * Observes the saved collection, cached data included, so Home stays up to date after a new scan or
 * a deletion, also offline.
 */
class RecentScansViewModel(private val repository: SavedGuideRepository) : ViewModel() {
  private val _uiState = MutableStateFlow(RecentScansUiState())
  val uiState: StateFlow<RecentScansUiState> = _uiState.asStateFlow()

  private var observationJob: Job? = null

  init {
    observeRecentScans()
  }

  /**
   * Observes the collection unless it is already observed. An error ends the observation, so
   * calling this again retries it; the last received list stays shown until the collection arrives.
   */
  fun observeRecentScans() {
    if (observationJob?.isActive == true) return
    observationJob = viewModelScope.launch {
      try {
        repository.observeSavedGuides().collect { guides ->
          _uiState.value = RecentScansUiState(isLoading = false, guides = recentScans(guides))
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (_: Exception) {
        _uiState.update { it.copy(isLoading = false, hasError = true) }
      }
    }
  }
}

/** Returns [guides] newest first, guides without a scan date last, limited to [limit]. */
internal fun recentScans(guides: List<Guide>, limit: Int = RECENT_SCANS_LIMIT): List<Guide> =
    guides
        .sortedWith(compareByDescending<Guide, Long?>(nullsFirst()) { it.discoveryDate })
        .take(limit)
