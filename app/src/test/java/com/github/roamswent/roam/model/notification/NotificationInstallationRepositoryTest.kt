/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.notification

import com.github.roamswent.roam.model.network.WriteNotConfirmedException
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkAll
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NotificationInstallationRepositoryTest {
  private val firestore = mockk<FirebaseFirestore>()
  private val auth = mockk<FirebaseAuth>()
  private val user = mockk<FirebaseUser>()
  private val installations = mockk<CollectionReference>()
  private val userDocument = mockk<DocumentReference>()
  private val userInstallations = mockk<CollectionReference>()
  private val installationDocument = mockk<DocumentReference>()

  @Before
  fun setUp() {
    every { firestore.collection("notificationInstallations") } returns installations
    every { installations.document("user-a") } returns userDocument
    every { userDocument.collection("installations") } returns userInstallations
    every { userInstallations.document("fid-a") } returns installationDocument
    every { user.uid } returns "user-a"
  }

  @After
  fun tearDown() {
    unmockkAll()
  }

  @Test
  fun synchronizeCurrentInstallation_usesFirebaseMessagingDefault() = runTest {
    val messaging = mockk<FirebaseMessaging>()
    mockkStatic(FirebaseMessaging::class)
    every { FirebaseMessaging.getInstance() } returns messaging
    every { messaging.register() } returns Tasks.forResult(null)
    val repository =
        FirestoreNotificationInstallationRepository(
            firestore,
            auth,
            getInstallationId = { "fid-a" },
        )

    repository.synchronizeCurrentInstallation()

    verify { messaging.register() }
  }

  @Test
  fun synchronizeCurrentInstallation_registersWithFcm() = runTest {
    var registered = false
    val repository =
        FirestoreNotificationInstallationRepository(
            firestore,
            auth,
            registerWithFcm = { registered = true },
            getInstallationId = { "fid-a" },
        )

    repository.synchronizeCurrentInstallation()

    assertTrue(registered)
  }

  @Test
  fun saveInstallationId_requiresNonBlankId() = runTest {
    val repository =
        FirestoreNotificationInstallationRepository(
            firestore,
            auth,
            registerWithFcm = {},
            getInstallationId = { "fid-a" },
        )

    try {
      repository.saveInstallationId(" ")
      throw AssertionError("Expected an IllegalArgumentException")
    } catch (_: IllegalArgumentException) {
      // Expected.
    }
  }

  @Test
  fun saveInstallationId_withoutSignedInUser_doesNotWrite() = runTest {
    every { auth.currentUser } returns null
    val repository =
        FirestoreNotificationInstallationRepository(
            firestore,
            auth,
            registerWithFcm = {},
            getInstallationId = { "fid-a" },
        )

    repository.saveInstallationId("fid-a")

    verify(exactly = 0) { firestore.collection(any()) }
  }

  @Test
  fun saveInstallationId_writesInstallationDocument() = runTest {
    every { auth.currentUser } returns user
    val values = slot<Map<String, Any>>()
    every { installationDocument.set(capture(values)) } returns Tasks.forResult(null)
    val repository =
        FirestoreNotificationInstallationRepository(
            firestore,
            auth,
            registerWithFcm = {},
            getInstallationId = { "fid-a" },
        )

    repository.saveInstallationId("fid-a")

    assertEquals("fid-a", values.captured["fid"])
    assertTrue(values.captured.containsKey("updatedAt"))
    verify { installationDocument.set(any<Map<String, Any>>()) }
  }

  @Test
  fun removeCurrentInstallation_deletesCurrentInstallation() = runTest {
    every { auth.currentUser } returns user
    every { installationDocument.delete() } returns Tasks.forResult(null)
    val repository =
        FirestoreNotificationInstallationRepository(
            firestore,
            auth,
            registerWithFcm = {},
            getInstallationId = { "fid-a" },
        )

    repository.removeCurrentInstallation()

    verify { installationDocument.delete() }
    verify(exactly = 0) { installationDocument.set(any()) }
  }

  @Test
  fun removeCurrentInstallation_notConfirmedIsReportedAndKeepsTheDeviceRegistered() = runTest {
    every { auth.currentUser } returns user
    // Offline, Firestore keeps the writes on the device and never completes their tasks.
    every { installationDocument.delete() } returns TaskCompletionSource<Void>().task
    val registration = slot<Map<String, Any>>()
    every { installationDocument.set(capture(registration)) } returns
        TaskCompletionSource<Void>().task
    val repository =
        FirestoreNotificationInstallationRepository(
            firestore,
            auth,
            registerWithFcm = {},
            getInstallationId = { "fid-a" },
        )

    val error = runCatching { repository.removeCurrentInstallation() }.exceptionOrNull()

    assertTrue(error is WriteNotConfirmedException)
    // Queued after the delete, the registration is what the server keeps once online.
    verifyOrder {
      installationDocument.delete()
      installationDocument.set(any())
    }
    assertEquals("fid-a", registration.captured["fid"])
  }

  @Test
  fun removeCurrentInstallation_usesFirebaseInstallationsDefault() = runTest {
    every { auth.currentUser } returns user
    every { installationDocument.delete() } returns Tasks.forResult(null)
    val installations = mockk<FirebaseInstallations>()
    mockkStatic(FirebaseInstallations::class)
    every { FirebaseInstallations.getInstance() } returns installations
    every { installations.id } returns Tasks.forResult("fid-a")
    val repository =
        FirestoreNotificationInstallationRepository(
            firestore,
            auth,
            registerWithFcm = {},
        )

    repository.removeCurrentInstallation()

    verify { installations.id }
    verify { installationDocument.delete() }
  }

  @Test
  fun removeCurrentInstallation_withoutSignedInUser_doesNotReadInstallationId() = runTest {
    every { auth.currentUser } returns null
    var read = false
    val repository =
        FirestoreNotificationInstallationRepository(
            firestore,
            auth,
            registerWithFcm = {},
            getInstallationId = {
              read = true
              "fid-a"
            },
        )

    repository.removeCurrentInstallation()

    assertEquals(false, read)
    verify(exactly = 0) { firestore.collection(any()) }
  }
}
