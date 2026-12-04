/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.model.profile

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationName
import com.github.roamswent.roam.model.location.LocationNameResolver
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreFriendProfileRepositoryTest {
  @Test
  fun showcaseEntryComparesPhotoBytesByContent() {
    val first = FriendShowcaseEntry("id", "Name", "", photoBytes = byteArrayOf(1, 2))
    val same = FriendShowcaseEntry("id", "Name", "", photoBytes = byteArrayOf(1, 2))
    val different = FriendShowcaseEntry("id", "Name", "", photoBytes = byteArrayOf(1, 3))

    assertEquals(first, same)
    assertEquals(first.hashCode(), same.hashCode())
    assertTrue(first != different)
  }

  @Test
  fun showcaseEntryEqualityIncludesEveryFieldAndNullablePhotos() {
    val entry =
        FriendShowcaseEntry(
            id = "id",
            title = "Name",
            location = "Paris",
            photoReference = "photo",
            photoBytes = byteArrayOf(1, 2),
            wishlistKey = "Q243",
            isWishlisted = true,
            isPrivate = true,
        )
    val equal = entry.copy(photoBytes = byteArrayOf(1, 2))
    val different =
        listOf(
            entry.copy(id = "other"),
            entry.copy(title = "Other"),
            entry.copy(location = "Other"),
            entry.copy(photoReference = null),
            entry.copy(photoReference = "other"),
            entry.copy(photoBytes = null),
            entry.copy(photoBytes = byteArrayOf(1, 3)),
            entry.copy(wishlistKey = "Q1"),
            entry.copy(isWishlisted = false),
            entry.copy(isPrivate = false),
        )

    assertEquals(entry, entry)
    assertNotEquals(entry, null)
    assertNotEquals(entry, "not a showcase entry")
    assertEquals(entry, equal)
    assertEquals(entry.hashCode(), equal.hashCode())
    different.forEach {
      assertNotEquals(entry, it)
      assertNotEquals(it, entry)
    }

    val withoutPhoto = entry.copy(photoReference = null, photoBytes = null)
    val sameWithoutPhoto = withoutPhoto.copy()
    assertEquals(withoutPhoto, sameWithoutPhoto)
    assertEquals(withoutPhoto.hashCode(), sameWithoutPhoto.hashCode())
  }

  @Test
  fun loadsProfileAndAccessibleShowcaseEntriesInStoredOrder() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val sharingRepository = mockk<MonumentSharingRepository>()
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    val guide =
        Guide(
            id = "guide-1",
            photoBytes = byteArrayOf(1),
            monumentName = "Tower",
            confidence = 1.0,
            history = "",
            facts = emptyList(),
            culture = "",
            location = Coordinates(46.2, 6.1),
        )
    coEvery { profileRepository.getProfile("friend-1") } returns
        PublicProfile("friend-1", "Alice", verifiedMonumentCount = 7)
    coEvery { sharingRepository.getSharedGuideFrom("friend-1", "guide-1") } returns guide
    coEvery { sharingRepository.getSharedGuideFrom("friend-1", "guide-2") } returns null
    coEvery { sharingRepository.getSharedGuideFrom("friend-1", "guide-3") } returns
        guide.copy(id = "guide-3")
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf("guide-1", "guide-2", "guide-3", "ignored")
    every { snapshot.get("showcaseMetadata") } returns null

    val repository =
        repository(
            profileRepository = profileRepository,
            sharingRepository = sharingRepository,
            document = document,
            resolver = LocationNameResolver { LocationName("Geneva", "Switzerland") },
        )

    val result = checkNotNull(repository.getFriendProfile("friend-1"))
    assertEquals(PublicProfile("friend-1", "Alice", verifiedMonumentCount = 7), result.profile)
    assertEquals(
        listOf(
                FriendShowcaseEntry(
                    "guide-1",
                    "Tower",
                    "Geneva, Switzerland",
                    wishlistKey = WishlistMonumentKey.forSharedGuide("friend-1", guide),
                ),
                FriendShowcaseEntry(
                    "guide-3",
                    "Tower",
                    "Geneva, Switzerland",
                    wishlistKey =
                        WishlistMonumentKey.forSharedGuide("friend-1", guide.copy(id = "guide-3")),
                ),
            )
            .map { it.copy(photoBytes = null) },
        result.showcase.map { it.copy(photoBytes = null) },
    )
    result.showcase.forEach { entry ->
      assertTrue(entry.photoBytes?.contentEquals(byteArrayOf(1)) == true)
    }
    verify(exactly = 1) { document.get() }
  }

  @Test
  fun accessibleEntriesUseEmptyLocationWhenCoordinatesOrResolvedPlaceAreMissing() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val sharingRepository = mockk<MonumentSharingRepository>()
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    val noCoordinates =
        Guide(
            id = "guide-no-coordinates",
            photoBytes = byteArrayOf(),
            monumentName = "No coordinates",
            confidence = 1.0,
            history = "",
            facts = emptyList(),
            culture = "",
        )
    val unresolved =
        Guide(
            id = "guide-unresolved",
            photoBytes = byteArrayOf(),
            monumentName = "Unresolved",
            confidence = 1.0,
            history = "",
            facts = emptyList(),
            culture = "",
            location = Coordinates(46.2, 6.1),
        )
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    coEvery { sharingRepository.getSharedGuideFrom("friend-1", noCoordinates.id) } returns
        noCoordinates
    coEvery { sharingRepository.getSharedGuideFrom("friend-1", unresolved.id) } returns unresolved
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf(noCoordinates.id, unresolved.id)
    every { snapshot.get("showcaseMetadata") } returns null

    val result =
        checkNotNull(
            repository(
                    profileRepository = profileRepository,
                    sharingRepository = sharingRepository,
                    document = document,
                    resolver = LocationNameResolver { null },
                )
                .getFriendProfile("friend-1")
        )

    assertEquals(listOf("", ""), result.showcase.map { it.location })
  }

  @Test
  fun resolvedLocationOmitsBlankComponents() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val sharingRepository = mockk<MonumentSharingRepository>()
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    val guide =
        Guide(
            id = "guide-1",
            photoBytes = byteArrayOf(),
            monumentName = "Tower",
            confidence = 1.0,
            history = "",
            facts = emptyList(),
            culture = "",
            location = Coordinates(46.2, 6.1),
        )
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    coEvery { sharingRepository.getSharedGuideFrom("friend-1", guide.id) } returns guide
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf(guide.id)
    every { snapshot.get("showcaseMetadata") } returns null

    val result =
        checkNotNull(
            repository(
                    profileRepository = profileRepository,
                    sharingRepository = sharingRepository,
                    document = document,
                    resolver = LocationNameResolver { LocationName("", "Switzerland") },
                )
                .getFriendProfile("friend-1")
        )

    assertEquals("Switzerland", result.showcase.single().location)
  }

  @Test
  fun missingProfileReturnsNullWithoutReadingShowcase() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val document = mockk<DocumentReference>()
    coEvery { profileRepository.getProfile("friend-1") } returns null

    assertNull(
        repository(profileRepository = profileRepository, document = document)
            .getFriendProfile("friend-1")
    )
    verify(exactly = 0) { document.get() }
  }

  @Test
  fun keepsInaccessibleShowcaseEntriesUsingPublishedMetadata() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val sharingRepository = mockk<MonumentSharingRepository>()
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    val photo = byteArrayOf(4, 5)
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    coEvery { sharingRepository.getSharedGuideFrom("friend-1", "private-guide") } returns null
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf("private-guide")
    every { snapshot.get("showcaseMetadata") } returns
        listOf(
            mapOf(
                "id" to "private-guide",
                "title" to "Statue of Liberty",
                "location" to "New York, United States",
                "photo" to Blob.fromBytes(photo),
            )
        )

    val result =
        checkNotNull(
            repository(
                    profileRepository = profileRepository,
                    sharingRepository = sharingRepository,
                    document = document,
                )
                .getFriendProfile("friend-1")
        )

    assertEquals(1, result.showcase.size)
    assertEquals("Statue of Liberty", result.showcase.single().title)
    assertEquals("New York, United States", result.showcase.single().location)
    assertTrue(result.showcase.single().isPrivate)
    assertEquals("ref_friend-1~private-guide", result.showcase.single().wishlistKey)
    assertTrue(result.showcase.single().photoBytes?.contentEquals(photo) == true)
  }

  @Test
  fun sharedAndPrivateGuideUseTheSameWikidataWishlistKey() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val sharingRepository = mockk<MonumentSharingRepository>()
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    val guide =
        Guide(
            id = "guide-1",
            photoBytes = byteArrayOf(),
            monumentName = "Tower",
            confidence = 1.0,
            history = "",
            facts = emptyList(),
            culture = "",
            location = Coordinates(46.2, 6.1),
            wikidataId = "Q243",
        )
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    coEvery { sharingRepository.getSharedGuideFrom("friend-1", guide.id) } returnsMany
        listOf(guide, null)
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf(guide.id)
    every { snapshot.get("showcaseMetadata") } returns
        listOf(
            mapOf("id" to guide.id, "title" to "Tower", "location" to "", "wikidataId" to "Q243")
        )
    val repository =
        repository(
            profileRepository = profileRepository,
            sharingRepository = sharingRepository,
            document = document,
        )

    val shared = checkNotNull(repository.getFriendProfile("friend-1")).showcase.single()
    val private = checkNotNull(repository.getFriendProfile("friend-1")).showcase.single()

    assertEquals("Q243", shared.wishlistKey)
    assertEquals(shared.wishlistKey, private.wishlistKey)
    assertTrue(private.isPrivate)
  }

  @Test
  fun malformedShowcaseValuesAreIgnoredAndAuthenticationIsRequired() = runTest {
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    val sharingRepository = mockk<MonumentSharingRepository>()
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf(42, null, "guide-1")
    every { snapshot.get("showcaseMetadata") } returns null
    val profileRepository = mockk<PublicProfileRepository>()
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    coEvery { sharingRepository.getSharedGuideFrom("friend-1", "guide-1") } returns null

    val repository =
        repository(
            profileRepository = profileRepository,
            sharingRepository = sharingRepository,
            document = document,
        )
    assertTrue(repository.getFriendProfile("friend-1")?.showcase?.isEmpty() == true)

    val auth = mockk<FirebaseAuth>()
    every { auth.currentUser } returns null
    val unauthenticated =
        repository(profileRepository = profileRepository, document = document, auth = auth)
    var failed = false
    try {
      unauthenticated.getFriendProfile("friend-1")
    } catch (_: IllegalStateException) {
      failed = true
    }
    assertTrue(failed)
  }

  @Test
  fun malformedMetadataValuesAreIgnoredAndByteArrayPhotosAreAccepted() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val sharingRepository = mockk<MonumentSharingRepository>()
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    val photo = byteArrayOf(6, 7)
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    coEvery { sharingRepository.getSharedGuideFrom("friend-1", "private-guide") } returns null
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf("private-guide")
    every { snapshot.get("showcaseMetadata") } returns
        listOf(
            42,
            mapOf("title" to "Missing id", "location" to ""),
            mapOf("id" to "missing-title", "location" to ""),
            mapOf("id" to "missing-location", "title" to "Missing location"),
            mapOf(
                "id" to "private-guide",
                "title" to "Private guide",
                "location" to "Paris, France",
                "photoReference" to "photo-reference",
                "photo" to photo,
            ),
            mapOf(
                "id" to "unsupported-photo",
                "title" to "Unsupported photo",
                "location" to "",
                "photo" to 42,
            ),
        )

    val result =
        checkNotNull(
            repository(
                    profileRepository = profileRepository,
                    sharingRepository = sharingRepository,
                    document = document,
                )
                .getFriendProfile("friend-1")
        )

    assertEquals(1, result.showcase.size)
    assertEquals("Private guide", result.showcase.single().title)
    assertTrue(result.showcase.single().photoBytes?.contentEquals(photo) == true)
    assertEquals("photo-reference", result.showcase.single().photoReference)
  }

  @Test
  fun nonListShowcaseValuesAreTreatedAsEmpty() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns "not-a-list"
    every { snapshot.get("showcaseMetadata") } returns null

    val result =
        checkNotNull(
            repository(profileRepository = profileRepository, document = document)
                .getFriendProfile("friend-1")
        )

    assertTrue(result.showcase.isEmpty())
  }

  @Test
  fun permissionDeniedShowcaseReadReturnsProfileWithoutShowcase() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val document = mockk<DocumentReference>()
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    every { document.get() } returns
        Tasks.forException(
            FirebaseFirestoreException(
                "Denied",
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
            )
        )

    val result =
        checkNotNull(
            repository(profileRepository = profileRepository, document = document)
                .getFriendProfile("friend-1")
        )

    assertEquals(PublicProfile("friend-1", "Alice"), result.profile)
    assertTrue(result.showcase.isEmpty())
  }

  private fun repository(
      profileRepository: PublicProfileRepository = mockk(),
      sharingRepository: MonumentSharingRepository = mockk(relaxed = true),
      document: DocumentReference = mockk(),
      resolver: LocationNameResolver = LocationNameResolver { null },
      auth: FirebaseAuth = authenticatedAuth(),
  ): FirestoreFriendProfileRepository {
    val firestore = mockk<FirebaseFirestore>()
    val collection = mockk<CollectionReference>()
    val profileDocument = mockk<DocumentReference>()
    val showcaseCollection = mockk<CollectionReference>()
    every { firestore.collection("publicProfiles") } returns collection
    every { collection.document("friend-1") } returns profileDocument
    every { profileDocument.collection("showcase") } returns showcaseCollection
    every { showcaseCollection.document("selection") } returns document
    return FirestoreFriendProfileRepository(
        publicProfileRepository = profileRepository,
        monumentSharingRepository = sharingRepository,
        locationNameResolver = resolver,
        firestore = firestore,
        auth = auth,
    )
  }

  private fun authenticatedAuth(): FirebaseAuth {
    val auth = mockk<FirebaseAuth>()
    val user = mockk<FirebaseUser>()
    every { auth.currentUser } returns user
    return auth
  }
}
