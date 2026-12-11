// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import org.junit.Assert.assertEquals
import org.junit.Test

/** Tests how Explore resolves and retains selected monuments. */
class ExploreMapMarkersTest {
  private val userLocation = Coordinates(46.51916, 6.56673)

  /** Verifies that the user's coordinates are only read from the location-available state. */
  @Test
  fun userLocationIsOnlyKnownWhenAvailable() {
    assertEquals(userLocation, exploreUserLocation(ExploreUiState.LocationAvailable(userLocation)))
    assertEquals(null, exploreUserLocation(ExploreUiState.Loading))
    assertEquals(null, exploreUserLocation(ExploreUiState.LocationUnavailable))
    assertEquals(
        null,
        exploreUserLocation(ExploreUiState.PermissionRequired(LocationPermissionDecision.DENIED)),
    )
  }

  /** Verifies when the camera has enough information to frame the map. */
  @Test
  fun cameraCanFrameOnceLocationOrMonumentsAreReady() {
    assertEquals(true, canFrameExploreCamera(userLocation, monumentsLoaded = false))
    assertEquals(true, canFrameExploreCamera(null, monumentsLoaded = true))
    assertEquals(false, canFrameExploreCamera(null, monumentsLoaded = false))
  }

  /** Verifies that a selected guide ID resolves to its corresponding monument. */
  @Test
  fun selectedMonumentForIdReturnsMatchingMonument() {
    val monument = ExploreMonument("guide-1", "Eiffel Tower", userLocation)

    assertEquals(monument, selectedMonumentForId(listOf(monument), "guide-1"))
  }

  /** Verifies that a missing selected guide ID produces no selected monument. */
  @Test
  fun selectedMonumentForIdReturnsNullWhenSelectedMonumentIsMissing() {
    val monument = ExploreMonument("guide-1", "Eiffel Tower", userLocation)

    assertEquals(null, selectedMonumentForId(listOf(monument), "guide-2"))
  }

  /** Verifies that a selection still resolves after the visible monuments are reordered. */
  @Test
  fun selectedMonumentRemainsSelectedAfterReorder() {
    val selected = ExploreMonument("guide-1", "Eiffel Tower", userLocation)
    val other = ExploreMonument("guide-2", "Arc de Triomphe", userLocation)

    assertEquals(selected, selectedMonumentForId(listOf(selected, other), selected.guideId))
    assertEquals(selected, selectedMonumentForId(listOf(other, selected), selected.guideId))
  }

  /** Verifies that a selection no longer resolves when the visible collection is cleared. */
  @Test
  fun selectedMonumentNoLongerResolvesWhenCollectionIsCleared() {
    val selected = ExploreMonument("guide-1", "Eiffel Tower", userLocation)

    assertEquals(selected, selectedMonumentForId(listOf(selected), selected.guideId))
    assertEquals(null, selectedMonumentForId(emptyList(), selected.guideId))
  }
}
