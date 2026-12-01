// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.nearby

import com.github.roamswent.roam.model.location.Coordinates
import java.util.Locale

/**
 * Builds the SPARQL query that asks the Wikidata Query Service (v2, QLever backend) for the
 * landmarks around a position.
 *
 * The query keeps items that:
 * - have a position (P625) within [NearbySearchPolicy.RADIUS_METERS] of the centre;
 * - are directly an instance (P31) of one of [LANDMARK_CLASSES]. Subclasses are not followed, as
 *   that is too slow;
 * - have at least one Wikipedia or other Wikimedia article, which removes obscure entries;
 * - have no dissolution or demolition date (P576), which removes buildings that no longer exist;
 * - are not part of a collection (P195), which removes artworks kept inside museums;
 * - have a name in the device language, the language-neutral `mul` label, or English.
 *
 * Results are ranked by number of Wikimedia articles, the most notable first, and limited to
 * [NearbySearchPolicy.MAX_RESULTS]. The centre is coarsened with [Coordinates.coarsened] (about 110
 * m) before it is put in the query, so the exact position never leaves the device.
 */
internal object WikidataLandmarkQuery {

  /** Wikidata classes whose direct instances count as landmarks. */
  val LANDMARK_CLASSES: List<String> =
      listOf(
          // Monuments and landmarks
          "Q4989906", // monument
          "Q570116", // tourist attraction
          "Q2319498", // architectural landmark
          "Q5003624", // memorial
          "Q575759", // war memorial
          "Q179700", // statue
          "Q483453", // fountain
          // Palaces and fortifications
          "Q16560", // palace
          "Q23413", // castle
          "Q751876", // château
          "Q57821", // fortification
          "Q1785071", // fort
          "Q82117", // city gate
          // Religious buildings
          "Q16970", // church building
          "Q108325", // chapel
          "Q163687", // basilica
          "Q2977", // cathedral
          "Q44613", // monastery
          "Q160742", // abbey
          "Q32815", // mosque
          "Q34627", // synagogue
          "Q44539", // temple
          "Q845945", // Shinto shrine
          "Q5393308", // Buddhist temple
          "Q842402", // Hindu temple
          // Culture
          "Q33506", // museum
          "Q207694", // art museum
          "Q153562", // opera house
          "Q24354", // theatre building
          // Structures
          "Q12518", // tower
          "Q1440300", // observation tower
          "Q12280", // bridge
          // Heritage
          "Q839954", // archaeological site
          "Q1081138", // historic site
          "Q9259", // World Heritage Site
          "Q358", // heritage site
      )

  /** Language used for names and descriptions when the device language has none. */
  const val FALLBACK_LANGUAGE = "en"

  private val LANGUAGE_REGEX = Regex("^[a-z]{2,3}$")

  /**
   * Returns the query for the landmarks around [center], with names and descriptions in [language]
   * when available. An unusable [language] is replaced by [FALLBACK_LANGUAGE].
   */
  fun build(center: Coordinates, language: String): String {
    val point = center.coarsened()
    val lang = sanitizeLanguage(language)
    val classes = LANDMARK_CLASSES.joinToString(" ") { "wd:$it" }
    val radiusKm = format(NearbySearchPolicy.RADIUS_METERS / 1_000)
    // WKT points are written longitude first.
    val wktPoint = "Point(${format(point.longitude)} ${format(point.latitude)})"
    return """
        |PREFIX wd: <http://www.wikidata.org/entity/>
        |PREFIX wdt: <http://www.wikidata.org/prop/direct/>
        |PREFIX wikibase: <http://wikiba.se/ontology#>
        |PREFIX geo: <http://www.opengis.net/ont/geosparql#>
        |PREFIX geof: <http://www.opengis.net/def/function/geosparql/>
        |PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#>
        |PREFIX schema: <http://schema.org/>
        |SELECT ?item (SAMPLE(?location) AS ?coordinates) (SAMPLE(?label) AS ?name)
        |  (SAMPLE(?desc) AS ?description) (MAX(?links) AS ?sitelinks) WHERE {
        |  ?item wdt:P625 ?location .
        |  FILTER(geof:distance("$wktPoint"^^geo:wktLiteral, ?location) <= $radiusKm)
        |  VALUES ?class { $classes }
        |  ?item wdt:P31 ?class ;
        |    wikibase:sitelinks ?links .
        |  FILTER(?links >= 1)
        |  MINUS { ?item wdt:P576 [] }
        |  MINUS { ?item wdt:P195 [] }
        |  OPTIONAL { ?item rdfs:label ?userLabel . FILTER(LANG(?userLabel) = "$lang") }
        |  OPTIONAL { ?item rdfs:label ?mulLabel . FILTER(LANG(?mulLabel) = "mul") }
        |  OPTIONAL { ?item rdfs:label ?enLabel . FILTER(LANG(?enLabel) = "$FALLBACK_LANGUAGE") }
        |  BIND(COALESCE(?userLabel, ?mulLabel, ?enLabel) AS ?label)
        |  FILTER(BOUND(?label))
        |  OPTIONAL { ?item schema:description ?userDesc . FILTER(LANG(?userDesc) = "$lang") }
        |  OPTIONAL {
        |    ?item schema:description ?enDesc . FILTER(LANG(?enDesc) = "$FALLBACK_LANGUAGE")
        |  }
        |  BIND(COALESCE(?userDesc, ?enDesc) AS ?desc)
        |}
        |GROUP BY ?item
        |ORDER BY DESC(?sitelinks) ?item
        |LIMIT ${NearbySearchPolicy.MAX_RESULTS}
        """
        .trimMargin()
  }

  /**
   * Returns [language] in lower case when it is a plain ISO 639 code such as `fr` or `ja`, and
   * [FALLBACK_LANGUAGE] otherwise. This also keeps anything else out of the query text.
   */
  fun sanitizeLanguage(language: String): String {
    val lower = language.lowercase(Locale.ROOT)
    return if (LANGUAGE_REGEX.matches(lower)) lower else FALLBACK_LANGUAGE
  }

  private fun format(value: Double): String = String.format(Locale.ROOT, "%.3f", value)
}
