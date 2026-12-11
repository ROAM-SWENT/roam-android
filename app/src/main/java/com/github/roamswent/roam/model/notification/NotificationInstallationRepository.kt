/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.notification

import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.github.roamswent.roam.model.firestore.awaitWriteConfirmation
import com.github.roamswent.roam.model.network.WriteNotConfirmedException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await

/** Provides FCM installation-ID synchronization for the signed-in user's devices. */
interface NotificationInstallationRepository {
  /** Registers with FCM; the messaging service persists its FID from the registration callback. */
  suspend fun synchronizeCurrentInstallation()

  /** Stores [installationId] for the signed-in user after an FCM registration callback. */
  suspend fun saveInstallationId(installationId: String)

  /**
   * Removes the server-side association for the signed-in user without unregistering this app
   * installation from FCM.
   *
   * @throws com.github.roamswent.roam.model.network.WriteNotConfirmedException when the server does
   *   not confirm the removal in time. The device then stays registered: the removal is undone by a
   *   registration queued after it, so the signed-in user keeps receiving notifications.
   */
  suspend fun removeCurrentInstallation()
}

/**
 * Stores FCM installation IDs in the private Firestore path consumed by Cloud Functions.
 *
 * Registration is invoked after notification permission is granted, and the messaging service
 * persists every FID reported by FCM.
 */
class FirestoreNotificationInstallationRepository(
    private val firestore: FirebaseFirestore = RoamFirestore.instance,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val registerWithFcm: suspend () -> Unit = {
      FirebaseMessaging.getInstance().register().await()
    },
    private val getInstallationId: suspend () -> String = {
      FirebaseInstallations.getInstance().id.await()
    },
) : NotificationInstallationRepository {

  override suspend fun synchronizeCurrentInstallation() {
    registerWithFcm()
  }

  override suspend fun saveInstallationId(installationId: String) {
    require(installationId.isNotBlank()) { "A Firebase Installation ID is required." }
    val uid = auth.currentUser?.uid ?: return
    installationDocument(uid, installationId).set(installationFields(installationId)).await()
  }

  override suspend fun removeCurrentInstallation() {
    val uid = auth.currentUser?.uid ?: return
    val installationId = getInstallationId()
    val document = installationDocument(uid, installationId)
    try {
      document.delete().awaitWriteConfirmation()
    } catch (exception: WriteNotConfirmedException) {
      // The delete stays queued on the device and would unregister it once online, although the
      // user stays signed in. Firestore sends queued writes in order, so registering again right
      // after it leaves the device registered. Not awaited: it is sent with the delete.
      document.set(installationFields(installationId))
      throw exception
    }
  }

  private fun installationFields(installationId: String): Map<String, Any> =
      mapOf(
          INSTALLATION_ID_FIELD to installationId,
          UPDATED_AT_FIELD to FieldValue.serverTimestamp(),
      )

  private fun installationDocument(uid: String, installationId: String) =
      firestore
          .collection(INSTALLATIONS_COLLECTION)
          .document(uid)
          .collection(USER_INSTALLATIONS_COLLECTION)
          .document(installationId)

  private companion object {
    const val INSTALLATIONS_COLLECTION = "notificationInstallations"
    const val USER_INSTALLATIONS_COLLECTION = "installations"
    const val INSTALLATION_ID_FIELD = "fid"
    const val UPDATED_AT_FIELD = "updatedAt"
  }
}
