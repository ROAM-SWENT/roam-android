// Co-authored-by: Codex <codex@openai.com>
/*
 * Portions of this code were generated with the help of GitHub Copilot.
 * Portions of this code were adapted from the bootcamp solution provided for SWENT.
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 */

package com.github.roamswent.roam.ui.settings

import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.achievement.PendingAchievementEvaluationStore
import com.github.roamswent.roam.model.authentication.AccountDeletionException
import com.github.roamswent.roam.model.authentication.AccountDeletionFailureReason
import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.authentication.PasswordChangeException
import com.github.roamswent.roam.model.authentication.PasswordChangeFailureReason
import com.github.roamswent.roam.model.authentication.PasswordPolicy
import com.github.roamswent.roam.model.authentication.PasswordSetupException
import com.github.roamswent.roam.model.authentication.PasswordSetupFailureReason
import com.github.roamswent.roam.model.interests.UserInterestsRepository
import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.network.ServerWriteResult
import com.github.roamswent.roam.model.network.runServerWrite
import com.github.roamswent.roam.model.notification.NotificationInstallationRepository
import com.github.roamswent.roam.model.profile.ProfileRepository
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileException
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.profile.UserProfile
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUIState(
    @param:StringRes val errorMsg: Int? = null,
    val signedOut: Boolean = false,
    val cameraPermissionGranted: Boolean = false,
    val locationPermissionGranted: Boolean = false,
    val profileLoading: Boolean = false,
    val profile: UserProfile? = null,
    val publicProfile: PublicProfile? = null,
    val isPublicProfileLoading: Boolean = false,
    val isUsernameSaving: Boolean = false,
    val isAvatarSaving: Boolean = false,
    @param:StringRes val avatarErrorMsg: Int? = null,
    @param:StringRes val usernameErrorMsg: Int? = null,
    val interests: List<String> = emptyList(),
    val hasEmailPasswordProvider: Boolean = false,
    val isPasswordChanging: Boolean = false,
    @param:StringRes val passwordChangeErrorMsg: Int? = null,
    val passwordChangeSucceeded: Boolean = false,
    val isAccountDeleting: Boolean = false,
    @param:StringRes val accountDeletionErrorMsg: Int? = null,
    /** Message shown once that is not an error, such as a change sent once back online. */
    @param:StringRes val noticeMsg: Int? = null,
    /** Whether an action was refused because the device is offline. */
    val showOfflineDialog: Boolean = false,
    /** Whether a sign-out is running, which can wait up to 10 s for the server. */
    val isSigningOut: Boolean = false,
)

