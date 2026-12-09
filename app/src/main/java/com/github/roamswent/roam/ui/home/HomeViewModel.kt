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
import com.github.roamswent.roam.model.profile.PublicProfileChange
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

  /**
   * The UID whose profile has already been applied by [showProfile] or [applyProfileChange], so
   * [seedInitialProfile] only applies at most once per user (and never after a live edit).
   */
  private var initializedProfileUid: String? = null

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
          initializedProfileUid = null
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
    if (publicProfileRepository != null) {
      viewModelScope.launch {
        publicProfileRepository.observeProfileChanges().collect { change ->
          applyProfileChange(change)
        }
      }
    }
  }

  /** Refreshes the username when returning to the home screen from settings. */
  fun refreshUserName() {
    refreshUserName(currentUser)
  }

  /**
   * Seeds Home with the sign-in profile snapshot at most once per signed-in user, before a live
   * profile read or a committed edit has been applied. No-op on activity recreation, or once the
   * profile has already been shown for that user.
   *
   * @param profile The signed-in user's public profile, already read by the profile check.
   */
  fun seedInitialProfile(profile: PublicProfile) {
    val uid = currentUser?.uid ?: return
    if (profile.uid != uid) return
    if (initializedProfileUid == uid) return
    profileJob?.cancel()
    showProfile(uid, profile)
    _isProfileLoaded.value = true
  }

  /**
   * Applies a field-scoped change committed to Firestore, updating only the changed field so a
   * concurrent edit of the other field cannot be reverted by a stale snapshot.
   *
   * @param change The committed change to apply.
   */
  private fun applyProfileChange(change: PublicProfileChange) {
    val uid = currentUser?.uid ?: return
    if (change.uid != uid) return
    profileJob?.cancel()
    when (change) {
      is PublicProfileChange.UsernameUpdated -> {
        _userName.value = change.username
        profileCache[uid] = CachedPublicProfile(change.username, _avatarBytes.value)
      }
      is PublicProfileChange.AvatarUpdated -> {
        _avatarBytes.value = change.avatarBytes
        profileCache[uid] = CachedPublicProfile(_userName.value, change.avatarBytes)
      }
    }
    _isProfileLoaded.value = true
    initializedProfileUid = uid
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
    initializedProfileUid = uid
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
