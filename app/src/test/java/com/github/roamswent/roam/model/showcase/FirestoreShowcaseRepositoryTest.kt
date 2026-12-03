/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.model.showcase

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationName
import com.github.roamswent.roam.model.location.LocationNameResolver
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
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
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FirestoreShowcaseRepositoryTest {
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
    every { document.set(any<Map<String, Any>>(), any<SetOptions>()) } returns Tasks.forResult(null)
    val repository = repositoryFor(document = document)
    val payload = slot<Map<String, Any>>()

    repository.saveSelectedMonumentIds(listOf("first", "second"))

    verify {
      document.set(
          capture(payload),
          any<SetOptions>(),
      )
    }
    assertEquals(
        mapOf("showcase" to listOf("first", "second"), "showcaseMetadata" to emptyList<Any>()),
        payload.captured,
    )
  }

  @Test
  fun saveSelectedMonumentIdsPublishesMetadataForSelectedMonuments() = runTest {
    val document = configuredDocument()
    every { document.set(any<Map<String, Any>>(), any<SetOptions>()) } returns Tasks.forResult(null)
    val guide = guide("first", null).copy(photoBytes = validPhoto(), wikidataId = "Q243")
    val repository = repositoryFor(guides = listOf(guide), document = document)
    val payload = slot<Map<String, Any>>()

    repository.saveSelectedMonumentIds(listOf("first"))

    verify { document.set(capture(payload), any<SetOptions>()) }
    val metadata = (payload.captured["showcaseMetadata"] as List<*>).single() as Map<*, *>
    assertEquals(listOf("first"), payload.captured["showcase"])
    assertEquals("first", metadata["id"])
    assertEquals("first", metadata["title"])
    assertEquals("", metadata["location"])
    assertEquals("Q243", metadata["wikidataId"])
    val photo = (metadata["photo"] as Blob).toBytes()
    assertTrue(photo.size <= 200 * 1024)
    assertTrue(!photo.contentEquals(guide.photoBytes))
  }

  @Test
  fun oversizedWikidataIdIsNotPublishedInMetadata() = runTest {
    val document = configuredDocument()
    every { document.set(any<Map<String, Any>>(), any<SetOptions>()) } returns Tasks.forResult(null)
    val guide = guide("first", null).copy(wikidataId = "Q" + "1".repeat(261))
    val repository = repositoryFor(guides = listOf(guide), document = document)
    val payload = slot<Map<String, Any>>()

    repository.saveSelectedMonumentIds(listOf("first"))

    verify { document.set(capture(payload), any<SetOptions>()) }
    val metadata = (payload.captured["showcaseMetadata"] as List<*>).single() as Map<*, *>
    assertTrue("wikidataId" !in metadata)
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
      repository.saveSelectedMonumentIds(listOf("first"))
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
    return FirestoreShowcaseRepository(
        savedGuideRepository = FakeSavedGuideRepository(guides),
        locationNameResolver = resolver,
        firestore = firestore,
        auth = auth,
    )
  }

  private fun configuredDocument(): DocumentReference = mockk()

  private fun configuredAuth(): FirebaseAuth {
    val auth = mockk<FirebaseAuth>()
    val user = mockk<FirebaseUser>()
    every { auth.currentUser } returns user
    every { user.uid } returns "user-1"
    return auth
  }
}
