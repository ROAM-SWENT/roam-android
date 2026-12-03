/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.model.showcase

import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.location.LocationNameResolver
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await

/**
 * Loads showcase candidates from the signed-in user's saved guides and persists their selection.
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

  override suspend fun saveSelectedMonumentIds(monumentIds: List<String>) {
    val metadata = monumentIds.mapNotNull { id ->
      availableMonuments
          .firstOrNull { it.id == id }
          ?.let { monument ->
            buildMap<String, Any> {
              put(METADATA_ID_FIELD, monument.id)
              put(METADATA_TITLE_FIELD, monument.name)
              put(METADATA_LOCATION_FIELD, monument.location)
              monument.photoReference?.let { put(METADATA_PHOTO_REFERENCE_FIELD, it) }
              monument.photoBytes?.let { put(METADATA_PHOTO_FIELD, Blob.fromBytes(it)) }
            }
          }
    }
    val payload = mutableMapOf<String, Any>(SHOWCASE_FIELD to monumentIds)
    if (metadata.isNotEmpty() || monumentIds.isEmpty()) {
      payload[SHOWCASE_METADATA_FIELD] = metadata
    }
    showcaseDocument().set(payload, SetOptions.merge()).await()
  }

  private fun showcaseDocument() =
      firestore
          .collection(PUBLIC_PROFILES_COLLECTION)
          .document(checkNotNull(auth.currentUser?.uid) { "A signed-in user is required." })
          .collection(SHOWCASE_COLLECTION)
          .document(SHOWCASE_DOCUMENT)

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
    const val METADATA_PHOTO_REFERENCE_FIELD = "photoReference"
    const val METADATA_PHOTO_FIELD = "photo"
  }
}
