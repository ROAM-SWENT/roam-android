// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.location

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LocationProviderTest {

  @Test
  fun defaultLocationUpdatesEmitTheCurrentPositionOnceAndComplete() = runTest {
    var calls = 0
    val provider =
        object : LocationProvider {
          override suspend fun currentCoordinates(): Coordinates? {
            calls++
            return Coordinates(46.5191, 6.6323)
          }
        }

    assertEquals(
        listOf<Coordinates?>(Coordinates(46.5191, 6.6323)),
        provider.locationUpdates().toList(),
    )
    assertEquals(1, calls)
  }

  @Test
  fun defaultLocationUpdatesEmitNullWhenNoPositionIsAvailable() = runTest {
    val provider =
        object : LocationProvider {
          override suspend fun currentCoordinates(): Coordinates? = null
        }

    assertEquals(listOf<Coordinates?>(null), provider.locationUpdates().toList())
  }
}
