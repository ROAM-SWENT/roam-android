// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini 3.8 Flash <noreply@google.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Mistral Vibe <vibe@mistral.ai>

package com.github.roamswent.roam.model.guide

import com.github.roamswent.roam.model.ai.GuideMilestone
import com.github.roamswent.roam.model.ai.GuideSection
import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.monument.WikidataId
import com.github.roamswent.roam.model.showcase.ShowcasedGuides
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import java.util.Date
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** Firestore-backed saved guides with an unlimited persistent local cache. */
class FirestoreSavedGuideRepository(
    private val firestore: FirebaseFirestore = RoamFirestore.instance,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : SavedGuideRepository {

  override suspend fun addGuide(guide: Guide): Guide {
    val collection = savedGuidesCollection()
    val document = if (guide.id.isBlank()) collection.document() else collection.document(guide.id)
    val savedGuide = guide.copy(id = document.id)
    GuideDocumentSize.requireWithinLimit(savedGuide, document.path)
    document.set(GuideFirestoreMapper.toFields(savedGuide)).await()
    return savedGuide
  }

  /**
   * Deletes the saved guide and any showcased copy in one transaction, also removing [guideId] from
   * the showcase selection and its display metadata.
   */
  override suspend fun removeGuide(guideId: String) {
    val ownerUid = currentUid()
    val guideDocument = savedGuidesCollection().document(guideId)
    val selectionDocument = showcaseSelectionDocument(ownerUid)
    firestore
        .runTransaction { transaction ->
          val selectionSnapshot = transaction.get(selectionDocument)
          transaction.delete(guideDocument)
          // A showcase that shared the guide keeps a copy of it: delete it with the guide.
          transaction.delete(
              selectionDocument.collection(ShowcasedGuides.COLLECTION).document(guideId)
          )
          if (selectionSnapshot.exists()) {
            val originalSelectedIds = selectionSnapshot.get(SHOWCASE_FIELD).asStringList()
            val originalMetadata = selectionSnapshot.get(SHOWCASE_METADATA_FIELD).asMetadataList()
            val selectedIds = originalSelectedIds.filterNot { it == guideId }
            val metadata = originalMetadata.filterNot { it[METADATA_ID_FIELD] == guideId }
            if (selectedIds != originalSelectedIds || metadata != originalMetadata) {
              transaction.update(
                  selectionDocument,
                  mapOf(
                      SHOWCASE_FIELD to selectedIds,
                      SHOWCASE_METADATA_FIELD to metadata,
                  ),
              )
            }
          }
        }
        .await()
  }

  override suspend fun setFavorite(guideId: String, isFavorite: Boolean) {
    // update() writes only the flag, so the photo is not re-sent, and it fails instead of
    // recreating a guide that was deleted meanwhile.
    savedGuidesCollection()
        .document(guideId)
        .update(GuideFirestoreMapper.FAVORITE_FIELD, isFavorite)
        .await()
  }

  override suspend fun setLocation(guideId: String, location: Coordinates?) {
    // Like setFavorite, update() writes only this field and fails for a deleted guide. Clearing
    // deletes the field, matching guides that never had a location. update() queues the write
    // before anything suspends, and Firestore sends queued writes in order and drops rejected ones;
    // await() only waits for the acknowledgement, so this meets the ordering contract.
    savedGuidesCollection()
        .document(guideId)
        .update(
            GuideFirestoreMapper.LOCATION_FIELD,
            location?.let(GuideFirestoreMapper::locationFields) ?: FieldValue.delete(),
        )
        .await()
  }

  override suspend fun getSavedGuides(): List<Guide> =
      savedGuidesCollection().get().await().documents.map { document ->
        GuideFirestoreMapper.fromFields(
            id = document.id,
            fields = checkNotNull(document.data) { "Saved guide ${document.id} has no data" },
        )
      }

  override fun observeSavedGuides(): Flow<List<Guide>> = observe { savedGuidesCollection() }

  /**
   * Lets Firestore sort and limit the guides, so only the newest [limit] documents and their photos
   * are downloaded. Guides without a discovery date are not part of the result.
   */
  override fun observeRecentGuides(limit: Int): Flow<List<Guide>> = observe {
    savedGuidesCollection()
        .orderBy(DISCOVERY_DATE_FIELD, Query.Direction.DESCENDING)
        .limit(limit.toLong())
  }

  /**
   * Observes the query built by [query], cached results included, and closes the flow on any error.
   * The query is built on collection, so a missing user fails the flow rather than the caller.
   */
  private fun observe(query: () -> Query): Flow<List<Guide>> = callbackFlow {
    val registration =
        query().addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
          if (error != null) {
            close(error)
          } else {
            try {
              val guides =
                  checkNotNull(snapshot) { "Saved guides snapshot is missing" }
                      .documents
                      .map { document ->
                        GuideFirestoreMapper.fromFields(
                            id = document.id,
                            fields =
                                checkNotNull(document.data) {
                                  "Saved guide ${document.id} has no data"
                                },
                        )
                      }
              trySend(guides)
            } catch (exception: Exception) {
              close(exception)
            }
          }
        }
    awaitClose { registration.remove() }
  }

  override suspend fun getGuide(guideId: String): Guide? {
    val document = savedGuidesCollection().document(guideId).get().await()
    if (!document.exists()) return null
    return GuideFirestoreMapper.fromFields(
        id = document.id,
        fields = checkNotNull(document.data) { "Saved guide ${document.id} has no data" },
    )
  }

  private fun savedGuidesCollection() =
      firestore
          .collection(USERS_COLLECTION)
          .document(currentUid())
          .collection(SAVED_GUIDES_COLLECTION)

  private fun currentUid(): String =
      checkNotNull(auth.currentUser) { "A signed-in user is required to access saved guides" }.uid

  private fun showcaseSelectionDocument(ownerUid: String) =
      firestore
          .collection(PUBLIC_PROFILES_COLLECTION)
          .document(ownerUid)
          .collection(SHOWCASE_COLLECTION)
          .document(SHOWCASE_DOCUMENT)

  private fun Any?.asStringList(): List<String> =
      (this as? List<*>)?.filterIsInstance<String>().orEmpty()

  private fun Any?.asMetadataList(): List<Map<String, Any?>> =
      (this as? List<*>)
          ?.mapNotNull { it as? Map<*, *> }
          ?.map { entry -> entry.entries.associate { (key, value) -> key.toString() to value } }
          .orEmpty()

  private companion object {
    const val USERS_COLLECTION = "users"
    const val SAVED_GUIDES_COLLECTION = "savedGuides"
    const val DISCOVERY_DATE_FIELD = "discoveryDate"
    const val PUBLIC_PROFILES_COLLECTION = "publicProfiles"
    const val SHOWCASE_COLLECTION = "showcase"
    const val SHOWCASE_DOCUMENT = "selection"
    const val SHOWCASE_FIELD = "showcase"
    const val SHOWCASE_METADATA_FIELD = "showcaseMetadata"
    const val METADATA_ID_FIELD = "id"
  }
}

