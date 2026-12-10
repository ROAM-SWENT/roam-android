// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ServerWriteTest {
  private val online = NetworkStatus { true }
  private val offline = NetworkStatus { false }

  @Test
  fun offlineWriteIsNotRun() = runTest {
    var ran = false

    val result = offline.runServerWrite { ran = true }

    assertEquals(ServerWriteResult.Offline, result)
    assertFalse(ran)
  }

  @Test
  fun confirmedWriteReturnsItsValue() = runTest {
    assertEquals(ServerWriteResult.Done(42), online.runServerWrite { 42 })
  }

  @Test
  fun unconfirmedWriteIsReportedAsNotConfirmed() = runTest {
    val result = online.runServerWrite<Unit> { throw WriteNotConfirmedException() }

    assertEquals(ServerWriteResult.NotConfirmed, result)
  }

  @Test
  fun unconfirmedWriteWrappedByARepositoryIsStillRecognized() = runTest {
    val result =
        online.runServerWrite<Unit> {
          throw IllegalStateException(
              "outer",
              RuntimeException("middle", WriteNotConfirmedException()),
          )
        }

    assertEquals(ServerWriteResult.NotConfirmed, result)
  }

  @Test
  fun failedWriteKeepsItsError() = runTest {
    val error = IllegalStateException("permission denied")

    val result = online.runServerWrite<Unit> { throw error }

    assertTrue(result is ServerWriteResult.Failed)
    assertSame(error, (result as ServerWriteResult.Failed).error)
  }

  @Test
  fun cancellationIsNotReportedAsAFailure() = runTest {
    try {
      online.runServerWrite<Unit> { throw CancellationException("left the screen") }
      fail("Cancellation must propagate")
    } catch (expected: CancellationException) {
      assertEquals("left the screen", expected.message)
    }
  }

  @Test
  fun connectionIsCheckedWhenTheWriteStarts() = runTest {
    var isOnline = false
    val status = NetworkStatus { isOnline }

    assertEquals(ServerWriteResult.Offline, status.runServerWrite { 1 })
    isOnline = true
    assertEquals(ServerWriteResult.Done(1), status.runServerWrite { 1 })
  }
}
