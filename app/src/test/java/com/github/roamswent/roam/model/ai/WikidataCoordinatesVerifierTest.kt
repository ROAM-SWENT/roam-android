// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.ai

import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.NearbyLandmarkException
import com.github.roamswent.roam.model.nearby.SparqlTransport
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WikidataCoordinatesVerifierTest {

  /** Eiffel Tower, as stored on Wikidata (longitude first). */
  private val eiffelWkt = "Point(2.294479 48.858296)"

  /** About 300 m from the Eiffel Tower, at the Pont d'Iéna end of the Champ de Mars. */
  private val nearEiffel = Coordinates(48.8612, 2.2930)

  /** Lausanne, far from Paris. */
  private val lausanne = Coordinates(46.5191, 6.5668)

  private val queries = mutableListOf<String>()

  private fun transport(answer: suspend () -> String) = SparqlTransport { sparql ->
    queries += sparql
    answer()
  }

  private fun results(vararg wkt: String): String =
      wkt.joinToString(prefix = """{"results":{"bindings":[""", postfix = "]}}") {
        """{"coordinates":{"type":"literal","value":"$it"}}"""
      }

  @Test
  fun keepsAQidWhoseCoordinatesAreNearThePosition() = runTest {
    val verifier = WikidataCoordinatesVerifier(transport { results(eiffelWkt) })

    assertEquals("Q243", verifier.verify("Q243", nearEiffel))
  }

  @Test
  fun keepsAQidWhenAnyOfItsCoordinatesIsNear() = runTest {
    val verifier = WikidataCoordinatesVerifier(transport { results("Point(6.6 46.5)", eiffelWkt) })

    assertEquals("Q243", verifier.verify("Q243", nearEiffel))
  }

  @Test
  fun rejectsAQidWhoseCoordinatesAreTooFarAway() = runTest {
    val verifier = WikidataCoordinatesVerifier(transport { results(eiffelWkt) })

    assertNull(verifier.verify("Q243", lausanne))
  }

  @Test
  fun rejectsAQidJustBeyondTheProximityThreshold() = runTest {
    // About 1.1 km north of the Eiffel Tower's Wikidata position.
    val verifier = WikidataCoordinatesVerifier(transport { results(eiffelWkt) })

    assertNull(verifier.verify("Q243", Coordinates(48.8682, 2.294479)))
  }

  @Test
  fun rejectsAnItemWithoutCoordinatesOrThatDoesNotExist() = runTest {
    // Wikidata answers an empty result both for an item without P625 and for a missing item.
    val verifier = WikidataCoordinatesVerifier(transport { results() })

    assertNull(verifier.verify("Q999999999", nearEiffel))
  }

  @Test
  fun rejectsUnusableResponses() = runTest {
    listOf(
            "not json",
            "[]",
            """{"results":{}}""",
            """{"results":{"bindings":[{"coordinates":{"value":42}}]}}""",
            """{"results":{"bindings":[{"other":{"value":"$eiffelWkt"}}]}}""",
            results("Point(not a point)"),
            results("Point(200 100)"),
            // A point on another globe, such as Mars, is written with the globe's IRI first.
            results("<http://www.wikidata.org/entity/Q111> $eiffelWkt"),
        )
        .forEach { raw ->
          val verifier = WikidataCoordinatesVerifier(transport { raw })
          assertNull("expected null for $raw", verifier.verify("Q243", nearEiffel))
        }
  }

  @Test
  fun rejectsWhenTheRequestFails() = runTest {
    listOf(
            NearbyLandmarkException.Network(IOException("offline")),
            NearbyLandmarkException.ServiceUnavailable("HTTP 503"),
            NearbyLandmarkException.InvalidResponse("HTTP 404"),
            IllegalStateException("unexpected"),
        )
        .forEach { error ->
          val verifier = WikidataCoordinatesVerifier(transport { throw error })
          assertNull("expected null for $error", verifier.verify("Q243", nearEiffel))
        }
  }

  @Test
  fun rejectsWhenWikidataDoesNotAnswerInTime() = runTest {
    val verifier = WikidataCoordinatesVerifier(transport { awaitCancellation() })

    assertNull(verifier.verify("Q243", nearEiffel))
    assertEquals(WikidataCoordinatesVerifier.TIMEOUT_MILLIS, testScheduler.currentTime)
  }

  @Test
  fun propagatesCancellation() = runTest {
    val verifier =
        WikidataCoordinatesVerifier(transport { throw CancellationException("scan cancelled") })

    val error = runCatching { verifier.verify("Q243", nearEiffel) }.exceptionOrNull()

    assertTrue(error is CancellationException)
  }

  @Test
  fun rejectsAMalformedQidWithoutAnyRequest() = runTest {
    val verifier = WikidataCoordinatesVerifier(transport { results(eiffelWkt) })

    listOf("q243", " Q243", "Q0243", "Q243 } ?x ?y ?z {").forEach {
      assertNull("expected null for $it", verifier.verify(it, nearEiffel))
    }
    assertTrue(queries.isEmpty())
  }

  @Test
  fun sendsOnlyTheQidNeverThePosition() = runTest {
    WikidataCoordinatesVerifier(transport { results(eiffelWkt) }).verify("Q243", nearEiffel)

    val query = queries.single()
    assertTrue(query.contains("wd:Q243 wdt:P625 ?coordinates"))
    assertFalse(query.contains("48.86"))
    assertFalse(query.contains("2.29"))
  }

  @Test
  fun queryRefusesAnInvalidQid() {
    assertThrows(IllegalArgumentException::class.java) {
      WikidataCoordinatesVerifier.query("Q1 } DELETE {")
    }
  }
}
