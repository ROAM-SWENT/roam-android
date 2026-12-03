// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.nearby

import com.github.roamswent.roam.model.location.Coordinates
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class WikidataNearbyLandmarkRepositoryTest {

  private val center = Coordinates(48.858372, 2.294481)

  @Test
  fun sendsTheLandmarkQueryForTheCoarsenedCenterInTheDeviceLanguage() = runTest {
    val queries = mutableListOf<String>()
    val repository =
        WikidataNearbyLandmarkRepository(
            transport = {
              queries += it
              EMPTY_RESULTS
            },
            language = { "fr" },
        )

    repository.landmarksAround(center)

    assertEquals(listOf(WikidataLandmarkQuery.build(center, "fr")), queries)
    assertTrue(queries.single().contains("Point(2.294 48.858)"))
  }

  @Test
  fun returnsTheParsedLandmarks() = runTest {
    val repository =
        WikidataNearbyLandmarkRepository(
            transport = {
              """
              |{"results": {"bindings": [{
              |"item": {"value": "http://www.wikidata.org/entity/Q243"},
              |"name": {"value": "tour Eiffel"},
              |"coordinates": {"value": "POINT(2.294479 48.858296)"},
              |"description": {"value": "tour de fer puddlé"}}]}}
              """
                  .trimMargin()
            },
            language = { "fr" },
        )

    assertEquals(
        listOf(
            NearbyLandmark(
                "Q243",
                "tour Eiffel",
                Coordinates(48.858296, 2.294479),
                "tour de fer puddlé",
            )
        ),
        repository.landmarksAround(center),
    )
  }

  @Test
  fun returnsAnEmptyListWhenNothingIsNearby() = runTest {
    val repository = WikidataNearbyLandmarkRepository(transport = { EMPTY_RESULTS })

    assertEquals(emptyList<NearbyLandmark>(), repository.landmarksAround(center))
  }

  @Test
  fun passesTransportFailuresThrough() = runTest {
    val failure = NearbyLandmarkException.ServiceUnavailable("HTTP 429")
    val repository = WikidataNearbyLandmarkRepository(transport = { throw failure })

    assertSame(failure, failureOf { repository.landmarksAround(center) })
  }

  @Test
  fun wrapsUnexpectedFailures() = runTest {
    val unexpected = IllegalStateException("boom")
    val repository = WikidataNearbyLandmarkRepository(transport = { throw unexpected })

    val error = failureOf { repository.landmarksAround(center) }

    assertTrue(error is NearbyLandmarkException.ServiceUnavailable)
    assertSame(unexpected, error.cause)
  }

  @Test
  fun rethrowsCancellation() = runTest {
    val repository =
        WikidataNearbyLandmarkRepository(transport = { throw CancellationException("stop") })

    try {
      repository.landmarksAround(center)
      fail("Expected cancellation")
    } catch (e: CancellationException) {
      assertEquals("stop", e.message)
    }
  }

  @Test
  fun rejectsBodiesThatAreNotSparqlResults() = runTest {
    val repository = WikidataNearbyLandmarkRepository(transport = { "<html>oops</html>" })

    assertTrue(
        failureOf { repository.landmarksAround(center) } is NearbyLandmarkException.InvalidResponse
    )
  }

  @Test
  fun buildsAUserAgentNamingTheAppVersionAndProject() {
    assertEquals(
        "RoamAndroid/1.0 (https://github.com/ROAM-SWENT/roam-android)",
        WikidataNearbyLandmarkRepository.userAgent("1.0"),
    )
    assertEquals(
        "RoamAndroid/2.3.1-debug (https://github.com/ROAM-SWENT/roam-android)",
        WikidataNearbyLandmarkRepository.userAgent("2.3.1-debug"),
    )
  }

  @Test
  fun writesAMissingOrUnusualVersionAsUnknown() {
    listOf(null, "", " ", "1.0 (evil)", "a\nb", "x".repeat(33)).forEach {
      assertEquals(
          "RoamAndroid/unknown (https://github.com/ROAM-SWENT/roam-android)",
          WikidataNearbyLandmarkRepository.userAgent(it),
      )
    }
  }

  @Test
  fun opensAConnectionOnlyWhenSearching() = runTest {
    // Same HTTP transport as the public constructor, with only the connection counted.
    var openedConnections = 0
    val repository =
        WikidataNearbyLandmarkRepository(
            HttpSparqlTransport(
                userAgent = WikidataNearbyLandmarkRepository.userAgent("1.0"),
                openConnection = {
                  openedConnections++
                  throw IOException("offline")
                },
            )
        )

    assertEquals(0, openedConnections)

    assertTrue(failureOf { repository.landmarksAround(center) } is NearbyLandmarkException.Network)
    assertEquals(1, openedConnections)
  }

  private suspend fun failureOf(block: suspend () -> Unit): NearbyLandmarkException {
    try {
      block()
    } catch (e: NearbyLandmarkException) {
      return e
    }
    fail("Expected a NearbyLandmarkException")
    throw AssertionError()
  }

  private companion object {
    const val EMPTY_RESULTS = """{"results": {"bindings": []}}"""
  }
}
