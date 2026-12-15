/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.showcase

import com.github.roamswent.roam.model.ai.ImagePreparer
import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.github.roamswent.roam.model.firestore.awaitWriteConfirmation
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.location.LocationNameResolver
import com.github.roamswent.roam.model.monument.WikidataId
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Loads showcase candidates from the signed-in user's saved guides and persists their selection.
 * When the showcase shares its guides, each selected guide is copied next to it (see
 * [ShowcasedGuides]), and the copies of guides it no longer shares are deleted in the same write.
 *
 * @param savedGuideRepository repository containing the user's collection.
 * @param locationNameResolver resolves guide coordinates to a city and country.
 */
class FirestoreShowcaseRepository(
    private val savedGuideRepository: SavedGuideRepository,
    private val locationNameResolver: LocationNameResolver,
    private val firestore: FirebaseFirestore = RoamFirestore.instance,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : ShowcaseRepository {
  private var availableMonuments: List<ShowcaseMonument> = emptyList()

  override suspend fun getAvailableMonuments(): List<ShowcaseMonument> {
    val guides = savedGuideRepository.getSavedGuides()
    val monuments = coroutineScope {
      guides
          .map { guide ->
            async {
              val location =
                  guide.location?.let { coordinates ->
                    locationNameResolver.resolve(coordinates)?.let { place ->
                      listOf(place.city, place.country)
                          .filter(String::isNotBlank)
                          .joinToString(", ")
                    }
                  } ?: ""
              ShowcaseMonument(
                  id = guide.id,
                  name = guide.monumentName,
                  location = location,
                  photoBytes = guide.photoBytes,
                  wikidataId =
                      WikidataId.parseOrNull(guide.wikidataId)?.takeIf {
                        it.length <= WishlistMonumentKey.MAX_KEY_LENGTH
                      },
                  discoveryDate = guide.discoveryDate,
              )
            }
          }
          .awaitAll()
    }
    availableMonuments = monuments
    return monuments
  }

  override suspend fun getSelectedMonumentIds(): List<String> =
      showcaseDocument().get().await().get(SHOWCASE_FIELD).asStringList()

  override suspend fun isSharingGuides(): Boolean =
      showcaseDocument().get().await().getBoolean(ShowcasedGuides.SHARE_GUIDES_FIELD) == true

  override suspend fun saveSelectedMonumentIds(monumentIds: List<String>, shareGuides: Boolean) {
    if (monumentIds.any { id -> availableMonuments.none { it.id == id } }) {
      getAvailableMonuments()
    }
    val monuments = availableMonuments
    val metadata =
        withContext(Dispatchers.Default) {
          monumentIds.mapNotNull { id ->
            monuments
                .firstOrNull { it.id == id }
                ?.let { monument ->
                  buildMap<String, Any> {
                    put(METADATA_ID_FIELD, monument.id)
                    put(METADATA_TITLE_FIELD, monument.name)
                    put(METADATA_LOCATION_FIELD, monument.location)
                    monument.discoveryDate?.let { put(METADATA_DISCOVERY_DATE_FIELD, it) }
                    monument.photoReference?.let { put(METADATA_PHOTO_REFERENCE_FIELD, it) }
                    monument.wikidataId?.let { put(METADATA_WIKIDATA_ID_FIELD, it) }
                    preparePhoto(monument.photoBytes)?.let {
                      put(METADATA_PHOTO_FIELD, Blob.fromBytes(it))
                    }
                  }
                }
          }
        }
    val payload =
        mapOf(
            SHOWCASE_FIELD to monumentIds,
            SHOWCASE_METADATA_FIELD to metadata,
            ShowcasedGuides.SHARE_GUIDES_FIELD to shareGuides,
        )
    val copies =
        if (shareGuides) monumentIds.mapNotNull { savedGuideRepository.getGuide(it) }
        else emptyList()
    // A guide left out of the new selection, or no longer shared, loses its copy.
    val copyIds = copies.mapTo(HashSet()) { it.id }
    val staleIds = (getSelectedMonumentIds() + monumentIds).distinct().filterNot(copyIds::contains)
    val guides = showcaseDocument().collection(ShowcasedGuides.COLLECTION)
    val batch = firestore.batch()
    batch.set(showcaseDocument(), payload, SetOptions.merge())
    copies.forEach { batch.set(guides.document(it.id), ShowcasedGuides.toFields(it)) }
    staleIds.forEach { batch.delete(guides.document(it)) }
    batch.commit().awaitWriteConfirmation()
  }

  private fun showcaseDocument() =
      firestore
          .collection(PUBLIC_PROFILES_COLLECTION)
          .document(checkNotNull(auth.currentUser?.uid) { "A signed-in user is required." })
          .collection(SHOWCASE_COLLECTION)
          .document(SHOWCASE_DOCUMENT)

  private fun preparePhoto(photoBytes: ByteArray?): ByteArray? =
      photoBytes
          ?.takeIf { it.isNotEmpty() }
          ?.let {
            runCatching {
              ImagePreparer(maxSide = SHOWCASE_PHOTO_MAX_SIDE, jpegQuality = 80).prepare(it).bytes
            }
                .getOrNull()
                ?.takeIf { bytes -> bytes.size <= SHOWCASE_PHOTO_MAX_BYTES }
          }

  private fun Any?.asStringList(): List<String> =
      (this as? List<*>)?.filterIsInstance<String>().orEmpty()

  private companion object {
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
    const val SHOWCASE_PHOTO_MAX_SIDE = 512
    const val SHOWCASE_PHOTO_MAX_BYTES = 200 * 1024
  }
}
