// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import com.github.roamswent.roam.model.nearby.NearbyLandmark

/**
 * State of the nearby landmark recommendations on Explore, exposed by
 * [ExploreViewModel.nearbyLandmarks].
 *
 * The search is independent of personal, shared, and wishlisted monuments. The filter state
 * separately annotates its results with collection status. [ExploreViewModel.uiState] reports
 * location permission and location errors.
 */
sealed interface NearbyLandmarksState {

  /**
   * No search can run: location permission is not granted, no position is known yet, or no landmark
   * source is configured.
   */
  data object Idle : NearbyLandmarksState

  /** The first search for the current position is running and nothing is shown yet. */
  data object Loading : NearbyLandmarksState

  /**
   * The landmarks around the user's position, most notable first. An empty list means that the
   * search succeeded and no landmark is nearby.
   */
  data class Loaded(val landmarks: List<NearbyLandmark>) : NearbyLandmarksState

  /**
   * The last search failed for [reason]. [landmarks] holds the last successfully loaded landmarks,
   * which can stay on the map, or is empty if no search has succeeded yet. Call
   * [ExploreViewModel.retryNearbyLandmarks] to search again.
   */
  data class Failed(
      val reason: NearbyLandmarksFailure,
      val landmarks: List<NearbyLandmark> = emptyList(),
  ) : NearbyLandmarksState
}

/** Why the nearby landmark search failed. */
enum class NearbyLandmarksFailure {
  /** The device could not reach the landmark source, for example because it is offline. */
  NETWORK,

  /** The landmark source is unavailable, rate limiting, too slow or gave an unusable answer. */
  SERVICE,
}
