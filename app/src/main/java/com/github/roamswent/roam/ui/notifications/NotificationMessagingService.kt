/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.ui.notifications

import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.authentication.AuthRepositoryFirebase
import com.github.roamswent.roam.model.notification.FirestoreNotificationInstallationRepository
import com.github.roamswent.roam.model.notification.NotificationInstallationRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Receives notification data pushes and refreshes this installation's registered FID. */
class NotificationMessagingService
internal constructor(
    private val authRepositoryFactory: () -> AuthRepository = { AuthRepositoryFirebase() },
    private val notificationInstallationRepositoryFactory:
        () -> NotificationInstallationRepository =
        {
          FirestoreNotificationInstallationRepository()
        },
) : FirebaseMessagingService() {
  /**
   * Default constructor required by the Android framework for [FirebaseMessagingService]
   * instantiation.
   */
  constructor() :
      this(
          authRepositoryFactory = { AuthRepositoryFirebase() },
          notificationInstallationRepositoryFactory = {
            FirestoreNotificationInstallationRepository()
          },
      )

  /** Persists refreshed FCM installation IDs so future pushes reach this installation. */
  override fun onRegistered(installationId: String) {
    if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return
    // Let this short write finish even if Android stops the service after the callback returns.
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        notificationInstallationRepositoryFactory().saveInstallationId(installationId)
      } catch (exception: Exception) {
        Log.e(TAG, "Could not save refreshed notification installation ID.", exception)
      }
    }
  }

  /** Converts supported data messages into local notifications with request actions. */
  override fun onMessageReceived(message: RemoteMessage) {
    val notification = FriendRequestNotificationData.from(message.data)
    val sharedMonument = MonumentShareNotificationData.from(message.data)
    if (notification == null && sharedMonument == null) {
      Log.w(TAG, "Ignoring an invalid or unsupported push notification.")
      return
    }
    val currentUid = authRepositoryFactory().currentUser()?.uid
    if (
        notification != null && !notification.isForAccount(currentUid) ||
            sharedMonument != null && !sharedMonument.isForAccount(currentUid)
    ) {
      Log.w(TAG, "Ignoring a notification registered to a different account.")
      return
    }
    if (notification != null) {
      FriendRequestNotifications.showFriendRequest(this, notification)
    } else {
      MonumentShareNotifications.show(this, checkNotNull(sharedMonument))
    }
  }

  private companion object {
    const val TAG = "NotificationMessaging"
  }
}
