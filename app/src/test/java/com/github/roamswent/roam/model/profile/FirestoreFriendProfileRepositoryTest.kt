/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.profile

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.showcase.ShowcasedGuides
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.HttpsCallableReference
import com.google.firebase.functions.HttpsCallableResult
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreFriendProfileRepositoryTest {
  @Test
  fun loadsAcceptedFriendCountForViewedUid() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    val functions = friendCountFunctions(count = 5)
    val snapshot = mockk<DocumentSnapshot>()
    every { snapshot.get("showcase") } returns emptyList<String>()
    every { snapshot.get("showcaseMetadata") } returns emptyList<Map<String, Any>>()
    every { snapshot.getBoolean("shareGuides") } returns false
    val document = mockk<DocumentReference>()
    every { document.get() } returns Tasks.forResult(snapshot)

    val result =
        checkNotNull(
            repository(
                    profileRepository = profileRepository,
                    document = document,
                    functions = functions,
                )
                .getFriendProfile("friend-1")
        )

    assertEquals(5, result.acceptedFriendCount)
  }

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
    val dated = entry.copy(discoveryDate = 1L)
    val sameDated = entry.copy(discoveryDate = 1L)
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
            entry.copy(discoveryDate = 1L),
        )

    assertEquals(entry, entry)
    assertNotEquals(entry, null)
    assertNotEquals(entry, "not a showcase entry")
    assertEquals(entry, equal)
    assertEquals(entry.hashCode(), equal.hashCode())
    assertEquals(dated, sameDated)
    assertEquals(dated.hashCode(), sameDated.hashCode())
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
  fun friendCountCancellationIsPropagated() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")

    val functions = friendCountFunctions()
    val callable = functions.getHttpsCallable("getAcceptedFriendCount")
    val exception = CancellationException("Cancelled")

    every { callable.call(any()) } throws exception

    val result = runCatching {
      repository(
              profileRepository = profileRepository,
              functions = functions,
          )
          .getFriendProfile("friend-1")
    }

    assertTrue(result.exceptionOrNull() is CancellationException)
    assertEquals(exception.message, result.exceptionOrNull()?.message)
  }

  @Test
  fun friendCountFailureIsPropagated() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")

    val functions = friendCountFunctions()
    val callable = functions.getHttpsCallable("getAcceptedFriendCount")
    val exception = IllegalStateException("Cloud Function failed")

    every { callable.call(any()) } returns Tasks.forException(exception)

    val result = runCatching {
      repository(
              profileRepository = profileRepository,
              functions = functions,
          )
          .getFriendProfile("friend-1")
    }

    assertTrue(result.exceptionOrNull() is IllegalStateException)
    assertEquals(exception.message, result.exceptionOrNull()?.message)
  }

  @Test
  fun friendCountUnavailableFailureIsPropagated() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")

    val functions = friendCountFunctions()
    val callable = functions.getHttpsCallable("getAcceptedFriendCount")
    val unavailable =
        mockk<FirebaseFunctionsException>(relaxed = true) {
          every { code } returns FirebaseFunctionsException.Code.UNAVAILABLE
          every { message } returns FirebaseFunctionsException.Code.UNAVAILABLE.name
        }
    every { callable.call(any()) } returns Tasks.forException(unavailable)

    val result = runCatching {
      repository(
              profileRepository = profileRepository,
              functions = functions,
          )
          .getFriendProfile("friend-1")
    }

    val propagated = result.exceptionOrNull() as? FirebaseFunctionsException
    assertEquals(FirebaseFunctionsException.Code.UNAVAILABLE, propagated?.code)
  }

  @Test
  fun friendCountPermissionDeniedReturnsZeroAndStillLoadsProfile() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns emptyList<String>()
    every { snapshot.get("showcaseMetadata") } returns emptyList<Map<String, Any>>()
    every { snapshot.getBoolean("shareGuides") } returns false

    val functions = friendCountFunctions()
    val callable = functions.getHttpsCallable("getAcceptedFriendCount")
    val denied = mockk<FirebaseFunctionsException>()
    every { denied.code } returns FirebaseFunctionsException.Code.PERMISSION_DENIED
    every { callable.call(any()) } returns Tasks.forException(denied)

    val result =
        checkNotNull(
            repository(
                    profileRepository = profileRepository,
                    document = document,
                    functions = functions,
                )
                .getFriendProfile("friend-1")
        )

    assertEquals(PublicProfile("friend-1", "Alice"), result.profile)
    assertEquals(0, result.acceptedFriendCount)
  }

  @Test
  fun invalidFriendCountResponsesAreRejected() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")

    val functions = friendCountFunctions()
    val callable = functions.getHttpsCallable("getAcceptedFriendCount")

    val resultConstructor =
        HttpsCallableResult::class.java.getDeclaredConstructor(Any::class.java).apply {
          isAccessible = true
        }

    val invalidResponses =
        listOf(
            null,
            "not-a-map",
            emptyMap<String, Any>(),
            mapOf("count" to "invalid"),
            mapOf("count" to -1L),
            mapOf("count" to (Int.MAX_VALUE.toLong() + 1)),
        )

    invalidResponses.forEach { response ->
      val callableResult = resultConstructor.newInstance(response)

      every { callable.call(any()) } returns Tasks.forResult(callableResult)

      val result = runCatching {
        repository(
                profileRepository = profileRepository,
                functions = functions,
            )
            .getFriendProfile("friend-1")
      }

      assertTrue(result.exceptionOrNull() is IllegalStateException)
      assertEquals(
          "Unexpected getAcceptedFriendCount response.",
          result.exceptionOrNull()?.message,
      )
    }
  }

  @Test
  fun loadsProfileAndShowcasedGuideCopiesInStoredOrder() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    val guide = guide("guide-1").copy(discoveryDate = 1_791_806_400_000)
    val undatedGuide = guide.copy(id = "guide-2", discoveryDate = null)
    val legacyUndatedGuide = guide.copy(id = "guide-3", discoveryDate = null)
    coEvery { profileRepository.getProfile("friend-1") } returns
        PublicProfile("friend-1", "Alice", verifiedMonumentCount = 7)
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf("guide-1", "guide-2", "guide-3", "ignored")
    every { snapshot.getBoolean("shareGuides") } returns true
    every { snapshot.get("showcaseMetadata") } returns
        listOf(
            mapOf(
                "id" to "guide-1",
                "title" to "Tower",
                "location" to "Geneva, Switzerland",
                "discoveryDate" to 1_791_806_400_000,
                "photoReference" to "photo-reference",
                "photo" to Blob.fromBytes(THUMBNAIL),
            ),
            mapOf(
                "id" to "guide-2",
                "title" to "Undated in copy",
                "location" to "Paris, France",
                "discoveryDate" to 1_700_000_000_000,
            ),
        )

    val repository =
        repository(
            profileRepository = profileRepository,
            document = document,
            copies = listOf(guide, undatedGuide, legacyUndatedGuide),
        )

    val result = checkNotNull(repository.getFriendProfile("friend-1"))
    assertEquals(PublicProfile("friend-1", "Alice", verifiedMonumentCount = 7), result.profile)
    assertEquals(
        listOf(
            // The copy has no photo: the entry keeps the showcase thumbnail.
            FriendShowcaseEntry(
                "guide-1",
                "Tower",
                "Geneva, Switzerland",
                discoveryDate = 1_791_806_400_000,
                photoReference = "photo-reference",
                photoBytes = THUMBNAIL,
                wishlistKey = WishlistMonumentKey.forSharedGuide("friend-1", guide),
            ),
            // The copy has no coordinates, and the city comes only from the metadata.
            FriendShowcaseEntry(
                "guide-2",
                "Tower",
                "Paris, France",
                discoveryDate = 1_700_000_000_000,
                wishlistKey = WishlistMonumentKey.forSharedGuide("friend-1", undatedGuide),
            ),
            FriendShowcaseEntry(
                "guide-3",
                "Tower",
                "",
                wishlistKey = WishlistMonumentKey.forSharedGuide("friend-1", legacyUndatedGuide),
            ),
        ),
        result.showcase,
    )
    verify(exactly = 1) { document.get() }
  }

  @Test
  @OptIn(ExperimentalCoroutinesApi::class)
  fun readsEveryShowcasedGuideAtOnceAndKeepsTheirOrder() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    val ids = listOf("guide-1", "guide-2", "guide-3")
    val snapshot = mockk<DocumentSnapshot>()
    every { snapshot.get("showcase") } returns ids
    every { snapshot.getBoolean("shareGuides") } returns true
    every { snapshot.get("showcaseMetadata") } returns emptyList<Map<String, Any>>()
    val reads = linkedMapOf<DocumentSnapshot, TaskCompletionSource<DocumentSnapshot>>()
    val repository =
        repository(
            profileRepository = profileRepository,
            document = mockk { every { get() } returns Tasks.forResult(snapshot) },
            copies = ids.map(::guide),
            readCopy = { copy ->
              TaskCompletionSource<DocumentSnapshot>().also { reads[copy] = it }.task
            },
        )

    val result = async { repository.getFriendProfile("friend-1") }
    runCurrent()
    assertEquals(ids, reads.keys.map { it.id })

    // The answers arrive in the reverse order.
    reads.entries.reversed().forEach { (copy, read) -> read.setResult(copy) }
    assertEquals(ids, checkNotNull(result.await()).showcase.map { it.id })
  }

  @Test
  fun showcaseThatDoesNotShareItsGuidesShowsOnlyPrivateEntries() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf("guide-1")
    every { snapshot.getBoolean("shareGuides") } returns null
    every { snapshot.get("showcaseMetadata") } returns
        listOf(
            mapOf(
                "id" to "guide-1",
                "title" to "Tower",
                "location" to "Geneva",
                "discoveryDate" to 1_791_806_400_000,
            )
        )

    val result =
        checkNotNull(
            repository(
                    profileRepository = profileRepository,
                    document = document,
                    copies = listOf(guide("guide-1")),
                )
                .getFriendProfile("friend-1")
        )

    assertTrue(result.showcase.single().isPrivate)
    assertEquals(1_791_806_400_000, result.showcase.single().discoveryDate)
    // A leftover copy is never read while the showcase does not share its guides.
    verify(exactly = 0) { document.collection("guides") }
  }

  @Test
  fun getShowcasedGuideReadsTheCopyWithTheShowcaseThumbnail() = runTest {
    val guide = guide("guide-1").copy(wikidataId = "Q243", overview = "Overview")
    val other = guide("guide-2")
    val repository =
        repository(
            document =
                selectionWithMetadata(
                    mapOf(
                        "id" to "guide-1",
                        "title" to "Tower",
                        "location" to "",
                        "photo" to Blob.fromBytes(THUMBNAIL),
                    )
                ),
            copies = listOf(guide, other),
        )

    val copy = checkNotNull(repository.getShowcasedGuide("friend-1", "guide-1"))
    // A guide whose entry has no thumbnail has no photo.
    val withoutThumbnail = checkNotNull(repository.getShowcasedGuide("friend-1", "guide-2"))

    assertEquals(guide.copy(location = null, photoBytes = THUMBNAIL), copy)
    assertTrue(copy.photoBytes.contentEquals(THUMBNAIL))
    assertTrue(withoutThumbnail.photoBytes.isEmpty())
    assertNull(repository.getShowcasedGuide("friend-1", "missing"))
  }

  @Test
  fun refusedCopyIsShownAsAPrivateEntry() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf("guide-1")
    every { snapshot.getBoolean("shareGuides") } returns true
    every { snapshot.get("showcaseMetadata") } returns
        listOf(mapOf("id" to "guide-1", "title" to "Tower", "location" to "Geneva"))
    val repository =
        repository(
            profileRepository = profileRepository,
            document = document,
            copyFailure = FirebaseFirestoreException.Code.PERMISSION_DENIED,
        )

    // The owner stopped sharing between the showcase read and the copy read.
    assertTrue(checkNotNull(repository.getFriendProfile("friend-1")).showcase.single().isPrivate)
    assertNull(repository.getShowcasedGuide("friend-1", "guide-1"))
  }

  @Test
  fun otherCopyReadFailuresAreReported() = runTest {
    val repository =
        repository(
            document = selectionWithMetadata(),
            copyFailure = FirebaseFirestoreException.Code.UNAVAILABLE,
        )
    var failed = false
    try {
      repository.getShowcasedGuide("friend-1", "guide-1")
    } catch (_: FirebaseFirestoreException) {
      failed = true
    }
    assertTrue(failed)
  }

  @Test
  fun getShowcasedGuideRequiresAnAuthenticatedUser() = runTest {
    val auth = mockk<FirebaseAuth>()
    every { auth.currentUser } returns null
    var failed = false
    try {
      repository(auth = auth).getShowcasedGuide("friend-1", "guide-1")
    } catch (_: IllegalStateException) {
      failed = true
    }
    assertTrue(failed)
  }

  @Test
  fun missingProfileReturnsNull() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    coEvery { profileRepository.getProfile("friend-1") } returns null

    assertNull(repository(profileRepository = profileRepository).getProfile("friend-1"))
  }

  @Test
  fun everyReadRequiresAFriendUid() = runTest {
    val repository = repository()
    val reads =
        listOf<suspend () -> Any?>(
            { repository.getProfile(" ") },
            { repository.getShowcase(" ") },
            { repository.getAcceptedFriendCount(" ") },
        )

    reads.forEach { read ->
      assertTrue(runCatching { read() }.exceptionOrNull() is IllegalArgumentException)
    }
  }

  @Test
  fun keepsInaccessibleShowcaseEntriesUsingPublishedMetadata() = runTest {
    val profileRepository = mockk<PublicProfileRepository>()
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    val photo = byteArrayOf(4, 5)
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf("private-guide")
    every { snapshot.getBoolean("shareGuides") } returns true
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
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf(guide.id)
    every { snapshot.getBoolean("shareGuides") } returns true
    every { snapshot.get("showcaseMetadata") } returns
        listOf(
            mapOf("id" to guide.id, "title" to "Tower", "location" to "", "wikidataId" to "Q243")
        )

    val shared =
        checkNotNull(
                repository(
                        profileRepository = profileRepository,
                        document = document,
                        copies = listOf(guide),
                    )
                    .getFriendProfile("friend-1")
            )
            .showcase
            .single()
    val private =
        checkNotNull(
                repository(profileRepository = profileRepository, document = document)
                    .getFriendProfile("friend-1")
            )
            .showcase
            .single()

    assertEquals("Q243", shared.wishlistKey)
    assertEquals(shared.wishlistKey, private.wishlistKey)
    assertTrue(private.isPrivate)
  }

  @Test
  fun malformedShowcaseValuesAreIgnoredAndAuthenticationIsRequired() = runTest {
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf(42, null, "guide-1")
    every { snapshot.getBoolean("shareGuides") } returns true
    every { snapshot.get("showcaseMetadata") } returns null
    val profileRepository = mockk<PublicProfileRepository>()
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")

    val repository =
        repository(
            profileRepository = profileRepository,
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
    val document = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    val photo = byteArrayOf(6, 7)
    coEvery { profileRepository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    every { document.get() } returns Tasks.forResult(snapshot)
    every { snapshot.get("showcase") } returns listOf("private-guide")
    every { snapshot.getBoolean("shareGuides") } returns true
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
    every { snapshot.getBoolean("shareGuides") } returns true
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
    val functions = friendCountFunctions(count = 5)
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
            repository(
                    profileRepository = profileRepository,
                    document = document,
                    functions = functions,
                )
                .getFriendProfile("friend-1")
        )

    assertEquals(PublicProfile("friend-1", "Alice"), result.profile)
    assertEquals(5, result.acceptedFriendCount)
    assertTrue(result.showcase.isEmpty())
  }

  @Test
  fun keepsWhatWasLoadedForTheUserWhoLoadedItOnly() = runTest {
    val profile = PublicProfile("friend-1", "Alice")
    val profileRepository = mockk<PublicProfileRepository>()
    coEvery { profileRepository.getProfile("friend-1") } returns profile
    val user = mockk<FirebaseUser>()
    val auth = mockk<FirebaseAuth>()
    every { auth.currentUser } returns user
    every { user.uid } returns "viewer-1"
    val repository =
        repository(
            profileRepository = profileRepository,
            auth = auth,
            functions = friendCountFunctions(count = 5),
        )
    assertEquals(CachedFriendProfile(), repository.getCachedProfile("friend-1"))

    repository.getFriendProfile("friend-1")

    assertEquals(
        CachedFriendProfile(profile, showcase = emptyList(), acceptedFriendCount = 5),
        repository.getCachedProfile("friend-1"),
    )
    assertEquals(CachedFriendProfile(), repository.getCachedProfile("friend-2"))

    every { user.uid } returns "viewer-2"
    assertEquals(CachedFriendProfile(), repository.getCachedProfile("friend-1"))

    every { auth.currentUser } returns null
    assertEquals(CachedFriendProfile(), repository.getCachedProfile("friend-1"))
  }

  @Test
  fun losingAccessToTheShowcaseClearsTheOneKept() = runTest {
    val snapshot = mockk<DocumentSnapshot>()
    every { snapshot.get("showcase") } returns listOf("guide-1")
    every { snapshot.getBoolean("shareGuides") } returns false
    every { snapshot.get("showcaseMetadata") } returns
        listOf(mapOf("id" to "guide-1", "title" to "Tower", "location" to "Geneva"))
    val document = mockk<DocumentReference>()
    every { document.get() } returns Tasks.forResult(snapshot)
    val repository = repository(document = document)
    repository.getShowcase("friend-1")
    assertEquals("Tower", repository.getCachedProfile("friend-1").showcase?.single()?.title)

    every { document.get() } returns
        Tasks.forException(
            FirebaseFirestoreException(
                "Denied",
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
            )
        )
    repository.getShowcase("friend-1")

    assertEquals(
        emptyList<FriendShowcaseEntry>(),
        repository.getCachedProfile("friend-1").showcase,
    )
  }

  private data class LoadedProfile(
      val profile: PublicProfile,
      val showcase: List<FriendShowcaseEntry>,
      val acceptedFriendCount: Int,
  )

  /** Loads every part of the profile, or null when there is no profile. */
  private suspend fun FirestoreFriendProfileRepository.getFriendProfile(uid: String) =
      getProfile(uid)?.let { LoadedProfile(it, getShowcase(uid), getAcceptedFriendCount(uid)) }

  private fun repository(
      profileRepository: PublicProfileRepository = mockk(),
      document: DocumentReference = emptySelectionDocument(),
      copies: List<Guide> = emptyList(),
      copyFailure: FirebaseFirestoreException.Code? = null,
      auth: FirebaseAuth = authenticatedAuth(),
      functions: FirebaseFunctions = friendCountFunctions(),
      readCopy: (DocumentSnapshot) -> Task<DocumentSnapshot> = { Tasks.forResult(it) },
  ): FirestoreFriendProfileRepository {
    val firestore = mockk<FirebaseFirestore>()
    val collection = mockk<CollectionReference>()
    val profileDocument = mockk<DocumentReference>()
    val showcaseCollection = mockk<CollectionReference>()
    val guidesCollection = mockk<CollectionReference>()
    every { firestore.collection("publicProfiles") } returns collection
    every { collection.document("friend-1") } returns profileDocument
    every { profileDocument.collection("showcase") } returns showcaseCollection
    every { showcaseCollection.document("selection") } returns document
    every { document.collection("guides") } returns guidesCollection
    every { guidesCollection.document(any()) } answers
        {
          val id = firstArg<String>()
          val copy = mockk<DocumentSnapshot>()
          every { copy.id } returns id
          every { copy.data } returns
              copies.find { it.id == id }?.let { ShowcasedGuides.toFields(it) }
          val result =
              copyFailure?.let { Tasks.forException(FirebaseFirestoreException("Refused", it)) }
                  ?: readCopy(copy)
          mockk<DocumentReference> { every { get() } returns result }
        }
    return FirestoreFriendProfileRepository(
        publicProfileRepository = profileRepository,
        firestore = firestore,
        auth = auth,
        functions = functions,
    )
  }

  private fun emptySelectionDocument(): DocumentReference {
    val snapshot = mockk<DocumentSnapshot>()
    every { snapshot.get("showcase") } returns emptyList<String>()
    every { snapshot.get("showcaseMetadata") } returns emptyList<Map<String, Any>>()
    every { snapshot.getBoolean("shareGuides") } returns false
    return mockk { every { get() } returns Tasks.forResult(snapshot) }
  }

  private fun friendCountFunctions(count: Long = 0): FirebaseFunctions {
    val functions = mockk<FirebaseFunctions>()
    val callable = mockk<HttpsCallableReference>()
    val resultConstructor =
        HttpsCallableResult::class.java.getDeclaredConstructor(Any::class.java).apply {
          isAccessible = true
        }
    val result = resultConstructor.newInstance(mapOf("count" to count))
    every { functions.getHttpsCallable("getAcceptedFriendCount") } returns callable
    every { callable.call(mapOf("friendUid" to "friend-1")) } returns Tasks.forResult(result)
    return functions
  }

  /** A showcase selection whose entries have the given [metadata]. */
  private fun selectionWithMetadata(vararg metadata: Map<String, Any>): DocumentReference {
    val snapshot = mockk<DocumentSnapshot>()
    every { snapshot.get("showcaseMetadata") } returns metadata.toList()
    return mockk { every { get() } returns Tasks.forResult(snapshot) }
  }

  private fun guide(id: String): Guide =
      Guide(
          id = id,
          photoBytes = byteArrayOf(1),
          monumentName = "Tower",
          confidence = 1.0,
          history = "",
          facts = emptyList(),
          culture = "",
          location = Coordinates(46.2, 6.1),
      )

  private fun authenticatedAuth(): FirebaseAuth {
    val auth = mockk<FirebaseAuth>()
    val user = mockk<FirebaseUser>()
    every { auth.currentUser } returns user
    every { user.uid } returns "viewer-1"
    return auth
  }

  private companion object {
    val THUMBNAIL = byteArrayOf(9, 8, 7)
  }
}
