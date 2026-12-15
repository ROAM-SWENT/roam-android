// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.NearbyLandmark

/**
 * State of the nearby landmark recommendations on Explore, exposed by
 * [ExploreViewModel.nearbyLandmarks].
 *
 * The search is independent of personal, shared, and wishlisted monuments. The filter state joins
 * the results to personal, friend and wishlist snapshots. [ExploreViewModel.uiState] reports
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

/** Selects the sheet message without discarding the previous successful snapshot. */
internal enum class NearbyFeedback(
    val message: Int,
    val loading: Boolean = false,
    val retry: Boolean = false,
) {
  PERMISSION(R.string.explore_permission_required),
  OFFLINE(R.string.explore_nearby_offline),
  LOCATING(R.string.explore_loading_location, loading = true),
  LOADING(R.string.explore_nearby_loading, loading = true),
  NETWORK(R.string.explore_nearby_network_error, retry = true),
  SERVICE(R.string.explore_nearby_service_error, retry = true),
  LOCATION(R.string.explore_location_unavailable),
  EMPTY(R.string.explore_nearby_empty),
}

/** Shared failure classification for the sheet and the map's compact status message. */
internal val NearbyLandmarksState.Failed.feedback: NearbyFeedback
  get() =
      when (reason) {
        NearbyLandmarksFailure.NETWORK -> NearbyFeedback.NETWORK
        NearbyLandmarksFailure.SERVICE -> NearbyFeedback.SERVICE
      }

/** Preserves permission and connectivity precedence even when cached results are visible. */
internal fun nearbyFeedback(
    state: NearbyLandmarksState,
    permissionGranted: Boolean,
    locationLoading: Boolean,
    location: Coordinates?,
    isOnline: Boolean,
    refreshing: Boolean,
    empty: Boolean,
): NearbyFeedback? =
    when {
      !permissionGranted -> NearbyFeedback.PERMISSION
      !isOnline -> NearbyFeedback.OFFLINE
      locationLoading && location == null -> NearbyFeedback.LOCATING
      refreshing || state is NearbyLandmarksState.Loading -> NearbyFeedback.LOADING
      state is NearbyLandmarksState.Failed -> state.feedback
      location == null -> NearbyFeedback.LOCATION
      empty && state is NearbyLandmarksState.Idle -> NearbyFeedback.LOADING
      empty -> NearbyFeedback.EMPTY
      else -> null
    }

/** Sorts the current snapshot by distance from the most recent position. */
internal fun List<ExploreNearbyEntry>.rankedByDistance(location: Coordinates?) = map {
  it to location?.distanceTo(it.landmark.coordinates)
}
    .sortedBy { it.second }
