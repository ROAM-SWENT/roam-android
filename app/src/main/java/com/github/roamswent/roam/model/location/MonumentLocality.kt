// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.model.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class MonumentLocality(val city: String?, val country: String?)

/** Finds the city and country of a monument, or null when they cannot be determined. */
internal fun interface MonumentLocalityResolver {
  suspend fun resolve(coordinates: Coordinates): MonumentLocality?
}

/** A [MonumentLocalityResolver] backed by the device geocoder. */
internal fun geocoderLocalityResolver(context: Context) = MonumentLocalityResolver {
  resolveMonumentLocality(context, it)
}

internal suspend fun resolveMonumentLocality(
    context: Context,
    coordinates: Coordinates,
): MonumentLocality? =
    reverseGeocode(Geocoder(context), coordinates)?.let {
      MonumentLocality(it.locality, it.countryName)
    }

/**
 * Looks up the first address at [coordinates], rounded to about 110 m so the exact position is
 * never sent to the geocoding service. Returns null when no geocoder is available, nothing is found
 * or the lookup fails.
 */
@Suppress("DEPRECATION") // The blocking API also supports Android versions below 33.
internal suspend fun reverseGeocode(geocoder: Geocoder, coordinates: Coordinates): Address? =
    withContext(Dispatchers.IO) {
      if (!Geocoder.isPresent()) return@withContext null
      val approximate = coordinates.coarsened()
      try {
        geocoder
            .getFromLocation(approximate.latitude, approximate.longitude, MAX_ADDRESS_RESULTS)
            ?.firstOrNull()
      } catch (_: IOException) {
        null
      } catch (_: IllegalArgumentException) {
        null
      }
    }

private const val MAX_ADDRESS_RESULTS = 1