internal object GuideFirestoreMapper {
  const val FAVORITE_FIELD = "isFavorite"
  const val LOCATION_FIELD = "location"
  const val MONUMENT_LOCATION_FIELD = "monumentLocation"
  const val SHARE_AUDIENCE_FIELD = "shareAudience"
  const val SHARED_WITH_UIDS_FIELD = "sharedWithUids"
  const val DISMISSED_BY_UIDS_FIELD = "dismissedByUids"
  const val SHARED_AT_FIELD = "sharedAt"
  const val SHARING_ELIGIBILITY_FIELD = "sharingEligibility"
  const val WIKIDATA_ID_FIELD = "wikidataId"
  const val LANGUAGE_FIELD = "language"
  const val RESOLVED_CITY_KEY_FIELD = "resolvedCityKey"

  fun locationFields(location: Coordinates): Map<String, Double> =
      mapOf("latitude" to location.latitude, "longitude" to location.longitude)

  fun toFields(guide: Guide): Map<String, Any> = buildMap {
    put("photo", Blob.fromBytes(guide.photoBytes))
    put("monumentName", guide.monumentName)
    put("confidence", guide.confidence)
    put("history", guide.history)
    put("facts", guide.facts)
    put("culture", guide.culture)
    put("sections", guide.sections.map { mapOf("title" to it.title, "content" to it.content) })
    put("interestCount", guide.interestCount)
    guide.overview?.let { put("overview", it) }
    if (guide.timeline.isNotEmpty()) {
      put("timeline", guide.timeline.map { mapOf("year" to it.year, "event" to it.event) })
    }
    guide.location?.let { put(LOCATION_FIELD, locationFields(it)) }
    guide.monumentLocation?.let { put(MONUMENT_LOCATION_FIELD, locationFields(it)) }
    guide.discoveryDate?.let { put("discoveryDate", it) }
    guide.wikidataId?.let { put(WIKIDATA_ID_FIELD, it) }
    guide.language?.trim()?.takeIf { it.isNotEmpty() }?.let { put(LANGUAGE_FIELD, it) }
    put(FAVORITE_FIELD, guide.isFavorite)
    put(SHARE_AUDIENCE_FIELD, guide.shareSettings.audience.name)
    guide.shareSettings.sharedAtMillis?.let { put(SHARED_AT_FIELD, Timestamp(Date(it))) }
    put(SHARING_ELIGIBILITY_FIELD, guide.sharingEligibility.name)
    if (guide.shareSettings.sharedWithUids.isNotEmpty()) {
      put(SHARED_WITH_UIDS_FIELD, guide.shareSettings.sharedWithUids.sorted())
    }
    if (guide.shareSettings.dismissedByUids.isNotEmpty()) {
      put(DISMISSED_BY_UIDS_FIELD, guide.shareSettings.dismissedByUids.sorted())
    }
    // RESOLVED_CITY_KEY_FIELD is intentionally omitted: it is server-owned and rejected by
    // Firestore security rules on client writes.
  }

