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
 * @param initialProfile The signed-in user's public profile, already read before Home opened. When
 *   it belongs to the current user, Home shows it at once and does not read it again until it is
 *   resumed a second time.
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

  /**
   * True once Home has the profile to show: given, cached, read, or known to be unavailable (no
   * signed-in user, no public-profile repository, or a failed read). Home waits for it before it
   * appears, so it never shows an empty username or picture first.
   */
  val isProfileLoaded: StateFlow<Boolean> = _isProfileLoaded
  private var currentUser: AuthenticatedUser? = repository.currentUser()
  private var profileJob: Job? = null
  // The user whose profile was given at creation; it is fresh until that user changes.
  private var initialProfileUid: String? = null
  // The first resume only shows Home, so it does not need to read the given profile again.
  private var skipNextResumeRefresh = false

  private data class CachedPublicProfile(
      val username: String,
      val avatarBytes: ByteArray?,
  )

  init {
    val signedInUid = currentUser?.uid
    val givenProfile = initialProfile?.takeIf {
      publicProfileRepository != null && it.uid == signedInUid
    }
    if (signedInUid != null && givenProfile != null) {
      showProfile(signedInUid, givenProfile)
      initialProfileUid = signedInUid
      skipNextResumeRefresh = true
    } else {
      signedInUid?.let { uid ->
        profileCache[uid]?.let { cached ->
          _userName.value = cached.username
          _avatarBytes.value = cached.avatarBytes
          _isProfileLoaded.value = true
        }
      }
      refreshUserName(currentUser)
    }
    viewModelScope.launch {
      repository.currentUserFlow().collect { user ->
        val userChanged = currentUser?.uid != user?.uid
        if (userChanged) {
          currentUser?.uid?.let { profileCache.remove(it) }
          initialProfileUid = null
          skipNextResumeRefresh = false
        }
        currentUser = user
        // The same user's given profile is already shown, so it is not read again.
        if (user != null && user.uid == initialProfileUid) return@collect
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
    if (skipNextResumeRefresh) {
      skipNextResumeRefresh = false
      return
    }
    refreshUserName(currentUser)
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
            // Home then shows its fallback greeting rather than waiting forever.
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
