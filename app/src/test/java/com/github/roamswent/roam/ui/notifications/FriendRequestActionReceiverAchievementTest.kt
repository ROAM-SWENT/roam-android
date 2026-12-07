// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.github.roamswent.roam.model.achievement.AchievementEvaluationResult
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.PendingAchievementEvaluationStore
import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.authentication.AuthenticatedUser
import com.github.roamswent.roam.model.friend.FriendRepository
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.spyk
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.delay
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FriendRequestActionReceiverAchievementTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val authRepository = mockk<AuthRepository>()
  private val friendRepository = mockk<FriendRepository>()
  private val achievementEvaluator = mockk<AchievementEvaluator>()
  private val pendingEvaluationStore = mockk<PendingAchievementEvaluationStore>()

  @Before
  fun setUp() {
    every { authRepository.currentUser() } returns
        AuthenticatedUser(RECIPIENT_UID, "Recipient", "recipient@example.com", true, false)

    mockkObject(FriendRequestNotifications)
    every { FriendRequestNotifications.cancel(any(), any()) } just Runs
    every { FriendRequestNotifications.showActionFailure(any(), any()) } just Runs

    coEvery { friendRepository.acceptFriendRequest(REQUEST_ID) } returns Unit
    coEvery { friendRepository.rejectFriendRequest(REQUEST_ID) } returns Unit
    coEvery { achievementEvaluator.evaluateAndUnlock() } returns
        AchievementEvaluationResult(emptyList(), emptyList())
    every { pendingEvaluationStore.markPending() } just Runs
    every { pendingEvaluationStore.clearPending() } just Runs
  }

  @After
  fun tearDown() {
    unmockkAll()
  }

  @Test
  fun onReceive_acceptCallsEvaluateAndUnlockClearsPendingAndCancelsNotification() {
    val pendingResult = mockk<BroadcastReceiver.PendingResult>(relaxed = true)
    val receiver = createReceiver(pendingResult)

    receiver.onReceive(context, validIntent("accept"))

    verify(timeout = 2_000) { pendingResult.finish() }
    coVerify(exactly = 1) { friendRepository.acceptFriendRequest(REQUEST_ID) }
    coVerify(exactly = 1) { achievementEvaluator.evaluateAndUnlock() }
    verify(exactly = 1) { pendingEvaluationStore.clearPending() }
    verify(exactly = 0) { pendingEvaluationStore.markPending() }
    verify(exactly = 1) { FriendRequestNotifications.cancel(context, REQUEST_ID) }
    verify(exactly = 0) { FriendRequestNotifications.showActionFailure(any(), any()) }
  }

  @Test
  fun onReceive_declineDoesNotCallEvaluateAndUnlock() {
    val pendingResult = mockk<BroadcastReceiver.PendingResult>(relaxed = true)
    val receiver = createReceiver(pendingResult)

    receiver.onReceive(context, validIntent("decline"))

    verify(timeout = 2_000) { pendingResult.finish() }
    coVerify(exactly = 1) { friendRepository.rejectFriendRequest(REQUEST_ID) }
    coVerify(exactly = 0) { achievementEvaluator.evaluateAndUnlock() }
    verify(exactly = 0) { pendingEvaluationStore.markPending() }
    verify(exactly = 0) { pendingEvaluationStore.clearPending() }
    verify(exactly = 1) { FriendRequestNotifications.cancel(context, REQUEST_ID) }
    verify(exactly = 0) { FriendRequestNotifications.showActionFailure(any(), any()) }
  }

  @Test
  fun onReceive_acceptSwallowsEvaluatorExceptionMarksPendingAndCancelsNotification() {
    coEvery { achievementEvaluator.evaluateAndUnlock() } throws
        IllegalStateException("evaluator failed")
    val pendingResult = mockk<BroadcastReceiver.PendingResult>(relaxed = true)
    val receiver = createReceiver(pendingResult)

    receiver.onReceive(context, validIntent("accept"))

    verify(timeout = 2_000) { pendingResult.finish() }
    coVerify(exactly = 1) { friendRepository.acceptFriendRequest(REQUEST_ID) }
    coVerify(exactly = 1) { achievementEvaluator.evaluateAndUnlock() }
    verify(exactly = 1) { pendingEvaluationStore.markPending() }
    verify(exactly = 0) { pendingEvaluationStore.clearPending() }
    verify(exactly = 1) { FriendRequestNotifications.cancel(context, REQUEST_ID) }
    verify(exactly = 0) { FriendRequestNotifications.showActionFailure(any(), any()) }
  }

  @Test
  fun onReceive_acceptSwallowsEvaluatorTimeoutMarksPendingAndCancelsNotification() {
    coEvery { achievementEvaluator.evaluateAndUnlock() } coAnswers
        {
          delay(1_000L)
          AchievementEvaluationResult(emptyList(), emptyList())
        }
    val pendingResult = mockk<BroadcastReceiver.PendingResult>(relaxed = true)
    val receiver = createReceiver(pendingResult, achievementEvaluationTimeoutMillis = 100L)

    receiver.onReceive(context, validIntent("accept"))

    verify(timeout = 2_000) { pendingResult.finish() }
    coVerify(exactly = 1) { friendRepository.acceptFriendRequest(REQUEST_ID) }
    coVerify(exactly = 1) { achievementEvaluator.evaluateAndUnlock() }
    verify(exactly = 1) { pendingEvaluationStore.markPending() }
    verify(exactly = 0) { pendingEvaluationStore.clearPending() }
    verify(exactly = 1) { FriendRequestNotifications.cancel(context, REQUEST_ID) }
    verify(exactly = 0) { FriendRequestNotifications.showActionFailure(any(), any()) }
  }

  @Test
  fun onReceive_acceptRethrowsExternalCancellationAndFinishesPendingResult() {
    coEvery { achievementEvaluator.evaluateAndUnlock() } throws
        kotlinx.coroutines.CancellationException("external cancel")
    val pendingResult = mockk<BroadcastReceiver.PendingResult>(relaxed = true)
    val receiver = createReceiver(pendingResult)

    receiver.onReceive(context, validIntent("accept"))

    verify(timeout = 2_000) { pendingResult.finish() }
    coVerify(exactly = 1) { friendRepository.acceptFriendRequest(REQUEST_ID) }
    coVerify(exactly = 1) { achievementEvaluator.evaluateAndUnlock() }
    verify(exactly = 0) { pendingEvaluationStore.markPending() }
    verify(exactly = 0) { pendingEvaluationStore.clearPending() }
    verify(exactly = 0) { FriendRequestNotifications.cancel(any(), any()) }
    verify(exactly = 0) { FriendRequestNotifications.showActionFailure(any(), any()) }
  }

  private fun createReceiver(
      pendingResult: BroadcastReceiver.PendingResult,
      achievementEvaluationTimeoutMillis: Long = 5_000L,
  ): FriendRequestActionReceiver =
      spyk(
              FriendRequestActionReceiver(
                  friendRepositoryFactory = { friendRepository },
                  achievementEvaluatorFactory = { achievementEvaluator },
                  pendingEvaluationStoreFactory = { pendingEvaluationStore },
                  achievementEvaluationTimeoutMillis = achievementEvaluationTimeoutMillis,
                  authRepositoryFactory = { authRepository },
              )
          )
          .also { every { it.goAsync() } returns pendingResult }

  private fun validIntent(action: String) =
      Intent().apply {
        putExtra(FriendRequestNotifications.EXTRA_REQUEST_ID, REQUEST_ID)
        putExtra(FriendRequestNotifications.EXTRA_RECIPIENT_UID, RECIPIENT_UID)
        putExtra(FriendRequestNotifications.EXTRA_ACTION, action)
      }

  private companion object {
    const val REQUEST_ID = "req-123"
    const val RECIPIENT_UID = "user-b"
  }
}
