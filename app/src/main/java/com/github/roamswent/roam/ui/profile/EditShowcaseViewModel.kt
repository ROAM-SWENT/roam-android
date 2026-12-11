// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.network.ServerWriteResult
import com.github.roamswent.roam.model.network.runServerWrite
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.model.showcase.ShowcaseRepository
import com.github.roamswent.roam.ui.collection.matchesText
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
    val searchQuery: String = "",
    val selectedMonumentIds: List<String> = emptyList(),
    /** Whether the people who see the showcase can read its guides. */
    val shareGuides: Boolean = false,
    val isSaving: Boolean = false,
    val saveCompleted: Boolean = false,
    /**
     * Whether the completed save is stored on the device but the server has not confirmed it yet;
     * it is sent once back online.
     */
    val savePending: Boolean = false,
    /** Whether the save was refused because the device is offline. */
    val showOfflineDialog: Boolean = false,
    val loadingError: Exception? = null,
    val saveError: Exception? = null,
) {
  /** Collection monuments matching the current search query. */
  val filteredMonuments: List<ShowcaseMonument>
    get() = monuments.filter { monument ->
      matchesText("${monument.name} ${monument.location}", searchQuery)
    }

  /** Whether another monument can be selected. */
  val canSelectMore: Boolean
    get() = selectedMonumentIds.size < EditShowcaseViewModel.MAX_SHOWCASE_SIZE
}

/**
 * Coordinates showcase loading, selection, and persistence without exposing repository details to
 * the UI.
 *
 * @param networkStatus checked before saving: offline, nothing is written.
 */
class EditShowcaseViewModel(
    private val repository: ShowcaseRepository,
    private val networkStatus: NetworkStatus = NetworkStatus.AlwaysOnline,
) : ViewModel() {
  private val _uiState = MutableStateFlow(EditShowcaseUiState())
  val uiState: StateFlow<EditShowcaseUiState> = _uiState.asStateFlow()

  init {
    load()
  }

  /** Loads available monuments and the current showcase selection. */
  fun load() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, loadingError = null, saveCompleted = false) }
      try {
        val monuments = repository.getAvailableMonuments()
        val availableIds = monuments.mapTo(HashSet(), ShowcaseMonument::id)
        val selectedIds =
            repository
                .getSelectedMonumentIds()
                .distinct()
                .filter(availableIds::contains)
                .take(MAX_SHOWCASE_SIZE)
        val shareGuides = repository.isSharingGuides()
        _uiState.value =
            EditShowcaseUiState(
                isLoading = false,
                monuments = monuments,
                selectedMonumentIds = selectedIds,
                shareGuides = shareGuides,
            )
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update { it.copy(isLoading = false, loadingError = exception) }
      }
    }
  }

  /**
   * Toggles [monumentId], preserving selection order and the three-monument limit.
   *
   * @param monumentId the monument to add or remove.
   */
  fun toggleSelection(monumentId: String) {
    _uiState.update { state ->
      when {
        state.isSaving -> state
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

  /**
   * Chooses whether the people who see the showcase can read all its guides. Applies on save.
   *
   * @param enabled true to let them read the guides, false to show only their summary.
   */
  fun setShareGuides(enabled: Boolean) {
    _uiState.update { state ->
      if (state.isSaving) state else state.copy(shareGuides = enabled, saveCompleted = false)
    }
  }

  /** Updates the collection search query. */
  fun onSearchQueryChange(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
  }

  /**
   * Moves a selected monument to a new showcase position.
   *
   * @param fromIndex the current zero-based position.
   * @param toIndex the target zero-based position.
   */
  fun reorderSelectedMonument(fromIndex: Int, toIndex: Int) {
    _uiState.update { state ->
      if (
          state.isSaving ||
              fromIndex !in state.selectedMonumentIds.indices ||
              toIndex !in state.selectedMonumentIds.indices ||
              fromIndex == toIndex
      ) {
        state
      } else {
        val reorderedIds = state.selectedMonumentIds.toMutableList()
        val movedId = reorderedIds.removeAt(fromIndex)
        reorderedIds.add(toIndex, movedId)
        state.copy(selectedMonumentIds = reorderedIds, saveCompleted = false)
      }
    }
  }

  /**
   * Persists the current selection when loading has completed and no save is active. Offline,
   * nothing is written and [EditShowcaseUiState.showOfflineDialog] is set. A save the server does
   * not confirm in time completes with [EditShowcaseUiState.savePending], as it is sent later.
   */
  fun save() {
    val state = _uiState.value
    if (state.isLoading || state.isSaving || state.loadingError != null) return
    val selectedIds = state.selectedMonumentIds
    val shareGuides = state.shareGuides
    _uiState.update {
      it.copy(isSaving = true, saveError = null, saveCompleted = false, savePending = false)
    }
    viewModelScope.launch {
      val result = networkStatus.runServerWrite {
        repository.saveSelectedMonumentIds(selectedIds, shareGuides)
      }
      _uiState.update {
        when (result) {
          is ServerWriteResult.Done -> it.copy(isSaving = false, saveCompleted = true)
          ServerWriteResult.NotConfirmed ->
              it.copy(isSaving = false, saveCompleted = true, savePending = true)
          ServerWriteResult.Offline -> it.copy(isSaving = false, showOfflineDialog = true)
          is ServerWriteResult.Failed -> it.copy(isSaving = false, saveError = result.error)
        }
      }
    }
  }

  /** Clears the one-shot save completion signal after navigation or feedback. */
  fun clearSaveCompleted() {
    _uiState.update { it.copy(saveCompleted = false, savePending = false) }
  }

  /** Closes the dialog shown when a save was refused offline. */
  fun dismissOfflineDialog() {
    _uiState.update { it.copy(showOfflineDialog = false) }
  }

  companion object {
    const val MAX_SHOWCASE_SIZE = 3
  }
}
