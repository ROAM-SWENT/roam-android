// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.nearby

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** Sends a SPARQL query to a query service and returns its raw JSON results, without parsing. */
internal fun interface SparqlTransport {

  /** @throws NearbyLandmarkException when no usable answer is received. */
  suspend fun query(sparql: String): String
}

/**
 * Sends SPARQL queries over HTTPS with a POST form, as the SPARQL protocol allows, on
 * [ioDispatcher].
 *
 * Every request carries [userAgent], which Wikimedia requires to identify the client. Failures are
 * mapped to [NearbyLandmarkException]: no connection to [NearbyLandmarkException.Network]; a
 * timeout, HTTP 429 (rate limited) or a 5xx status to [NearbyLandmarkException.ServiceUnavailable];
 * any other status or an oversized body to [NearbyLandmarkException.InvalidResponse]. Nothing is
 * retried here. Cancelling the caller interrupts the request.
 */
internal class HttpSparqlTransport(
    private val userAgent: String,
    private val endpoint: URL = URL(WikidataNearbyLandmarkRepository.ENDPOINT),
    private val openConnection: (URL) -> HttpURLConnection = {
      it.openConnection() as HttpURLConnection
    },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SparqlTransport {

  override suspend fun query(sparql: String): String =
      runInterruptible(ioDispatcher) { send(sparql) }

  private fun send(sparql: String): String {
    val connection =
        try {
          openConnection(endpoint)
        } catch (e: IOException) {
          throw NearbyLandmarkException.Network(e)
        }
    try {
      connection.requestMethod = "POST"
      connection.connectTimeout = CONNECT_TIMEOUT_MS
      connection.readTimeout = READ_TIMEOUT_MS
      connection.doOutput = true
      connection.setRequestProperty("User-Agent", userAgent)
      connection.setRequestProperty("Accept", "application/sparql-results+json")
      connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
      val form = "query=" + URLEncoder.encode(sparql, Charsets.UTF_8.name())
      connection.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
      val status = connection.responseCode
      return when {
        status == HttpURLConnection.HTTP_OK ->
            connection.inputStream.use { it.readCapped() }.toString(Charsets.UTF_8.name())
        status == HTTP_TOO_MANY_REQUESTS || status in 500..599 ->
            throw NearbyLandmarkException.ServiceUnavailable(
                "Landmark source answered HTTP $status"
            )
        else -> throw NearbyLandmarkException.InvalidResponse("Unexpected HTTP status $status")
      }
    } catch (e: SocketTimeoutException) {
      throw NearbyLandmarkException.ServiceUnavailable("Landmark source timed out", e)
    } catch (e: IOException) {
      throw NearbyLandmarkException.Network(e)
    } finally {
      connection.disconnect()
    }
  }

  /** Reads the whole body, refusing anything larger than [MAX_RESPONSE_BYTES]. */
  private fun InputStream.readCapped(): ByteArrayOutputStream {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(BUFFER_BYTES)
    while (true) {
      val read = read(buffer)
      if (read < 0) return output
      if (output.size() + read > MAX_RESPONSE_BYTES) {
        throw NearbyLandmarkException.InvalidResponse("Response is larger than expected")
      }
      output.write(buffer, 0, read)
    }
  }

  companion object {
    /** Time allowed to connect, in milliseconds. */
    const val CONNECT_TIMEOUT_MS = 10_000

    /** Time allowed between two reads of the answer, in milliseconds. */
    const val READ_TIMEOUT_MS = 20_000

    /** Largest accepted answer. A full answer of 40 landmarks is about 25 KB. */
    const val MAX_RESPONSE_BYTES = 1_000_000

    private const val HTTP_TOO_MANY_REQUESTS = 429
    private const val BUFFER_BYTES = 8_192
  }
}