  /**
   * Rebuilds guide [id] from Firestore fields, applying legacy defaults for optional metadata.
   * Invalid Wikidata IDs are treated as absent. Invalid optional section and timeline entries are
   * skipped.
   *
   * @throws IllegalStateException If a required field or the stored location cannot be decoded.
   * @throws IllegalArgumentException If decoded coordinates are outside their valid ranges.
   */
  fun fromFields(id: String, fields: Map<String, Any>): Guide {
    val rawAudience = fields[SHARE_AUDIENCE_FIELD]
    val audience =
        when (rawAudience) {
          // Same as the Firestore rules: a guide without the field is private.
          null -> DEFAULT_SHARE_AUDIENCE
          is String ->
              ShareAudience.entries.firstOrNull { it.name == rawAudience } ?: ShareAudience.NONE
          else -> ShareAudience.NONE
        }
    val rawEligibility = fields[SHARING_ELIGIBILITY_FIELD]
    val sharingEligibility =
        when (rawEligibility) {
          is String ->
              SharingEligibility.entries.firstOrNull { it.name == rawEligibility }
                  ?: SharingEligibility.UNKNOWN
          null ->
              if (fields[LOCATION_FIELD] != null) SharingEligibility.ALLOWED
              else SharingEligibility.UNKNOWN
          else -> SharingEligibility.UNKNOWN
        }
    return Guide(
        id = id,
        photoBytes = required<Blob>(fields, "photo").toBytes(),
        monumentName = required(fields, "monumentName"),
        confidence = required(fields, "confidence"),
        history = required(fields, "history"),
        facts = requiredStringList(fields, "facts"),
        culture = required(fields, "culture"),
        sections = optionalSections(fields["sections"]),
        overview = fields["overview"] as? String,
        timeline = optionalTimeline(fields["timeline"]),
        interestCount = (fields["interestCount"] as? Number)?.toInt() ?: 0,
        location = optionalCoordinates(fields[LOCATION_FIELD]),
        // A malformed monument position only hides the guide map, so it never fails the read.
        monumentLocation =
            runCatching { optionalCoordinates(fields[MONUMENT_LOCATION_FIELD]) }.getOrNull(),
        discoveryDate = (fields["discoveryDate"] as? Number)?.toLong(),
        // Guides saved before favourites existed have no flag, so they are not favourites.
        isFavorite = fields[FAVORITE_FIELD] as? Boolean ?: false,
        shareSettings =
            MonumentShareSettings(
                audience = audience,
                sharedWithUids = optionalStringSet(fields, SHARED_WITH_UIDS_FIELD),
                dismissedByUids = optionalStringSet(fields, DISMISSED_BY_UIDS_FIELD),
                sharedAtMillis = (fields[SHARED_AT_FIELD] as? Timestamp)?.toDate()?.time,
            ),
        sharingEligibility = sharingEligibility,
        // Unlike a broken location, a missing, malformed or non-string QID never makes the guide
        // unreadable: it is optional, so it is read as null.
        wikidataId = WikidataId.parseOrNull(fields[WIKIDATA_ID_FIELD]),
        // A missing, blank or non-string language on a legacy document is read as null.
        language = (fields[LANGUAGE_FIELD] as? String)?.trim()?.takeIf { it.isNotEmpty() },
        // Server-owned canonical city key; missing, blank or non-string values read as null.
        resolvedCityKey =
            (fields[RESOLVED_CITY_KEY_FIELD] as? String)?.trim()?.takeIf { it.isNotEmpty() },
    )
  }

