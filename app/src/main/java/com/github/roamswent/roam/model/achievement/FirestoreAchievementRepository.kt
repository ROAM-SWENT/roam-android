// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Mistral Vibe <noreply@mistral.ai>

package com.github.roamswent.roam.model.achievement

import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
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
 * Firestore-backed implementation of [AchievementRepository] reading immutable unlock documents
 * under `users/{ownerUid}/achievements/{achievementId}` and delegating achievement unlocks to the
 * server-side `unlockAchievement` callable Cloud Function.
 *
 * @param firestore The [FirebaseFirestore] instance (defaults to [RoamFirestore.instance]).
 * @param auth The [FirebaseAuth] instance providing the currently signed-in user.
 * @param functions Optional [FirebaseFunctions] instance for invoking `unlockAchievement` (defaults
 *   to the `europe-west1` instance associated with [auth]'s Firebase app).
 */
class FirestoreAchievementRepository(
    private val firestore: FirebaseFirestore = RoamFirestore.instance,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    functions: FirebaseFunctions? = null,
) : AchievementRepository {

  private val functionsInstance by lazy {
    functions ?: FirebaseFunctions.getInstance(auth.app, FUNCTIONS_REGION)
  }

  /**
   * Idempotently unlocks [achievementId] for the signed-in user via the `unlockAchievement`
   * callable Cloud Function, which verifies eligibility server-side before writing.
   *
   * @param achievementId The catalog identifier of the achievement to unlock.
   * @return [UnlockAchievementResult.UNLOCKED] if newly written, or
   *   [UnlockAchievementResult.ALREADY_UNLOCKED] if already present.
   * @throws AchievementRepositoryException.UnauthenticatedUser if no valid signed-in user exists.
   * @throws AchievementRepositoryException.UnknownAchievementId if [achievementId] is not in
   *   [AchievementCatalog].
   * @throws AchievementRepositoryException.RequirementsNotMet if the server rejects the unlock
   *   because eligibility or account preconditions are not met.
   * @throws AchievementRepositoryException.FirestoreFailure if the Cloud Function call fails or
   *   returns an unexpected response.
   */
  override suspend fun unlockAchievement(achievementId: String): UnlockAchievementResult {
    val initiatingUid = requireCurrentUid()
    if (!AchievementCatalog.isValidId(achievementId)) {
      throw AchievementRepositoryException.UnknownAchievementId(achievementId)
    }

    return withFirestoreErrors(achievementId = achievementId) {
      callWithTokenRefreshRetry(initiatingUid) {
        callUnlockAchievement(achievementId, initiatingUid)
      }
    }
  }

  /**
   * Invokes the `backfillResolvedCityKeys` callable Cloud Function for the signed-in user so legacy
   * or newly geolocated saved guides receive server-resolved `resolvedCityKey` values independent
   * of achievement eligibility.
   *
   * @return The number of saved guides updated with a newly resolved city key, or `0` if none.
   * @throws AchievementRepositoryException.UnauthenticatedUser if no valid signed-in user exists.
   * @throws AchievementRepositoryException.FirestoreFailure if the Cloud Function call fails.
   */
  override suspend fun backfillResolvedCityKeys(): Int {
    val initiatingUid = requireCurrentUid()
    return withFirestoreErrors {
      callWithTokenRefreshRetry(initiatingUid) {
        val result =
            functionsInstance
                .getHttpsCallable(BACKFILL_RESOLVED_CITY_KEYS_FUNCTION)
                .call(mapOf(EXPECTED_UID_FIELD to initiatingUid))
                .await()
        ((result.data as? Map<*, *>)?.get(RESOLVED_COUNT_FIELD) as? Number)
            ?.toInt()
            ?.coerceAtLeast(0) ?: 0
      }
    }
  }

  /**
   * Executes a callable Cloud Function [call] for [initiatingUid], refreshing the ID token and
   * retrying once when Firebase rejects the first attempt with `UNAUTHENTICATED` while the same
   * user remains signed in.
   */
  private suspend fun <T> callWithTokenRefreshRetry(
      initiatingUid: String,
      call: suspend () -> T,
  ): T =
      try {
        call()
      } catch (exception: FirebaseFunctionsException) {
        val user = auth.currentUser
        if (
            exception.code != FirebaseFunctionsException.Code.UNAUTHENTICATED ||
                user == null ||
                user.uid != initiatingUid
        ) {
          throw exception
        }
        try {
          user.getIdToken(true).await()
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (_: Exception) {
          throw exception
        }
        if (auth.currentUser?.uid != initiatingUid) throw exception
        call()
      }

  /**
   * Sends a warm-up request to the `unlockAchievement` Cloud Function, which only starts an
   * instance, so the unlocks that follow a scan do not wait for a cold start.
   *
   * @throws AchievementRepositoryException.UnauthenticatedUser if no valid signed-in user exists.
   * @throws AchievementRepositoryException.FirestoreFailure if the Cloud Function call fails.
   */
  override suspend fun warmUp() {
    requireCurrentUid()
    withFirestoreErrors {
      functionsInstance
          .getHttpsCallable(UNLOCK_ACHIEVEMENT_FUNCTION)
          .call(mapOf(WARM_UP_FIELD to true))
          .await()
    }
  }

  /**
   * Invokes the `unlockAchievement` callable Cloud Function for [achievementId] on behalf of
   * [expectedUid] and parses its response status. The server rejects the call when it runs under a
   * different signed-in user, so a token-refresh retry cannot land on another account.
   *
   * @param achievementId The catalog identifier of the achievement to unlock.
   * @param expectedUid The UID of the user who initiated the unlock.
   * @return The [UnlockAchievementResult] reported by the Cloud Function.
   * @throws FirebaseFunctionsException if the call fails or the server returns an error code.
   * @throws IllegalStateException if the response carries an unexpected status.
   */
  private suspend fun callUnlockAchievement(
      achievementId: String,
      expectedUid: String,
  ): UnlockAchievementResult {
    val result =
        functionsInstance
            .getHttpsCallable(UNLOCK_ACHIEVEMENT_FUNCTION)
            .call(
                mapOf(
                    ACHIEVEMENT_ID_FIELD to achievementId,
                    EXPECTED_UID_FIELD to expectedUid,
                )
            )
            .await()
    return when (val status = (result.data as? Map<*, *>)?.get(STATUS_FIELD) as? String) {
      STATUS_ALREADY_UNLOCKED -> UnlockAchievementResult.ALREADY_UNLOCKED
      STATUS_UNLOCKED -> UnlockAchievementResult.UNLOCKED
      else -> throw IllegalStateException("Unexpected unlockAchievement response status: $status")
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
      achievementId: String? = null,
      operation: suspend () -> T,
  ): T =
      try {
        operation()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: AchievementRepositoryException) {
        throw exception
      } catch (exception: FirebaseFunctionsException) {
        when (exception.code) {
          FirebaseFunctionsException.Code.UNAUTHENTICATED ->
              throw AchievementRepositoryException.UnauthenticatedUser()
          FirebaseFunctionsException.Code.INVALID_ARGUMENT ->
              if (achievementId != null) {
                throw AchievementRepositoryException.UnknownAchievementId(achievementId)
              } else {
                throw AchievementRepositoryException.FirestoreFailure(exception)
              }
          FirebaseFunctionsException.Code.FAILED_PRECONDITION ->
              if (achievementId != null) {
                throw AchievementRepositoryException.RequirementsNotMet(achievementId, exception)
              } else {
                throw AchievementRepositoryException.FirestoreFailure(exception)
              }
          else -> throw AchievementRepositoryException.FirestoreFailure(exception)
        }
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
    const val FUNCTIONS_REGION = "europe-west1"
    const val UNLOCK_ACHIEVEMENT_FUNCTION = "unlockAchievement"
    const val BACKFILL_RESOLVED_CITY_KEYS_FUNCTION = "backfillResolvedCityKeys"
    const val ACHIEVEMENT_ID_FIELD = "achievementId"
    const val WARM_UP_FIELD = "warmUp"
    const val EXPECTED_UID_FIELD = "expectedUid"
    const val RESOLVED_COUNT_FIELD = "resolvedCount"
    const val STATUS_FIELD = "status"
    const val STATUS_UNLOCKED = "UNLOCKED"
    const val STATUS_ALREADY_UNLOCKED = "ALREADY_UNLOCKED"
    val UID_REGEX = Regex("^[A-Za-z0-9_-]{1,128}$")
  }
}
