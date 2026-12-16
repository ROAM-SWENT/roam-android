// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.model.achievement

import com.github.roamswent.roam.model.guide.Guide
import java.util.Locale

/**
 * [CityResolver] implementation that reads the server-resolved canonical city key
 * ([Guide.resolvedCityKey]) directly from each saved guide without invoking on-device geocoding.
 */
object ResolvedCityKeyResolver : CityResolver {
  override suspend fun resolveDistinctCities(guides: List<Guide>): Set<String> =
      guides
          .mapNotNull {
            it.resolvedCityKey?.trim()?.lowercase(Locale.ROOT)?.takeIf(String::isNotEmpty)
          }
          .toSet()

  override fun potentialDistinctCities(guides: List<Guide>, resolvedCount: Int): Int =
      resolvedCount + guides.count { it.location != null && it.resolvedCityKey.isNullOrBlank() }
}
