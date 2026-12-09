/*
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.authentication.AuthenticatedUser
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel for the Home screen.
 *
 * Exposes the registered username when available, or the authentication display name when no
 * public-profile repository is provided.
 *
 * @property repository The repository used to observe the currently signed-in user.
 * @param initialProfile The signed-in user's public profile, already read by the profile check, so
 *   Home shows it without reading it again. Ignored when it belongs to another user.
 */
class HomeViewModel(
    private val repository: AuthRepository,
    private val publicProfileRepository: PublicProfileRepository? = null,
    initialProfile: PublicProfile? = null,
) : ViewModel() {

  private val _userName = MutableStateFlow(DEFAULT_USER_NAME)
  val userName: StateFlow<String> = _userName
  private val _avatarBytes = MutableStateFlow<ByteArray?>(null)
  val avatarBytes: StateFlow<ByteArray?> = _avatarBytes
  private val _isProfileLoaded = MutableStateFlow(false)

  /** True once the profile is shown, or known to be unavailable, so Home can be drawn. */
  val isProfileLoaded: StateFlow<Boolean> = _isProfileLoaded
  private var currentUser: AuthenticatedUser? = repository.currentUser()
  private var profileJob: Job? = null

  private data class CachedPublicProfile(
      val username: String,
      val avatarBytes: ByteArray?,
  )

  init {
    val signedInUser = currentUser
    val givenProfile = initialProfile?.takeIf {
      publicProfileRepository != null && it.uid == signedInUser?.uid
    }
    if (signedInUser != null && givenProfile != null) {
      showProfile(signedInUser.uid, givenProfile)
    } else {
      signedInUser?.uid?.let { uid ->
        profileCache[uid]?.let { cached ->
          _userName.value = cached.username
          _avatarBytes.value = cached.avatarBytes
          _isProfileLoaded.value = true
        }
      }
      refreshUserName(signedInUser)
    }
    viewModelScope.launch {
      repository.currentUserFlow().collect { user ->
        val userChanged = currentUser?.uid != user?.uid
        if (userChanged) {
          currentUser?.uid?.let { profileCache.remove(it) }
        }
        currentUser = user
        if (userChanged && publicProfileRepository != null) {
          _userName.value = DEFAULT_USER_NAME
          _avatarBytes.value = null
          _isProfileLoaded.value = false
        }
        refreshUserName(user)
      }
    }
  }

  /** Refreshes the username when returning to the home screen from settings. */
  fun refreshUserName() {
    refreshUserName(currentUser)
  }

  /**
   * Updates the displayed username, avatar, and in-memory cache immediately after the signed-in
   * user edits their public profile (e.g., uploading/removing an avatar or renaming).
   *
   * @param profile The updated [PublicProfile] returned by the repository.
   */
  fun onProfileUpdated(profile: PublicProfile) {
    val uid = currentUser?.uid ?: return
    if (profile.uid != uid) return
    profileJob?.cancel()
    showProfile(uid, profile)
    _isProfileLoaded.value = true
  }

  private fun refreshUserName(user: AuthenticatedUser?) {
    val fallbackName = resolveDisplayName(user)
    profileJob?.cancel()
    if (publicProfileRepository == null || user == null) {
      _userName.value = fallbackName
      _avatarBytes.value = null
      _isProfileLoaded.value = true
      return
    }

    profileJob = viewModelScope.launch {
      val profile =
          try {
            publicProfileRepository.getCurrentProfile()
          } catch (exception: CancellationException) {
            throw exception
          } catch (_: Exception) {
            // Home then shows its fallback greeting instead of waiting forever.
            _isProfileLoaded.value = true
            return@launch
          }
      if (profile != null) showProfile(user.uid, profile)
      _isProfileLoaded.value = true
    }
  }

  private fun showProfile(uid: String, profile: PublicProfile) {
    _userName.value = profile.username
    _avatarBytes.value = profile.avatarBytes
    _isProfileLoaded.value = true
    profileCache[uid] = CachedPublicProfile(profile.username, profile.avatarBytes)
  }

  /**
   * Resolves the display name of an [AuthenticatedUser].
   *
   * Uses the user's display name when available, otherwise the local part of the email, otherwise
   * the default user name.
   *
   * @param user The currently signed-in user, or null when signed out.
   * @return The resolved display name.
   */
  private fun resolveDisplayName(user: AuthenticatedUser?): String {
    user
        ?.displayName
        ?.takeIf { it.isNotBlank() }
        ?.let {
          return it
        }
    user
        ?.email
        ?.takeIf { it.isNotBlank() }
        ?.let {
          return it.substringBefore("@")
        }
    return DEFAULT_USER_NAME
  }

  companion object {
    const val DEFAULT_USER_NAME = ""
    private val profileCache = mutableMapOf<String, CachedPublicProfile>()

    internal fun clearProfileCacheForTests() {
      profileCache.clear()
    }
  }
}
