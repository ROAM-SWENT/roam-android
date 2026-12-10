// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.firestore

import com.github.roamswent.roam.model.network.WRITE_CONFIRMATION_TIMEOUT_MILLIS
import com.github.roamswent.roam.model.network.WriteNotConfirmedException
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WriteConfirmationTest {

  @Test
  fun confirmedWriteReturns() = runTest {
    // A write task completes with null: it must not be taken for a timeout.
    val result = runCatching { Tasks.forResult<Void>(null).awaitWriteConfirmation() }

    assertTrue(result.isSuccess)
  }

  @Test
  fun writeTheServerNeverConfirmsFailsAfterTheTimeout() = runTest {
    val pending = TaskCompletionSource<Void>().task
    val result = async { runCatching { pending.awaitWriteConfirmation() } }

    advanceTimeBy(WRITE_CONFIRMATION_TIMEOUT_MILLIS - 1)
    runCurrent()
    assertFalse(result.isCompleted)

    advanceTimeBy(2)
    runCurrent()
    assertTrue(result.await().exceptionOrNull() is WriteNotConfirmedException)
  }

  @Test
  fun writeConfirmedBeforeTheTimeoutReturns() = runTest {
    val source = TaskCompletionSource<Void>()
    val result = async { runCatching { source.task.awaitWriteConfirmation(timeoutMillis = 1_000) } }

    advanceTimeBy(500)
    source.setResult(null)
    runCurrent()

    assertTrue(result.await().isSuccess)
  }

  @Test
  fun rejectedWriteKeepsItsError() = runTest {
    val error = IllegalStateException("permission denied")

    val thrown = runCatching { Tasks.forException<Void>(error).awaitWriteConfirmation() }

    // Coroutines may hand back a copy of the exception with a recovered stack trace.
    val rethrown = thrown.exceptionOrNull()
    assertTrue(rethrown is IllegalStateException)
    assertEquals(error.message, rethrown?.message)
  }

  @Test
  fun cancelledWriteIsACancellationNotATimeout() = runTest {
    val thrown = runCatching { Tasks.forCanceled<Void>().awaitWriteConfirmation() }

    val error = thrown.exceptionOrNull()
    assertTrue(error is CancellationException)
    assertFalse(error is WriteNotConfirmedException)
    assertEquals(0L, testScheduler.currentTime)
  }
}
