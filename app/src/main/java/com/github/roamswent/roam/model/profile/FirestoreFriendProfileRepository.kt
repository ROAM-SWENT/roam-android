/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.model.profile

import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.location.LocationNameResolver
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * Firestore adapter for the friend profile screen.
 *
 * The public profile stores only selected guide IDs. Guide content is read through
 * [monumentSharingRepository], so existing friendship, privacy, blocklist, and dismissal rules
 * remain the source of truth for access.
 */
class FirestoreFriendProfileRepository(
    private val publicProfileRepository: PublicProfileRepository,
    private val monumentSharingRepository: MonumentSharingRepository,
    private val locationNameResolver: LocationNameResolver,
    private val firestore: FirebaseFirestore = RoamFirestore.instance,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : FriendProfileRepository {
  override suspend fun getFriendProfile(friendUid: String): FriendProfileData? {
    requireCurrentUser()
    require(friendUid.isNotBlank()) { "A friend user ID is required." }

    val profile = publicProfileRepository.getProfile(friendUid) ?: return null
    val selectedIds =
        firestore
            .collection(PUBLIC_PROFILES_COLLECTION)
            .document(friendUid)
            .collection(SHOWCASE_COLLECTION)
            .document(SHOWCASE_DOCUMENT)
            .get()
            .await()
            .get(SHOWCASE_FIELD)
            .asStringList()
            .distinct()
            .take(MAX_SHOWCASE_SIZE)

    val showcase = selectedIds.mapNotNull { guideId ->
      monumentSharingRepository.getSharedGuideFrom(friendUid, guideId)?.let { guide ->
        val location =
            guide.location?.let { coordinates ->
              locationNameResolver.resolve(coordinates)?.let { place ->
                listOf(place.city, place.country).filter(String::isNotBlank).joinToString(", ")
              }
            } ?: ""
        FriendShowcaseEntry(
            id = guide.id,
            title = guide.monumentName,
            location = location,
            photoBytes = guide.photoBytes,
            wishlistKey = WishlistMonumentKey.forGuide(friendUid, guide),
        )
      }
    }

    return FriendProfileData(profile = profile, showcase = showcase)
  }

  private fun requireCurrentUser() {
    checkNotNull(auth.currentUser) { "A signed-in user is required." }
  }

  private fun Any?.asStringList(): List<String> =
      (this as? List<*>)?.filterIsInstance<String>().orEmpty()

  private companion object {
    const val PUBLIC_PROFILES_COLLECTION = "publicProfiles"
    const val SHOWCASE_COLLECTION = "showcase"
    const val SHOWCASE_DOCUMENT = "selection"
    const val SHOWCASE_FIELD = "showcase"
    const val MAX_SHOWCASE_SIZE = 3
  }
}
