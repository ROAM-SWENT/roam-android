/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.profile.FriendProfileData
import com.github.roamswent.roam.model.profile.FriendProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** State used by the friend profile route. */
data class FriendProfileUiState(
    val isLoading: Boolean = false,
    val profile: FriendProfileData? = null,
    val error: Exception? = null,
)

/** Loads and maps the friend profile backend data for the friend profile screen. */
class FriendProfileViewModel(
    private val friendUid: String,
    private val repository: FriendProfileRepository,
) : ViewModel() {
  private val _uiState = MutableStateFlow(FriendProfileUiState(isLoading = true))
  val uiState: StateFlow<FriendProfileUiState> = _uiState.asStateFlow()

  init {
    load()
  }

  /** Reloads the friend's profile and accessible showcase. */
  fun load() {
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isLoading = true, error = null)
      try {
        _uiState.value =
            FriendProfileUiState(
                profile = repository.getFriendProfile(friendUid),
            )
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.value = FriendProfileUiState(error = exception)
      }
    }
  }
}
