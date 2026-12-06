// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.xp

import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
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

/** Firestore-backed reader for XP balances stored under `users/{uid}/xp/state`. */
class FirestoreXpRepository(
    private val firestore: FirebaseFirestore = RoamFirestore.instance,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : XpRepository {

  override suspend fun getXp(): UserXp {
    val uid = requireCurrentUid()
    return withFirestoreErrors { xpDocument(uid).get().await().toUserXp() }
  }

  override suspend fun getXpForUser(userId: String): UserXp {
    val currentUid = requireCurrentUid()
    validateUid(userId)
    return withFirestoreErrors(isForeignRead = userId != currentUid) {
      xpDocument(userId).get().await().toUserXp()
    }
  }

  @OptIn(ExperimentalCoroutinesApi::class)
  override fun observeXp(): Flow<UserXp> =
      observeCurrentUid()
          .flatMapLatest { uid ->
            if (uid == null) {
              flow { throw XpRepositoryException.UnauthenticatedUser() }
            } else {
              observeXpForUid(uid)
            }
          }
          .distinctUntilChanged()

  private fun observeCurrentUid(): Flow<String?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
      trySend(firebaseAuth.currentUser?.uid?.takeIf(UID_REGEX::matches))
    }
    auth.addAuthStateListener(listener)
    trySend(auth.currentUser?.uid?.takeIf(UID_REGEX::matches))
    awaitClose { auth.removeAuthStateListener(listener) }
  }
      .distinctUntilChanged()

  private fun observeXpForUid(uid: String): Flow<UserXp> = callbackFlow {
    val registration =
        xpDocument(uid).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
          if (error != null) {
            close(XpRepositoryException.FirestoreFailure(error))
          } else {
            try {
              trySend(snapshot?.toUserXp() ?: UserXp(0L))
            } catch (exception: Exception) {
              close(
                  if (exception is XpRepositoryException) {
                    exception
                  } else {
                    XpRepositoryException.FirestoreFailure(exception)
                  }
              )
            }
          }
        }
    awaitClose { registration.remove() }
  }

  private fun xpDocument(uid: String) =
      firestore
          .collection(USERS_COLLECTION)
          .document(uid)
          .collection(XP_COLLECTION)
          .document(XP_STATE_DOCUMENT)

  private fun requireCurrentUid(): String =
      auth.currentUser?.uid?.takeIf(UID_REGEX::matches)
          ?: throw XpRepositoryException.UnauthenticatedUser()

  private fun validateUid(uid: String) {
    if (!UID_REGEX.matches(uid)) throw XpRepositoryException.InvalidUid()
  }

  private fun DocumentSnapshot.toUserXp(): UserXp {
    if (!exists()) return UserXp(0L)
    val totalXp =
        getLong(TOTAL_XP_FIELD)
            ?: throw XpRepositoryException.FirestoreFailure(
                IllegalStateException("The XP document has no valid total.")
            )
    if (totalXp < 0L) {
      throw XpRepositoryException.FirestoreFailure(
          IllegalStateException("The XP document contains a negative total.")
      )
    }
    return UserXp(totalXp)
  }

  private suspend fun <T> withFirestoreErrors(
      isForeignRead: Boolean = false,
      operation: suspend () -> T,
  ): T =
      try {
        operation()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: XpRepositoryException) {
        throw exception
      } catch (exception: FirebaseFirestoreException) {
        if (isForeignRead && exception.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
          throw XpRepositoryException.PermissionDenied()
        }
        throw XpRepositoryException.FirestoreFailure(exception)
      } catch (exception: Exception) {
        throw XpRepositoryException.FirestoreFailure(exception)
      }

  private companion object {
    const val USERS_COLLECTION = "users"
    const val XP_COLLECTION = "xp"
    const val XP_STATE_DOCUMENT = "state"
    const val TOTAL_XP_FIELD = "totalXp"
    val UID_REGEX = Regex("^[A-Za-z0-9_-]{1,128}$")
  }
}
