// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.nearby

import com.github.roamswent.roam.model.location.Coordinates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WikidataLandmarkParserTest {

  @Test
  fun parsesARealWikidataResponse() {
    val json =
        javaClass.getResourceAsStream("/fixtures/wikidata_landmarks_kyoto.json")!!.use {
          it.readBytes().decodeToString()
        }

    assertEquals(
        listOf(
            NearbyLandmark(
                "Q221716",
                "清水寺",
                Coordinates(34.994831, 135.785003),
                "京都市東山区にある仏教寺院",
            ),
            NearbyLandmark("Q692714", "八坂神社", Coordinates(35.003645, 135.778529), "京都市東山区にある神社"),
            NearbyLandmark("Q1089767", "南禅寺", Coordinates(35.011111, 135.794167), "京都の仏教寺院"),
        ),
        WikidataLandmarkParser.parse(json),
    )
  }

  @Test
  fun returnsAnEmptyListWhenNoLandmarkIsNearby() {
    assertEquals(emptyList<NearbyLandmark>(), WikidataLandmarkParser.parse(response()))
  }

  @Test
  fun readsLongitudeFirstAndAcceptsAnyCaseAndSpacing() {
    val landmarks =
        WikidataLandmarkParser.parse(
            response(
                row("Q1", "A", "Point(6.5 46.5)"),
                row("Q2", "B", "  point ( -73.98 40.75 ) "),
                row("Q3", "C", "POINT(1.5e1 -2E0)"),
            )
        )

    assertEquals(
        listOf(Coordinates(46.5, 6.5), Coordinates(40.75, -73.98), Coordinates(-2.0, 15.0)),
        landmarks.map { it.coordinates },
    )
  }

  @Test
  fun matchesOnlyTheCanonicalWikidataEntityIri() {
    // Wikidata item IRIs are identifiers defined with http; they are compared, never fetched.
    val landmarks =
        WikidataLandmarkParser.parse(
            response(
                rowWithItem("http://www.wikidata.org/entity/Q1", "Canonical"),
                rowWithItem("https://www.wikidata.org/entity/Q2", "Not the canonical IRI"),
                rowWithItem("http://www.wikidata.org/wiki/Q3", "Page URL, not an entity"),
            )
        )

    assertEquals(listOf("Q1"), landmarks.map { it.id })
  }

  @Test
  fun keepsTheDescriptionOptional() {
    val landmarks =
        WikidataLandmarkParser.parse(
            response(
                row("Q1", "No description", "POINT(6.5 46.5)", description = null),
                row("Q2", "Blank description", "POINT(6.5 46.5)", description = "  "),
                row("Q3", "Trimmed", "POINT(6.5 46.5)", description = "  a chapel "),
            )
        )

    assertNull(landmarks[0].description)
    assertNull(landmarks[1].description)
    assertEquals("a chapel", landmarks[2].description)
  }

  @Test
  fun trimsNames() {
    val landmark = WikidataLandmarkParser.parse(response(row("Q1", "  Tower ", "POINT(6.5 46.5)")))

    assertEquals("Tower", landmark.single().name)
  }

  @Test
  fun skipsRowsThatCannotBeUsedAndKeepsTheOthers() {
    val landmarks =
        WikidataLandmarkParser.parse(
            response(
                row("Q1", "Kept", "POINT(6.5 46.5)"),
                row("Q2", null, "POINT(6.5 46.5)"),
                row("Q3", "   ", "POINT(6.5 46.5)"),
                row("Q4", "No position", null),
                row("Q5", "Bad WKT", "LINESTRING(1 2, 3 4)"),
                row("Q6", "Other globe", "<http://www.wikidata.org/entity/Q405> POINT(1 2)"),
                row("Q7", "Latitude out of range", "POINT(6.5 91)"),
                row("Q8", "Longitude out of range", "POINT(181 46.5)"),
                row("P625", "Not an item", "POINT(6.5 46.5)"),
                rowWithItem("https://example.org/entity/Q9", "Foreign entity"),
                rowWithItem("http://www.wikidata.org/entity/Q010", "Malformed QID"),
                """{"item": {"type": "uri", "value": 42}, "name": {"value": "x"}}""",
                """{"item": {"type": "uri"}, "name": {"value": "x"}}""",
                """{"item": "http://www.wikidata.org/entity/Q10"}""",
                """"not an object"""",
                row("Q11", "Also kept", "POINT(6.5 46.5)"),
            )
        )

    assertEquals(listOf("Q1", "Q11"), landmarks.map { it.id })
  }

  @Test
  fun keepsTheFirstRowOfADuplicateId() {
    val landmarks =
        WikidataLandmarkParser.parse(
            response(
                row("Q1", "First", "POINT(6.5 46.5)"),
                row("Q2", "Other", "POINT(6.5 46.5)"),
                row("Q1", "Second", "POINT(7.5 47.5)"),
            )
        )

    assertEquals(listOf("First", "Other"), landmarks.map { it.name })
  }

  @Test
  fun returnsAtMostTheMaximumNumberOfResults() {
    val rows =
        (1..NearbySearchPolicy.MAX_RESULTS + 5).map { row("Q$it", "L$it", "POINT(6.5 46.5)") }

    val landmarks = WikidataLandmarkParser.parse(response(*rows.toTypedArray()))

    assertEquals(NearbySearchPolicy.MAX_RESULTS, landmarks.size)
    assertEquals("Q1", landmarks.first().id)
  }

  @Test
  fun rejectsResponsesThatAreNotSparqlResults() {
    listOf(
            "",
            "not json",
            "<html>502 Bad Gateway</html>",
            "[]",
            "{}",
            """{"results": {}}""",
            """{"results": {"bindings": {}}}""",
            """{"results": []}""",
        )
        .forEach { body ->
          val error =
              assertThrows(body, NearbyLandmarkException.InvalidResponse::class.java) {
                WikidataLandmarkParser.parse(body)
              }
          assertTrue(error.message!!.isNotEmpty())
        }
  }

  private fun response(vararg rows: String): String =
      """{"head": {"vars": []}, "results": {"bindings": [${rows.joinToString(",")}]}}"""

  private fun row(
      id: String,
      name: String?,
      point: String?,
      description: String? = null,
  ): String {
    val fields = buildList {
      add(""""item": {"type": "uri", "value": "http://www.wikidata.org/entity/$id"}""")
      if (point != null) add(""""coordinates": {"type": "literal", "value": "$point"}""")
      if (name != null) add(""""name": {"type": "literal", "value": "$name"}""")
      if (description != null) {
        add(""""description": {"type": "literal", "value": "$description"}""")
      }
    }
    return fields.joinToString(prefix = "{", postfix = "}")
  }

  private fun rowWithItem(itemUri: String, name: String): String =
      """{"item": {"type": "uri", "value": "$itemUri"}, "name": {"value": "$name"},
        |"coordinates": {"value": "POINT(6.5 46.5)"}}"""
          .trimMargin()
}