  private fun optionalStringSet(fields: Map<String, Any>, key: String): Set<String> =
      (fields[key] as? List<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet()

  private fun optionalSections(value: Any?): List<GuideSection> =
      (value as? List<*>)?.mapNotNull { item ->
        val section = item as? Map<*, *> ?: return@mapNotNull null
        val title = section["title"] as? String ?: return@mapNotNull null
        val content = section["content"] as? String ?: return@mapNotNull null
        GuideSection(title, content)
      } ?: emptyList()

  private fun optionalTimeline(value: Any?): List<GuideMilestone> =
      (value as? List<*>)
          ?.mapNotNull { item ->
            val milestone = item as? Map<*, *> ?: return@mapNotNull null
            val year = (milestone["year"] as? Number)?.toString()?.toIntOrNull()
            if (year == null || year == 0 || year == Int.MIN_VALUE) return@mapNotNull null
            val event =
                (milestone["event"] as? String)?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
            GuideMilestone(year, event)
          }
          .orEmpty()

  private fun optionalCoordinates(value: Any?): Coordinates? {
    if (value == null) return null
    val coordinates = value as? Map<*, *> ?: error("Saved guide has an invalid 'location' field")
    val latitude = (coordinates["latitude"] as? Number)?.toDouble()
    val longitude = (coordinates["longitude"] as? Number)?.toDouble()
    if (latitude == null || longitude == null) {
      error("Saved guide has an invalid 'location' field")
    }
    return Coordinates(latitude, longitude)
  }

  private fun requiredStringList(fields: Map<String, Any>, key: String): List<String> =
      required<List<*>>(fields, key).mapIndexed { index, value ->
        value as? String ?: error("Saved guide has an invalid '$key' item at index $index")
      }

  private inline fun <reified T> required(fields: Map<String, Any>, key: String): T =
      checkNotNull(fields[key] as? T) { "Saved guide is missing a valid '$key' field" }
}
