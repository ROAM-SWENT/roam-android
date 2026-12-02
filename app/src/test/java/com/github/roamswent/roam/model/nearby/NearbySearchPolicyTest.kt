// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.nearby

import com.github.roamswent.roam.model.location.Coordinates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbySearchPolicyTest {

  private val center = Coordinates(46.5191, 6.6323)
  private val searchedAt = 1_000_000L

  @Test
  fun usesTheApprovedDefaults() {
    assertEquals(2_000.0, NearbySearchPolicy.RADIUS_METERS, 0.0)
    assertEquals(500.0, NearbySearchPolicy.REFETCH_DISTANCE_METERS, 0.0)
    assertEquals(15 * 60 * 1_000L, NearbySearchPolicy.CACHE_DURATION_MILLIS)
    assertEquals(40, NearbySearchPolicy.MAX_RESULTS)
  }

  @Test
  fun reusesASearchAtTheSamePlaceAndTime() {
    assertTrue(NearbySearchPolicy.canReuse(center, searchedAt, center, searchedAt))
  }

  @Test
  fun reusesASearchWhenTheUserMovedLessThanTheRefetchDistance() {
    assertTrue(canReuseAfterMoving(meters = 490.0))
  }

  @Test
  fun refetchesWhenTheUserMovedMoreThanTheRefetchDistance() {
    assertFalse(canReuseAfterMoving(meters = 510.0))
  }

  @Test
  fun refetchesWhenTheUserIsFarAway() {
    assertFalse(
        NearbySearchPolicy.canReuse(center, searchedAt, Coordinates(48.8566, 2.3522), searchedAt)
    )
  }

  @Test
  fun reusesASearchJustBeforeItExpires() {
    val now = searchedAt + NearbySearchPolicy.CACHE_DURATION_MILLIS - 1
    assertTrue(NearbySearchPolicy.canReuse(center, searchedAt, center, now))
  }

  @Test
  fun refetchesOnceTheSearchExpires() {
    val now = searchedAt + NearbySearchPolicy.CACHE_DURATION_MILLIS
    assertFalse(NearbySearchPolicy.canReuse(center, searchedAt, center, now))
  }

  @Test
  fun treatsASearchFromTheFutureAsStale() {
    assertFalse(NearbySearchPolicy.canReuse(center, searchedAt, center, searchedAt - 1))
  }

  private fun canReuseAfterMoving(meters: Double): Boolean {
    val moved = northOf(center, meters)
    assertEquals(meters, center.distanceTo(moved), 1.0)
    return NearbySearchPolicy.canReuse(center, searchedAt, moved, searchedAt)
  }

  /** The point [meters] due north of [origin], on the same sphere as [Coordinates.distanceTo]. */
  private fun northOf(origin: Coordinates, meters: Double): Coordinates =
      Coordinates(
          origin.latitude + Math.toDegrees(meters / Coordinates.EARTH_RADIUS_METERS),
          origin.longitude,
      )
}
