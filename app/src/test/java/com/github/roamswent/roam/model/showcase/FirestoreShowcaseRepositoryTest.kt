/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.showcase

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationName
import com.github.roamswent.roam.model.location.LocationNameResolver
import com.github.roamswent.roam.model.network.WriteNotConfirmedException
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.WriteBatch
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FirestoreShowcaseRepositoryTest {
  private val batch = mockk<WriteBatch>(relaxed = true)
  private val copies = mutableMapOf<String, DocumentReference>()

  /** The document of the copy of guide [id], the same mock on every call. */
  private fun copy(id: String): DocumentReference = copies.getOrPut(id) { mockk(name = id) }

  @Test
  fun mapsSavedGuidesToShowcaseMonumentsWithResolvedLocations() = runTest {
    val photo = validPhoto()
    val repository =
        FirestoreShowcaseRepository(
            savedGuideRepository =
                FakeSavedGuideRepository(
                    listOf(
                        Guide(
                            id = "guide-1",
                            photoBytes = photo,
                            monumentName = "Tower",
                            confidence = 1.0,
                            history = "",
                            facts = emptyList(),
                            culture = "",
                            location = Coordinates(46.2, 6.1),
                            discoveryDate = 1_791_806_400_000,
                        )
                    )
                ),
            locationNameResolver =
                LocationNameResolver { LocationName(city = "Geneva", country = "Switzerland") },
            firestore = mock(),
            auth = mock(),
        )

    assertEquals(
        listOf(
            ShowcaseMonument(
                id = "guide-1",
                name = "Tower",
                location = "Geneva, Switzerland",
                photoBytes = photo,
                discoveryDate = 1_791_806_400_000,
            )
        ),
        repository.getAvailableMonuments(),
    )
  }

  @Test
  fun mapsMissingAndPartialLocationsWithoutAddingSeparators() = runTest {
    val repository =
        repositoryFor(
            guides =
                listOf(
                    guide("city", Coordinates(1.0, 2.0)),
                    guide("country", Coordinates(3.0, 4.0)),
                    guide("missing", null),
                ),
            resolver =
                LocationNameResolver { coordinates ->
                  when (coordinates.latitude) {
                    1.0 -> LocationName("Paris", "")
                    3.0 -> LocationName("", "France")
                    else -> null
                  }
                },
        )

    assertEquals(
        listOf("Paris", "France", ""),
        repository.getAvailableMonuments().map { it.location },
    )
  }

  @Test
  fun resolvesLocationsConcurrentlyWhilePreservingGuideOrder() = runTest {
    val activeLookups = AtomicInteger(0)
    val maximumConcurrentLookups = AtomicInteger(0)
    val repository =
        repositoryFor(
            guides =
                listOf(
                    guide("first", Coordinates(1.0, 1.0)),
                    guide("second", Coordinates(2.0, 2.0)),
                ),
            resolver =
                LocationNameResolver { coordinates ->
                  val active = activeLookups.incrementAndGet()
                  maximumConcurrentLookups.updateAndGet { current -> maxOf(current, active) }
                  delay(1)
                  activeLookups.decrementAndGet()
                  LocationName("City ${coordinates.latitude.toInt()}", "Country")
                },
        )

    val result = repository.getAvailableMonuments()

    assertEquals(listOf("first", "second"), result.map { it.id })
    assertEquals(listOf("City 1, Country", "City 2, Country"), result.map { it.location })
    assertTrue(maximumConcurrentLookups.get() > 1)
  }

  @Test
  fun getSelectedMonumentIdsReadsOnlyStringValues() = runTest {
    val document = configuredDocument()
    val snapshot = mockk<DocumentSnapshot>()
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf("first", 42, null, "second")

    assertEquals(
        listOf("first", "second"),
        repositoryFor(document = document).getSelectedMonumentIds(),
    )
  }

  @Test
  fun getSelectedMonumentIdsReturnsEmptyWhenFieldIsMissing() = runTest {
    val document = configuredDocument()
    val snapshot = mockk<DocumentSnapshot>()
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns null

    assertEquals(emptyList<String>(), repositoryFor(document = document).getSelectedMonumentIds())
  }

  @Test
  fun saveSelectedMonumentIdsClearsMetadataWhenNoSelectedGuidesResolve() = runTest {
    val document = configuredDocument()
    val repository = repositoryFor(document = document)
    val payload = slot<Map<String, Any>>()

    repository.saveSelectedMonumentIds(listOf("first", "second"), shareGuides = false)

    verify { batch.set(document, capture(payload), any<SetOptions>()) }
    assertEquals(
        mapOf(
            "showcase" to listOf("first", "second"),
            "showcaseMetadata" to emptyList<Any>(),
            "shareGuides" to false,
        ),
        payload.captured,
    )
  }

  @Test
  fun saveSelectedMonumentIdsPublishesMetadataForSelectedMonuments() = runTest {
    val document = configuredDocument()
    val guide = guide("first", null).copy(photoBytes = validPhoto(), wikidataId = "Q243")
    val repository = repositoryFor(guides = listOf(guide), document = document)
    val payload = slot<Map<String, Any>>()

    repository.saveSelectedMonumentIds(listOf("first"), shareGuides = false)

    verify { batch.set(document, capture(payload), any<SetOptions>()) }
    val metadata = (payload.captured["showcaseMetadata"] as List<*>).single() as Map<*, *>
    assertEquals(listOf("first"), payload.captured["showcase"])
    assertEquals("first", metadata["id"])
    assertEquals("first", metadata["title"])
    assertEquals("", metadata["location"])
    assertEquals(guide.discoveryDate, metadata["discoveryDate"])
    assertEquals("Q243", metadata["wikidataId"])
    val photo = (metadata["photo"] as Blob).toBytes()
    assertTrue(photo.size <= 200 * 1024)
    assertTrue(!photo.contentEquals(guide.photoBytes))
  }

  @Test
  fun oversizedWikidataIdIsNotPublishedInMetadata() = runTest {
    val document = configuredDocument()
    val guide = guide("first", null).copy(wikidataId = "Q" + "1".repeat(261), discoveryDate = null)
    val repository = repositoryFor(guides = listOf(guide), document = document)
    val payload = slot<Map<String, Any>>()

    repository.saveSelectedMonumentIds(listOf("first"), shareGuides = false)

    verify { batch.set(document, capture(payload), any<SetOptions>()) }
    val metadata = (payload.captured["showcaseMetadata"] as List<*>).single() as Map<*, *>
    assertTrue("wikidataId" !in metadata)
    assertTrue("discoveryDate" !in metadata)
  }

  @Test
  fun sharingGuidesCopiesEachSelectedGuideAndDeletesTheOthers() = runTest {
    val document = configuredDocument(previousIds = listOf("old", "first"))
    val first = guide("first", Coordinates(48.8, 2.3)).copy(isFavorite = true)
    val second = guide("second", null)
    val repository = repositoryFor(guides = listOf(first, second), document = document)

    repository.saveSelectedMonumentIds(listOf("first", "second", "gone"), shareGuides = true)

    val copied = slot<Map<String, Any>>()
    verify { batch.set(copy("first"), capture(copied)) }
    verify { batch.set(copy("second"), ShowcasedGuides.toFields(second)) }
    // A copy never carries the guide's location, favourite flag or sharing state.
    assertEquals(ShowcasedGuides.toFields(first), copied.captured)
    assertFalse("location" in copied.captured)
    // Nor its photo, which would store it twice: friends see the showcase thumbnail.
    assertFalse("photo" in copied.captured)
    assertFalse("isFavorite" in copied.captured)
    assertFalse("shareAudience" in copied.captured)
    // The guide left out of the selection and the deleted guide lose their copy.
    verify { batch.delete(copy("old")) }
    verify { batch.delete(copy("gone")) }
    verify(exactly = 0) { batch.delete(copy("first")) }
    verify { batch.commit() }
  }

  @Test
  fun saveTheServerNeverConfirmsIsReportedAsNotConfirmed() = runTest {
    val repository = repositoryFor(guides = listOf(guide("first", null)))
    // Offline, Firestore keeps the batch on the device and never completes its task.
    every { batch.commit() } returns TaskCompletionSource<Void>().task

    val result = runCatching {
      repository.saveSelectedMonumentIds(listOf("first"), shareGuides = false)
    }

    assertTrue(result.exceptionOrNull() is WriteNotConfirmedException)
    verify { batch.commit() }
  }

  @Test
  fun notSharingGuidesDeletesEveryCopy() = runTest {
    val document = configuredDocument(previousIds = listOf("first"))
    val repository =
        repositoryFor(
            guides = listOf(guide("first", null), guide("second", null)),
            document = document,
        )

    repository.saveSelectedMonumentIds(listOf("second"), shareGuides = false)

    verify { batch.delete(copy("first")) }
    verify { batch.delete(copy("second")) }
    verify(exactly = 0) { batch.set(any<DocumentReference>(), any<Map<String, Any>>()) }
  }

  @Test
  fun isSharingGuidesReadsTheShowcaseFlag() = runTest {
    assertTrue(repositoryFor(document = configuredDocument(shareGuides = true)).isSharingGuides())
    assertFalse(repositoryFor(document = configuredDocument(shareGuides = false)).isSharingGuides())
    assertFalse(repositoryFor(document = configuredDocument(shareGuides = null)).isSharingGuides())
  }

  @Test
  fun firestoreOperationsRequireAnAuthenticatedUser() = runTest {
    val auth = mockk<FirebaseAuth>()
    every { auth.currentUser } returns null
    val repository =
        repositoryFor(
            document = mockk(),
            auth = auth,
        )

    var readFailed = false
    try {
      repository.getSelectedMonumentIds()
    } catch (_: IllegalStateException) {
      readFailed = true
    }
    var writeFailed = false
    try {
      repository.saveSelectedMonumentIds(listOf("first"), shareGuides = false)
    } catch (_: IllegalStateException) {
      writeFailed = true
    }
    assertTrue(readFailed)
    assertTrue(writeFailed)
  }

  private class FakeSavedGuideRepository(private val guides: List<Guide>) : SavedGuideRepository {
    override suspend fun addGuide(guide: Guide): Guide = guide

    override suspend fun removeGuide(guideId: String) = Unit

    override suspend fun setFavorite(guideId: String, isFavorite: Boolean) = Unit

    override suspend fun setLocation(guideId: String, location: Coordinates?) = Unit

    override suspend fun getSavedGuides(): List<Guide> = guides

    override fun observeSavedGuides(): Flow<List<Guide>> = emptyFlow()

    override suspend fun getGuide(guideId: String): Guide? = guides.find { it.id == guideId }
  }

  private fun guide(id: String, location: Coordinates?): Guide =
      Guide(
          id = id,
          photoBytes = byteArrayOf(),
          monumentName = id,
          confidence = 1.0,
          history = "",
          facts = emptyList(),
          culture = "",
          location = location,
      )

  private fun validPhoto(): ByteArray {
    return javaClass.getResourceAsStream("/fixtures/eiffel_landscape_2000x1333.jpg")!!.readBytes()
  }

  private fun repositoryFor(
      guides: List<Guide> = emptyList(),
      resolver: LocationNameResolver = LocationNameResolver { null },
      document: DocumentReference = configuredDocument(),
      auth: FirebaseAuth = configuredAuth(),
  ): FirestoreShowcaseRepository {
    val firestore = mockk<FirebaseFirestore>()
    val collection = mockk<CollectionReference>()
    val profileDocument = mockk<DocumentReference>()
    val showcaseCollection = mockk<CollectionReference>()
    every { firestore.collection("publicProfiles") } returns collection
    every { collection.document("user-1") } returns profileDocument
    every { profileDocument.collection("showcase") } returns showcaseCollection
    every { showcaseCollection.document("selection") } returns document
    val guidesCollection = mockk<CollectionReference>()
    every { document.collection("guides") } returns guidesCollection
    every { guidesCollection.document(any()) } answers { copy(firstArg()) }
    every { firestore.batch() } returns batch
    every { batch.commit() } returns Tasks.forResult(null)
    return FirestoreShowcaseRepository(
        savedGuideRepository = FakeSavedGuideRepository(guides),
        locationNameResolver = resolver,
        firestore = firestore,
        auth = auth,
    )
  }

  /** The showcase selection, which currently selects [previousIds] and shares if [shareGuides]. */
  private fun configuredDocument(
      previousIds: List<String> = emptyList(),
      shareGuides: Boolean? = null,
  ): DocumentReference {
    val snapshot = mockk<DocumentSnapshot>()
    every { snapshot.get("showcase") } returns previousIds
    every { snapshot.getBoolean("shareGuides") } returns shareGuides
    return mockk { every { get() } returns Tasks.forResult(snapshot) }
  }

  private fun configuredAuth(): FirebaseAuth {
    val auth = mockk<FirebaseAuth>()
    val user = mockk<FirebaseUser>()
    every { auth.currentUser } returns user
    every { user.uid } returns "user-1"
    return auth
  }
}
