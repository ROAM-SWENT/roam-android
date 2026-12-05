// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.xp

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.EventListener
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FirestoreXpRepositoryTest {
  private val firestore = mockk<FirebaseFirestore>()
  private val auth = mockk<FirebaseAuth>()
  private val user = mockk<FirebaseUser>()
  private val users = mockk<CollectionReference>()
  private val userDocument = mockk<DocumentReference>()
  private val friendDocument = mockk<DocumentReference>()
  private val xpCollection = mockk<CollectionReference>()
  private val xpDocument = mockk<DocumentReference>()
  private val friendXpCollection = mockk<CollectionReference>()
  private val friendXpDocument = mockk<DocumentReference>()
  private val repository = FirestoreXpRepository(firestore, auth)

  @Before
  fun setUp() {
    every { auth.currentUser } returns user
    every { user.uid } returns "user-id"
    every { firestore.collection("users") } returns users
    every { users.document("user-id") } returns userDocument
    every { users.document("friend-id") } returns friendDocument
    every { userDocument.collection("xp") } returns xpCollection
    every { xpCollection.document("state") } returns xpDocument
    every { friendDocument.collection("xp") } returns friendXpCollection
    every { friendXpCollection.document("state") } returns friendXpDocument
  }

  @Test
  fun getXpTreatsMissingDocumentAsZero() = runTest {
    val snapshot = mockk<DocumentSnapshot>()
    every { snapshot.exists() } returns false
    every { xpDocument.get() } returns Tasks.forResult(snapshot)

    assertEquals(UserXp(0L), repository.getXp())
  }

  @Test
  fun getXpReturnsStoredBalance() = runTest {
    val snapshot = mockk<DocumentSnapshot>()
    every { snapshot.exists() } returns true
    every { snapshot.getLong("totalXp") } returns 42L
    every { xpDocument.get() } returns Tasks.forResult(snapshot)

    assertEquals(UserXp(42L), repository.getXp())
  }

  @Test
  fun getXpRejectsMalformedStoredBalance() = runTest {
    val snapshot = mockk<DocumentSnapshot>()
    every { snapshot.exists() } returns true
    every { snapshot.getLong("totalXp") } returns -1L
    every { xpDocument.get() } returns Tasks.forResult(snapshot)

    val error = runCatching { repository.getXp() }.exceptionOrNull()

    assertTrue(error is XpRepositoryException.FirestoreFailure)
  }

  @Test
  fun getXpRequiresAuthenticatedUser() = runTest {
    every { auth.currentUser } returns null

    val error = runCatching { repository.getXp() }.exceptionOrNull()

    assertTrue(error is XpRepositoryException.UnauthenticatedUser)
  }

  @Test
  fun getXpForUserReturnsFriendBalance() = runTest {
    val snapshot = mockk<DocumentSnapshot>()
    every { snapshot.exists() } returns true
    every { snapshot.getLong("totalXp") } returns 64L
    every { friendXpDocument.get() } returns Tasks.forResult(snapshot)

    assertEquals(UserXp(64L), repository.getXpForUser("friend-id"))
  }

  @Test
  fun getXpForUserMapsForeignPermissionDenied() = runTest {
    every { friendXpDocument.get() } returns
        Tasks.forException(
            FirebaseFirestoreException(
                "permission denied",
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
            )
        )

    val error = runCatching { repository.getXpForUser("friend-id") }.exceptionOrNull()

    assertTrue(error is XpRepositoryException.PermissionDenied)
  }

  @Test
  fun getXpForUserRejectsInvalidUidBeforeReading() = runTest {
    val error = runCatching { repository.getXpForUser("bad/uid") }.exceptionOrNull()

    assertTrue(error is XpRepositoryException.InvalidUid)
  }

  @Test
  fun getXpForUserRequiresAuthentication() = runTest {
    every { auth.currentUser } returns null

    val error = runCatching { repository.getXpForUser("friend-id") }.exceptionOrNull()

    assertTrue(error is XpRepositoryException.UnauthenticatedUser)
  }

  @Test
  fun observeXpEmitsMissingAndUpdatedBalances() = runTest {
    var listener: EventListener<DocumentSnapshot>? = null
    val registration = mockk<ListenerRegistration>(relaxed = true)
    every { auth.addAuthStateListener(any()) } answers { Unit }
    every { auth.removeAuthStateListener(any()) } answers { Unit }
    every { xpDocument.addSnapshotListener(MetadataChanges.INCLUDE, any()) } answers
        {
          listener = secondArg()
          registration
        }

    val values = async { repository.observeXp().take(2).toList() }
    runCurrent()

    val missingSnapshot = mockk<DocumentSnapshot>()
    every { missingSnapshot.exists() } returns false
    listener!!.onEvent(missingSnapshot, null)

    val updatedSnapshot = mockk<DocumentSnapshot>()
    every { updatedSnapshot.exists() } returns true
    every { updatedSnapshot.getLong("totalXp") } returns 15L
    listener!!.onEvent(updatedSnapshot, null)

    assertEquals(listOf(UserXp(0L), UserXp(15L)), values.await())
    verify { registration.remove() }
  }
}
