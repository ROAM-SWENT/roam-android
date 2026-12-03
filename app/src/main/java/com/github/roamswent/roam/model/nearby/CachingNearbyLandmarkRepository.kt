// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.model.nearby

import com.github.roamswent.roam.model.location.Coordinates
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Avoids unnecessary requests to [delegate] by keeping the last successful search in memory.
 *
 * A search is reused, without a request, while the user is less than
 * [NearbySearchPolicy.REFETCH_DISTANCE_METERS] from its centre and it is less than
 * [NearbySearchPolicy.CACHE_DURATION_MILLIS] old. Only one request runs at a time: a caller that
 * arrives while a search is running waits for it, then reuses its result when the policy allows.
 *
 * Failures leave the last successful search intact. Explicit refresh always asks [delegate] and
 * replaces the cache on success. Share an instance across the app session to reuse searches when
 * reopening a screen.
 *
 * @param clock Current time in milliseconds, replaceable in tests.
 */
class CachingNearbyLandmarkRepository(
    private val delegate: NearbyLandmarkRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) : NearbyLandmarkRepository {

  private class Search(
      val center: Coordinates,
      val atMillis: Long,
      val landmarks: List<NearbyLandmark>,
  )

  private val mutex = Mutex()
  private var lastSearch: Search? = null

  override suspend fun landmarksAround(center: Coordinates): List<NearbyLandmark> = mutex.withLock {
    val now = clock()
    val reusable = lastSearch?.takeIf {
      NearbySearchPolicy.canReuse(it.center, it.atMillis, center, now)
    }
    if (reusable != null) return@withLock reusable.landmarks
    search(center, now)
  }

  override suspend fun refreshAround(center: Coordinates): List<NearbyLandmark> = mutex.withLock {
    search(center, clock())
  }

  private suspend fun search(center: Coordinates, now: Long): List<NearbyLandmark> =
      delegate.landmarksAround(center).also { lastSearch = Search(center, now, it) }
}
