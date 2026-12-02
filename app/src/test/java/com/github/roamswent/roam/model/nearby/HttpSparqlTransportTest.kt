// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.nearby

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLDecoder
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class HttpSparqlTransportTest {

  private val endpoint = URL("https://query.example.org/sparql")

  @Test
  fun postsTheQueryAndReturnsTheBody() = runTest {
    val connection = FakeConnection(status = 200, body = """{"results": {"bindings": []}}""")

    val body = transport(connection).query("SELECT ?x WHERE { ?x ?p \"é & ü\" }")

    assertEquals("""{"results": {"bindings": []}}""", body)
    assertEquals(
        "SELECT ?x WHERE { ?x ?p \"é & ü\" }",
        URLDecoder.decode(connection.sentBody().removePrefix("query="), "UTF-8"),
    )
    verify { connection.mock.requestMethod = "POST" }
    verify { connection.mock.doOutput = true }
    verify { connection.mock.disconnect() }
  }

  @Test
  fun identifiesItselfAndAsksForSparqlJson() = runTest {
    val connection = FakeConnection(status = 200, body = "{}")

    transport(connection, userAgent = "RoamAndroid/1.0 (https://example.org)").query("Q")

    verify {
      connection.mock.setRequestProperty("User-Agent", "RoamAndroid/1.0 (https://example.org)")
    }
    verify { connection.mock.setRequestProperty("Accept", "application/sparql-results+json") }
    verify {
      connection.mock.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
    }
  }

  @Test
  fun setsTimeouts() = runTest {
    val connection = FakeConnection(status = 200, body = "{}")

    transport(connection).query("Q")

    verify { connection.mock.connectTimeout = HttpSparqlTransport.CONNECT_TIMEOUT_MS }
    verify { connection.mock.readTimeout = HttpSparqlTransport.READ_TIMEOUT_MS }
  }

  @Test
  fun mapsRateLimitingAndServerErrorsToServiceUnavailable() = runTest {
    listOf(429, 500, 502, 503, 504).forEach { status ->
      val connection = FakeConnection(status = status)

      val error = failure { transport(connection).query("Q") }

      assertTrue("$status", error is NearbyLandmarkException.ServiceUnavailable)
      assertTrue(error.message!!.contains("$status"))
      verify { connection.mock.disconnect() }
    }
  }

  @Test
  fun mapsOtherStatusesToInvalidResponse() = runTest {
    listOf(204, 301, 400, 403, 404).forEach { status ->
      val error = failure { transport(FakeConnection(status = status)).query("Q") }

      assertTrue("$status", error is NearbyLandmarkException.InvalidResponse)
    }
  }

  @Test
  fun mapsTimeoutsToServiceUnavailable() = runTest {
    val connection = FakeConnection(status = 200)
    every { connection.mock.responseCode } throws SocketTimeoutException("slow")

    val error = failure { transport(connection).query("Q") }

    assertTrue(error is NearbyLandmarkException.ServiceUnavailable)
    verify { connection.mock.disconnect() }
  }

  @Test
  fun mapsConnectionFailuresToNetwork() = runTest {
    val connection = FakeConnection(status = 200)
    val offline = UnknownHostException("query.example.org")
    every { connection.mock.outputStream } throws offline

    val error = failure { transport(connection).query("Q") }

    assertTrue(error is NearbyLandmarkException.Network)
    assertSame(offline, error.cause)
    verify { connection.mock.disconnect() }
  }

  @Test
  fun mapsFailuresToOpenAConnectionToNetwork() = runTest {
    val transport =
        HttpSparqlTransport(
            userAgent = "test",
            endpoint = endpoint,
            openConnection = { throw IOException("no route") },
            ioDispatcher = Dispatchers.Unconfined,
        )

    assertTrue(failure { transport.query("Q") } is NearbyLandmarkException.Network)
  }

  @Test
  fun acceptsABodyUpToTheLimit() = runTest {
    val body = "x".repeat(HttpSparqlTransport.MAX_RESPONSE_BYTES)

    assertEquals(body.length, transport(FakeConnection(200, body)).query("Q").length)
  }

  @Test
  fun rejectsAnOversizedBody() = runTest {
    val body = "x".repeat(HttpSparqlTransport.MAX_RESPONSE_BYTES + 1)
    val connection = FakeConnection(200, body)

    val error = failure { transport(connection).query("Q") }

    assertTrue(error is NearbyLandmarkException.InvalidResponse)
    verify { connection.mock.disconnect() }
  }

  @Test
  fun queriesTheGivenEndpoint() = runTest {
    var opened: URL? = null
    val connection = FakeConnection(status = 200, body = "{}")
    HttpSparqlTransport(
            userAgent = "test",
            endpoint = endpoint,
            openConnection = {
              opened = it
              connection.mock
            },
            ioDispatcher = Dispatchers.Unconfined,
        )
        .query("Q")

    assertEquals(endpoint, opened)
  }

  @Test
  fun defaultsToTheWikidataV2Endpoint() {
    assertEquals(
        "https://query-next.wikidata.org/sparql",
        WikidataNearbyLandmarkRepository.ENDPOINT,
    )
  }

  private fun transport(connection: FakeConnection, userAgent: String = "test") =
      HttpSparqlTransport(
          userAgent = userAgent,
          endpoint = endpoint,
          openConnection = { connection.mock },
          ioDispatcher = Dispatchers.Unconfined,
      )

  private suspend fun failure(block: suspend () -> Unit): NearbyLandmarkException {
    try {
      block()
    } catch (e: NearbyLandmarkException) {
      return e
    }
    fail("Expected a NearbyLandmarkException")
    throw AssertionError()
  }

  /** A mocked connection answering [status] with [body], recording what is written to it. */
  private class FakeConnection(status: Int, body: String = "") {
    private val sent = ByteArrayOutputStream()
    val mock: HttpURLConnection = mockk(relaxed = true)

    init {
      every { mock.outputStream } returns sent
      every { mock.responseCode } returns status
      every { mock.inputStream } returns ByteArrayInputStream(body.toByteArray())
    }

    fun sentBody(): String = sent.toString("UTF-8")
  }
}
