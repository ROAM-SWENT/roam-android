// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Mistral Vibe <vibe@mistral.ai>

package com.github.roamswent.roam.model.profile

import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.github.roamswent.roam.model.firestore.awaitWriteConfirmation
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale
import java.util.concurrent.Executor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.tasks.await

/** Firestore-backed public profiles with transactionally unique, case-insensitive usernames. */
class FirestorePublicProfileRepository(
    private val firestore: FirebaseFirestore = RoamFirestore.instance,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : PublicProfileRepository {

  private val profileChanges = MutableSharedFlow<PublicProfileChange>(extraBufferCapacity = 16)

  override fun observeProfileChanges(): Flow<PublicProfileChange> = profileChanges.asSharedFlow()

  override suspend fun getCurrentProfile(): PublicProfile? = withFirestoreErrors {
    val uid = requireCurrentUid()
    val snapshot = publicProfiles().document(uid).get().await()
    if (snapshot.exists()) snapshot.toPublicProfile() else null
  }

  override suspend fun getProfile(uid: String): PublicProfile? = withFirestoreErrors {
    requireCurrentUid()
    require(uid.isNotBlank()) { "A user ID is required to load a public profile." }
    val snapshot = publicProfiles().document(uid).get().await()
    if (snapshot.exists()) snapshot.toPublicProfile() else null
  }

  /**
   * Claims [username] case-insensitively and creates the user's profile in one transaction. An
   * existing profile with the same normalized username is returned unchanged.
   *
   * @throws PublicProfileException.InvalidUsername If the name is outside the allowed format.
   * @throws PublicProfileException.UsernameTaken If the name already has a claim.
   * @throws PublicProfileException.UsernameAlreadyRegistered If the user has a different name.
   */
  override suspend fun registerUsername(username: String): PublicProfile {
    val uid = requireCurrentUid()
    val usernameLower = normalizedUsername(username)
    return withFirestoreErrors {
      val profileReference = publicProfiles().document(uid)
      val claimReference = usernameClaims().document(usernameLower)
      firestore
          .runTransaction { transaction ->
            val profileSnapshot = transaction.get(profileReference)
            val claimSnapshot = transaction.get(claimReference)
            if (profileSnapshot.exists()) {
              val currentProfile = profileSnapshot.toPublicProfile()
              if (currentProfile.username.lowercase(Locale.ROOT) == usernameLower) {
                return@runTransaction currentProfile
              }
              throw PublicProfileException.UsernameAlreadyRegistered()
            }
            if (claimSnapshot.exists()) throw PublicProfileException.UsernameTaken()

            transaction.set(
                profileReference,
                profileFields(
                    uid,
                    username,
                    usernameLower,
                    isPublic = false,
                    allowFriendRequests = true,
                ),
            )
            transaction.set(claimReference, mapOf(UID_FIELD to uid))
            PublicProfile(uid, username, isPublic = false, allowFriendRequests = true)
          }
          .also { task ->
            task.addOnSuccessListener(DIRECT_EXECUTOR) { profile ->
              profileChanges.tryEmit(
                  PublicProfileChange.UsernameUpdated(profile.uid, profile.username)
              )
            }
          }
          .await()
    }
  }

  /**
   * Updates the display name and, for a different normalized username, swaps the old and new claims
   * in one transaction. A casing-only change preserves the existing claim.
   *
   * @throws PublicProfileException.ProfileNotRegistered If the user has no public profile.
   * @throws PublicProfileException.UsernameTaken If the new name already has a claim.
   */
  override suspend fun renameUsername(username: String): PublicProfile {
    val uid = requireCurrentUid()
    val usernameLower = normalizedUsername(username)
    return withFirestoreErrors {
      val profileReference = publicProfiles().document(uid)
      firestore
          .runTransaction { transaction ->
            val profileSnapshot = transaction.get(profileReference)
            if (!profileSnapshot.exists()) {
              throw PublicProfileException.ProfileNotRegistered()
            }
            val currentProfile = profileSnapshot.toPublicProfile()
            val oldUsernameLower = currentProfile.username.lowercase(Locale.ROOT)
            if (oldUsernameLower == usernameLower) {
              if (currentProfile.username == username) return@runTransaction currentProfile
              transaction.update(profileReference, USERNAME_FIELD, username)
              return@runTransaction currentProfile.copy(username = username)
            }

            val newClaimReference = usernameClaims().document(usernameLower)
            val newClaimSnapshot = transaction.get(newClaimReference)
            if (newClaimSnapshot.exists()) throw PublicProfileException.UsernameTaken()

            val oldClaimReference = usernameClaims().document(oldUsernameLower)
            val oldClaimSnapshot = transaction.get(oldClaimReference)
            check(oldClaimSnapshot.getString(UID_FIELD) == uid) {
              "The current username claim is missing or belongs to another user."
            }

            transaction.delete(oldClaimReference)
            transaction.set(newClaimReference, mapOf(UID_FIELD to uid))
            transaction.update(
                profileReference,
                profileFields(
                    uid,
                    username,
                    usernameLower,
                    isPublic = currentProfile.isPublic,
                    allowFriendRequests = currentProfile.allowFriendRequests,
                ),
            )
            // The update keeps the other fields, so the returned profile keeps them too.
            currentProfile.copy(username = username)
          }
          .also { task ->
            task.addOnSuccessListener(DIRECT_EXECUTOR) { profile ->
              profileChanges.tryEmit(
                  PublicProfileChange.UsernameUpdated(profile.uid, profile.username)
              )
            }
          }
          .await()
    }
  }

  override suspend fun uploadAvatar(imageBytes: ByteArray): PublicProfile = withAvatarErrors {
    val uid = requireCurrentUid()
    val profileReference = publicProfiles().document(uid)
    val snapshot = profileReference.get().await()
    if (!snapshot.exists()) throw PublicProfileException.ProfileNotRegistered()
    val currentProfile = snapshot.toPublicProfile()
    val updateTask = profileReference.update(AVATAR_FIELD, Blob.fromBytes(imageBytes))
    updateTask.addOnSuccessListener(DIRECT_EXECUTOR) {
      profileChanges.tryEmit(PublicProfileChange.AvatarUpdated(uid, imageBytes.copyOf()))
    }
    updateTask.awaitWriteConfirmation()
    currentProfile.copy(avatarBytes = imageBytes)
  }

  override suspend fun removeAvatar(): PublicProfile = withAvatarErrors {
    val uid = requireCurrentUid()
    val profileReference = publicProfiles().document(uid)
    val snapshot = profileReference.get().await()
    if (!snapshot.exists()) throw PublicProfileException.ProfileNotRegistered()
    val currentProfile = snapshot.toPublicProfile()
    val updateTask = profileReference.update(AVATAR_FIELD, FieldValue.delete())
    updateTask.addOnSuccessListener(DIRECT_EXECUTOR) {
      profileChanges.tryEmit(PublicProfileChange.AvatarUpdated(uid, null))
    }
    updateTask.awaitWriteConfirmation()
    currentProfile.copy(avatarBytes = null)
  }

  override suspend fun searchProfiles(prefix: String): List<PublicProfile> = withFirestoreErrors {
    requireCurrentUid()
    val normalizedPrefix = normalizedPrefix(prefix)
    if (normalizedPrefix.isEmpty()) return@withFirestoreErrors emptyList()

    publicProfiles()
        .orderBy(USERNAME_LOWER_FIELD)
        .startAt(normalizedPrefix)
        .endAt("$normalizedPrefix\uf8ff")
        .limit(MAX_SEARCH_RESULTS.toLong())
        .get()
        .await()
        .documents
        .map { it.toPublicProfile() }
  }

  override suspend fun updatePrivacySettings(
      isPublic: Boolean,
      allowFriendRequests: Boolean,
  ): PublicProfile = withFirestoreErrors {
    val uid = requireCurrentUid()
    val profileReference = publicProfiles().document(uid)
    firestore
        .runTransaction { transaction ->
          val profileSnapshot = transaction.get(profileReference)
          if (!profileSnapshot.exists()) {
            throw PublicProfileException.ProfileNotRegistered()
          }

          val currentProfile = profileSnapshot.toPublicProfile()
          transaction.update(
              profileReference,
              mapOf(
                  IS_PUBLIC_FIELD to isPublic,
                  ALLOW_FRIEND_REQUESTS_FIELD to allowFriendRequests,
              ),
          )
          currentProfile.copy(
              isPublic = isPublic,
              allowFriendRequests = allowFriendRequests,
          )
        }
        .await()
  }

  private fun requireCurrentUid(): String =
      auth.currentUser?.uid?.takeIf(String::isNotBlank)
          ?: throw PublicProfileException.UnauthenticatedUser()

  private fun publicProfiles() = firestore.collection(PUBLIC_PROFILES_COLLECTION)

  private fun usernameClaims() = firestore.collection(USERNAME_CLAIMS_COLLECTION)

  private suspend fun <T> withFirestoreErrors(operation: suspend () -> T): T =
      try {
        operation()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: PublicProfileException) {
        throw exception
      } catch (exception: Exception) {
        throw PublicProfileException.FirestoreFailure(exception)
      }

  private suspend fun <T> withAvatarErrors(operation: suspend () -> T): T =
      try {
        operation()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: PublicProfileException) {
        throw exception
      } catch (exception: Exception) {
        throw PublicProfileException.AvatarFailure(exception)
      }

  private fun DocumentSnapshot.toPublicProfile(): PublicProfile {
    val uid = checkNotNull(getString(UID_FIELD)) { "Public profile is missing its UID." }
    val username =
        checkNotNull(getString(USERNAME_FIELD)) { "Public profile is missing its username." }
    val usernameLower =
        checkNotNull(getString(USERNAME_LOWER_FIELD)) {
          "Public profile is missing its normalized username."
        }
    check(username.matches(USERNAME_PATTERN) && username.lowercase(Locale.ROOT) == usernameLower) {
      "Public profile contains an invalid username."
    }
    // A missing count means the user has not verified a monument yet.
    val verifiedMonumentCount = getLong(VERIFIED_MONUMENT_COUNT_FIELD) ?: 0L
    check(verifiedMonumentCount in 0..Int.MAX_VALUE) {
      "Public profile contains an invalid verified monument count."
    }
    val avatarBytes = getBlob(AVATAR_FIELD)?.toBytes()
    val isPublic = getBoolean(IS_PUBLIC_FIELD) ?: false
    val allowFriendRequests = getBoolean(ALLOW_FRIEND_REQUESTS_FIELD) ?: true
    return PublicProfile(
        uid = uid,
        username = username,
        verifiedMonumentCount = verifiedMonumentCount.toInt(),
        avatarBytes = avatarBytes,
        isPublic = isPublic,
        allowFriendRequests = allowFriendRequests,
    )
  }

  private fun profileFields(
      uid: String,
      username: String,
      usernameLower: String,
      isPublic: Boolean = false,
      allowFriendRequests: Boolean = true,
  ) =
      mapOf(
          UID_FIELD to uid,
          USERNAME_FIELD to username,
          USERNAME_LOWER_FIELD to usernameLower,
          IS_PUBLIC_FIELD to isPublic,
          ALLOW_FRIEND_REQUESTS_FIELD to allowFriendRequests,
      )

  private fun normalizedUsername(username: String): String {
    if (!username.matches(USERNAME_PATTERN)) {
      throw PublicProfileException.InvalidUsername()
    }
    return username.lowercase(Locale.ROOT)
  }

  private fun normalizedPrefix(prefix: String): String {
    if (
        prefix.length > MAX_USERNAME_LENGTH ||
            prefix.any { it !in 'A'..'Z' && it !in 'a'..'z' && it !in '0'..'9' && it != '_' }
    ) {
      throw PublicProfileException.InvalidUsername()
    }
    return prefix.lowercase(Locale.ROOT)
  }

  private companion object {
    const val PUBLIC_PROFILES_COLLECTION = "publicProfiles"
    const val USERNAME_CLAIMS_COLLECTION = "usernameClaims"
    const val UID_FIELD = "uid"
    const val USERNAME_FIELD = "username"
    const val USERNAME_LOWER_FIELD = "usernameLower"
    const val VERIFIED_MONUMENT_COUNT_FIELD = "verifiedMonumentCount"
    const val AVATAR_FIELD = "avatar"
    const val IS_PUBLIC_FIELD = "isPublic"
    const val ALLOW_FRIEND_REQUESTS_FIELD = "allowFriendRequests"
    const val MAX_USERNAME_LENGTH = 20
    const val MAX_SEARCH_RESULTS = 20
    val USERNAME_PATTERN = Regex("[A-Za-z0-9_]{3,20}")

    /**
     * Runs success listeners directly on the calling thread, so emissions fire even when the
     * caller's coroutine scope (e.g. a viewModelScope) is cancelled while a write is in flight.
     * This avoids Android's Looper, keeping JVM unit tests usable.
     */
    private val DIRECT_EXECUTOR = Executor { it.run() }
  }
}
