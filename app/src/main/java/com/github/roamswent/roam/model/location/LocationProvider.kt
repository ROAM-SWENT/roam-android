// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.location

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

interface LocationProvider {

  /**
   * Returns the current position, or null when location permission is denied, GPS is off, or no fix
   * is available. A null result means the location is omitted from the request.
   */
  suspend fun currentCoordinates(): Coordinates?

  /**
   * Emits the position while collected: first the current position, then each new position as the
   * user moves. Null means that no position is available, for example because location permission
   * is denied. The flow completes when updates cannot be received.
   *
   * The default implementation emits [currentCoordinates] once and completes, for providers that
   * cannot follow the user.
   */
  fun locationUpdates(): Flow<Coordinates?> = flow { emit(currentCoordinates()) }
}