class SettingsViewModel(
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
    private val userInterestsRepository: UserInterestsRepository,
    private val publicProfileRepository: PublicProfileRepository? = null,
    private val notificationInstallationRepository: NotificationInstallationRepository,
    private val pendingAchievementEvaluationStore: PendingAchievementEvaluationStore,
    private val networkStatus: NetworkStatus = NetworkStatus.AlwaysOnline,
) : ViewModel() {

  private val _uiState =
      MutableStateFlow(
          SettingsUIState(
              interests = userInterestsRepository.getUserInterests().interests,
              hasEmailPasswordProvider = authRepository.hasPasswordProvider(),
          )
      )
  val uiState: StateFlow<SettingsUIState> = _uiState.asStateFlow()

  /** Clears the error message in the UI state. */
  fun clearErrorMsg() {
    _uiState.update { it.copy(errorMsg = null) }
  }

  fun clearPasswordChangeFeedback() {
    _uiState.update { it.copy(passwordChangeErrorMsg = null, passwordChangeSucceeded = false) }
  }

  fun clearAccountDeletionFeedback() {
    _uiState.update { it.copy(accountDeletionErrorMsg = null) }
  }

  /**
   * Requests account deletion via the password provider when linked, or obtains a Google credential
   * using [context] and [credentialManager]. [currentPassword] is required for the password path.
   * Success clears local interests and pending achievement evaluation, then publishes signed-out
   * state. Failures are exposed as localized feedback. Offline, nothing starts, not even the Google
   * check, and [SettingsUIState.showOfflineDialog] is set.
   */
  fun deleteAccount(
      context: Context,
      credentialManager: CredentialManager,
      currentPassword: String,
  ) {
    if (_uiState.value.isAccountDeleting) return
    if (_uiState.value.hasEmailPasswordProvider && currentPassword.isEmpty()) {
      _uiState.update {
        it.copy(accountDeletionErrorMsg = R.string.settings_delete_account_password_required)
      }
      return
    }
    if (!networkStatus.isOnline()) {
      _uiState.update { it.copy(showOfflineDialog = true, accountDeletionErrorMsg = null) }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isAccountDeleting = true, accountDeletionErrorMsg = null) }
      try {
        val result =
            if (_uiState.value.hasEmailPasswordProvider) {
              authRepository.deleteAccount(currentPassword)
            } else {
              val googleOption =
                  GetSignInWithGoogleOption.Builder(
                          serverClientId = context.getString(R.string.default_web_client_id)
                      )
                      .build()
              val request = GetCredentialRequest.Builder().addCredentialOption(googleOption).build()
              val credential = credentialManager.getCredential(context, request).credential
              authRepository.deleteAccount(credential)
            }

        result.fold(
            onSuccess = {
              userInterestsRepository.clear()
              pendingAchievementEvaluationStore.clearPending()
              _uiState.update { it.copy(isAccountDeleting = false, signedOut = true) }
              try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
              } catch (exception: ClearCredentialException) {
                Log.w(
                    "SettingsViewModel",
                    "Failed to clear credentials after account deletion",
                    exception,
                )
              }
            },
            onFailure = { failure ->
              _uiState.update {
                it.copy(
                    isAccountDeleting = false,
                    accountDeletionErrorMsg = accountDeletionErrorMessage(failure),
                )
              }
            },
        )
      } catch (_: GetCredentialCancellationException) {
        _uiState.update {
          it.copy(
              isAccountDeleting = false,
              accountDeletionErrorMsg = R.string.settings_delete_account_google_cancelled,
          )
        }
      } catch (_: GetCredentialException) {
        _uiState.update {
          it.copy(
              isAccountDeleting = false,
              accountDeletionErrorMsg = R.string.settings_delete_account_google_error,
          )
        }
      } catch (exception: CancellationException) {
        _uiState.update { it.copy(isAccountDeleting = false) }
        throw exception
      } catch (exception: Exception) {
        _uiState.update {
          it.copy(
              isAccountDeleting = false,
              accountDeletionErrorMsg = accountDeletionErrorMessage(exception),
          )
        }
      }
    }
  }

  @StringRes
  private fun accountDeletionErrorMessage(error: Throwable): Int =
      when ((error as? AccountDeletionException)?.reason) {
        AccountDeletionFailureReason.INCORRECT_CREDENTIAL ->
            R.string.settings_delete_account_reauthentication_failed
        AccountDeletionFailureReason.RECENT_LOGIN_REQUIRED ->
            R.string.settings_delete_account_recent_login
        AccountDeletionFailureReason.NETWORK -> R.string.settings_delete_account_network
        AccountDeletionFailureReason.FAILED -> R.string.settings_delete_account_error
        null -> R.string.settings_delete_account_error
      }

  fun changePassword(currentPassword: String, newPassword: String, confirmation: String) {
    if (_uiState.value.isPasswordChanging) return
    val validationError =
        when {
          currentPassword.isEmpty() -> R.string.settings_password_current_required
          !PasswordPolicy.isValid(newPassword) -> R.string.auth_validation_password
          newPassword != confirmation -> R.string.auth_validation_password_confirmation
          else -> null
        }
    if (validationError != null) {
      _uiState.update {
        it.copy(passwordChangeErrorMsg = validationError, passwordChangeSucceeded = false)
      }
      return
    }

    viewModelScope.launch {
      startPasswordOperation()
      authRepository
          .changePassword(currentPassword, newPassword)
          .fold(
              onSuccess = {
                _uiState.update {
                  it.copy(isPasswordChanging = false, passwordChangeSucceeded = true)
                }
              },
              onFailure = { failure ->
                _uiState.update {
                  it.copy(
                      isPasswordChanging = false,
                      passwordChangeErrorMsg = passwordErrorMessage(failure),
                  )
                }
              },
          )
    }
  }

  fun setPassword(
      context: Context,
      credentialManager: CredentialManager,
      newPassword: String,
      confirmation: String,
  ) {
    if (_uiState.value.isPasswordChanging) return
    val validationError =
        when {
          !PasswordPolicy.isValid(newPassword) -> R.string.auth_validation_password
          newPassword != confirmation -> R.string.auth_validation_password_confirmation
          else -> null
        }
    if (validationError != null) {
      _uiState.update {
        it.copy(passwordChangeErrorMsg = validationError, passwordChangeSucceeded = false)
      }
      return
    }

    viewModelScope.launch {
      startPasswordOperation()
      try {
        val googleOption =
            GetSignInWithGoogleOption.Builder(
                    serverClientId = context.getString(R.string.default_web_client_id)
                )
                .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(googleOption).build()
        val credential = credentialManager.getCredential(context, request).credential
        authRepository
            .addPasswordWithGoogle(credential, newPassword)
            .fold(
                onSuccess = {
                  _uiState.update {
                    it.copy(
                        isPasswordChanging = false,
                        passwordChangeSucceeded = true,
                        hasEmailPasswordProvider = authRepository.hasPasswordProvider(),
                    )
                  }
                },
                onFailure = { failure ->
                  _uiState.update {
                    it.copy(
                        isPasswordChanging = false,
                        passwordChangeErrorMsg = passwordErrorMessage(failure),
                    )
                  }
                },
            )
      } catch (_: GetCredentialCancellationException) {
        _uiState.update {
          it.copy(
              isPasswordChanging = false,
              passwordChangeErrorMsg = R.string.settings_password_google_cancelled,
          )
        }
      } catch (_: GetCredentialException) {
        _uiState.update {
          it.copy(
              isPasswordChanging = false,
              passwordChangeErrorMsg = R.string.settings_password_google_error,
          )
        }
      } catch (exception: CancellationException) {
        _uiState.update { it.copy(isPasswordChanging = false) }
        throw exception
      }
    }
  }

  @StringRes
  private fun passwordErrorMessage(error: Throwable): Int =
      when (error) {
        is PasswordChangeException ->
            when (error.reason) {
              PasswordChangeFailureReason.INCORRECT_CURRENT_PASSWORD ->
                  R.string.settings_password_change_incorrect
              PasswordChangeFailureReason.WEAK_PASSWORD -> R.string.settings_password_change_weak
              PasswordChangeFailureReason.TOO_MANY_REQUESTS ->
                  R.string.settings_password_change_rate_limited
              PasswordChangeFailureReason.NETWORK -> R.string.settings_password_change_network
              PasswordChangeFailureReason.RECENT_LOGIN_REQUIRED ->
                  R.string.settings_password_change_recent_login
            }
        is PasswordSetupException ->
            when (error.reason) {
              PasswordSetupFailureReason.GOOGLE_REAUTHENTICATION_FAILED ->
                  R.string.settings_password_google_error
              PasswordSetupFailureReason.WEAK_PASSWORD -> R.string.settings_password_change_weak
              PasswordSetupFailureReason.TOO_MANY_REQUESTS ->
                  R.string.settings_password_change_rate_limited
              PasswordSetupFailureReason.NETWORK -> R.string.settings_password_change_network
            }
        else -> R.string.settings_password_change_error
      }

  /** Clears [SettingsUIState.avatarErrorMsg] once the UI has shown it. */
  fun clearAvatarError() {
    _uiState.update { it.copy(avatarErrorMsg = null) }
  }

  /** Clears [SettingsUIState.noticeMsg] once the UI has shown it. */
  fun clearNoticeMsg() {
    _uiState.update { it.copy(noticeMsg = null) }
  }

  /** Closes the dialog shown when an action was refused offline. */
  fun dismissOfflineDialog() {
    _uiState.update { it.copy(showOfflineDialog = false) }
  }

  fun setAvatarError(exception: Throwable? = null) {
    _uiState.update {
      it.copy(
          isAvatarSaving = false,
          avatarErrorMsg = R.string.settings_avatar_error_update,
      )
    }
  }

  /** Updates the camera permission status reported by the UI permission controller. */
  fun setCameraPermissionGranted(granted: Boolean) {
    _uiState.update { it.copy(cameraPermissionGranted = granted) }
  }

  /** Updates the location permission status reported by the UI permission controller. */
  fun setLocationPermissionGranted(granted: Boolean) {
    _uiState.update { it.copy(locationPermissionGranted = granted) }
  }

  /** Adds an interest and persists the updated list without changing first-scan prompt state. */
  fun addInterest(interest: String) {
    val interests = _uiState.value.interests
    if (interest in interests) return
    val updatedInterests = interests + interest
    userInterestsRepository.updateInterests(updatedInterests)
    _uiState.update { it.copy(interests = updatedInterests) }
  }

  /** Removes an interest and persists the updated list without changing first-scan prompt state. */
  fun removeInterest(interest: String) {
    val interests = _uiState.value.interests
    if (interest !in interests) return
    val updatedInterests = interests - interest
    userInterestsRepository.updateInterests(updatedInterests)
    _uiState.update { it.copy(interests = updatedInterests) }
  }

  /** Loads the authenticated user's profile and preferences from the backend. */
  fun loadProfile() {
    if (_uiState.value.profileLoading) return
    loadPublicProfile()
    viewModelScope.launch {
      _uiState.update { it.copy(profileLoading = true, errorMsg = null) }
      profileRepository
          .loadProfile()
          .fold(
              onSuccess = { profile ->
                _uiState.update {
                  it.copy(
                      profileLoading = false,
                      profile = profile,
                  )
                }
              },
              onFailure = { _ ->
                _uiState.update {
                  it.copy(
                      profileLoading = false,
                      errorMsg = R.string.settings_error_profile_load,
                  )
                }
              },
          )
    }
  }

  private fun loadPublicProfile() {
    val repository = publicProfileRepository ?: return
    if (_uiState.value.isPublicProfileLoading || _uiState.value.isUsernameSaving) return
    _uiState.update { it.copy(isPublicProfileLoading = true, usernameErrorMsg = null) }
    viewModelScope.launch {
      try {
        val publicProfile = repository.getCurrentProfile()
        _uiState.update { it.copy(publicProfile = publicProfile, isPublicProfileLoading = false) }
      } catch (exception: CancellationException) {
        _uiState.update { it.copy(isPublicProfileLoading = false) }
        throw exception
      } catch (_: Exception) {
        _uiState.update {
          it.copy(
              isPublicProfileLoading = false,
              usernameErrorMsg = R.string.settings_username_error_load,
          )
        }
      }
    }
  }

  /**
   * Changes the public username using the repository's existing validation and uniqueness checks.
   */
  fun renameUsername(username: String) {
    val repository =
        publicProfileRepository
            ?: run {
              _uiState.update {
                it.copy(usernameErrorMsg = R.string.settings_username_error_update)
              }
              return
            }
    if (_uiState.value.isPublicProfileLoading || _uiState.value.isUsernameSaving) return

    _uiState.update { it.copy(isUsernameSaving = true, usernameErrorMsg = null) }
    viewModelScope.launch {
      try {
        val updatedProfile = repository.renameUsername(username.trim())
        _uiState.update {
          it.copy(
              // Merge only the username so a concurrent avatar edit is not overwritten.
              publicProfile =
                  it.publicProfile?.copy(username = updatedProfile.username) ?: updatedProfile,
              isUsernameSaving = false,
              usernameErrorMsg = null,
          )
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        val errorMessage =
            when (exception) {
              is PublicProfileException.InvalidUsername -> R.string.settings_username_error_invalid
              is PublicProfileException.UsernameTaken -> R.string.settings_username_error_taken
              else -> R.string.settings_username_error_update
            }
        _uiState.update { it.copy(isUsernameSaving = false, usernameErrorMsg = errorMessage) }
      }
    }
  }

  /**
   * Replaces the profile picture with [imageBytes]. Offline, nothing is written and
   * [SettingsUIState.showOfflineDialog] is set.
   */
  fun uploadAvatar(imageBytes: ByteArray) {
    changeAvatar(newAvatar = imageBytes, errorMsg = R.string.settings_avatar_error_update) {
      it.uploadAvatar(imageBytes)
    }
  }

  /** Removes the profile picture. Offline, nothing is written and the offline dialog is shown. */
  fun removeAvatar() {
    changeAvatar(newAvatar = null, errorMsg = R.string.settings_avatar_error_remove) {
      it.removeAvatar()
    }
  }

  /**
   * Runs one avatar [write] at a time and shows [newAvatar] once it is written. A write the server
   * does not confirm in time shows it too, with a notice that it is sent once back online.
   */
  private fun changeAvatar(
      newAvatar: ByteArray?,
      @StringRes errorMsg: Int,
      write: suspend (PublicProfileRepository) -> PublicProfile,
  ) {
    val repository =
        publicProfileRepository
            ?: run {
              _uiState.update { it.copy(avatarErrorMsg = errorMsg) }
              return
            }
    if (_uiState.value.isAvatarSaving) return
    _uiState.update { it.copy(isAvatarSaving = true, avatarErrorMsg = null) }
    viewModelScope.launch {
      val result = networkStatus.runServerWrite { write(repository) }
      _uiState.update {
        when (result) {
          is ServerWriteResult.Done ->
              it.copy(
                  // Merge only the avatar so a concurrent username edit is not overwritten.
                  publicProfile = it.publicProfile?.copy(avatarBytes = newAvatar) ?: result.value,
                  isAvatarSaving = false,
              )
          ServerWriteResult.NotConfirmed ->
              it.copy(
                  publicProfile = it.publicProfile?.copy(avatarBytes = newAvatar),
                  isAvatarSaving = false,
                  noticeMsg = R.string.offline_change_pending,
              )
          ServerWriteResult.Offline -> it.copy(isAvatarSaving = false, showOfflineDialog = true)
          is ServerWriteResult.Failed -> it.copy(isAvatarSaving = false, avatarErrorMsg = errorMsg)
        }
      }
    }
  }

  private fun startPasswordOperation() {
    _uiState.update {
      it.copy(
          isPasswordChanging = true,
          passwordChangeErrorMsg = null,
          passwordChangeSucceeded = false,
      )
    }
  }

  /**
   * Signs out after removing this device's notification registration, so the account stops sending
   * notifications here. The user stays signed in when that cannot reach the server: offline,
   * [SettingsUIState.showOfflineDialog] is set, and when the server does not confirm in time the
   * sign-out error is shown. While it runs, [SettingsUIState.isSigningOut] is set and a second tap
   * is ignored.
   */
  fun signOut(credentialManager: CredentialManager) {
    if (_uiState.value.isSigningOut) return
    _uiState.update { it.copy(isSigningOut = true) }
    viewModelScope.launch {
      try {
        if (removeNotificationInstallation()) signOutOfAccount(credentialManager)
      } finally {
        _uiState.update { it.copy(isSigningOut = false) }
      }
    }
  }

  /** @return whether the sign-out can go on, after reporting why it cannot. */
  private suspend fun removeNotificationInstallation(): Boolean =
      when (
          val removal = networkStatus.runServerWrite {
            notificationInstallationRepository.removeCurrentInstallation()
          }
      ) {
        is ServerWriteResult.Done -> true
        ServerWriteResult.Offline -> {
          _uiState.update { it.copy(showOfflineDialog = true) }
          false
        }
        ServerWriteResult.NotConfirmed -> {
          _uiState.update { it.copy(errorMsg = R.string.settings_error_sign_out) }
          false
        }
        is ServerWriteResult.Failed -> {
          // A rejected removal is not worth keeping the user signed in for.
          Log.e("SettingsViewModel", "Failed to remove notification installation.", removal.error)
          true
        }
      }

  private suspend fun signOutOfAccount(credentialManager: CredentialManager) {
    authRepository
        .signOut()
        .fold(
            onSuccess = {
              try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
              } catch (e: ClearCredentialException) {
                Log.w("SettingsViewModel", "Failed to clear credentials", e)
              }
              _uiState.update { it.copy(signedOut = true) }
            },
            onFailure = { _ ->
              _uiState.update { it.copy(errorMsg = R.string.settings_error_sign_out) }
            },
        )
  }
}
