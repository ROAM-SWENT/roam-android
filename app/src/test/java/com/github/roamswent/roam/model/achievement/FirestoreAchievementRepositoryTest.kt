// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Mistral Vibe <noreply@mistral.ai>

package com.github.roamswent.roam.model.achievement

import com.google.android.gms.tasks.Tasks
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GetTokenResult
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.EventListener
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.HttpsCallableReference
import com.google.firebase.functions.HttpsCallableResult
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FirestoreAchievementRepositoryTest {
  private val firestore = mockk<FirebaseFirestore>()
  private val auth = mockk<FirebaseAuth>()
  private val functions = mockk<FirebaseFunctions>()
  private val unlockCallable = mockk<HttpsCallableReference>()
  private val backfillCallable = mockk<HttpsCallableReference>()
  private val user = mockk<FirebaseUser>()
  private val users = mockk<CollectionReference>()
  private val userDocs = mutableMapOf<String, DocumentReference>()
  private val achievementCollections = mutableMapOf<String, CollectionReference>()
  private val authListeners = mutableListOf<FirebaseAuth.AuthStateListener>()

  private val repository = FirestoreAchievementRepository(firestore, auth, functions)

  @Before
  fun setUp() {
    authListeners.clear()
    every { auth.currentUser } returns user
    every { user.uid } returns CURRENT_UID
    every { auth.addAuthStateListener(capture(authListeners)) } just Runs
    every { auth.removeAuthStateListener(any()) } just Runs
    every { firestore.collection("users") } returns users
    every { functions.getHttpsCallable("unlockAchievement") } returns unlockCallable
    every { functions.getHttpsCallable("backfillResolvedCityKeys") } returns backfillCallable
  }

  @Test
  fun operations_rejectSignedOutAndInvalidCurrentUid() = runTest {
    val operations: List<Pair<String, suspend () -> Any?>> =
        listOf(
            "unlockAchievement" to { repository.unlockAchievement(VALID_ID) },
            "backfillResolvedCityKeys" to { repository.backfillResolvedCityKeys() },
            "getUnlockedAchievements" to { repository.getUnlockedAchievements() },
            "observeUnlockedAchievements" to { repository.observeUnlockedAchievements().first() },
            "getUnlockedAchievementsForUser" to
                {
                  repository.getUnlockedAchievementsForUser(OTHER_UID)
                },
        )

    every { auth.currentUser } returns null
    for ((name, op) in operations) {
      assertTrue(
          "$name should fail when signed out",
          captureFailure(op) is AchievementRepositoryException.UnauthenticatedUser,
      )
    }

    every { auth.currentUser } returns user
    for (badUid in listOf("", "bad/uid", "u".repeat(129))) {
      every { user.uid } returns badUid
      for ((name, op) in operations) {
        assertTrue(
            "$name should fail for invalid UID '$badUid'",
            captureFailure(op) is AchievementRepositoryException.UnauthenticatedUser,
        )
      }
    }
    verify(exactly = 0) { firestore.collection("users") }
    verify(exactly = 0) { functions.getHttpsCallable(any()) }
  }

  @Test
  fun getUnlockedAchievementsForUser_rejectsInvalidTargetUidBeforeTouchingFirestore() = runTest {
    for (badUid in listOf("", "bad/uid", "uid with space", "u".repeat(129))) {
      assertTrue(
          "Expected InvalidUid for '$badUid'",
          captureFailure { repository.getUnlockedAchievementsForUser(badUid) }
              is AchievementRepositoryException.InvalidUid,
      )
    }
    verify(exactly = 0) { firestore.collection("users") }
    verify(exactly = 0) { functions.getHttpsCallable(any()) }
  }

  @Test
  fun unlockAchievement_rejectsInvalidIdsBeforeInvokingCloudFunction() = runTest {
    for (badId in listOf("", "   ", "unknown_id", "FIRST_DISCOVERY")) {
      val error = captureFailure { repository.unlockAchievement(badId) }
      assertTrue(
          "Expected UnknownAchievementId for '$badId'",
          error is AchievementRepositoryException.UnknownAchievementId,
      )
      assertEquals(
          badId,
          (error as AchievementRepositoryException.UnknownAchievementId).achievementId,
      )
    }
    verify(exactly = 0) { functions.getHttpsCallable(any()) }
  }

  @Test
  fun unlockAchievement_delegatesToCloudFunctionForUnlockedAndAlreadyUnlockedResponses() = runTest {
    val payloadSlot = slot<Any>()
    every { unlockCallable.call(capture(payloadSlot)) } returns
        Tasks.forResult(callableResult(mapOf("status" to "UNLOCKED")))

    assertEquals(UnlockAchievementResult.UNLOCKED, repository.unlockAchievement(VALID_ID))
    verify(exactly = 1) { functions.getHttpsCallable("unlockAchievement") }
    assertEquals(unlockPayload(), payloadSlot.captured)

    every { unlockCallable.call(unlockPayload()) } returns
        Tasks.forResult(callableResult(mapOf("status" to "ALREADY_UNLOCKED")))

    assertEquals(UnlockAchievementResult.ALREADY_UNLOCKED, repository.unlockAchievement(VALID_ID))
    verify(exactly = 2) { functions.getHttpsCallable("unlockAchievement") }
  }

  @Test
  fun warmUp_sendsOnlyAWarmUpRequestToTheUnlockFunction() = runTest {
    val payloadSlot = slot<Any>()
    every { unlockCallable.call(capture(payloadSlot)) } returns
        Tasks.forResult(callableResult(mapOf("status" to "WARM")))

    repository.warmUp()

    assertEquals(mapOf("warmUp" to true), payloadSlot.captured)
  }

  @Test
  fun warmUp_rejectsSignedOutUserAndWrapsCallFailures() = runTest {
    every { auth.currentUser } returns null
    assertTrue(
        captureFailure { repository.warmUp() } is AchievementRepositoryException.UnauthenticatedUser
    )
    verify(exactly = 0) { functions.getHttpsCallable(any()) }

    every { auth.currentUser } returns user
    every { unlockCallable.call(any()) } returns
        Tasks.forException(functionsException(FirebaseFunctionsException.Code.UNAVAILABLE))
    assertTrue(
        captureFailure { repository.warmUp() } is AchievementRepositoryException.FirestoreFailure
    )
  }

  @Test
  fun backfillResolvedCityKeys_parsesResolvedCountAndClampsNegativeMissingOrMalformedPayloads() =
      runTest {
        val payloadSlot = slot<Any>()
        every { backfillCallable.call(capture(payloadSlot)) } returns
            Tasks.forResult(callableResult(mapOf("resolvedCount" to 3)))

        assertEquals(3, repository.backfillResolvedCityKeys())
        verify(exactly = 1) { functions.getHttpsCallable("backfillResolvedCityKeys") }
        assertEquals(mapOf("expectedUid" to CURRENT_UID), payloadSlot.captured)

        every { backfillCallable.call(mapOf("expectedUid" to CURRENT_UID)) } returns
            Tasks.forResult(callableResult(mapOf("resolvedCount" to 2L)))
        assertEquals(2, repository.backfillResolvedCityKeys())

        val zeroPayloads: List<Any?> =
            listOf(
                mapOf("resolvedCount" to -5),
                emptyMap<String, Any>(),
                mapOf("resolvedCount" to "3"),
                "not-a-map",
                null,
            )
        for (payload in zeroPayloads) {
          every { backfillCallable.call(mapOf("expectedUid" to CURRENT_UID)) } returns
              Tasks.forResult(callableResult(payload))
          assertEquals("Expected 0 for payload=$payload", 0, repository.backfillResolvedCityKeys())
        }
      }

  @Test
  fun backfillResolvedCityKeys_retriesOnceOnUnauthenticatedAndWrapsNonRetryableFailures() =
      runTest {
        val expectedPayload = mapOf("expectedUid" to CURRENT_UID)
        every { user.getIdToken(true) } returns Tasks.forResult(mockk<GetTokenResult>())
        every { backfillCallable.call(expectedPayload) } returnsMany
            listOf(
                Tasks.forException(
                    functionsException(FirebaseFunctionsException.Code.UNAUTHENTICATED)
                ),
                Tasks.forResult(callableResult(mapOf("resolvedCount" to 2))),
            )

        assertEquals(2, repository.backfillResolvedCityKeys())
        verify(exactly = 1) { user.getIdToken(true) }
        verify(exactly = 2) { backfillCallable.call(expectedPayload) }

        val unavailable = functionsException(FirebaseFunctionsException.Code.UNAVAILABLE)
        every { backfillCallable.call(expectedPayload) } returns Tasks.forException(unavailable)
        val error = captureFailure { repository.backfillResolvedCityKeys() }
        assertTrue(error is AchievementRepositoryException.FirestoreFailure)
        assertSame(unavailable, error.cause)
        verify(exactly = 1) { user.getIdToken(true) }
      }

  @Test
  fun unlockAchievement_wrapsMissingUnexpectedOrNonMapResponsePayloadAsFirestoreFailure() =
      runTest {
        val malformedPayloads: List<Any?> =
            listOf(
                null,
                "not-a-map",
                emptyMap<String, Any>(),
                mapOf("status" to 42),
                mapOf("status" to "UNKNOWN_STATUS"),
            )

        for (payload in malformedPayloads) {
          every { unlockCallable.call(unlockPayload()) } returns
              Tasks.forResult(callableResult(payload))

          val error = captureFailure { repository.unlockAchievement(VALID_ID) }
          assertTrue(
              "Expected FirestoreFailure for payload=$payload",
              error is AchievementRepositoryException.FirestoreFailure,
          )
          assertTrue(error.cause is IllegalStateException)
        }
      }

  @Test
  fun unlockAchievement_retriesOnceWithForcedTokenRefreshOnUnauthenticatedFailure() = runTest {
    every { user.getIdToken(true) } returns Tasks.forResult(mockk<GetTokenResult>())
    every { unlockCallable.call(unlockPayload()) } returnsMany
        listOf(
            Tasks.forException(functionsException(FirebaseFunctionsException.Code.UNAUTHENTICATED)),
            Tasks.forResult(callableResult(mapOf("status" to "UNLOCKED"))),
        )

    assertEquals(UnlockAchievementResult.UNLOCKED, repository.unlockAchievement(VALID_ID))
    verify(exactly = 1) { user.getIdToken(true) }
    verify(exactly = 2) { unlockCallable.call(unlockPayload()) }

    every { unlockCallable.call(unlockPayload()) } returnsMany
        listOf(
            Tasks.forException(functionsException(FirebaseFunctionsException.Code.UNAUTHENTICATED)),
            Tasks.forResult(callableResult(mapOf("status" to "ALREADY_UNLOCKED"))),
        )

    assertEquals(UnlockAchievementResult.ALREADY_UNLOCKED, repository.unlockAchievement(VALID_ID))
    verify(exactly = 2) { user.getIdToken(true) }
    verify(exactly = 4) { unlockCallable.call(unlockPayload()) }
  }

  @Test
  fun unlockAchievement_doesNotRetryThirdTimeWhenRefreshedAttemptStillFailsUnauthenticated() =
      runTest {
        every { user.getIdToken(true) } returns Tasks.forResult(mockk<GetTokenResult>())
        every { unlockCallable.call(unlockPayload()) } returns
            Tasks.forException(functionsException(FirebaseFunctionsException.Code.UNAUTHENTICATED))

        assertTrue(
            captureFailure { repository.unlockAchievement(VALID_ID) }
                is AchievementRepositoryException.UnauthenticatedUser,
        )
        verify(exactly = 1) { user.getIdToken(true) }
        verify(exactly = 2) { unlockCallable.call(unlockPayload()) }
      }

  @Test
  fun unlockAchievement_tokenRefreshFailureRethrowsOriginalUnauthenticatedWithoutSecondCall() =
      runTest {
        every { user.getIdToken(true) } returns
            Tasks.forException(IllegalStateException("token refresh failed"))
        every { unlockCallable.call(unlockPayload()) } returns
            Tasks.forException(functionsException(FirebaseFunctionsException.Code.UNAUTHENTICATED))

        assertTrue(
            captureFailure { repository.unlockAchievement(VALID_ID) }
                is AchievementRepositoryException.UnauthenticatedUser,
        )
        verify(exactly = 1) { user.getIdToken(true) }
        verify(exactly = 1) { unlockCallable.call(unlockPayload()) }
      }

  @Test
  fun unlockAchievement_cancellationDuringTokenRefreshPropagatesUntouched() = runTest {
    every { user.getIdToken(true) } returns Tasks.forCanceled()
    every { unlockCallable.call(unlockPayload()) } returns
        Tasks.forException(functionsException(FirebaseFunctionsException.Code.UNAUTHENTICATED))

    assertTrue(
        captureFailure { repository.unlockAchievement(VALID_ID) } is CancellationException,
    )
    verify(exactly = 1) { user.getIdToken(true) }
    verify(exactly = 1) { unlockCallable.call(unlockPayload()) }
  }

  @Test
  fun unlockAchievement_doesNotRefreshTokenWhenUserSignedOutBeforeCatch() = runTest {
    every { auth.currentUser } returnsMany listOf(user, null)
    every { unlockCallable.call(unlockPayload()) } returns
        Tasks.forException(functionsException(FirebaseFunctionsException.Code.UNAUTHENTICATED))

    assertTrue(
        captureFailure { repository.unlockAchievement(VALID_ID) }
            is AchievementRepositoryException.UnauthenticatedUser,
    )
    verify(exactly = 0) { user.getIdToken(any()) }
    verify(exactly = 1) { unlockCallable.call(unlockPayload()) }
  }

  @Test
  fun unlockAchievement_doesNotRefreshTokenForNonUnauthenticatedCallableFailure() = runTest {
    val internal = functionsException(FirebaseFunctionsException.Code.INTERNAL)
    every { unlockCallable.call(unlockPayload()) } returns Tasks.forException(internal)

    val error = captureFailure { repository.unlockAchievement(VALID_ID) }
    assertTrue(error is AchievementRepositoryException.FirestoreFailure)
    assertSame(internal, error.cause)
    verify(exactly = 0) { user.getIdToken(any()) }
    verify(exactly = 1) { unlockCallable.call(unlockPayload()) }
  }

  @Test
  fun unlockAchievement_doesNotRefreshTokenWhenAccountSwitchesBeforeRefresh() = runTest {
    val otherUser = mockk<FirebaseUser>()
    every { otherUser.uid } returns OTHER_UID
    // User A reads the initiating UID, but user B is signed in when the failure lands.
    every { auth.currentUser } returnsMany listOf(user, otherUser)
    every { unlockCallable.call(unlockPayload()) } returns
        Tasks.forException(functionsException(FirebaseFunctionsException.Code.UNAUTHENTICATED))

    assertTrue(
        captureFailure { repository.unlockAchievement(VALID_ID) }
            is AchievementRepositoryException.UnauthenticatedUser,
    )
    verify(exactly = 0) { user.getIdToken(any()) }
    verify(exactly = 0) { otherUser.getIdToken(any()) }
    verify(exactly = 1) { unlockCallable.call(unlockPayload()) }
  }

  @Test
  fun unlockAchievement_doesNotRetryWhenAccountSwitchesDuringTokenRefresh() = runTest {
    val otherUser = mockk<FirebaseUser>()
    every { otherUser.uid } returns OTHER_UID
    every { user.getIdToken(true) } returns Tasks.forResult(mockk<GetTokenResult>())
    // User A refreshes the token, but user B is signed in when the retry would run.
    every { auth.currentUser } returnsMany listOf(user, user, otherUser)
    every { unlockCallable.call(unlockPayload()) } returns
        Tasks.forException(functionsException(FirebaseFunctionsException.Code.UNAUTHENTICATED))

    assertTrue(
        captureFailure { repository.unlockAchievement(VALID_ID) }
            is AchievementRepositoryException.UnauthenticatedUser,
    )
    verify(exactly = 1) { user.getIdToken(true) }
    verify(exactly = 0) { otherUser.getIdToken(any()) }
    verify(exactly = 1) { unlockCallable.call(unlockPayload()) }
  }

  @Test
  fun unlockAchievement_doesNotRetryWhenSignedOutDuringTokenRefresh() = runTest {
    every { user.getIdToken(true) } returns Tasks.forResult(mockk<GetTokenResult>())
    // User A refreshes the token, but nobody is signed in when the retry would run.
    every { auth.currentUser } returnsMany listOf(user, user, null)
    every { unlockCallable.call(unlockPayload()) } returns
        Tasks.forException(functionsException(FirebaseFunctionsException.Code.UNAUTHENTICATED))

    assertTrue(
        captureFailure { repository.unlockAchievement(VALID_ID) }
            is AchievementRepositoryException.UnauthenticatedUser,
    )
    verify(exactly = 1) { user.getIdToken(true) }
    verify(exactly = 1) { unlockCallable.call(unlockPayload()) }
  }

  @Test
  fun getUnlockedAchievements_returnsEmptySortsDeterministicallyAndSkipsMalformedDocs() = runTest {
    val collection = stubAchievementCollection(CURRENT_UID)
    every { collection.get() } returns Tasks.forResult(querySnapshot(emptyList()))
    assertEquals(emptyList<UnlockedAchievement>(), repository.getUnlockedAchievements())

    val docs =
        listOf(
            validDoc(AchievementCatalog.ID_SHARES_5, 300_000L),
            validDoc(AchievementCatalog.ID_MONUMENTS_5, 100_000L),
            validDoc(AchievementCatalog.ID_CITIES_3, 100_000L),
            validDoc(AchievementCatalog.ID_FIRST_DISCOVERY, 0L),
            malformedDocNullData(AchievementCatalog.ID_FIRST_FRIEND),
            malformedDocMissingId(AchievementCatalog.ID_FIRST_SHARE),
            malformedDocMismatchedId(
                AchievementCatalog.ID_FRIENDS_5,
                AchievementCatalog.ID_SHARES_5,
            ),
            validDoc("unknown_catalog_id", 200_000L),
            malformedDocNullTimestamp(AchievementCatalog.ID_MONUMENTS_10),
            malformedDocNegativeTimestamp(AchievementCatalog.ID_FIRST_FRIEND),
            malformedDocThrowingTimestamp(AchievementCatalog.ID_FIRST_SHARE),
        )
    every { collection.get() } returns Tasks.forResult(querySnapshot(docs))

    assertEquals(
        listOf(
            UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 0L),
            UnlockedAchievement(AchievementCatalog.ID_CITIES_3, 100_000L),
            UnlockedAchievement(AchievementCatalog.ID_MONUMENTS_5, 100_000L),
            UnlockedAchievement(AchievementCatalog.ID_SHARES_5, 300_000L),
        ),
        repository.getUnlockedAchievements(),
    )
  }

  @Test
  fun getUnlockedAchievementsForUser_readsForeignAndSelfWithSortingAndMalformedFiltering() =
      runTest {
        val foreignCol = stubAchievementCollection(OTHER_UID)
        every { foreignCol.get() } returns
            Tasks.forResult(
                querySnapshot(
                    listOf(
                        validDoc(AchievementCatalog.ID_MONUMENTS_10, 200_000L),
                        validDoc(AchievementCatalog.ID_FIRST_DISCOVERY, 200_000L),
                        malformedDocNullTimestamp(AchievementCatalog.ID_CITIES_3),
                    )
                )
            )

        assertEquals(
            listOf(
                UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 200_000L),
                UnlockedAchievement(AchievementCatalog.ID_MONUMENTS_10, 200_000L),
            ),
            repository.getUnlockedAchievementsForUser(OTHER_UID),
        )

        val selfCol = stubAchievementCollection(CURRENT_UID)
        every { selfCol.get() } returns Tasks.forResult(querySnapshot(emptyList()))
        assertEquals(
            emptyList<UnlockedAchievement>(),
            repository.getUnlockedAchievementsForUser(CURRENT_UID),
        )
      }

  @Test
  fun observeUnlockedAchievements_emitsSortedUpdatesClosesOnErrorAndRemovesListenerOnCancel() =
      runTest {
        val collection = stubAchievementCollection(CURRENT_UID)
        val listenerSlot = slot<EventListener<QuerySnapshot>>()
        val registration = mockk<ListenerRegistration>(relaxed = true)
        every {
          collection.addSnapshotListener(MetadataChanges.INCLUDE, capture(listenerSlot))
        } returns registration

        val emissions = mutableListOf<List<UnlockedAchievement>>()
        val job = launch { repository.observeUnlockedAchievements().take(3).toList(emissions) }
        advanceUntilIdle()

        listenerSlot.captured.onEvent(
            querySnapshot(
                listOf(
                    validDoc(AchievementCatalog.ID_MONUMENTS_5, 200_000L),
                    validDoc(AchievementCatalog.ID_FIRST_DISCOVERY, 100_000L),
                )
            ),
            null,
        )
        listenerSlot.captured.onEvent(
            querySnapshot(
                listOf(
                    validDoc(AchievementCatalog.ID_MONUMENTS_5, 200_000L),
                    validDoc(AchievementCatalog.ID_CITIES_3, 200_000L),
                    malformedDocThrowingTimestamp(AchievementCatalog.ID_FIRST_SHARE),
                )
            ),
            null,
        )
        listenerSlot.captured.onEvent(null, null)
        advanceUntilIdle()
        job.join()

        assertEquals(
            listOf(
                listOf(
                    UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 100_000L),
                    UnlockedAchievement(AchievementCatalog.ID_MONUMENTS_5, 200_000L),
                ),
                listOf(
                    UnlockedAchievement(AchievementCatalog.ID_CITIES_3, 200_000L),
                    UnlockedAchievement(AchievementCatalog.ID_MONUMENTS_5, 200_000L),
                ),
                emptyList(),
            ),
            emissions,
        )
        verify(exactly = 1) { collection.addSnapshotListener(MetadataChanges.INCLUDE, any()) }
        verify(exactly = 1) { registration.remove() }
        verify(exactly = 1) { auth.removeAuthStateListener(authListeners.first()) }

        val errorListenerSlot = slot<EventListener<QuerySnapshot>>()
        val errorRegistration = mockk<ListenerRegistration>(relaxed = true)
        every {
          collection.addSnapshotListener(MetadataChanges.INCLUDE, capture(errorListenerSlot))
        } returns errorRegistration

        var caught: Throwable? = null
        val errorJob = launch {
          try {
            repository.observeUnlockedAchievements().first()
          } catch (exception: Throwable) {
            caught = exception
          }
        }
        advanceUntilIdle()
        val fsError =
            FirebaseFirestoreException("Denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        errorListenerSlot.captured.onEvent(null, fsError)
        advanceUntilIdle()
        errorJob.join()

        assertTrue(caught is AchievementRepositoryException.FirestoreFailure)
        assertEquals("Denied", generateSequence(caught) { it.cause }.last().message)
        verify(exactly = 1) { errorRegistration.remove() }
        verify(exactly = 1) { auth.removeAuthStateListener(authListeners.last()) }
      }

  @Test
  fun observeUnlockedAchievements_switchesFirestoreListenerOnAccountSwitch() = runTest {
    val colA = stubAchievementCollection(CURRENT_UID)
    val listenerA = slot<EventListener<QuerySnapshot>>()
    val regA = mockk<ListenerRegistration>(relaxed = true)
    every { colA.addSnapshotListener(MetadataChanges.INCLUDE, capture(listenerA)) } returns regA

    val colB = stubAchievementCollection(OTHER_UID)
    val listenerB = slot<EventListener<QuerySnapshot>>()
    val regB = mockk<ListenerRegistration>(relaxed = true)
    every { colB.addSnapshotListener(MetadataChanges.INCLUDE, capture(listenerB)) } returns regB

    val emissions = mutableListOf<List<UnlockedAchievement>>()
    val job = launch { repository.observeUnlockedAchievements().take(2).toList(emissions) }
    advanceUntilIdle()

    listenerA.captured.onEvent(
        querySnapshot(listOf(validDoc(AchievementCatalog.ID_FIRST_DISCOVERY, 100_000L))),
        null,
    )
    advanceUntilIdle()

    every { user.uid } returns OTHER_UID
    notifyAuthChanged()
    advanceUntilIdle()

    verify(exactly = 1) { regA.remove() }

    listenerB.captured.onEvent(
        querySnapshot(listOf(validDoc(AchievementCatalog.ID_FRIENDS_5, 200_000L))),
        null,
    )
    advanceUntilIdle()
    job.join()

    assertEquals(
        listOf(
            listOf(UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 100_000L)),
            listOf(UnlockedAchievement(AchievementCatalog.ID_FRIENDS_5, 200_000L)),
        ),
        emissions,
    )
    verify(exactly = 1) { regB.remove() }
    verify(exactly = 1) { auth.removeAuthStateListener(authListeners.single()) }
  }

  @Test
  fun observeUnlockedAchievements_detachesListenerAndFailsWithUnauthenticatedUserOnSignOut() =
      runTest {
        val col = stubAchievementCollection(CURRENT_UID)
        val listener = slot<EventListener<QuerySnapshot>>()
        val reg = mockk<ListenerRegistration>(relaxed = true)
        every { col.addSnapshotListener(MetadataChanges.INCLUDE, capture(listener)) } returns reg

        val emissions = mutableListOf<List<UnlockedAchievement>>()
        var caught: Throwable? = null
        val job = launch {
          try {
            repository.observeUnlockedAchievements().collect { emissions += it }
          } catch (exception: Throwable) {
            caught = exception
          }
        }
        advanceUntilIdle()

        listener.captured.onEvent(
            querySnapshot(listOf(validDoc(AchievementCatalog.ID_FIRST_DISCOVERY, 100_000L))),
            null,
        )
        advanceUntilIdle()

        every { auth.currentUser } returns null
        notifyAuthChanged()
        advanceUntilIdle()
        job.join()

        assertEquals(
            listOf(listOf(UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 100_000L))),
            emissions,
        )
        assertTrue(caught is AchievementRepositoryException.UnauthenticatedUser)
        verify(exactly = 1) { reg.remove() }
        verify(exactly = 1) { auth.removeAuthStateListener(authListeners.single()) }
      }

  @Test
  fun observeUnlockedAchievements_ignoresRedundantAuthRefreshForSameUid() = runTest {
    val col = stubAchievementCollection(CURRENT_UID)
    val listener = slot<EventListener<QuerySnapshot>>()
    val reg = mockk<ListenerRegistration>(relaxed = true)
    every { col.addSnapshotListener(MetadataChanges.INCLUDE, capture(listener)) } returns reg

    val emissions = mutableListOf<List<UnlockedAchievement>>()
    val job = launch { repository.observeUnlockedAchievements().take(2).toList(emissions) }
    advanceUntilIdle()

    listener.captured.onEvent(
        querySnapshot(listOf(validDoc(AchievementCatalog.ID_FIRST_DISCOVERY, 100_000L))),
        null,
    )
    advanceUntilIdle()

    notifyAuthChanged()
    notifyAuthChanged()
    advanceUntilIdle()

    verify(exactly = 1) { col.addSnapshotListener(MetadataChanges.INCLUDE, any()) }
    verify(exactly = 0) { reg.remove() }

    listener.captured.onEvent(
        querySnapshot(listOf(validDoc(AchievementCatalog.ID_MONUMENTS_5, 200_000L))),
        null,
    )
    advanceUntilIdle()
    job.join()

    assertEquals(
        listOf(
            listOf(UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 100_000L)),
            listOf(UnlockedAchievement(AchievementCatalog.ID_MONUMENTS_5, 200_000L)),
        ),
        emissions,
    )
    verify(exactly = 1) { reg.remove() }
    verify(exactly = 1) { auth.removeAuthStateListener(authListeners.single()) }
  }

  private fun notifyAuthChanged() {
    authListeners.last().onAuthStateChanged(auth)
  }

  /** The payload every unlockAchievement call carries, binding any retry to the caller's UID. */
  private fun unlockPayload(achievementId: String = VALID_ID): Map<String, String> =
      mapOf("achievementId" to achievementId, "expectedUid" to CURRENT_UID)

  @Test
  fun errorMapping_distinguishesForeignPermissionDeniedOwnFailuresAndGenericExceptions() = runTest {
    val foreignCol = stubAchievementCollection(OTHER_UID)
    every { foreignCol.get() } returns
        Tasks.forException(fsException(FirebaseFirestoreException.Code.PERMISSION_DENIED))
    assertTrue(
        captureFailure { repository.getUnlockedAchievementsForUser(OTHER_UID) }
            is AchievementRepositoryException.PermissionDenied
    )

    val unavailable = fsException(FirebaseFirestoreException.Code.UNAVAILABLE)
    every { foreignCol.get() } returns Tasks.forException(unavailable)
    val foreignUnavailable = captureFailure { repository.getUnlockedAchievementsForUser(OTHER_UID) }
    assertTrue(foreignUnavailable is AchievementRepositoryException.FirestoreFailure)
    assertSame(unavailable, foreignUnavailable.cause)

    val selfCol = stubAchievementCollection(CURRENT_UID)
    for (code in
        listOf(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            FirebaseFirestoreException.Code.UNAVAILABLE,
        )) {
      val exception = fsException(code)
      every { selfCol.get() } returns Tasks.forException(exception)

      val ownReadError = captureFailure { repository.getUnlockedAchievements() }
      assertTrue(ownReadError is AchievementRepositoryException.FirestoreFailure)
      assertSame(exception, ownReadError.cause)

      val ownForUserError = captureFailure {
        repository.getUnlockedAchievementsForUser(CURRENT_UID)
      }
      assertTrue(ownForUserError is AchievementRepositoryException.FirestoreFailure)
      assertSame(exception, ownForUserError.cause)
    }

    every { unlockCallable.call(unlockPayload()) } returns
        Tasks.forException(functionsException(FirebaseFunctionsException.Code.UNAUTHENTICATED))
    assertTrue(
        captureFailure { repository.unlockAchievement(VALID_ID) }
            is AchievementRepositoryException.UnauthenticatedUser
    )

    every { unlockCallable.call(unlockPayload()) } returns
        Tasks.forException(functionsException(FirebaseFunctionsException.Code.INVALID_ARGUMENT))
    val invalidArgError = captureFailure { repository.unlockAchievement(VALID_ID) }
    assertTrue(invalidArgError is AchievementRepositoryException.UnknownAchievementId)
    assertEquals(
        VALID_ID,
        (invalidArgError as AchievementRepositoryException.UnknownAchievementId).achievementId,
    )

    val failedPrecondition = functionsException(FirebaseFunctionsException.Code.FAILED_PRECONDITION)
    every { unlockCallable.call(unlockPayload()) } returns Tasks.forException(failedPrecondition)
    val requirementsNotMetError = captureFailure { repository.unlockAchievement(VALID_ID) }
    assertTrue(requirementsNotMetError is AchievementRepositoryException.RequirementsNotMet)
    assertEquals(
        VALID_ID,
        (requirementsNotMetError as AchievementRepositoryException.RequirementsNotMet)
            .achievementId,
    )
    assertSame(failedPrecondition, requirementsNotMetError.cause)

    for (code in
        listOf(
            FirebaseFunctionsException.Code.INTERNAL,
            FirebaseFunctionsException.Code.UNAVAILABLE,
        )) {
      val functionsFailure = functionsException(code)
      every { unlockCallable.call(unlockPayload()) } returns Tasks.forException(functionsFailure)
      val unlockError = captureFailure { repository.unlockAchievement(VALID_ID) }
      assertTrue(unlockError is AchievementRepositoryException.FirestoreFailure)
      assertSame(functionsFailure, unlockError.cause)
    }

    val readFailedPrecondition =
        functionsException(FirebaseFunctionsException.Code.FAILED_PRECONDITION)
    every { selfCol.get() } returns Tasks.forException(readFailedPrecondition)
    val readFailedPreconditionError = captureFailure { repository.getUnlockedAchievements() }
    assertTrue(readFailedPreconditionError is AchievementRepositoryException.FirestoreFailure)
    assertSame(readFailedPrecondition, readFailedPreconditionError.cause)

    val readInvalidArg = functionsException(FirebaseFunctionsException.Code.INVALID_ARGUMENT)
    every { selfCol.get() } returns Tasks.forException(readInvalidArg)
    val readInvalidArgError = captureFailure { repository.getUnlockedAchievements() }
    assertTrue(readInvalidArgError is AchievementRepositoryException.FirestoreFailure)
    assertSame(readInvalidArg, readInvalidArgError.cause)

    val genericError = IllegalStateException("Unexpected failure")
    every { selfCol.get() } returns Tasks.forException(genericError)
    val wrappedGeneric = captureFailure { repository.getUnlockedAchievements() }
    assertTrue(wrappedGeneric is AchievementRepositoryException.FirestoreFailure)
    assertSame(genericError, wrappedGeneric.cause)

    val domainError = AchievementRepositoryException.InvalidUid()
    every { selfCol.get() } returns Tasks.forException(domainError)
    assertSame(domainError, captureFailure { repository.getUnlockedAchievements() })
  }

  @Test
  fun cancellationException_isRethrownUntouchedAcrossCallableAndReads() = runTest {
    every { unlockCallable.call(unlockPayload()) } returns Tasks.forCanceled()
    assertTrue(captureFailure { repository.unlockAchievement(VALID_ID) } is CancellationException)

    val selfCol = stubAchievementCollection(CURRENT_UID)
    every { selfCol.get() } returns Tasks.forCanceled()
    assertTrue(captureFailure { repository.getUnlockedAchievements() } is CancellationException)

    val foreignCol = stubAchievementCollection(OTHER_UID)
    every { foreignCol.get() } returns Tasks.forCanceled()
    assertTrue(
        captureFailure { repository.getUnlockedAchievementsForUser(OTHER_UID) }
            is CancellationException
    )
  }

  private fun stubUserDoc(uid: String): DocumentReference =
      userDocs.getOrPut(uid) {
        val doc = mockk<DocumentReference>()
        every { users.document(uid) } returns doc
        doc
      }

  private fun stubAchievementCollection(uid: String): CollectionReference =
      achievementCollections.getOrPut(uid) {
        val userDoc = stubUserDoc(uid)
        val col = mockk<CollectionReference>()
        every { userDoc.collection("achievements") } returns col
        col
      }

  private fun callableResult(data: Any?): HttpsCallableResult = mockk {
    every { getData() } returns data
  }

  private fun functionsException(
      code: FirebaseFunctionsException.Code
  ): FirebaseFunctionsException =
      mockk(relaxed = true) {
        every { this@mockk.code } returns code
        every { message } returns code.name
      }

  private fun querySnapshot(docs: List<DocumentSnapshot>): QuerySnapshot = mockk {
    every { documents } returns docs
  }

  private fun validDoc(id: String, unlockedAtMillis: Long): DocumentSnapshot = mockk {
    every { this@mockk.id } returns id
    every { data } returns mapOf("id" to id, "unlockedAt" to Timestamp(Date(unlockedAtMillis)))
    every { getTimestamp("unlockedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } returns
        Timestamp(Date(unlockedAtMillis))
  }

  private fun malformedDocNullData(id: String): DocumentSnapshot = mockk {
    every { this@mockk.id } returns id
    every { data } returns null
  }

  private fun malformedDocMissingId(id: String): DocumentSnapshot = mockk {
    every { this@mockk.id } returns id
    every { data } returns mapOf("unlockedAt" to Timestamp(Date(100_000L)))
  }

  private fun malformedDocMismatchedId(docId: String, fieldId: String): DocumentSnapshot = mockk {
    every { this@mockk.id } returns docId
    every { data } returns mapOf("id" to fieldId, "unlockedAt" to Timestamp(Date(100_000L)))
  }

  private fun malformedDocNullTimestamp(id: String): DocumentSnapshot = mockk {
    every { this@mockk.id } returns id
    every { data } returns mapOf("id" to id)
    every { getTimestamp("unlockedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } returns
        null
  }

  private fun malformedDocNegativeTimestamp(id: String): DocumentSnapshot = mockk {
    every { this@mockk.id } returns id
    every { data } returns mapOf("id" to id)
    every { getTimestamp("unlockedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } returns
        Timestamp(-1, 0)
  }

  private fun malformedDocThrowingTimestamp(id: String): DocumentSnapshot = mockk {
    every { this@mockk.id } returns id
    every { data } returns mapOf("id" to id, "unlockedAt" to "not-a-timestamp")
    every { getTimestamp("unlockedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } throws
        RuntimeException("Field 'unlockedAt' is not a Timestamp")
  }

  private fun fsException(code: FirebaseFirestoreException.Code) =
      FirebaseFirestoreException(code.name, code)

  private suspend fun captureFailure(action: suspend () -> Any?): Exception {
    try {
      action()
    } catch (exception: Exception) {
      return exception
    }
    throw AssertionError("Expected operation to fail")
  }

  private companion object {
    const val CURRENT_UID = "current-user"
    const val OTHER_UID = "other-user"
    const val VALID_ID = AchievementCatalog.ID_FIRST_DISCOVERY
  }
}
