// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.model.nearby

import com.github.roamswent.roam.model.location.Coordinates
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CachingNearbyLandmarkRepositoryTest {

  private val lausanne = Coordinates(46.5191, 6.6323)
  private val paris = Coordinates(48.8566, 2.3522)

  private var now = 1_000_000L
  private val source = CountingSource()
  private val repository = CachingNearbyLandmarkRepository(source, clock = { now })

  @Test
  fun firstSearchAsksTheSource() = runTest {
    val result = repository.landmarksAround(lausanne)

    assertEquals(source.resultFor(lausanne), result)
    assertEquals(listOf(lausanne), source.requests)
  }

  @Test
  fun reusesTheSearchAtTheSamePlace() = runTest {
    val first = repository.landmarksAround(lausanne)
    now += 60_000

    val second = repository.landmarksAround(lausanne)

    assertSame(first, second)
    assertEquals(1, source.requests.size)
  }

  @Test
  fun reusesTheSearchAfterASmallMove() = runTest {
    repository.landmarksAround(lausanne)

    repository.landmarksAround(northOf(lausanne, 490.0))

    assertEquals(listOf(lausanne), source.requests)
  }

  @Test
  fun searchesAgainAfterMovingBeyondTheRefetchDistance() = runTest {
    repository.landmarksAround(lausanne)
    val moved = northOf(lausanne, 510.0)

    val result = repository.landmarksAround(moved)

    assertEquals(source.resultFor(moved), result)
    assertEquals(listOf(lausanne, moved), source.requests)
  }

  @Test
  fun comparesWithTheLastSearchedCentreNotTheLastPosition() = runTest {
    repository.landmarksAround(lausanne)
    repository.landmarksAround(northOf(lausanne, 300.0))

    // 600 m from the searched centre, though only 300 m from the previous position.
    repository.landmarksAround(northOf(lausanne, 600.0))

    assertEquals(2, source.requests.size)
  }

  @Test
  fun searchesAgainOnceTheCacheExpires() = runTest {
    repository.landmarksAround(lausanne)
    now += NearbySearchPolicy.CACHE_DURATION_MILLIS - 1
    repository.landmarksAround(lausanne)
    assertEquals(1, source.requests.size)

    now += 1
    repository.landmarksAround(lausanne)

    assertEquals(2, source.requests.size)
  }

  @Test
  fun anExpiredSearchRestartsTheCacheDurationFromTheNewSearch() = runTest {
    repository.landmarksAround(lausanne)
    now += NearbySearchPolicy.CACHE_DURATION_MILLIS
    repository.landmarksAround(lausanne)
    now += NearbySearchPolicy.CACHE_DURATION_MILLIS - 1

    repository.landmarksAround(lausanne)

    assertEquals(2, source.requests.size)
  }

  @Test
  fun returningToAnEarlierPlaceSearchesAgain() = runTest {
    repository.landmarksAround(lausanne)
    repository.landmarksAround(paris)

    repository.landmarksAround(lausanne)

    assertEquals(listOf(lausanne, paris, lausanne), source.requests)
  }

  @Test
  fun doesNotCacheFailures() = runTest {
    source.failure = NearbyLandmarkException.Network()
    assertTrue(
        failureOf { repository.landmarksAround(lausanne) } is NearbyLandmarkException.Network
    )

    source.failure = null
    val result = repository.landmarksAround(lausanne)

    assertEquals(source.resultFor(lausanne), result)
    assertEquals(2, source.requests.size)
  }

  @Test
  fun aFailureKeepsTheLastSuccessfulSearch() = runTest {
    val first = repository.landmarksAround(lausanne)
    source.failure = NearbyLandmarkException.ServiceUnavailable("HTTP 429")
    failureOf { repository.landmarksAround(paris) }

    val again = repository.landmarksAround(lausanne)

    assertSame(first, again)
    assertEquals(listOf(lausanne, paris), source.requests)
  }

  @Test
  fun refreshBypassesFreshCacheAndReplacesItOnlyOnSuccess() = runTest {
    val cached = repository.landmarksAround(lausanne)
    source.failure = NearbyLandmarkException.Network()
    assertTrue(failureOf { repository.refreshAround(lausanne) } is NearbyLandmarkException.Network)
    assertSame(cached, repository.landmarksAround(lausanne))

    source.failure = null
    source.empty = true
    val refreshed = repository.refreshAround(lausanne)
    assertTrue(refreshed.isEmpty())
    assertSame(refreshed, repository.landmarksAround(lausanne))
    assertEquals(listOf(lausanne, lausanne, lausanne), source.requests)
  }

  @Test
  fun concurrentSearchesForTheSameAreaMakeOneRequest() = runTest {
    val gate = CompletableDeferred<Unit>()
    source.gate = gate

    val first = async { repository.landmarksAround(lausanne) }
    val second = async { repository.landmarksAround(northOf(lausanne, 100.0)) }
    runCurrent()
    assertEquals(1, source.requests.size)
    gate.complete(Unit)

    assertSame(first.await(), second.await())
    assertEquals(1, source.requests.size)
  }

  @Test
  fun aCancelledSearchDoesNotBlockTheNextOne() = runTest {
    val gate = CompletableDeferred<Unit>()
    source.gate = gate
    val cancelled = async { repository.landmarksAround(lausanne) }
    runCurrent()
    cancelled.cancel()
    runCurrent()

    source.gate = null
    val result = repository.landmarksAround(lausanne)

    assertEquals(source.resultFor(lausanne), result)
    assertEquals(2, source.requests.size)
  }

  @Test
  fun anEmptyResultIsCachedLikeAnyOther() = runTest {
    source.empty = true
    assertEquals(emptyList<NearbyLandmark>(), repository.landmarksAround(lausanne))

    repository.landmarksAround(lausanne)

    assertEquals(1, source.requests.size)
  }

  private suspend fun failureOf(block: suspend () -> Unit): NearbyLandmarkException {
    try {
      block()
    } catch (e: NearbyLandmarkException) {
      return e
    }
    fail("Expected a NearbyLandmarkException")
    throw AssertionError()
  }

  private fun northOf(origin: Coordinates, meters: Double): Coordinates =
      Coordinates(
          origin.latitude + Math.toDegrees(meters / Coordinates.EARTH_RADIUS_METERS),
          origin.longitude,
      )

  /** Records every request and answers with one landmark at the requested centre. */
  private class CountingSource : NearbyLandmarkRepository {
    val requests = mutableListOf<Coordinates>()
    var failure: NearbyLandmarkException? = null
    var gate: CompletableDeferred<Unit>? = null
    var empty = false

    fun resultFor(center: Coordinates): List<NearbyLandmark> =
        if (empty) emptyList() else listOf(NearbyLandmark("Q1", "Landmark", center))

    override suspend fun landmarksAround(center: Coordinates): List<NearbyLandmark> {
      requests += center
      gate?.await()
      failure?.let { throw it }
      return resultFor(center)
    }
  }
}
