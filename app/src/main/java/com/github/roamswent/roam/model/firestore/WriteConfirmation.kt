// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.firestore

import com.github.roamswent.roam.model.network.WRITE_CONFIRMATION_TIMEOUT_MILLIS
import com.github.roamswent.roam.model.network.WriteNotConfirmedException
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Waits for the server to confirm this Firestore write. Offline, Firestore stores the write on the
 * device at once but only completes its task when the server answers, which can take until the
 * connection returns; this stops waiting after [timeoutMillis] instead. The write stays queued.
 *
 * @param timeoutMillis how long to wait for the server.
 * @throws WriteNotConfirmedException when the server does not answer in time.
 */
suspend fun Task<*>.awaitWriteConfirmation(
    timeoutMillis: Long = WRITE_CONFIRMATION_TIMEOUT_MILLIS
) {
  // A write task completes with null, so the block returns Unit to tell success from a timeout.
  withTimeoutOrNull(timeoutMillis) { await().let {} } ?: throw WriteNotConfirmedException()
}
