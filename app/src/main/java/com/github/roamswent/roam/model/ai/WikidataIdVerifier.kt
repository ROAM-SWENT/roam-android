// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.ai

import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.ProximityPolicy
import com.github.roamswent.roam.model.monument.WikidataId
import com.github.roamswent.roam.model.nearby.HttpSparqlTransport
import com.github.roamswent.roam.model.nearby.SparqlTransport
import com.github.roamswent.roam.model.nearby.WikidataLandmarkParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Checks a Wikidata QID suggested by the AI against a source the AI does not control. */
fun interface WikidataIdVerifier {

  /**
   * Returns [wikidataId] when it is confirmed to name a place near [position], or null when it is
   * not confirmed or cannot be checked. Only cancellation is thrown.
   */
  suspend fun verify(wikidataId: String, position: Coordinates): String?
}

/**
 * Confirms a QID when one of the item's Wikidata coordinates (P625) lies within
 * [ProximityPolicy.MAX_DISTANCE_METERS] of the position it is compared with.
 *
 * Data flow and privacy: the request sends Wikidata only the QID; the position never leaves the
 * device, as the distance is computed here. The check is conservative: a malformed QID, an item
 * that does not exist or has no coordinates, a position too far away, an unusable response, a
 * failed request, or no answer within [timeoutMillis] all give null. Nothing is retried.
 */
class WikidataCoordinatesVerifier
internal constructor(
    private val transport: SparqlTransport,
    private val timeoutMillis: Long = TIMEOUT_MILLIS,
) : WikidataIdVerifier {

  /** Creates a verifier that asks the Wikidata Query Service, identifying itself as [userAgent]. */
  constructor(userAgent: String) : this(HttpSparqlTransport(userAgent))

  override suspend fun verify(wikidataId: String, position: Coordinates): String? {
    val qid = WikidataId.parseOrNull(wikidataId) ?: return null
    val json =
        try {
          withTimeoutOrNull(timeoutMillis) { transport.query(query(qid)) }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          null
        } ?: return null
    return qid.takeIf { coordinatesIn(json).any { ProximityPolicy.isNear(position, it) } }
  }

  companion object {
    /** Longest wait for Wikidata, in milliseconds, so a slow answer barely delays the scan. */
    const val TIMEOUT_MILLIS = 2_000L

    /** Most coordinates read for one item; a monument rarely has more than one or two. */
    private const val MAX_COORDINATES = 10

    /**
     * The SPARQL query for the coordinates of [qid], which must already be a valid QID, so nothing
     * else can reach the query text.
     */
    internal fun query(qid: String): String {
      require(WikidataId.isValid(qid)) { "Invalid QID" }
      return """
          |PREFIX wd: <http://www.wikidata.org/entity/>
          |PREFIX wdt: <http://www.wikidata.org/prop/direct/>
          |SELECT ?coordinates WHERE { wd:$qid wdt:P625 ?coordinates . }
          |LIMIT $MAX_COORDINATES
          """
          .trimMargin()
    }

    /**
     * The coordinates in the SPARQL JSON results [json]. Malformed JSON, a missing
     * `results.bindings` array or an unusable row gives no coordinates rather than an error. Points
     * on another globe, written with a globe IRI before `Point(...)`, are not read.
     */
    internal fun coordinatesIn(json: String): List<Coordinates> {
      val root =
          try {
            Json.parseToJsonElement(json)
          } catch (e: IllegalArgumentException) {
            return emptyList()
          }
      val bindings =
          ((root as? JsonObject)?.get("results") as? JsonObject)?.get("bindings") as? JsonArray
              ?: return emptyList()
      return bindings.take(MAX_COORDINATES).mapNotNull { row ->
        val binding = (row as? JsonObject)?.get("coordinates") as? JsonObject
        val wkt = (binding?.get("value") as? JsonPrimitive)?.takeIf { it.isString }?.content
        wkt?.let(WikidataLandmarkParser::parsePoint)
      }
    }
  }
}
