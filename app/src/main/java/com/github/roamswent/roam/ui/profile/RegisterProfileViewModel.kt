// Co-authored-by: Codex <codex@openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.profile

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.profile.ProfileRepository
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileException
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ProfileRegistrationStatus {
  UNKNOWN,
  CHECKING,
  REGISTRATION_REQUIRED,
  REGISTERED,
  ERROR,
}

/**
 * @property errorMessageRes The translated message for the last failure, or null.
 * @property profile The profile found or registered, so Home can show it without reading it.
 * @property showCheckError Whether the user still has to be told that the profile check failed.
 *   Unlike [status], which stays [ProfileRegistrationStatus.ERROR], this is cleared by
 *   [RegisterProfileViewModel.onCheckErrorShown] so the failure is reported once.
 */
data class RegisterProfileUiState(
    val status: ProfileRegistrationStatus = ProfileRegistrationStatus.UNKNOWN,
    val isLoading: Boolean = false,
    @param:StringRes val errorMessageRes: Int? = null,
    val profile: PublicProfile? = null,
    val showCheckError: Boolean = false,
)

class RegisterProfileViewModel(
    private val repository: PublicProfileRepository,
    private val privateProfileRepository: ProfileRepository? = null,
) : ViewModel() {
  private var activeProfileJob: Job? = null
  private val _uiState = MutableStateFlow(RegisterProfileUiState())
  val uiState: StateFlow<RegisterProfileUiState> = _uiState

  /**
   * Initializes the private profile when configured, then looks up the public profile to decide
   * whether username registration is required. Repository failures are exposed in [uiState].
   */
  fun checkCurrentProfile() {
    if (_uiState.value.isLoading || _uiState.value.status == ProfileRegistrationStatus.CHECKING) {
      return
    }

    activeProfileJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
            status = ProfileRegistrationStatus.CHECKING,
            isLoading = true,
            errorMessageRes = null,
            showCheckError = false,
        )
      }
      try {
        privateProfileRepository
            ?.initializePrivateProfile()
            ?.fold(
                onSuccess = {},
                onFailure = { throw it },
            )
        val profile = repository.getCurrentProfile()
        _uiState.update {
          it.copy(
              status =
                  if (profile == null) ProfileRegistrationStatus.REGISTRATION_REQUIRED
                  else ProfileRegistrationStatus.REGISTERED,
              isLoading = false,
              profile = profile,
          )
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update {
          it.copy(
              status = ProfileRegistrationStatus.ERROR,
              isLoading = false,
              errorMessageRes = R.string.register_profile_check_error,
              showCheckError = true,
          )
        }
      }
    }
  }

  /**
   * Submits the trimmed [username] only while registration is required and idle. A successful claim
   * publishes the registered profile. On failure the user can retry.
   */
  fun registerUsername(username: String) {
    if (
        _uiState.value.isLoading ||
            _uiState.value.status != ProfileRegistrationStatus.REGISTRATION_REQUIRED
    ) {
      return
    }

    activeProfileJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessageRes = null) }
      try {
        val profile = repository.registerUsername(username.trim())
        _uiState.update {
          it.copy(
              status = ProfileRegistrationStatus.REGISTERED,
              isLoading = false,
              profile = profile,
          )
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update {
          it.copy(isLoading = false, errorMessageRes = registrationErrorMessage(exception))
        }
      }
    }
  }

  /** Records that the UI has told the user the profile check failed. */
  fun onCheckErrorShown() {
    _uiState.update { it.copy(showCheckError = false) }
  }

  @StringRes
  private fun registrationErrorMessage(exception: Exception): Int =
      when (exception) {
        is PublicProfileException.InvalidUsername -> R.string.settings_username_error_invalid
        is PublicProfileException.UsernameTaken -> R.string.settings_username_error_taken
        else -> R.string.register_profile_error
      }

  fun reset() {
    activeProfileJob?.cancel()
    activeProfileJob = null
    _uiState.value = RegisterProfileUiState()
  }
}
