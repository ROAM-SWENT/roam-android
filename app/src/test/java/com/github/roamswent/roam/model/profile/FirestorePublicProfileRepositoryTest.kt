// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Mistral Vibe <vibe@mistral.ai>

package com.github.roamswent.roam.model.profile

import com.github.roamswent.roam.model.network.WriteNotConfirmedException
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Transaction
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FirestorePublicProfileRepositoryTest {
  private val firestore = mockk<FirebaseFirestore>()
  private val auth = mockk<FirebaseAuth>()
  private val user = mockk<FirebaseUser>()
  private val profiles = mockk<CollectionReference>()
  private val claims = mockk<CollectionReference>()
  private val profileReference = mockk<DocumentReference>()
  private val repository = FirestorePublicProfileRepository(firestore, auth)

  @Before
  fun setUp() {
    every { auth.currentUser } returns user
    every { user.uid } returns "user-id"
    every { firestore.collection("publicProfiles") } returns profiles
    every { firestore.collection("usernameClaims") } returns claims
    every { profiles.document("user-id") } returns profileReference
  }

  @Test
  fun uploadAvatar_storesBlobInPublicProfile() = runTest {
    val snapshot = profileSnapshot("user-id", "Traveler", "traveler")
    every { profileReference.get() } returns Tasks.forResult(snapshot)
    val imageBytes = byteArrayOf(1, 2, 3)
    every { profileReference.update("avatar", any<Blob>()) } returns Tasks.forResult(null)

    val result = repository.uploadAvatar(imageBytes)

    assertTrue(result.avatarBytes.contentEquals(imageBytes))
    verify { profileReference.update("avatar", any<Blob>()) }
  }

  @Test
  fun uploadAvatar_firestoreFailureReturnsAvatarFailure() = runTest {
    val snapshot = profileSnapshot("user-id", "Traveler", "traveler")
    every { profileReference.get() } returns Tasks.forResult(snapshot)
    val firestoreFailure = IllegalStateException("Firestore unavailable")
    every { profileReference.update("avatar", any<Blob>()) } returns
        Tasks.forException(firestoreFailure)

    val error = captureFailure { repository.uploadAvatar(byteArrayOf(1)) }

    assertTrue(error is PublicProfileException.AvatarFailure)
  }

  @Test
  fun removeAvatar_deletesBlobField() = runTest {
    val snapshot = profileSnapshot("user-id", "Traveler", "traveler")
    every { profileReference.get() } returns Tasks.forResult(snapshot)
    every { profileReference.update("avatar", any<FieldValue>()) } returns Tasks.forResult(null)

    val result = repository.removeAvatar()

    assertNull(result.avatarBytes)
  }

  @Test
  fun uploadAvatar_withoutAuthenticatedUserReturnsTypedError() = runTest {
    every { auth.currentUser } returns null

    val error = captureFailure { repository.uploadAvatar(byteArrayOf(1)) }

    assertTrue(error is PublicProfileException.UnauthenticatedUser)
  }

  @Test
  fun uploadAvatar_missingProfileReturnsTypedError() = runTest {
    val snapshot = mockk<DocumentSnapshot>()
    every { snapshot.exists() } returns false
    every { profileReference.get() } returns Tasks.forResult(snapshot)

    val error = captureFailure { repository.uploadAvatar(byteArrayOf(1)) }

    assertTrue(error is PublicProfileException.ProfileNotRegistered)
  }

  @Test
  fun removeAvatar_firestoreFailureReturnsAvatarFailure() = runTest {
    val snapshot = profileSnapshot("user-id", "Traveler", "traveler")
    every { profileReference.get() } returns Tasks.forResult(snapshot)
    every { profileReference.update("avatar", any<FieldValue>()) } returns
        Tasks.forException(IllegalStateException("Remove failed"))

    val error = captureFailure { repository.removeAvatar() }

    assertTrue(error is PublicProfileException.AvatarFailure)
  }

  @Test
  fun registerUsername_validatesUsernameBeforeWriting() = runTest {
    val error = captureFailure { repository.registerUsername("ab-é") }

    assertTrue(error is PublicProfileException.InvalidUsername)
  }

  @Test
  fun registerUsername_withoutAuthenticatedUserReturnsTypedError() = runTest {
    every { auth.currentUser } returns null

    val error = captureFailure { repository.registerUsername("traveler") }

    assertTrue(error is PublicProfileException.UnauthenticatedUser)
  }

  @Test
  fun registerUsername_claimedNameReturnsTypedError() = runTest {
    val claim = mockk<DocumentReference>()
    val transaction = mockk<Transaction>()
    val profileSnapshot = mockk<DocumentSnapshot>()
    val claimSnapshot = mockk<DocumentSnapshot>()
    every { claims.document("traveler") } returns claim
    every { transaction.get(profileReference) } returns profileSnapshot
    every { transaction.get(claim) } returns claimSnapshot
    every { profileSnapshot.exists() } returns false
    every { claimSnapshot.exists() } returns true
    runTransactionWith(transaction)

    val error = captureFailure { repository.registerUsername("TRAVELER") }

    assertTrue(error.toString(), error is PublicProfileException.UsernameTaken)
  }

  @Test
  fun registerUsername_createsProfileAndNormalizedClaimInOneTransaction() = runTest {
    val claim = mockk<DocumentReference>()
    val transaction = mockk<Transaction>(relaxed = true)
    val profileSnapshot = mockk<DocumentSnapshot>()
    val claimSnapshot = mockk<DocumentSnapshot>()
    every { claims.document("traveler_1") } returns claim
    every { transaction.get(profileReference) } returns profileSnapshot
    every { transaction.get(claim) } returns claimSnapshot
    every { profileSnapshot.exists() } returns false
    every { claimSnapshot.exists() } returns false
    runTransactionWith(transaction)

    val result = repository.registerUsername("Traveler_1")

    assertEquals(
        PublicProfile("user-id", "Traveler_1", isPublic = false, allowFriendRequests = true),
        result,
    )
    verify {
      transaction.set(
          profileReference,
          mapOf(
              "uid" to "user-id",
              "username" to "Traveler_1",
              "usernameLower" to "traveler_1",
              "isPublic" to false,
              "allowFriendRequests" to true,
          ),
      )
    }
    verify { transaction.set(claim, mapOf("uid" to "user-id")) }
  }

  @Test
  fun registerUsername_firestoreFailureIsDistinguishable() = runTest {
    val failure = IllegalStateException("Firestore unavailable")
    every { profiles.document("user-id").get() } returns Tasks.forException(failure)

    val error = captureFailure { repository.getCurrentProfile() }

    assertTrue(error is PublicProfileException.FirestoreFailure)
    assertTrue(error.cause === failure)
  }

  @Test
  fun renameUsername_releasesOldClaimAndCreatesNewClaimAtomically() = runTest {
    val oldClaim = mockk<DocumentReference>()
    val newClaim = mockk<DocumentReference>()
    val transaction = mockk<Transaction>(relaxed = true)
    val profileSnapshot = profileSnapshot("user-id", "OldName", "oldname")
    val oldClaimSnapshot = mockk<DocumentSnapshot>()
    val newClaimSnapshot = mockk<DocumentSnapshot>()
    every { claims.document("newname") } returns newClaim
    every { claims.document("oldname") } returns oldClaim
    every { transaction.get(profileReference) } returns profileSnapshot
    every { transaction.get(newClaim) } returns newClaimSnapshot
    every { transaction.get(oldClaim) } returns oldClaimSnapshot
    every { newClaimSnapshot.exists() } returns false
    every { oldClaimSnapshot.getString("uid") } returns "user-id"
    runTransactionWith(transaction)

    val result = repository.renameUsername("NewName")

    assertEquals(PublicProfile("user-id", "NewName"), result)
    verify { transaction.delete(oldClaim) }
    verify { transaction.set(newClaim, mapOf("uid" to "user-id")) }
    verify {
      transaction.update(
          profileReference,
          mapOf(
              "uid" to "user-id",
              "username" to "NewName",
              "usernameLower" to "newname",
              "isPublic" to false,
              "allowFriendRequests" to true,
          ),
      )
    }
  }

  @Test
  fun renameUsername_claimedNameReturnsTypedErrorWithoutReleasingCurrentClaim() = runTest {
    val newClaim = mockk<DocumentReference>()
    val transaction = mockk<Transaction>(relaxed = true)
    val profileSnapshot = profileSnapshot("user-id", "OldName", "oldname")
    val newClaimSnapshot = mockk<DocumentSnapshot>()
    every { claims.document("newname") } returns newClaim
    every { transaction.get(profileReference) } returns profileSnapshot
    every { transaction.get(newClaim) } returns newClaimSnapshot
    every { newClaimSnapshot.exists() } returns true
    runTransactionWith(transaction)

    val error = captureFailure { repository.renameUsername("NewName") }

    assertTrue(error.toString(), error is PublicProfileException.UsernameTaken)
    verify(exactly = 0) { transaction.delete(any()) }
  }

  @Test
  fun renameUsername_sameNameWithDifferentCapitalizationUpdatesOnlyProfile() = runTest {
    val transaction = mockk<Transaction>(relaxed = true)
    every { transaction.get(profileReference) } returns
        profileSnapshot("user-id", "Traveler", "traveler")
    runTransactionWith(transaction)

    val result = repository.renameUsername("TRAVELER")

    assertEquals(PublicProfile("user-id", "TRAVELER"), result)
    verify { transaction.update(profileReference, "username", "TRAVELER") }
    verify(exactly = 0) { transaction.delete(any()) }
    verify(exactly = 0) { transaction.set(any(), any<Map<String, Any>>()) }
  }

  @Test
  fun searchProfiles_normalizesPrefixAndLimitsQueryToTwenty() = runTest {
    val query = mockk<Query>()
    val snapshot = mockk<QuerySnapshot>()
    every { profiles.orderBy("usernameLower") } returns query
    every { query.startAt("trav") } returns query
    every { query.endAt("trav\uf8ff") } returns query
    every { query.limit(20) } returns query
    every { query.get() } returns Tasks.forResult(snapshot)
    every { snapshot.documents } returns emptyList()

    val result = repository.searchProfiles("TRAV")

    assertTrue(result.isEmpty())
    verify { query.limit(20) }
  }

  @Test
  fun getCurrentProfile_returnsNullWhenNotRegistered() = runTest {
    val snapshot = mockk<DocumentSnapshot>()
    every { profileReference.get() } returns Tasks.forResult(snapshot)
    every { snapshot.exists() } returns false

    assertNull(repository.getCurrentProfile())
  }

  @Test
  fun getProfile_readsVerifiedMonumentCount() = runTest {
    val friendReference = mockk<DocumentReference>()
    every { profiles.document("friend-id") } returns friendReference
    every { friendReference.get() } returns
        Tasks.forResult(
            profileSnapshot("friend-id", "Friend", "friend", verifiedMonumentCount = 12)
        )

    assertEquals(
        PublicProfile("friend-id", "Friend", verifiedMonumentCount = 12),
        repository.getProfile("friend-id"),
    )
  }

  @Test
  fun getProfile_missingVerifiedMonumentCountIsZero() = runTest {
    every { profileReference.get() } returns
        Tasks.forResult(profileSnapshot("user-id", "Traveler", "traveler"))

    assertEquals(0, repository.getCurrentProfile()?.verifiedMonumentCount)
  }

  @Test
  fun getProfile_negativeVerifiedMonumentCountIsFirestoreFailure() = runTest {
    every { profileReference.get() } returns
        Tasks.forResult(
            profileSnapshot("user-id", "Traveler", "traveler", verifiedMonumentCount = -1)
        )

    val error = captureFailure { repository.getCurrentProfile() }

    assertTrue(error.toString(), error is PublicProfileException.FirestoreFailure)
  }

  @Test
  fun getProfile_verifiedMonumentCountAboveIntRangeIsFirestoreFailure() = runTest {
    every { profileReference.get() } returns
        Tasks.forResult(
            profileSnapshot(
                "user-id",
                "Traveler",
                "traveler",
                verifiedMonumentCount = Int.MAX_VALUE.toLong() + 1,
            )
        )

    val error = captureFailure { repository.getCurrentProfile() }

    assertTrue(error.toString(), error is PublicProfileException.FirestoreFailure)
  }

  @Test
  fun getProfile_nonNumericVerifiedMonumentCountIsFirestoreFailure() = runTest {
    val snapshot = profileSnapshot("user-id", "Traveler", "traveler")
    every { snapshot.getLong("verifiedMonumentCount") } throws RuntimeException("Not a number")
    every { profileReference.get() } returns Tasks.forResult(snapshot)

    val error = captureFailure { repository.getCurrentProfile() }

    assertTrue(error.toString(), error is PublicProfileException.FirestoreFailure)
  }

  @Test
  fun renameUsername_keepsVerifiedMonumentCount() = runTest {
    val oldClaim = mockk<DocumentReference>()
    val newClaim = mockk<DocumentReference>()
    val transaction = mockk<Transaction>(relaxed = true)
    val oldClaimSnapshot = mockk<DocumentSnapshot>()
    val newClaimSnapshot = mockk<DocumentSnapshot>()
    every { claims.document("newname") } returns newClaim
    every { claims.document("oldname") } returns oldClaim
    every { transaction.get(profileReference) } returns
        profileSnapshot("user-id", "OldName", "oldname", verifiedMonumentCount = 5)
    every { transaction.get(newClaim) } returns newClaimSnapshot
    every { transaction.get(oldClaim) } returns oldClaimSnapshot
    every { newClaimSnapshot.exists() } returns false
    every { oldClaimSnapshot.getString("uid") } returns "user-id"
    runTransactionWith(transaction)

    val result = repository.renameUsername("NewName")

    assertEquals(PublicProfile("user-id", "NewName", verifiedMonumentCount = 5), result)
  }

  @Test
  fun registerUsername_existingProfileRejectsNewUsername() = runTest {
    val claim = mockk<DocumentReference>()
    val transaction = mockk<Transaction>(relaxed = true)
    val profileSnapshot = profileSnapshot("user-id", "Staross123", "staross123")
    val claimSnapshot = mockk<DocumentSnapshot>()

    every { claims.document("alex") } returns claim
    every { transaction.get(profileReference) } returns profileSnapshot
    every { transaction.get(claim) } returns claimSnapshot
    runTransactionWith(transaction)

    val error = captureFailure { repository.registerUsername("Alex") }

    assertTrue(error is PublicProfileException.UsernameAlreadyRegistered)
    verify(exactly = 0) { transaction.set(any(), any<Map<String, Any>>()) }
  }

  @Test
  fun searchProfiles_returnsMatchingPublicProfiles() = runTest {
    val query = mockk<Query>()
    val snapshot = mockk<QuerySnapshot>()

    val firstProfile = profileSnapshot("user-1", "Staross123", "staross123")
    val secondProfile = profileSnapshot("user-2", "StarKing", "starking")

    every { profiles.orderBy("usernameLower") } returns query
    every { query.startAt("star") } returns query
    every { query.endAt("star\uf8ff") } returns query
    every { query.limit(20) } returns query
    every { query.get() } returns Tasks.forResult(snapshot)
    every { snapshot.documents } returns listOf(firstProfile, secondProfile)

    val result = repository.searchProfiles("STAR")

    assertEquals(
        listOf(
            PublicProfile("user-1", "Staross123"),
            PublicProfile("user-2", "StarKing"),
        ),
        result,
    )
  }

  @Test
  fun registerUsername_sameUsernameReturnsExistingProfile() = runTest {
    val claim = mockk<DocumentReference>()
    val transaction = mockk<Transaction>(relaxed = true)

    every { claims.document("traveler") } returns claim
    every { transaction.get(profileReference) } returns
        profileSnapshot("user-id", "Traveler", "traveler")
    every { transaction.get(claim) } returns mockk<DocumentSnapshot>()
    runTransactionWith(transaction)

    val result = repository.registerUsername("TRAVELER")

    assertEquals(PublicProfile("user-id", "Traveler"), result)
    verify(exactly = 0) { transaction.set(any(), any<Map<String, Any>>()) }
  }

  @Test
  fun renameUsername_withoutProfileReturnsTypedError() = runTest {
    val transaction = mockk<Transaction>(relaxed = true)
    val snapshot = mockk<DocumentSnapshot>()

    every { transaction.get(profileReference) } returns snapshot
    every { snapshot.exists() } returns false
    runTransactionWith(transaction)

    val error = captureFailure { repository.renameUsername("NewName") }

    assertTrue(error is PublicProfileException.ProfileNotRegistered)
    verify(exactly = 0) { transaction.set(any(), any<Map<String, Any>>()) }
  }

  @Test
  fun renameUsername_sameUsernameKeepsExistingProfile() = runTest {
    val transaction = mockk<Transaction>(relaxed = true)

    every { transaction.get(profileReference) } returns
        profileSnapshot("user-id", "Traveler", "traveler")
    runTransactionWith(transaction)

    val result = repository.renameUsername("Traveler")

    assertEquals(PublicProfile("user-id", "Traveler"), result)
    verify(exactly = 0) { transaction.delete(any()) }
    verify(exactly = 0) { transaction.set(any(), any<Map<String, Any>>()) }
    verify(exactly = 0) { transaction.update(profileReference, "username", "Traveler") }
  }

  @Test
  fun getCurrentProfile_returnsExistingProfile() = runTest {
    val snapshot = profileSnapshot("user-id", "Traveler", "traveler")
    every { profileReference.get() } returns Tasks.forResult(snapshot)

    val result = repository.getCurrentProfile()

    assertEquals(PublicProfile("user-id", "Traveler"), result)
  }

  @Test
  fun getProfile_returnsPublicProfileForUid() = runTest {
    val targetReference = mockk<DocumentReference>()
    val snapshot = profileSnapshot("friend-id", "Friend_1", "friend_1")
    every { profiles.document("friend-id") } returns targetReference
    every { targetReference.get() } returns Tasks.forResult(snapshot)

    val result = repository.getProfile("friend-id")

    assertEquals(PublicProfile("friend-id", "Friend_1"), result)
  }

  @Test
  fun getProfile_returnsNullWhenUidHasNoRegisteredProfile() = runTest {
    val targetReference = mockk<DocumentReference>()
    val snapshot = mockk<DocumentSnapshot>()
    every { profiles.document("friend-id") } returns targetReference
    every { targetReference.get() } returns Tasks.forResult(snapshot)
    every { snapshot.exists() } returns false

    assertNull(repository.getProfile("friend-id"))
  }

  @Test
  fun getProfile_rejectsBlankUid() = runTest {
    val error = captureFailure { repository.getProfile(" ") }

    assertTrue(error is PublicProfileException.FirestoreFailure)
    assertTrue(error.cause is IllegalArgumentException)
  }

  @Test
  fun getProfile_requiresSignedInUser() = runTest {
    every { auth.currentUser } returns null

    val error = captureFailure { repository.getProfile("friend-id") }

    assertTrue(error is PublicProfileException.UnauthenticatedUser)
  }

  @Test
  fun getProfile_reportsFirestoreFailure() = runTest {
    val targetReference = mockk<DocumentReference>()
    val failure = IllegalStateException("Firestore unavailable")
    every { profiles.document("friend-id") } returns targetReference
    every { targetReference.get() } returns Tasks.forException(failure)

    val error = captureFailure { repository.getProfile("friend-id") }

    assertTrue(error is PublicProfileException.FirestoreFailure)
    assertTrue(error.cause === failure)
  }

  @Test
  fun getCurrentProfile_rejectsMalformedProfile() = runTest {
    val snapshot = profileSnapshot("user-id", "Traveler", "wrongname")
    every { profileReference.get() } returns Tasks.forResult(snapshot)

    val error = captureFailure { repository.getCurrentProfile() }

    assertTrue(error is PublicProfileException.FirestoreFailure)
    assertTrue(error.cause is IllegalStateException)
  }

  @Test
  fun renameUsername_missingOldClaimFailsWithoutWriting() = runTest {
    val transaction = mockk<Transaction>(relaxed = true)
    val newClaim = mockk<DocumentReference>()
    val oldClaim = mockk<DocumentReference>()
    val newClaimSnapshot = mockk<DocumentSnapshot>()
    val oldClaimSnapshot = mockk<DocumentSnapshot>()

    every { claims.document("newname") } returns newClaim
    every { claims.document("oldname") } returns oldClaim

    every { transaction.get(profileReference) } returns
        profileSnapshot("user-id", "OldName", "oldname")
    every { transaction.get(newClaim) } returns newClaimSnapshot
    every { transaction.get(oldClaim) } returns oldClaimSnapshot

    every { newClaimSnapshot.exists() } returns false
    every { oldClaimSnapshot.getString("uid") } returns null

    runTransactionWith(transaction)

    val error = captureFailure { repository.renameUsername("NewName") }

    assertTrue(error is PublicProfileException.FirestoreFailure)
    verify(exactly = 0) { transaction.delete(any()) }
    verify(exactly = 0) { transaction.set(any(), any<Map<String, Any>>()) }
  }

  @Test
  fun getCurrentProfile_rejectsMissingFields() = runTest {
    for (field in listOf("uid", "username", "usernameLower")) {
      val snapshot = profileSnapshot("user-id", "Traveler", "traveler")

      every { snapshot.getString(field) } returns null
      every { profileReference.get() } returns Tasks.forResult(snapshot)

      val error = captureFailure { repository.getCurrentProfile() }

      assertTrue(
          "Missing $field should cause a FirestoreFailure",
          error is PublicProfileException.FirestoreFailure,
      )
      assertTrue(error.cause is IllegalStateException)
    }
  }

  @Test
  fun getCurrentProfile_rejectsInvalidStoredUsername() = runTest {
    val snapshot = profileSnapshot("user-id", "Bad Name", "bad name")
    every { profileReference.get() } returns Tasks.forResult(snapshot)

    val error = captureFailure { repository.getCurrentProfile() }

    assertTrue(error is PublicProfileException.FirestoreFailure)
    assertTrue(error.cause is IllegalStateException)
  }

  @Test
  fun searchProfiles_rejectsInvalidPrefixes() = runTest {
    val invalidPrefixes =
        listOf(
            "a".repeat(21),
            "trav!",
        )

    for (prefix in invalidPrefixes) {
      val error = captureFailure { repository.searchProfiles(prefix) }

      assertTrue(
          "Prefix '$prefix' should be invalid",
          error is PublicProfileException.InvalidUsername,
      )
    }

    verify(exactly = 0) { firestore.collection("publicProfiles") }
  }

  @Test
  fun getCurrentProfile_propagatesCancellation() = runTest {
    every { profileReference.get() } returns Tasks.forCanceled<DocumentSnapshot>()

    val error = captureFailure { repository.getCurrentProfile() }

    assertTrue(error is CancellationException)
  }

  @Test
  fun getCurrentProfile_legacyDocumentDefaultsPrivacySettings() = runTest {
    val snapshot =
        profileSnapshot(
            "user-id",
            "Traveler",
            "traveler",
            isPublic = null,
            allowFriendRequests = null,
        )
    every { profileReference.get() } returns Tasks.forResult(snapshot)

    val result = repository.getCurrentProfile()

    assertEquals(
        PublicProfile("user-id", "Traveler", isPublic = false, allowFriendRequests = true),
        result,
    )
  }

  @Test
  fun getCurrentProfile_deserializesExplicitPrivacySettings() = runTest {
    val publicNoRequests =
        profileSnapshot(
            "user-id",
            "Traveler",
            "traveler",
            isPublic = true,
            allowFriendRequests = false,
        )
    every { profileReference.get() } returns Tasks.forResult(publicNoRequests)
    assertEquals(
        PublicProfile("user-id", "Traveler", isPublic = true, allowFriendRequests = false),
        repository.getCurrentProfile(),
    )

    val privateNoRequests =
        profileSnapshot(
            "user-id",
            "Traveler",
            "traveler",
            isPublic = false,
            allowFriendRequests = false,
        )
    every { profileReference.get() } returns Tasks.forResult(privateNoRequests)
    assertEquals(
        PublicProfile("user-id", "Traveler", isPublic = false, allowFriendRequests = false),
        repository.getCurrentProfile(),
    )
  }

  @Test
  fun renameUsername_preservesPrivacySettingsOnCaseOnlyAndFullRename() = runTest {
    val caseTransaction = mockk<Transaction>(relaxed = true)
    every { caseTransaction.get(profileReference) } returns
        profileSnapshot(
            "user-id",
            "Traveler",
            "traveler",
            isPublic = true,
            allowFriendRequests = false,
        )
    runTransactionWith(caseTransaction)

    val caseResult = repository.renameUsername("TRAVELER")

    assertEquals(
        PublicProfile("user-id", "TRAVELER", isPublic = true, allowFriendRequests = false),
        caseResult,
    )
    verify { caseTransaction.update(profileReference, "username", "TRAVELER") }

    val oldClaim = mockk<DocumentReference>()
    val newClaim = mockk<DocumentReference>()
    val fullTransaction = mockk<Transaction>(relaxed = true)
    val oldClaimSnapshot = mockk<DocumentSnapshot>()
    val newClaimSnapshot = mockk<DocumentSnapshot>()
    every { claims.document("newname") } returns newClaim
    every { claims.document("traveler") } returns oldClaim
    every { fullTransaction.get(profileReference) } returns
        profileSnapshot(
            "user-id",
            "Traveler",
            "traveler",
            isPublic = true,
            allowFriendRequests = false,
        )
    every { fullTransaction.get(newClaim) } returns newClaimSnapshot
    every { fullTransaction.get(oldClaim) } returns oldClaimSnapshot
    every { newClaimSnapshot.exists() } returns false
    every { oldClaimSnapshot.getString("uid") } returns "user-id"
    runTransactionWith(fullTransaction)

    val fullResult = repository.renameUsername("NewName")

    assertEquals(
        PublicProfile("user-id", "NewName", isPublic = true, allowFriendRequests = false),
        fullResult,
    )
    verify {
      fullTransaction.update(
          profileReference,
          mapOf(
              "uid" to "user-id",
              "username" to "NewName",
              "usernameLower" to "newname",
              "isPublic" to true,
              "allowFriendRequests" to false,
          ),
      )
    }
  }

  @Test
  fun updatePrivacySettings_persistsSettingsAndReturnsUpdatedProfile() = runTest {
    val transaction = mockk<Transaction>(relaxed = true)
    every { transaction.get(profileReference) } returns
        profileSnapshot("user-id", "Traveler", "traveler")
    runTransactionWith(transaction)

    val publicResult =
        repository.updatePrivacySettings(isPublic = true, allowFriendRequests = false)
    assertEquals(
        PublicProfile("user-id", "Traveler", isPublic = true, allowFriendRequests = false),
        publicResult,
    )
    verify {
      transaction.update(
          profileReference,
          mapOf("isPublic" to true, "allowFriendRequests" to false),
      )
    }

    val privateResult =
        repository.updatePrivacySettings(isPublic = false, allowFriendRequests = false)
    assertEquals(
        PublicProfile("user-id", "Traveler", isPublic = false, allowFriendRequests = false),
        privateResult,
    )
    verify {
      transaction.update(
          profileReference,
          mapOf("isPublic" to false, "allowFriendRequests" to false),
      )
    }
  }

  @Test
  fun updatePrivacySettings_throwsProfileNotRegisteredWhenProfileMissing() = runTest {
    val transaction = mockk<Transaction>(relaxed = true)
    val missingSnapshot = mockk<DocumentSnapshot> { every { exists() } returns false }
    every { transaction.get(profileReference) } returns missingSnapshot
    runTransactionWith(transaction)

    val error = captureFailure {
      repository.updatePrivacySettings(isPublic = true, allowFriendRequests = false)
    }

    assertTrue(error is PublicProfileException.ProfileNotRegistered)
    verify(exactly = 0) { transaction.update(any(), any<Map<String, Any>>()) }
  }

  @Test
  fun updatePrivacySettings_throwsUnauthenticatedUserWhenSignedOut() = runTest {
    every { auth.currentUser } returns null

    val error = captureFailure {
      repository.updatePrivacySettings(isPublic = true, allowFriendRequests = false)
    }

    assertTrue(error is PublicProfileException.UnauthenticatedUser)
  }

  @Test
  fun updatePrivacySettings_wrapsUnexpectedFirestoreExceptionsInFirestoreFailure() = runTest {
    val failure = IllegalStateException("Firestore unavailable")
    every { firestore.runTransaction<PublicProfile>(any()) } returns Tasks.forException(failure)

    val error = captureFailure {
      repository.updatePrivacySettings(isPublic = true, allowFriendRequests = false)
    }

    assertTrue(error is PublicProfileException.FirestoreFailure)
    assertTrue(error.cause === failure)
  }

  @Test
  fun updatePrivacySettings_propagatesCancellationException() = runTest {
    every { firestore.runTransaction<PublicProfile>(any()) } returns Tasks.forCanceled()

    val error = captureFailure {
      repository.updatePrivacySettings(isPublic = true, allowFriendRequests = false)
    }

    assertTrue(error is CancellationException)
  }

  @Test
  fun uploadAvatar_propagatesCancellation() = runTest {
    every { profileReference.get() } returns Tasks.forCanceled<DocumentSnapshot>()

    val error = captureFailure { repository.uploadAvatar(byteArrayOf(1, 2, 3)) }

    assertTrue(error is CancellationException)
  }

  @Test
  fun searchProfiles_emptyPrefixReturnsEmptyWithoutQueryingFirestore() = runTest {
    val result = repository.searchProfiles("")

    assertTrue(result.isEmpty())
    verify(exactly = 0) { firestore.collection("publicProfiles") }
  }

  @Test
  fun searchProfiles_acceptsMixedValidCharactersInPrefix() = runTest {
    val query = mockk<Query>()
    val snapshot = mockk<QuerySnapshot>()
    every { profiles.orderBy("usernameLower") } returns query
    every { query.startAt("ab_1") } returns query
    every { query.endAt("ab_1\uf8ff") } returns query
    every { query.limit(20) } returns query
    every { query.get() } returns Tasks.forResult(snapshot)
    every { snapshot.documents } returns emptyList()

    val result = repository.searchProfiles("Ab_1")

    assertTrue(result.isEmpty())
    verify { query.startAt("ab_1") }
  }

  @Test
  fun updatePrivacySettings_throwsUnauthenticatedUserWhenUidIsBlank() = runTest {
    every { user.uid } returns "   "

    val error = captureFailure {
      repository.updatePrivacySettings(isPublic = true, allowFriendRequests = true)
    }

    assertTrue(error is PublicProfileException.UnauthenticatedUser)
  }

  @Test
  fun removeAvatar_propagatesCancellation() = runTest {
    every { profileReference.get() } returns Tasks.forCanceled<DocumentSnapshot>()

    val error = captureFailure { repository.removeAvatar() }

    assertTrue(error is CancellationException)
  }

  @Test
  fun registerUsername_emitsCommittedUsernameChange() = runTest {
    val claim = mockk<DocumentReference>()
    val transaction = mockk<Transaction>(relaxed = true)
    val profileSnapshot = mockk<DocumentSnapshot>()
    val claimSnapshot = mockk<DocumentSnapshot>()
    every { claims.document("traveler") } returns claim
    every { transaction.get(profileReference) } returns profileSnapshot
    every { transaction.get(claim) } returns claimSnapshot
    every { profileSnapshot.exists() } returns false
    every { claimSnapshot.exists() } returns false
    runTransactionWith(transaction)
    val (changes, collector) = collectProfileChanges()

    repository.registerUsername("Traveler")
    advanceUntilIdle()

    assertEquals(
        listOf(PublicProfileChange.UsernameUpdated("user-id", "Traveler")),
        changes,
    )
    collector.cancel()
  }

  @Test
  fun renameUsername_emitsCommittedUsernameChange() = runTest {
    val transaction = mockk<Transaction>(relaxed = true)
    every { transaction.get(profileReference) } returns
        profileSnapshot("user-id", "Traveler", "traveler")
    runTransactionWith(transaction)
    val (changes, collector) = collectProfileChanges()

    repository.renameUsername("TRAVELER")
    advanceUntilIdle()

    assertEquals(
        listOf(PublicProfileChange.UsernameUpdated("user-id", "TRAVELER")),
        changes,
    )
    collector.cancel()
  }

  @Test
  fun uploadAvatar_emitsCommittedAvatarChangeWithCopiedBytes() = runTest {
    val snapshot = profileSnapshot("user-id", "Traveler", "traveler")
    every { profileReference.get() } returns Tasks.forResult(snapshot)
    val imageBytes = byteArrayOf(1, 2, 3)
    every { profileReference.update("avatar", any<Blob>()) } returns Tasks.forResult(null)
    val (changes, collector) = collectProfileChanges()

    repository.uploadAvatar(imageBytes)
    advanceUntilIdle()

    assertEquals(
        listOf(PublicProfileChange.AvatarUpdated("user-id", byteArrayOf(1, 2, 3))),
        changes,
    )

    // The emission holds a defensive copy, so the caller mutating its array is not reflected.
    imageBytes[0] = 9
    assertEquals(
        PublicProfileChange.AvatarUpdated("user-id", byteArrayOf(1, 2, 3)),
        changes.single(),
    )
    collector.cancel()
  }

  @Test
  fun uploadAvatar_notConfirmedInTimeFailsButStillPublishesTheChangeOnceConfirmed() = runTest {
    val snapshot = profileSnapshot("user-id", "Traveler", "traveler")
    every { profileReference.get() } returns Tasks.forResult(snapshot)
    val updateSource = TaskCompletionSource<Void>()
    every { profileReference.update("avatar", any<Blob>()) } returns updateSource.task
    val (changes, collector) = collectProfileChanges()

    val error = captureFailure { repository.uploadAvatar(byteArrayOf(1, 2)) }

    assertTrue(error is PublicProfileException.AvatarFailure)
    assertTrue(error.cause is WriteNotConfirmedException)
    assertTrue(changes.isEmpty())

    // Back online, Firestore sends the queued write and the server confirms it.
    updateSource.setResult(null)
    advanceUntilIdle()

    assertEquals(listOf(PublicProfileChange.AvatarUpdated("user-id", byteArrayOf(1, 2))), changes)
    collector.cancel()
  }

  @Test
  fun removeAvatar_emitsCommittedAvatarRemovalChange() = runTest {
    val snapshot = profileSnapshot("user-id", "Traveler", "traveler")
    every { profileReference.get() } returns Tasks.forResult(snapshot)
    every { profileReference.update("avatar", any<FieldValue>()) } returns Tasks.forResult(null)
    val (changes, collector) = collectProfileChanges()

    repository.removeAvatar()
    advanceUntilIdle()

    assertEquals(listOf(PublicProfileChange.AvatarUpdated("user-id", null)), changes)
    collector.cancel()
  }

  /**
   * Settings can be popped while an avatar removal is still in flight, cancelling the caller's
   * coroutine. The change flow must still emit once the Firestore write commits.
   */
  @Test
  fun removeAvatar_emitsChangeEvenWhenCallerScopeIsCancelledMidWrite() = runTest {
    val snapshot = profileSnapshot("user-id", "Traveler", "traveler")
    every { profileReference.get() } returns Tasks.forResult(snapshot)
    val updateSource = TaskCompletionSource<Void>()
    every { profileReference.update("avatar", any<FieldValue>()) } returns updateSource.task
    val (changes, collector) = collectProfileChanges()

    val write = launch { repository.removeAvatar() }
    // Runs only what is due, so the write is still within its confirmation timeout.
    runCurrent()

    // The Settings screen is popped while the write is still pending.
    write.cancel()
    advanceUntilIdle()
    assertTrue(changes.isEmpty())

    updateSource.setResult(null)
    advanceUntilIdle()

    assertEquals(listOf(PublicProfileChange.AvatarUpdated("user-id", null)), changes)
    collector.cancel()
  }

  @Test
  fun avatarUpdated_equalsComparesByteContentAndUid() {
    val change = PublicProfileChange.AvatarUpdated("user-id", byteArrayOf(1, 2))

    assertEquals(change, change)
    assertEquals(change, PublicProfileChange.AvatarUpdated("user-id", byteArrayOf(1, 2)))
    assertNotEquals(change, PublicProfileChange.AvatarUpdated("user-id", byteArrayOf(9)))
    assertNotEquals(change, PublicProfileChange.AvatarUpdated("other-user", byteArrayOf(1, 2)))
  }

  @Test
  fun avatarUpdated_equalsHandlesNullVersusNonNullAvatarBytes() {
    val removal = PublicProfileChange.AvatarUpdated("user-id", null)

    assertEquals(removal, PublicProfileChange.AvatarUpdated("user-id", null))
    assertNotEquals(removal, PublicProfileChange.AvatarUpdated("user-id", byteArrayOf(1)))
    assertNotEquals(PublicProfileChange.AvatarUpdated("user-id", byteArrayOf(1)), removal)
  }

  @Test
  fun avatarUpdated_equalsRejectsOtherTypes() {
    val change = PublicProfileChange.AvatarUpdated("user-id", byteArrayOf(1))

    assertFalse(change.equals(null))
    assertFalse(change.equals("user-id"))
    assertFalse(change.equals(PublicProfileChange.UsernameUpdated("user-id", "name")))
  }

  @Test
  fun avatarUpdated_hashCodeMatchesEqualChanges() {
    val change = PublicProfileChange.AvatarUpdated("user-id", byteArrayOf(1, 2))

    assertEquals(
        change.hashCode(),
        PublicProfileChange.AvatarUpdated("user-id", byteArrayOf(1, 2)).hashCode(),
    )
    assertEquals(
        PublicProfileChange.AvatarUpdated("user-id", null).hashCode(),
        PublicProfileChange.AvatarUpdated("user-id", null).hashCode(),
    )
  }

  @Test
  fun defaultObserveProfileChangesNeverEmits() = runTest {
    val repository = DefaultFlowPublicProfileRepository()

    assertEquals(emptyList<PublicProfileChange>(), repository.observeProfileChanges().toList())
  }

  /** Starts collecting [repository]'s change flow; the test must cancel the returned job. */
  private suspend fun TestScope.collectProfileChanges():
      Pair<MutableList<PublicProfileChange>, Job> {
    val changes = mutableListOf<PublicProfileChange>()
    val collector = launch { repository.observeProfileChanges().collect { changes.add(it) } }
    advanceUntilIdle()
    return changes to collector
  }

  /** A repository that relies on the interface's default [observeProfileChanges]. */
  private class DefaultFlowPublicProfileRepository : PublicProfileRepository {
    override suspend fun getCurrentProfile(): PublicProfile? = null

    override suspend fun getProfile(uid: String): PublicProfile? = null

    override suspend fun registerUsername(username: String): PublicProfile = error("unused")

    override suspend fun renameUsername(username: String): PublicProfile = error("unused")

    override suspend fun uploadAvatar(imageBytes: ByteArray): PublicProfile = error("unused")

    override suspend fun removeAvatar(): PublicProfile = error("unused")

    override suspend fun searchProfiles(prefix: String): List<PublicProfile> = emptyList()

    override suspend fun updatePrivacySettings(
        isPublic: Boolean,
        allowFriendRequests: Boolean,
    ): PublicProfile = error("unused")
  }

  private fun profileSnapshot(
      uid: String,
      username: String,
      usernameLower: String,
      verifiedMonumentCount: Long? = null,
      isPublic: Boolean? = null,
      allowFriendRequests: Boolean? = null,
  ) =
      mockk<DocumentSnapshot> {
        every { exists() } returns true
        every { getString("uid") } returns uid
        every { getString("username") } returns username
        every { getString("usernameLower") } returns usernameLower
        every { getLong("verifiedMonumentCount") } returns verifiedMonumentCount
        every { getBlob("avatar") } returns null
        every { getBoolean("isPublic") } returns isPublic
        every { getBoolean("allowFriendRequests") } returns allowFriendRequests
      }

  private fun runTransactionWith(transaction: Transaction) {
    every { firestore.runTransaction<PublicProfile>(any()) } answers
        {
          val function = firstArg<Transaction.Function<PublicProfile>>()
          Tasks.forResult(function.apply(transaction))
        }
  }

  private suspend fun captureFailure(action: suspend () -> Any?): Exception {
    try {
      action()
    } catch (exception: Exception) {
      return exception
    }
    throw AssertionError("Expected operation to fail")
  }
}
