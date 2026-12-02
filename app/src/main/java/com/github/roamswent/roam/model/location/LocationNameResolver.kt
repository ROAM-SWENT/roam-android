// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.github.roamswent.roam.model.location

import android.content.Context
import android.location.Geocoder
import java.util.Locale

/** A place name; a part that is unknown is an empty string, never blank. */
data class LocationName(val city: String, val country: String)

fun interface LocationNameResolver {
  suspend fun resolve(coordinates: Coordinates): LocationName?
}

class AndroidLocationNameResolver internal constructor(private val geocoder: Geocoder) :
    LocationNameResolver {
  constructor(context: Context) : this(Geocoder(context.applicationContext, Locale.getDefault()))

  /**
   * Resolves the city and country of the coarsened [coordinates], or null when neither is known.
   */
  override suspend fun resolve(coordinates: Coordinates): LocationName? {
    val address = reverseGeocode(geocoder, coordinates) ?: return null
    val city = address.locality.usable() ?: address.subAdminArea.usable().orEmpty()
    val country = address.countryName.usable().orEmpty()
    return if (city.isEmpty() && country.isEmpty()) null else LocationName(city, country)
  }

  private fun String?.usable(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
}
