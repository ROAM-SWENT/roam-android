// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.network

import kotlinx.coroutines.CancellationException

/** How long a write waits for the server to confirm it before it is reported as not confirmed. */
const val WRITE_CONFIRMATION_TIMEOUT_MILLIS = 10_000L

/**
 * The server did not confirm a write in time. The write is already stored on the device, and
 * Firestore sends it once the connection returns, so the change is delayed rather than lost.
 */
class WriteNotConfirmedException :
    Exception("The server did not confirm the write in time; it is sent once back online.")

/** Outcome of a write that needs the server, as [runServerWrite] reports it. */
sealed interface ServerWriteResult<out T> {
  /** The server confirmed the write, which returned [value]. */
  data class Done<out T>(val value: T) : ServerWriteResult<T>

  /** The device was offline, so nothing was written. */
  data object Offline : ServerWriteResult<Nothing>

  /**
   * The write is stored on the device and is sent once back online: see
   * [WriteNotConfirmedException].
   */
  data object NotConfirmed : ServerWriteResult<Nothing>

  /** The write failed with [error]. */
  data class Failed(val error: Exception) : ServerWriteResult<Nothing>
}

/**
 * Runs [write] only when the device is online, and tells apart a write that was refused offline,
 * one the server did not confirm in time, and one that failed. A [WriteNotConfirmedException] is
 * recognized even when a repository wraps it in its own exception.
 *
 * @param write the write; it throws [WriteNotConfirmedException] when the server does not confirm
 *   it.
 * @return the outcome of the write.
 */
suspend fun <T> NetworkStatus.runServerWrite(write: suspend () -> T): ServerWriteResult<T> {
  if (!isOnline()) return ServerWriteResult.Offline
  return try {
    ServerWriteResult.Done(write())
  } catch (exception: CancellationException) {
    throw exception
  } catch (exception: Exception) {
    if (exception.isWriteNotConfirmed()) ServerWriteResult.NotConfirmed
    else ServerWriteResult.Failed(exception)
  }
}

private fun Throwable.isWriteNotConfirmed(): Boolean =
    generateSequence(this) { it.cause }.any { it is WriteNotConfirmedException }
