// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.nearby

import com.github.roamswent.roam.model.location.Coordinates

/**
 * A real-world landmark near the user, such as a monument, church, castle or museum, recommended as
 * a place to visit.
 *
 * Nearby landmarks come from an external source and are independent of ROAM user data: they are
 * never merged with or filtered against the user's scans, friends' scans or wishlist.
 *
 * @property id Stable identifier of the landmark in its source, a Wikidata QID such as `Q243`. Two
 *   landmarks with the same [id] are the same place.
 * @property name Display name, in the device language when the source has one, otherwise in a
 *   fallback language.
 * @property coordinates Position of the landmark.
 * @property description Short one-line summary of what the landmark is, or null when the source has
 *   none.
 */
data class NearbyLandmark(
    val id: String,
    val name: String,
    val coordinates: Coordinates,
    val description: String? = null,
) {

  init {
    require(isValidId(id)) { "Invalid landmark id: $id" }
    require(name.isNotBlank()) { "Landmark name must not be blank" }
  }

  companion object {
    private val QID_REGEX = Regex("^Q[1-9][0-9]*$")

    /** Whether [id] is a well-formed Wikidata QID, such as `Q243`. */
    fun isValidId(id: String): Boolean = QID_REGEX.matches(id)
  }
}
