/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.profile

import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.monument.WikidataId
import com.github.roamswent.roam.model.showcase.ShowcasedGuides
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await

/**
 * Firestore adapter for the friend profile screen.
 *
 * The showcase stores the selected guide IDs and a summary of each guide. When the friend shows
 * their guides, it also holds a copy of each one (see [ShowcasedGuides]), readable by whoever can
 * see the showcase; monument sharing plays no part. Otherwise the entries are private summaries.
 */
class FirestoreFriendProfileRepository(
    private val publicProfileRepository: PublicProfileRepository,
    private val firestore: FirebaseFirestore = RoamFirestore.instance,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    functions: FirebaseFunctions? = null,
) : FriendProfileRepository {
  private val cache = FriendProfileCache()

  private val functionsInstance by lazy {
    functions ?: FirebaseFunctions.getInstance(auth.app, FUNCTIONS_REGION)
  }

  override fun getCachedProfile(friendUid: String): CachedFriendProfile =
      auth.currentUser?.let { cache.get(it.uid, friendUid) } ?: CachedFriendProfile()

  override suspend fun getProfile(friendUid: String): PublicProfile? {
    val viewerUid = requireFriendRead(friendUid)
    return publicProfileRepository.getProfile(friendUid).also { profile ->
      cache.update(viewerUid, friendUid) { it.copy(profile = profile) }
    }
  }

  override suspend fun getShowcase(friendUid: String): List<FriendShowcaseEntry> {
    val viewerUid = requireFriendRead(friendUid)
    // A showcase the user may no longer see loads as empty, which also clears the one kept.
    return loadShowcase(friendUid).also { showcase ->
      cache.update(viewerUid, friendUid) { it.copy(showcase = showcase) }
    }
  }

  private suspend fun loadShowcase(friendUid: String): List<FriendShowcaseEntry> {
    val selection =
        try {
          selectionDocument(friendUid).get().await()
        } catch (exception: CancellationException) {
          throw exception
        } catch (exception: FirebaseFirestoreException) {
          if (exception.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            return emptyList()
          }
          throw exception
        }
    val selectedIds =
        selection.get(SHOWCASE_FIELD).asStringList().distinct().take(MAX_SHOWCASE_SIZE)
    val metadataById = selection.get(SHOWCASE_METADATA_FIELD).asMetadataById()
    val sharesGuides = selection.getBoolean(ShowcasedGuides.SHARE_GUIDES_FIELD) == true

    return coroutineScope {
      selectedIds
          .map { guideId ->
            async { loadShowcaseEntry(friendUid, guideId, metadataById[guideId], sharesGuides) }
          }
          .awaitAll()
          .filterNotNull()
    }
  }

  /**
   * Builds the showcase entry of [guideId] from its copy when the showcase [sharesGuides], else
   * from its [metadata] alone. Returns null when there is neither.
   */
  private suspend fun loadShowcaseEntry(
      friendUid: String,
      guideId: String,
      metadata: ShowcaseMetadata?,
      sharesGuides: Boolean,
  ): FriendShowcaseEntry? {
    val guide =
        if (sharesGuides) readShowcasedGuide(friendUid, guideId, metadata?.photoBytes) else null
    if (guide != null) {
      return FriendShowcaseEntry(
          id = guide.id,
          title = guide.monumentName,
          // The copy has no coordinates: the owner resolved the city when saving the showcase.
          location = metadata?.location.orEmpty(),
          discoveryDate = guide.discoveryDate ?: metadata?.discoveryDate,
          photoReference = metadata?.photoReference,
          photoBytes = metadata?.photoBytes,
          wishlistKey = WishlistMonumentKey.forSharedGuide(friendUid, guide),
      )
    }
    return metadata?.let {
      FriendShowcaseEntry(
          id = guideId,
          title = it.title,
          location = it.location,
          discoveryDate = it.discoveryDate,
          photoReference = it.photoReference,
          photoBytes = it.photoBytes,
          wishlistKey =
              it.wikidataId?.let(WishlistMonumentKey::fromWikidataId)
                  ?: WishlistMonumentKey.forSharedGuide(friendUid, guideId),
          isPrivate = true,
      )
    }
  }

  override suspend fun getShowcasedGuide(friendUid: String, guideId: String): Guide? {
    requireCurrentUser()
    // The copy has no photo: the guide shows the thumbnail of its showcase entry.
    val thumbnail =
        refusedAsNull { selectionDocument(friendUid).get().await() }
            ?.get(SHOWCASE_METADATA_FIELD)
            .asMetadataById()[guideId]
            ?.photoBytes
    return readShowcasedGuide(friendUid, guideId, thumbnail)
  }

  /** Reads the copy of [guideId] that [friendUid] shows, with [thumbnail] as its photo. */
  private suspend fun readShowcasedGuide(
      friendUid: String,
      guideId: String,
      thumbnail: ByteArray?,
  ): Guide? {
    val copy = refusedAsNull {
      selectionDocument(friendUid)
          .collection(ShowcasedGuides.COLLECTION)
          .document(guideId)
          .get()
          .await()
    }
    val fields = copy?.data ?: return null
    return ShowcasedGuides.fromFields(copy.id, fields, thumbnail)
  }

  /**
   * Runs [read], or returns null when the rules refuse it: they refuse a copy once the showcase
   * stops sharing it or the user loses access to the showcase, and the guide is then not shown.
   */
  private suspend fun <T> refusedAsNull(read: suspend () -> T): T? =
      try {
        read()
      } catch (exception: FirebaseFirestoreException) {
        if (exception.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) null
        else throw exception
      }

  private fun selectionDocument(friendUid: String) =
      firestore
          .collection(PUBLIC_PROFILES_COLLECTION)
          .document(friendUid)
          .collection(SHOWCASE_COLLECTION)
          .document(SHOWCASE_DOCUMENT)

  override suspend fun getAcceptedFriendCount(friendUid: String): Int {
    val viewerUid = requireFriendRead(friendUid)
    return loadAcceptedFriendCount(friendUid).also { count ->
      cache.update(viewerUid, friendUid) { it.copy(acceptedFriendCount = count) }
    }
  }

  private suspend fun loadAcceptedFriendCount(friendUid: String): Int {
    val result =
        try {
          functionsInstance
              .getHttpsCallable(FRIEND_COUNT_FUNCTION)
              .call(mapOf(FRIEND_UID_FIELD to friendUid))
              .await()
        } catch (exception: FirebaseFunctionsException) {
          if (exception.code == FirebaseFunctionsException.Code.PERMISSION_DENIED) return 0
          throw exception
        }

    val count = (result.data as? Map<*, *>)?.get(FRIEND_COUNT_FIELD) as? Number
    check(count != null && count.toLong() in 0..Int.MAX_VALUE.toLong()) {
      "Unexpected getAcceptedFriendCount response."
    }
    return count.toInt()
  }

  /** Checks that [friendUid] can be read and returns the UID of the signed-in user. */
  private fun requireFriendRead(friendUid: String): String {
    val viewerUid = requireCurrentUser().uid
    require(friendUid.isNotBlank()) { "A friend user ID is required." }
    return viewerUid
  }

  private fun requireCurrentUser(): FirebaseUser =
      checkNotNull(auth.currentUser) { "A signed-in user is required." }

  private fun Any?.asStringList(): List<String> =
      (this as? List<*>)?.filterIsInstance<String>().orEmpty()

  private fun Any?.asMetadataById(): Map<String, ShowcaseMetadata> =
      (this as? List<*>)
          ?.mapNotNull { raw ->
            val entry = raw as? Map<*, *> ?: return@mapNotNull null
            val id = entry[METADATA_ID_FIELD] as? String ?: return@mapNotNull null
            val title = entry[METADATA_TITLE_FIELD] as? String ?: return@mapNotNull null
            val location = entry[METADATA_LOCATION_FIELD] as? String ?: return@mapNotNull null
            val discoveryDate = entry[METADATA_DISCOVERY_DATE_FIELD] as? Long
            val photoReference = entry[METADATA_PHOTO_REFERENCE_FIELD] as? String
            val photoBytes =
                when (val photo = entry[METADATA_PHOTO_FIELD]) {
                  is Blob -> photo.toBytes()
                  is ByteArray -> photo
                  else -> null
                }
            val wikidataId = WikidataId.parseOrNull(entry[METADATA_WIKIDATA_ID_FIELD])
            id to
                ShowcaseMetadata(
                    id,
                    title,
                    location,
                    photoReference,
                    photoBytes,
                    wikidataId,
                    discoveryDate,
                )
          }
          ?.toMap()
          .orEmpty()

  private data class ShowcaseMetadata(
      val id: String,
      val title: String,
      val location: String,
      val photoReference: String?,
      val photoBytes: ByteArray?,
      val wikidataId: String?,
      val discoveryDate: Long?,
  )

  private companion object {
    const val FUNCTIONS_REGION = "europe-west1"
    const val FRIEND_COUNT_FUNCTION = "getAcceptedFriendCount"
    const val FRIEND_UID_FIELD = "friendUid"
    const val FRIEND_COUNT_FIELD = "count"
    const val PUBLIC_PROFILES_COLLECTION = "publicProfiles"
    const val SHOWCASE_COLLECTION = "showcase"
    const val SHOWCASE_DOCUMENT = "selection"
    const val SHOWCASE_FIELD = "showcase"
    const val SHOWCASE_METADATA_FIELD = "showcaseMetadata"
    const val METADATA_ID_FIELD = "id"
    const val METADATA_TITLE_FIELD = "title"
    const val METADATA_LOCATION_FIELD = "location"
    const val METADATA_DISCOVERY_DATE_FIELD = "discoveryDate"
    const val METADATA_PHOTO_REFERENCE_FIELD = "photoReference"
    const val METADATA_PHOTO_FIELD = "photo"
    const val METADATA_WIKIDATA_ID_FIELD = "wikidataId"
    const val MAX_SHOWCASE_SIZE = 3
  }
}
