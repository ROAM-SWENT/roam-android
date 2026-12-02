// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.model.achievement

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.location.LocationNameResolver
import java.util.Locale

/**
 * [CityResolver] implementation backed by a [LocationNameResolver].
 *
 * Guide coordinates are coarsened and deduplicated before invoking [locationNameResolver] so
 * multiple guides in the same ~110 m grid cell trigger at most one reverse-geocoding request.
 *
 * @param locationNameResolver Resolver mapping coarsened coordinates to city and country names.
 */
class LocationNameCityResolver(
    private val locationNameResolver: LocationNameResolver,
) : CityResolver {

  /**
   * Resolves distinct normalized city-and-country keys across [guides].
   *
   * Each non-blank city is paired with its normalized country as `"city|country"` to avoid
   * collapsing same-named cities in different countries, falling back to `"city"` when the resolved
   * country is empty.
   *
   * @param guides The user's saved guides to inspect.
   * @return A set of trimmed, root-lowercased city-and-country keys (or city names when country is
   *   empty) for all resolvable guides.
   */
  override suspend fun resolveDistinctCities(guides: List<Guide>): Set<String> {
    val distinctCoords = guides.mapNotNull { it.location?.coarsened() }.distinct()
    val cities = linkedSetOf<String>()
    for (coords in distinctCoords) {
      val resolved = locationNameResolver.resolve(coords) ?: continue
      val city = resolved.city.trim().lowercase(Locale.ROOT)
      if (city.isNotEmpty()) {
        val country = resolved.country.trim().lowercase(Locale.ROOT)
        cities += if (country.isNotEmpty()) "$city|$country" else city
      }
    }
    return cities
  }
}
