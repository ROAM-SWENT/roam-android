// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.model.achievement

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationName
import com.github.roamswent.roam.model.location.LocationNameResolver
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LocationNameCityResolverTest {

  @Test
  fun emptyGuideList_returnsEmptySetWithoutResolving() = runTest {
    val calls = mutableListOf<Coordinates>()
    val resolver =
        LocationNameCityResolver(
            LocationNameResolver { coords ->
              calls += coords
              LocationName("Paris", "France")
            }
        )

    assertEquals(emptySet<String>(), resolver.resolveDistinctCities(emptyList()))
    assertEquals(emptyList<Coordinates>(), calls)
  }

  @Test
  fun deduplicatesCoarsenedCoordinateCells_invokingResolverOncePerCell() = runTest {
    val parisA = Coordinates(48.8581, 2.2941)
    val parisB = Coordinates(48.8584, 2.2944) // Same coarsened cell: (48.858, 2.294)
    val rome = Coordinates(41.8902, 12.4922)
    assertEquals(parisA.coarsened(), parisB.coarsened())

    val calls = mutableListOf<Coordinates>()
    val resolver =
        LocationNameCityResolver(
            LocationNameResolver { coords ->
              calls += coords
              when (coords) {
                parisA.coarsened() -> LocationName("Paris", "France")
                rome.coarsened() -> LocationName("Rome", "Italy")
                else -> null
              }
            }
        )

    val cities =
        resolver.resolveDistinctCities(
            listOf(
                guide("g1", location = parisA),
                guide("g2", location = parisB),
                guide("g3", location = rome),
            )
        )

    assertEquals(setOf("paris|france", "rome|italy"), cities)
    assertEquals(listOf(parisA.coarsened(), rome.coarsened()), calls)
  }

  @Test
  fun skipsGuidesWithNullLocation() = runTest {
    val paris = Coordinates(48.8584, 2.2945)
    val calls = mutableListOf<Coordinates>()
    val resolver =
        LocationNameCityResolver(
            LocationNameResolver { coords ->
              calls += coords
              LocationName("Paris", "France")
            }
        )

    val cities =
        resolver.resolveDistinctCities(
            listOf(
                guide("g1", location = null),
                guide("g2", location = paris),
                guide("g3", location = null),
            )
        )

    assertEquals(setOf("paris|france"), cities)
    assertEquals(listOf(paris.coarsened()), calls)
  }

  @Test
  fun normalizesCityNames_collapsingCaseAndWhitespaceDuplicates() = runTest {
    val coord1 = Coordinates(48.858, 2.294)
    val coord2 = Coordinates(48.860, 2.337)
    val coord3 = Coordinates(46.519, 6.632)
    val resolver =
        LocationNameCityResolver(
            LocationNameResolver { coords ->
              when (coords) {
                coord1.coarsened() -> LocationName("  Paris  ", "France")
                coord2.coarsened() -> LocationName("pArIs", "France")
                coord3.coarsened() -> LocationName("\tLAUSANNE\n", "Switzerland")
                else -> null
              }
            }
        )

    val cities =
        resolver.resolveDistinctCities(
            listOf(
                guide("g1", location = coord1),
                guide("g2", location = coord2),
                guide("g3", location = coord3),
            )
        )

    assertEquals(setOf("paris|france", "lausanne|switzerland"), cities)
  }

  @Test
  fun ignoresNullResultsAndBlankOrEmptyCityFields() = runTest {
    val nullCoord = Coordinates(48.858, 2.294)
    val emptyCoord = Coordinates(41.890, 12.492)
    val blankCoord = Coordinates(51.501, -0.125)
    val validCoord = Coordinates(40.417, -3.704)
    val resolver =
        LocationNameCityResolver(
            LocationNameResolver { coords ->
              when (coords) {
                nullCoord.coarsened() -> null
                emptyCoord.coarsened() -> LocationName("", "Italy")
                blankCoord.coarsened() -> LocationName("   ", "UK")
                validCoord.coarsened() -> LocationName("Madrid", "Spain")
                else -> null
              }
            }
        )

    val cities =
        resolver.resolveDistinctCities(
            listOf(
                guide("g1", location = nullCoord),
                guide("g2", location = emptyCoord),
                guide("g3", location = blankCoord),
                guide("g4", location = validCoord),
            )
        )

    assertEquals(setOf("madrid|spain"), cities)
  }

  @Test
  fun distinguishesSameCityNameInDifferentCountries() = runTest {
    val parisFrance = Coordinates(48.8566, 2.3522)
    val parisTexas = Coordinates(33.6609, -95.5555)
    val resolver =
        LocationNameCityResolver(
            LocationNameResolver { coords ->
              when (coords) {
                parisFrance.coarsened() -> LocationName("Paris", "France")
                parisTexas.coarsened() -> LocationName("Paris", "United States")
                else -> null
              }
            }
        )

    val cities =
        resolver.resolveDistinctCities(
            listOf(
                guide("g1", location = parisFrance),
                guide("g2", location = parisTexas),
            )
        )

    assertEquals(setOf("paris|france", "paris|united states"), cities)
  }

  @Test
  fun collapsesSameCityAndCountryWithDifferentCaseAndWhitespace() = runTest {
    val coord1 = Coordinates(48.858, 2.294)
    val coord2 = Coordinates(48.860, 2.337)
    val resolver =
        LocationNameCityResolver(
            LocationNameResolver { coords ->
              when (coords) {
                coord1.coarsened() -> LocationName("  Paris  ", "  FRANCE ")
                coord2.coarsened() -> LocationName("pArIs", "\tfrance\n")
                else -> null
              }
            }
        )

    val cities =
        resolver.resolveDistinctCities(
            listOf(
                guide("g1", location = coord1),
                guide("g2", location = coord2),
            )
        )

    assertEquals(setOf("paris|france"), cities)
  }

  @Test
  fun omitsSeparatorWhenCountryIsEmptyOrBlank() = runTest {
    val emptyCountryCoord = Coordinates(48.858, 2.294)
    val blankCountryCoord = Coordinates(48.860, 2.337)
    val resolver =
        LocationNameCityResolver(
            LocationNameResolver { coords ->
              when (coords) {
                emptyCountryCoord.coarsened() -> LocationName("Paris", "")
                blankCountryCoord.coarsened() -> LocationName("Paris", "   ")
                else -> null
              }
            }
        )

    val cities =
        resolver.resolveDistinctCities(
            listOf(
                guide("g1", location = emptyCountryCoord),
                guide("g2", location = blankCountryCoord),
            )
        )

    assertEquals(setOf("paris"), cities)
  }

  private fun guide(id: String, location: Coordinates?): Guide =
      Guide(
          id = id,
          photoBytes = byteArrayOf(1),
          monumentName = "Monument $id",
          confidence = 0.9,
          history = "History",
          facts = emptyList(),
          culture = "Culture",
          location = location,
      )
}
