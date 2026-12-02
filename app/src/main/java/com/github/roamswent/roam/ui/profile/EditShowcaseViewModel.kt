// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.model.showcase.ShowcaseRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** UI state for editing the signed-in user's monument showcase. */
data class EditShowcaseUiState(
    val isLoading: Boolean = true,
    val monuments: List<ShowcaseMonument> = emptyList(),
    val selectedMonumentIds: List<String> = emptyList(),
    val isSaving: Boolean = false,
    val saveCompleted: Boolean = false,
    val error: Exception? = null,
) {
  /** Whether another monument can be selected. */
  val canSelectMore: Boolean
    get() = selectedMonumentIds.size < EditShowcaseViewModel.MAX_SHOWCASE_SIZE
}

/**
 * Coordinates showcase loading, selection, and persistence without exposing repository details to
 * the UI.
 */
class EditShowcaseViewModel(private val repository: ShowcaseRepository) : ViewModel() {
  private val _uiState = MutableStateFlow(EditShowcaseUiState())
  val uiState: StateFlow<EditShowcaseUiState> = _uiState.asStateFlow()

  init {
    load()
  }

  /** Loads available monuments and the current showcase selection. */
  fun load() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, error = null, saveCompleted = false) }
      try {
        val monuments = repository.getAvailableMonuments()
        val availableIds = monuments.mapTo(HashSet(), ShowcaseMonument::id)
        val selectedIds =
            repository
                .getSelectedMonumentIds()
                .filter(availableIds::contains)
                .take(MAX_SHOWCASE_SIZE)
        _uiState.value =
            EditShowcaseUiState(
                isLoading = false,
                monuments = monuments,
                selectedMonumentIds = selectedIds,
            )
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update { it.copy(isLoading = false, error = exception) }
      }
    }
  }

  /** Toggles [monumentId], preserving selection order and the three-monument limit. */
  fun toggleSelection(monumentId: String) {
    _uiState.update { state ->
      when {
        monumentId !in state.monuments.map(ShowcaseMonument::id) -> state
        monumentId in state.selectedMonumentIds ->
            state.copy(
                selectedMonumentIds = state.selectedMonumentIds.filterNot { it == monumentId },
                saveCompleted = false,
            )
        !state.canSelectMore -> state
        else ->
            state.copy(
                selectedMonumentIds = state.selectedMonumentIds + monumentId,
                saveCompleted = false,
            )
      }
    }
  }

  /** Persists the current selection. */
  fun save() {
    val selectedIds = _uiState.value.selectedMonumentIds
    if (_uiState.value.isSaving) return
    viewModelScope.launch {
      _uiState.update { it.copy(isSaving = true, error = null, saveCompleted = false) }
      try {
        repository.saveSelectedMonumentIds(selectedIds)
        _uiState.update { it.copy(isSaving = false, saveCompleted = true) }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update { it.copy(isSaving = false, error = exception) }
      }
    }
  }

  /** Clears the one-shot save completion signal after navigation or feedback. */
  fun clearSaveCompleted() {
    _uiState.update { it.copy(saveCompleted = false) }
  }

  companion object {
    const val MAX_SHOWCASE_SIZE = 3
  }
}
