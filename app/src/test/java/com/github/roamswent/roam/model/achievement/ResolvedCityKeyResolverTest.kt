// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.model.achievement

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.location.Coordinates
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ResolvedCityKeyResolverTest {

  private fun guide(location: Coordinates? = null, resolvedCityKey: String? = null) =
      Guide(
          id = "g",
          photoBytes = byteArrayOf(1),
          monumentName = "Monument",
          confidence = 0.9,
          history = "H",
          facts = listOf("F"),
          culture = "C",
          location = location,
          resolvedCityKey = resolvedCityKey,
      )

  @Test
  fun resolveDistinctCities_normalizesDeduplicatesAndIgnoresMissingOrBlank() = runTest {
    assertEquals(emptySet<String>(), ResolvedCityKeyResolver.resolveDistinctCities(emptyList()))

    val guides =
        listOf(
            guide(resolvedCityKey = null),
            guide(resolvedCityKey = ""),
            guide(resolvedCityKey = "   \t "),
            guide(resolvedCityKey = "  Lausanne|Switzerland  "),
            guide(resolvedCityKey = "lausanne|switzerland"),
            guide(resolvedCityKey = "LAUSANNE|SWITZERLAND"),
            guide(resolvedCityKey = "morges|switzerland"),
            guide(resolvedCityKey = "Paris"),
        )
    assertEquals(
        setOf("lausanne|switzerland", "morges|switzerland", "paris"),
        ResolvedCityKeyResolver.resolveDistinctCities(guides),
    )
  }

  @Test
  fun potentialDistinctCities_countsOnlyUnresolvedGeolocatedGuides() {
    val coords = Coordinates(46.5197, 6.6323)
    val guides =
        listOf(
            guide(location = coords, resolvedCityKey = "lausanne|switzerland"),
            guide(location = coords, resolvedCityKey = null),
            guide(location = coords, resolvedCityKey = "   "),
            guide(location = null, resolvedCityKey = null),
            guide(location = null, resolvedCityKey = "morges|switzerland"),
        )

    assertEquals(4, ResolvedCityKeyResolver.potentialDistinctCities(guides, resolvedCount = 2))
    assertEquals(0, ResolvedCityKeyResolver.potentialDistinctCities(emptyList(), resolvedCount = 0))
    assertEquals(2, CityResolver { emptySet() }.potentialDistinctCities(guides, resolvedCount = 2))
  }
}
