// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.model.achievement

import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.tasks.await

/**
 * Firestore-backed implementation of [AchievementRepository] storing immutable unlock documents
 * under `users/{ownerUid}/achievements/{achievementId}` with server-assigned timestamps.
 *
 * @param firestore The [FirebaseFirestore] instance (defaults to [RoamFirestore.instance]).
 * @param auth The [FirebaseAuth] instance providing the currently signed-in user.
 */
class FirestoreAchievementRepository(
    private val firestore: FirebaseFirestore = RoamFirestore.instance,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : AchievementRepository {

  /**
   * Idempotently unlocks [achievementId] for the signed-in user inside a Firestore transaction.
   * Writes a server timestamp only when the document does not yet exist.
   *
   * @param achievementId The catalog identifier of the achievement to unlock.
   * @return [UnlockAchievementResult.UNLOCKED] if newly written, or
   *   [UnlockAchievementResult.ALREADY_UNLOCKED] if already present.
   * @throws AchievementRepositoryException.UnauthenticatedUser if no valid signed-in user exists.
   * @throws AchievementRepositoryException.UnknownAchievementId if [achievementId] is not in
   *   [AchievementCatalog].
   * @throws AchievementRepositoryException.FirestoreFailure if the Firestore transaction fails.
   */
  override suspend fun unlockAchievement(achievementId: String): UnlockAchievementResult {
    val uid = requireCurrentUid()
    if (!AchievementCatalog.isValidId(achievementId)) {
      throw AchievementRepositoryException.UnknownAchievementId(achievementId)
    }

    return withFirestoreErrors {
      val docRef = achievementsCollection(uid).document(achievementId)
      firestore
          .runTransaction { tx ->
            val snapshot = tx.get(docRef)
            if (snapshot.exists()) {
              UnlockAchievementResult.ALREADY_UNLOCKED
            } else {
              tx.set(
                  docRef,
                  mapOf(
                      ID_FIELD to achievementId,
                      UNLOCKED_AT_FIELD to FieldValue.serverTimestamp(),
                  ),
              )
              UnlockAchievementResult.UNLOCKED
            }
          }
          .await()
    }
  }

  /**
   * Loads the signed-in user's unlocked achievements sorted by ascending
   * [UnlockedAchievement.unlockedAtMillis] and ascending [UnlockedAchievement.achievementId].
   * Malformed or unknown documents are skipped.
   *
   * @return The sorted list of valid [UnlockedAchievement] records.
   * @throws AchievementRepositoryException.UnauthenticatedUser if no valid signed-in user exists.
   * @throws AchievementRepositoryException.FirestoreFailure if the Firestore read fails.
   */
  override suspend fun getUnlockedAchievements(): List<UnlockedAchievement> {
    val uid = requireCurrentUid()
    return withFirestoreErrors {
      achievementsCollection(uid)
          .get()
          .await()
          .documents
          .mapNotNull(::fromDocument)
          .let(::sortAchievements)
    }
  }

  /**
   * Observes the signed-in user's unlocked achievements in real time, including metadata changes
   * for offline cache updates. Reacts to authentication state changes by detaching the previous
   * Firestore listener and re-subscribing for the new user, or failing with
   * [AchievementRepositoryException.UnauthenticatedUser] upon collection or sign-out when no valid
   * user is signed in.
   *
   * @return A [Flow] emitting sorted [UnlockedAchievement] lists whenever the collection changes.
   */
  @OptIn(ExperimentalCoroutinesApi::class)
  override fun observeUnlockedAchievements(): Flow<List<UnlockedAchievement>> =
      observeCurrentUid().flatMapLatest { uid ->
        if (uid == null) {
          flow { throw AchievementRepositoryException.UnauthenticatedUser() }
        } else {
          observeAchievementsForUid(uid)
        }
      }

  /**
   * Loads unlocked achievements for [userUid] sorted by ascending
   * [UnlockedAchievement.unlockedAtMillis] and ascending [UnlockedAchievement.achievementId].
   * Malformed or unknown documents are skipped.
   *
   * @param userUid The UID of the user whose unlocked achievements are requested.
   * @return The sorted list of valid [UnlockedAchievement] records.
   * @throws AchievementRepositoryException.UnauthenticatedUser if no valid signed-in user exists.
   * @throws AchievementRepositoryException.InvalidUid if [userUid] is malformed.
   * @throws AchievementRepositoryException.PermissionDenied if the viewer cannot read [userUid]'s
   *   achievements.
   * @throws AchievementRepositoryException.FirestoreFailure if the Firestore read fails.
   */
  override suspend fun getUnlockedAchievementsForUser(userUid: String): List<UnlockedAchievement> {
    val currentUid = requireCurrentUid()
    validateUid(userUid)
    return withFirestoreErrors(isForeignRead = userUid != currentUid) {
      achievementsCollection(userUid)
          .get()
          .await()
          .documents
          .mapNotNull(::fromDocument)
          .let(::sortAchievements)
    }
  }

  private fun observeCurrentUid(): Flow<String?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
      trySend(firebaseAuth.currentUser?.uid?.takeIf(UID_REGEX::matches))
    }
    auth.addAuthStateListener(listener)
    trySend(auth.currentUser?.uid?.takeIf(UID_REGEX::matches))
    awaitClose { auth.removeAuthStateListener(listener) }
  }
      .distinctUntilChanged()

  private fun observeAchievementsForUid(uid: String): Flow<List<UnlockedAchievement>> =
      callbackFlow {
        val registration =
            achievementsCollection(uid).addSnapshotListener(MetadataChanges.INCLUDE) {
                snapshot,
                error ->
              if (error != null) {
                close(AchievementRepositoryException.FirestoreFailure(error))
                return@addSnapshotListener
              }
              val items =
                  snapshot?.documents.orEmpty().mapNotNull(::fromDocument).let(::sortAchievements)
              trySend(items)
            }
        awaitClose { registration.remove() }
      }

  private fun achievementsCollection(uid: String) =
      firestore.collection(USERS_COLLECTION).document(uid).collection(ACHIEVEMENTS_COLLECTION)

  private fun requireCurrentUid(): String =
      auth.currentUser?.uid?.takeIf(UID_REGEX::matches)
          ?: throw AchievementRepositoryException.UnauthenticatedUser()

  private fun validateUid(uid: String) {
    if (!UID_REGEX.matches(uid)) throw AchievementRepositoryException.InvalidUid()
  }

  private fun fromDocument(snapshot: DocumentSnapshot): UnlockedAchievement? {
    val data = snapshot.data ?: return null
    val id = data[ID_FIELD] as? String ?: return null
    if (id != snapshot.id || !AchievementCatalog.isValidId(id)) return null
    val unlockedAtMillis =
        try {
          snapshot
              .getTimestamp(UNLOCKED_AT_FIELD, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
              ?.toDate()
              ?.time
              ?.takeIf { it >= 0L }
        } catch (_: RuntimeException) {
          null
        } ?: return null
    return UnlockedAchievement(achievementId = id, unlockedAtMillis = unlockedAtMillis)
  }

  private fun sortAchievements(items: List<UnlockedAchievement>): List<UnlockedAchievement> =
      items.sortedWith(
          compareBy<UnlockedAchievement>({ it.unlockedAtMillis }, { it.achievementId })
      )

  private suspend fun <T> withFirestoreErrors(
      isForeignRead: Boolean = false,
      operation: suspend () -> T,
  ): T =
      try {
        operation()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: AchievementRepositoryException) {
        throw exception
      } catch (exception: FirebaseFirestoreException) {
        if (isForeignRead && exception.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
          throw AchievementRepositoryException.PermissionDenied()
        }
        throw AchievementRepositoryException.FirestoreFailure(exception)
      } catch (exception: Exception) {
        throw AchievementRepositoryException.FirestoreFailure(exception)
      }

  private companion object {
    const val USERS_COLLECTION = "users"
    const val ACHIEVEMENTS_COLLECTION = "achievements"
    const val ID_FIELD = "id"
    const val UNLOCKED_AT_FIELD = "unlockedAt"
    val UID_REGEX = Regex("^[A-Za-z0-9_-]{1,128}$")
  }
}
