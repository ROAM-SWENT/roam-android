// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.wishlist

import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map

/**
 * A monument in a friend's wishlist. [wikidataId] is its QID when the entry uses a QID key, and
 * null for entries saved with the older coordinate or reference keys. The key itself is never
 * exposed, since coordinate keys describe a place.
 */
data class FriendWishlistEntry(val name: String, val wikidataId: String? = null)

/** Reads the wishlists of other users (accepted friends) in real time. */
interface FriendWishlistRepository {
  /**
   * Observes the monument names in the wishlist of [friendUid]. Entries with a blank or invalid
   * name are skipped.
   *
   * @param friendUid UID of an accepted friend whose wishlist the signed-in user may list.
   * @return A [Flow] emitting the names on every change; it fails with a
   *   [WishlistRepositoryException] when the user is signed out, [friendUid] is invalid or the
   *   Firestore listener fails.
   */
  fun observeWishlistedMonumentNames(friendUid: String): Flow<List<String>>

  /**
   * Like [observeWishlistedMonumentNames], with the Wikidata QID of each entry that has one, so
   * monuments can be matched across friends without relying on their names.
   */
  fun observeWishlistedMonuments(friendUid: String): Flow<List<FriendWishlistEntry>> =
      observeWishlistedMonumentNames(friendUid).map { names ->
        names.map { FriendWishlistEntry(it) }
      }
}

/** Firestore implementation listening to `users/{friendUid}/wishlist`. */
class FirestoreFriendWishlistRepository(
    private val firestore: FirebaseFirestore = RoamFirestore.instance,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : FriendWishlistRepository {

  override fun observeWishlistedMonumentNames(friendUid: String): Flow<List<String>> =
      observeWishlistedMonuments(friendUid).map { entries -> entries.map { it.name } }

  override fun observeWishlistedMonuments(friendUid: String): Flow<List<FriendWishlistEntry>> {
    if (auth.currentUser?.uid?.let(UID_REGEX::matches) != true) {
      throw WishlistRepositoryException.UnauthenticatedUser()
    }
    if (!UID_REGEX.matches(friendUid)) throw WishlistRepositoryException.InvalidUid()
    return callbackFlow {
      val registration =
          firestore
              .collection("users")
              .document(friendUid)
              .collection("wishlist")
              .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                  close(WishlistRepositoryException.FirestoreFailure(error))
                  return@addSnapshotListener
                }
                val entries =
                    snapshot?.documents.orEmpty().mapNotNull { document ->
                      val name = document.get("monumentName") as? String
                      name
                          ?.takeIf { it.isNotBlank() && it.length <= MAX_MONUMENT_NAME_LENGTH }
                          ?.let {
                            FriendWishlistEntry(
                                it,
                                WishlistMonumentKey.wikidataIdOf(document.id),
                            )
                          }
                    }
                trySend(entries)
              }
      awaitClose { registration.remove() }
    }
  }
}
