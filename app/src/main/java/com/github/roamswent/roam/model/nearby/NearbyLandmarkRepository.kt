// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.model.nearby

import com.github.roamswent.roam.model.location.Coordinates

/** Finds real-world landmarks around a position. The only entry point ViewModels use. */
interface NearbyLandmarkRepository {

  /**
   * Returns the landmarks within [NearbySearchPolicy.RADIUS_METERS] of [center], most notable
   * first, at most [NearbySearchPolicy.MAX_RESULTS], without duplicate ids. An empty list means
   * that no landmark is known around [center].
   *
   * @throws NearbyLandmarkException when the landmarks cannot be retrieved.
   */
  suspend fun landmarksAround(center: Coordinates): List<NearbyLandmark>

  /** Explicitly refreshes this position, bypassing cached results when supported. */
  suspend fun refreshAround(center: Coordinates): List<NearbyLandmark> = landmarksAround(center)
}

/** Why nearby landmarks could not be retrieved. */
sealed class NearbyLandmarkException(message: String, cause: Throwable? = null) :
    Exception(message, cause) {

  /** The device could not reach the source, for example because it is offline. */
  class Network(cause: Throwable? = null) :
      NearbyLandmarkException("Could not reach the landmark source", cause)

  /** The source was reached but is busy, rate limiting, failing or too slow to answer. */
  class ServiceUnavailable(message: String, cause: Throwable? = null) :
      NearbyLandmarkException(message, cause)

  /** The source answered with something that is not a usable landmark list. */
  class InvalidResponse(message: String, cause: Throwable? = null) :
      NearbyLandmarkException(message, cause)
}
