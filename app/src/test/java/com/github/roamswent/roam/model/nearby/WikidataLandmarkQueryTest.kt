// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.nearby

import com.github.roamswent.roam.model.location.Coordinates
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WikidataLandmarkQueryTest {

  private val defaultLocale = Locale.getDefault()

  @After
  fun restoreLocale() {
    Locale.setDefault(defaultLocale)
  }

  @Test
  fun sendsOnlyTheCoarsenedPositionLongitudeFirst() {
    val query = WikidataLandmarkQuery.build(Coordinates(46.519123, 6.632345), "en")

    assertTrue(query.contains("\"Point(6.632 46.519)\"^^geo:wktLiteral"))
    assertFalse(query.contains("46.519123"))
    assertFalse(query.contains("6.632345"))
  }

  @Test
  fun writesNumbersWithADotWhateverTheDeviceLocale() {
    Locale.setDefault(Locale.FRANCE)

    val query = WikidataLandmarkQuery.build(Coordinates(-33.856784, 151.215297), "fr")

    assertTrue(query.contains("Point(151.215 -33.857)"))
    assertTrue(query.contains("<= 2.000)"))
  }

  @Test
  fun searchesWithinTheRadiusAndLimitsTheResults() {
    val query = WikidataLandmarkQuery.build(Coordinates(46.5, 6.6), "en")

    assertTrue(
        query.contains(
            "FILTER(geof:distance(\"Point(6.600 46.500)\"^^geo:wktLiteral, ?location) <= 2.000)"
        )
    )
    assertTrue(query.contains("LIMIT ${NearbySearchPolicy.MAX_RESULTS}"))
    assertTrue(query.contains("ORDER BY DESC(?sitelinks) ?item"))
  }

  @Test
  fun keepsOnlyDirectInstancesOfTheLandmarkClasses() {
    val query = WikidataLandmarkQuery.build(Coordinates(46.5, 6.6), "en")

    val values = Regex("""VALUES \?class \{ ([^}]*) }""").find(query)!!.groupValues[1]
    assertEquals(WikidataLandmarkQuery.LANDMARK_CLASSES.map { "wd:$it" }, values.split(" "))
    assertTrue(query.contains("?item wdt:P31 ?class ;"))
    assertFalse(query.contains("P279"))
  }

  @Test
  fun landmarkClassesAreWellFormedAndDistinct() {
    val classes = WikidataLandmarkQuery.LANDMARK_CLASSES

    assertTrue(classes.all(NearbyLandmark::isValidId))
    assertEquals(classes.size, classes.toSet().size)
    // A sample of the approved categories, including non-European religious buildings.
    assertTrue(
        classes.containsAll(listOf("Q4989906", "Q23413", "Q16970", "Q845945", "Q5393308", "Q33506"))
    )
    // Too broad: would bring back ordinary buildings.
    assertFalse(classes.contains("Q41176"))
    assertFalse(classes.contains("Q811979"))
  }

  @Test
  fun excludesObscureDemolishedAndCollectionItems() {
    val query = WikidataLandmarkQuery.build(Coordinates(46.5, 6.6), "en")

    assertTrue(query.contains("FILTER(?links >= 1)"))
    assertTrue(query.contains("MINUS { ?item wdt:P576 [] }"))
    assertTrue(query.contains("MINUS { ?item wdt:P195 [] }"))
  }

  @Test
  fun asksForNamesAndDescriptionsInTheRequestedLanguageWithFallbacks() {
    val query = WikidataLandmarkQuery.build(Coordinates(46.5, 6.6), "ja")

    assertTrue(query.contains("FILTER(LANG(?userLabel) = \"ja\")"))
    assertTrue(query.contains("FILTER(LANG(?mulLabel) = \"mul\")"))
    assertTrue(query.contains("FILTER(LANG(?enLabel) = \"en\")"))
    assertTrue(query.contains("COALESCE(?userLabel, ?mulLabel, ?enLabel)"))
    assertTrue(query.contains("FILTER(LANG(?userDesc) = \"ja\")"))
    assertTrue(query.contains("COALESCE(?userDesc, ?enDesc)"))
    assertTrue(query.contains("FILTER(BOUND(?label))"))
  }

  @Test
  fun keepsPlainLanguageCodes() {
    assertEquals("fr", WikidataLandmarkQuery.sanitizeLanguage("fr"))
    assertEquals("de", WikidataLandmarkQuery.sanitizeLanguage("DE"))
    assertEquals("fil", WikidataLandmarkQuery.sanitizeLanguage("fil"))
  }

  @Test
  fun replacesUnusableLanguagesWithEnglish() {
    listOf("", "f", "abcd", "fr-CH", "zh_Hant", "e\"n", "en\") }", "1a").forEach {
      assertEquals(it, "en", WikidataLandmarkQuery.sanitizeLanguage(it))
    }
  }

  @Test
  fun neverPutsAnUnsanitizedLanguageInTheQuery() {
    val query = WikidataLandmarkQuery.build(Coordinates(46.5, 6.6), "x\") } DELETE {")

    assertFalse(query.contains("DELETE"))
    assertTrue(query.contains("FILTER(LANG(?userLabel) = \"en\")"))
  }
}
