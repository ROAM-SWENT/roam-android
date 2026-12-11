// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Mistral Vibe <vibe@mistral.ai>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.profile

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Stores public profiles and searches registered usernames. */
interface PublicProfileRepository {
  /** Loads the signed-in user's public profile, or `null` if they have not registered. */
  suspend fun getCurrentProfile(): PublicProfile?

  /** Loads a public profile by UID, or `null` if the user has not registered. */
  suspend fun getProfile(uid: String): PublicProfile?

  /** Registers a username for the signed-in user. */
  suspend fun registerUsername(username: String): PublicProfile

  /** Changes the signed-in user's username and releases the previous username. */
  suspend fun renameUsername(username: String): PublicProfile

  /**
   * Uploads a profile picture and updates the signed-in user's public profile.
   *
   * @throws com.github.roamswent.roam.model.network.WriteNotConfirmedException, possibly as the
   *   cause, when the server does not confirm the change in time; it is sent once back online.
   */
  suspend fun uploadAvatar(imageBytes: ByteArray): PublicProfile

  /**
   * Removes the signed-in user's profile picture.
   *
   * @throws com.github.roamswent.roam.model.network.WriteNotConfirmedException, possibly as the
   *   cause, when the server does not confirm the change in time; it is sent once back online.
   */
  suspend fun removeAvatar(): PublicProfile

  /** Searches usernames by case-insensitive prefix, returning at most 20 profiles. */
  suspend fun searchProfiles(prefix: String): List<PublicProfile>

  /**
   * Observes field-scoped changes as they are committed to public profiles.
   *
   * The default never emits, so lightweight fakes stay source-compatible.
   */
  fun observeProfileChanges(): Flow<PublicProfileChange> = emptyFlow()

  /**
   * Updates the signed-in user's account privacy settings.
   *
   * @param isPublic Whether the account is public and allows unidirectional followers.
   * @param allowFriendRequests Whether other users may send incoming friend requests.
   * @return The updated [PublicProfile].
   */
  suspend fun updatePrivacySettings(isPublic: Boolean, allowFriendRequests: Boolean): PublicProfile
}

/** A single field-scoped change committed to a public profile. */
sealed interface PublicProfileChange {
  /** The UID of the profile the change was committed to. */
  val uid: String

  /** The profile's username was changed to [username]. */
  data class UsernameUpdated(override val uid: String, val username: String) : PublicProfileChange

  /**
   * The profile's avatar was changed to [avatarBytes].
   *
   * [avatarBytes] is `null` when the avatar was removed.
   */
  data class AvatarUpdated(override val uid: String, val avatarBytes: ByteArray?) :
      PublicProfileChange {
    override fun equals(other: Any?): Boolean =
        other is AvatarUpdated && other.uid == uid && other.avatarBytes.contentEquals(avatarBytes)

    override fun hashCode(): Int = uid.hashCode() * 31 + (avatarBytes?.contentHashCode() ?: 0)
  }
}

/** A distinguishable failure from a public-profile operation. */
sealed class PublicProfileException(message: String, cause: Throwable? = null) :
    Exception(message, cause) {
  class InvalidUsername :
      PublicProfileException("Username must contain 3 to 20 ASCII letters, digits, or underscores.")

  class UsernameTaken : PublicProfileException("That username is already taken.")

  class UnauthenticatedUser :
      PublicProfileException("A signed-in user is required for this operation.")

  class UsernameAlreadyRegistered :
      PublicProfileException("The signed-in user already has a registered username.")

  class ProfileNotRegistered :
      PublicProfileException("The signed-in user does not have a registered username.")

  class AvatarFailure(cause: Throwable) :
      PublicProfileException("The profile picture operation failed.", cause)

  class FirestoreFailure(cause: Throwable) :
      PublicProfileException("The public profile operation failed in Firestore.", cause)
}
