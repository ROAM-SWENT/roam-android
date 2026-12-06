/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.ui.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.DefaultAchievementEvaluatorProvider
import com.github.roamswent.roam.model.achievement.PendingAchievementEvaluationStore
import com.github.roamswent.roam.model.achievement.SharedPreferencesPendingAchievementEvaluationStore
import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.authentication.AuthRepositoryFirebase
import com.github.roamswent.roam.model.friend.FirestoreFriendRepository
import com.github.roamswent.roam.model.friend.FriendRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** Applies Accept or Decline from an Android notification action. */
class FriendRequestActionReceiver
internal constructor(
    private val friendRepositoryFactory: () -> FriendRepository = { FirestoreFriendRepository() },
    private val achievementEvaluatorFactory: () -> AchievementEvaluator = {
      DefaultAchievementEvaluatorProvider().evaluator()
    },
    private val pendingEvaluationStoreFactory: (Context) -> PendingAchievementEvaluationStore = {
      SharedPreferencesPendingAchievementEvaluationStore(it)
    },
    private val achievementEvaluationTimeoutMillis: Long = ACHIEVEMENT_EVALUATION_TIMEOUT_MILLIS,
    private val authRepositoryFactory: () -> AuthRepository = { AuthRepositoryFirebase() },
) : BroadcastReceiver() {
  /**
   * Default constructor required by the Android framework for [BroadcastReceiver] instantiation.
   */
  constructor() :
      this(
          friendRepositoryFactory = { FirestoreFriendRepository() },
          achievementEvaluatorFactory = { DefaultAchievementEvaluatorProvider().evaluator() },
          pendingEvaluationStoreFactory = {
            SharedPreferencesPendingAchievementEvaluationStore(it)
          },
          achievementEvaluationTimeoutMillis = ACHIEVEMENT_EVALUATION_TIMEOUT_MILLIS,
          authRepositoryFactory = { AuthRepositoryFirebase() },
      )

  /**
   * Completes the authenticated repository operation off the main thread.
   *
   * goAsync keeps the receiver alive while Firestore completes; failures leave a notification that
   * routes the user to Friends so the request can be handled in the app.
   */
  override fun onReceive(context: Context, intent: Intent) {
    val requestId =
        intent
            .getStringExtra(FriendRequestNotifications.EXTRA_REQUEST_ID)
            ?.takeIf(String::isNotBlank)
    val recipientUid =
        intent
            .getStringExtra(FriendRequestNotifications.EXTRA_RECIPIENT_UID)
            ?.takeIf(String::isNotBlank)
    val action =
        FriendRequestAction.from(intent.getStringExtra(FriendRequestNotifications.EXTRA_ACTION))
    if (requestId == null || recipientUid == null || action == null) {
      Log.w(TAG, "Ignoring an invalid friend-request notification action.")
      return
    }
    if (authRepositoryFactory().currentUser()?.uid != recipientUid) {
      Log.w(TAG, "Ignoring a notification action for a different account.")
      FriendRequestNotifications.cancel(context, requestId)
      return
    }

    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val repository = friendRepositoryFactory()
        when (action) {
          FriendRequestAction.ACCEPT -> {
            repository.acceptFriendRequest(requestId)
            val pendingStore = pendingEvaluationStoreFactory(context)
            try {
              withTimeout(achievementEvaluationTimeoutMillis) {
                achievementEvaluatorFactory().evaluateAndUnlock()
              }
              pendingStore.clearPending()
            } catch (exception: TimeoutCancellationException) {
              pendingStore.markPending()
              Log.w(
                  TAG,
                  "Achievement evaluation timed out after accepting friend request.",
                  exception,
              )
            } catch (exception: CancellationException) {
              throw exception
            } catch (exception: Exception) {
              pendingStore.markPending()
              Log.w(TAG, "Achievement evaluation failed after accepting friend request.", exception)
            }
          }
          FriendRequestAction.DECLINE -> repository.rejectFriendRequest(requestId)
        }
        FriendRequestNotifications.cancel(context, requestId)
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Log.e(TAG, "Could not process friend-request notification action.", exception)
        FriendRequestNotifications.showActionFailure(context, requestId)
      } finally {
        pendingResult.finish()
      }
    }
  }

  private companion object {
    const val TAG = "FriendRequestAction"
    const val ACHIEVEMENT_EVALUATION_TIMEOUT_MILLIS = 5_000L
  }
}
