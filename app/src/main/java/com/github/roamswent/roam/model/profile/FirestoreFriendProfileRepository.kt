/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.model.profile

import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.location.LocationNameResolver
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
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
    val selection =
        firestore
            .collection(PUBLIC_PROFILES_COLLECTION)
            .document(friendUid)
            .collection(SHOWCASE_COLLECTION)
            .document(SHOWCASE_DOCUMENT)
            .get()
            .await()
    val selectedIds =
        selection.get(SHOWCASE_FIELD).asStringList().distinct().take(MAX_SHOWCASE_SIZE)
    val metadataById = selection.get(SHOWCASE_METADATA_FIELD).asMetadataById()

    val showcase = selectedIds.mapNotNull { guideId ->
      val guide = monumentSharingRepository.getSharedGuideFrom(friendUid, guideId)
      if (guide != null) {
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
      } else {
        metadataById[guideId]?.let { metadata ->
          FriendShowcaseEntry(
              id = guideId,
              title = metadata.title,
              location = metadata.location,
              photoReference = metadata.photoReference,
              photoBytes = metadata.photoBytes,
              wishlistKey = WishlistMonumentKey.forSharedGuide(friendUid, guideId),
              isPrivate = true,
          )
        }
      }
    }

    return FriendProfileData(profile = profile, showcase = showcase)
  }

  private fun requireCurrentUser() {
    checkNotNull(auth.currentUser) { "A signed-in user is required." }
  }

  private fun Any?.asStringList(): List<String> =
      (this as? List<*>)?.filterIsInstance<String>().orEmpty()

  private fun Any?.asMetadataById(): Map<String, ShowcaseMetadata> =
      (this as? List<*>)
          ?.mapNotNull { raw ->
            val entry = raw as? Map<*, *> ?: return@mapNotNull null
            val id = entry[METADATA_ID_FIELD] as? String ?: return@mapNotNull null
            val title = entry[METADATA_TITLE_FIELD] as? String ?: return@mapNotNull null
            val location = entry[METADATA_LOCATION_FIELD] as? String ?: return@mapNotNull null
            val photoReference = entry[METADATA_PHOTO_REFERENCE_FIELD] as? String
            val photoBytes =
                when (val photo = entry[METADATA_PHOTO_FIELD]) {
                  is Blob -> photo.toBytes()
                  is ByteArray -> photo
                  else -> null
                }
            id to ShowcaseMetadata(id, title, location, photoReference, photoBytes)
          }
          ?.toMap()
          .orEmpty()

  private data class ShowcaseMetadata(
      val id: String,
      val title: String,
      val location: String,
      val photoReference: String?,
      val photoBytes: ByteArray?,
  )

  private companion object {
    const val PUBLIC_PROFILES_COLLECTION = "publicProfiles"
    const val SHOWCASE_COLLECTION = "showcase"
    const val SHOWCASE_DOCUMENT = "selection"
    const val SHOWCASE_FIELD = "showcase"
    const val SHOWCASE_METADATA_FIELD = "showcaseMetadata"
    const val METADATA_ID_FIELD = "id"
    const val METADATA_TITLE_FIELD = "title"
    const val METADATA_LOCATION_FIELD = "location"
    const val METADATA_PHOTO_REFERENCE_FIELD = "photoReference"
    const val METADATA_PHOTO_FIELD = "photo"
    const val MAX_SHOWCASE_SIZE = 3
  }
}
