// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.nearby

import com.github.roamswent.roam.model.location.Coordinates

/**
 * Tunable limits of the nearby landmark search, and the rule that decides when an earlier search
 * can be reused instead of asking the source again.
 *
 * These values are implementation choices, not product requirements, and can be adjusted.
 */
object NearbySearchPolicy {

  /** Landmarks are searched within this distance of the user, in metres. */
  const val RADIUS_METERS = 2_000.0

  /** A new search is made once the user is this far, in metres, from the last search centre. */
  const val REFETCH_DISTANCE_METERS = 500.0

  /** How long, in milliseconds, the result of a search can be reused. */
  const val CACHE_DURATION_MILLIS = 15 * 60 * 1_000L

  /** Largest number of landmarks returned by one search. */
  const val MAX_RESULTS = 40

  /**
   * Whether a search made around [searchedCenter] at [searchedAtMillis] can be reused for a user at
   * [center] at [nowMillis]: the user is less than [REFETCH_DISTANCE_METERS] from the searched
   * centre and the search is less than [CACHE_DURATION_MILLIS] old. A search time in the future, as
   * after a clock change, is treated as stale.
   */
  fun canReuse(
      searchedCenter: Coordinates,
      searchedAtMillis: Long,
      center: Coordinates,
      nowMillis: Long,
  ): Boolean {
    val age = nowMillis - searchedAtMillis
    if (age !in 0 until CACHE_DURATION_MILLIS) return false
    return searchedCenter.distanceTo(center) < REFETCH_DISTANCE_METERS
  }
}
