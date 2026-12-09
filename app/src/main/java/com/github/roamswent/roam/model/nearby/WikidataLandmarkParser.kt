// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.nearby

import com.github.roamswent.roam.model.location.Coordinates
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Reads the SPARQL JSON results of [WikidataLandmarkQuery] into landmarks.
 *
 * A response without a `results.bindings` array is rejected. Inside it, a row that cannot be used
 * (an item that is not a Wikidata entity, a missing or blank name, a missing or invalid position)
 * is skipped, so one bad entry never hides the others. Rows are kept in the order received, the
 * first row of an id wins, and at most [NearbySearchPolicy.MAX_RESULTS] landmarks are returned.
 */
internal object WikidataLandmarkParser {

  /**
   * Canonical RDF IRI prefix of Wikidata items, as written in SPARQL results. It is an identifier
   * compared with strings, never a URL that is fetched, and Wikidata defines it with `http`: using
   * `https` here would reject every result. Requests themselves go to the HTTPS
   * [WikidataNearbyLandmarkRepository.ENDPOINT].
   */
  private const val ENTITY_PREFIX =
      "http://www.wikidata.org/entity/" // NOSONAR: RDF IRI, not a request

  private const val NUMBER = """[-+]?\d+(?:\.\d+)?(?:[eE][-+]?\d+)?"""

  /** A WKT point, longitude first, such as `POINT(2.2945 48.8584)`. */
  private val WKT_POINT =
      Regex("""^\s*POINT\s*\(\s*($NUMBER)\s+($NUMBER)\s*\)\s*$""", RegexOption.IGNORE_CASE)

  /**
   * Returns the landmarks in [json].
   *
   * @throws NearbyLandmarkException.InvalidResponse if [json] is not a SPARQL JSON result.
   */
  fun parse(json: String): List<NearbyLandmark> {
    val root =
        try {
          Json.parseToJsonElement(json)
        } catch (e: IllegalArgumentException) {
          // kotlinx.serialization reports malformed JSON as a SerializationException, a subclass.
          throw NearbyLandmarkException.InvalidResponse("Response is not JSON", e)
        }
    val bindings =
        ((root as? JsonObject)?.get("results") as? JsonObject)?.get("bindings") as? JsonArray
            ?: throw NearbyLandmarkException.InvalidResponse("Response has no results.bindings")
    return bindings
        .mapNotNull { (it as? JsonObject)?.toLandmarkOrNull() }
        .distinctBy { it.id }
        .take(NearbySearchPolicy.MAX_RESULTS)
  }

  private fun JsonObject.toLandmarkOrNull(): NearbyLandmark? {
    val itemUri = value("item") ?: return null
    if (!itemUri.startsWith(ENTITY_PREFIX)) return null
    val id = itemUri.removePrefix(ENTITY_PREFIX)
    if (!NearbyLandmark.isValidId(id)) return null
    val name = value("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val coordinates = value("coordinates")?.let(::parsePoint) ?: return null
    val description = value("description")?.trim()?.takeIf { it.isNotEmpty() }
    return NearbyLandmark(id, name, coordinates, description)
  }

  /** The `value` of the binding named [name], or null when it is absent or not a string. */
  private fun JsonObject.value(name: String): String? {
    val binding = get(name) as? JsonObject ?: return null
    val value: JsonElement = binding["value"] ?: return null
    return (value as? JsonPrimitive)?.takeIf { it.isString }?.content
  }

  /** The position written in [wkt], or null when it is not a valid point on Earth. */
  internal fun parsePoint(wkt: String): Coordinates? {
    val match = WKT_POINT.matchEntire(wkt) ?: return null
    val longitude = match.groupValues[1].toDoubleOrNull() ?: return null
    val latitude = match.groupValues[2].toDoubleOrNull() ?: return null
    return try {
      Coordinates(latitude, longitude)
    } catch (e: IllegalArgumentException) {
      null
    }
  }
}
