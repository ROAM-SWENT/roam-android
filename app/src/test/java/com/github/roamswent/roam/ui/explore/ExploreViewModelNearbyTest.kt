// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import com.github.roamswent.roam.model.basemap.FakeOfflineBaseMapRepository
import com.github.roamswent.roam.model.guide.FakeSavedGuideRepository
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationProvider
import com.github.roamswent.roam.model.nearby.NearbyLandmark
import com.github.roamswent.roam.model.nearby.NearbyLandmarkException
import com.github.roamswent.roam.model.nearby.NearbyLandmarkRepository
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreViewModelNearbyTest {
  private val dispatcher = StandardTestDispatcher()

  private val lausanne = Coordinates(46.5191, 6.6323)
  private val ouchy = Coordinates(46.5070, 6.6270)
  private val cathedral =
      NearbyLandmark("Q669544", "Lausanne Cathedral", Coordinates(46.5225, 6.6356))
  private val castle =
      NearbyLandmark("Q688912", "Château Saint-Maire", Coordinates(46.5249, 6.6357))

  private val location = FakeLocationUpdates()
  private val landmarks = FakeNearbyLandmarks()

  @Before
  fun setMainDispatcher() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun resetMainDispatcher() {
    Dispatchers.resetMain()
  }

  @Test
  fun startsIdle() =
      runTest(dispatcher) {
        assertEquals(NearbyLandmarksState.Idle, createViewModel().nearbyLandmarks.value)
      }

  @Test
  fun staysIdleAndDoesNotFollowTheUserWithoutPermission() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.onPermissionStateChanged(false, LocationPermissionDecision.DENIED)
        val states = collect(viewModel)
        runCurrent()

        assertEquals(listOf<NearbyLandmarksState>(NearbyLandmarksState.Idle), states)
        assertEquals(0, location.collections)
        assertEquals(0, landmarks.requests.size)
      }

  @Test
  fun staysIdleWithoutALandmarkSource() =
      runTest(dispatcher) {
        val viewModel = createViewModel(repository = null)
        grant(viewModel)
        val states = collect(viewModel)
        runCurrent()

        assertEquals(listOf<NearbyLandmarksState>(NearbyLandmarksState.Idle), states)
        assertEquals(0, location.collections)
      }

  @Test
  fun doesNothingUntilTheUiCollects() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        grant(viewModel)
        runCurrent()

        assertEquals(0, location.collections)
        assertEquals(0, landmarks.requests.size)
      }

  @Test
  fun loadsTheLandmarksAroundTheUser() =
      runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        landmarks.gate = gate
        landmarks.result = listOf(cathedral, castle)
        val viewModel = createViewModel()
        grant(viewModel)
        val states = collect(viewModel)
        runCurrent()

        location.emit(lausanne)
        runCurrent()
        assertEquals(NearbyLandmarksState.Loading, viewModel.nearbyLandmarks.value)
        gate.complete(Unit)
        runCurrent()

        assertEquals(
            listOf(
                NearbyLandmarksState.Idle,
                NearbyLandmarksState.Loading,
                NearbyLandmarksState.Loaded(listOf(cathedral, castle)),
            ),
            states,
        )
        assertEquals(listOf(lausanne), landmarks.requests)
      }

  @Test
  fun anEmptyResultIsLoadedAndEmpty() =
      runTest(dispatcher) {
        landmarks.result = emptyList()
        val viewModel = loadedViewModel()

        assertEquals(NearbyLandmarksState.Loaded(emptyList()), viewModel.nearbyLandmarks.value)
      }

  @Test
  fun staysIdleWhileNoPositionIsKnown() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        grant(viewModel)
        collect(viewModel)
        runCurrent()

        location.emit(null)
        runCurrent()

        assertEquals(NearbyLandmarksState.Idle, viewModel.nearbyLandmarks.value)
        assertEquals(0, landmarks.requests.size)
      }

  @Test
  fun followsTheUserWithoutShowingLoadingAgain() =
      runTest(dispatcher) {
        landmarks.result = listOf(cathedral)
        val viewModel = loadedViewModel()
        val states = collect(viewModel)
        landmarks.result = listOf(castle)

        location.emit(ouchy)
        runCurrent()

        assertEquals(
            listOf(
                NearbyLandmarksState.Loaded(listOf(cathedral)),
                NearbyLandmarksState.Loaded(listOf(castle)),
            ),
            states,
        )
        assertEquals(listOf(lausanne, ouchy), landmarks.requests)
      }

  @Test
  fun searchesOnlyTheLatestPositionAfterASlowSearch() =
      runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        landmarks.gate = gate
        val viewModel = createViewModel()
        grant(viewModel)
        collect(viewModel)
        runCurrent()

        location.emit(lausanne)
        runCurrent()
        location.emit(Coordinates(46.51, 6.62))
        location.emit(ouchy)
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf(lausanne, ouchy), landmarks.requests)
      }

  @Test
  fun keepsTheLandmarksWhenThePositionIsLost() =
      runTest(dispatcher) {
        landmarks.result = listOf(cathedral)
        val viewModel = loadedViewModel()
        assertEquals(lausanne, viewModel.nearbyLocation.value)

        location.emit(null)
        runCurrent()

        assertEquals(
            NearbyLandmarksState.Loaded(listOf(cathedral)),
            viewModel.nearbyLandmarks.value,
        )
        assertEquals(1, landmarks.requests.size)
        assertNull(viewModel.nearbyLocation.value)
      }

  @Test
  fun previewPositionUpdatesDuringRefreshWithoutChangingTheOneShotLocation() =
      runTest(dispatcher) {
        landmarks.result = listOf(cathedral)
        val viewModel = loadedViewModel()
        val gate = CompletableDeferred<Unit>()
        landmarks.gate = gate
        location.emit(ouchy)
        runCurrent()
        val nextPosition = Coordinates(46.50, 6.62)
        landmarks.resultsByPosition[nextPosition] = listOf(castle)
        location.emit(nextPosition)
        runCurrent()

        assertEquals(nextPosition, viewModel.nearbyLocation.value)
        assertEquals(ExploreUiState.LocationAvailable(lausanne), viewModel.uiState.value)
        assertEquals(listOf(lausanne, ouchy), landmarks.requests)
        assertEquals(
            NearbyLandmarksState.Loaded(listOf(cathedral)),
            viewModel.nearbyLandmarks.value,
        )
        assertEquals(1, location.collections)
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf(lausanne, ouchy, nextPosition), landmarks.requests)
        assertEquals(NearbyLandmarksState.Loaded(listOf(castle)), viewModel.nearbyLandmarks.value)
      }

  @Test
  fun reportsNetworkFailures() =
      runTest(dispatcher) {
        landmarks.failure = NearbyLandmarkException.Network()

        val viewModel = loadedViewModel()

        assertEquals(
            NearbyLandmarksState.Failed(NearbyLandmarksFailure.NETWORK),
            viewModel.nearbyLandmarks.value,
        )
      }

  @Test
  fun reportsServiceFailures() =
      runTest(dispatcher) {
        listOf(
                NearbyLandmarkException.ServiceUnavailable("HTTP 429"),
                NearbyLandmarkException.InvalidResponse("not json"),
                IllegalStateException("unexpected"),
            )
            .forEach { failure ->
              landmarks.failure = failure

              val viewModel = loadedViewModel()

              assertEquals(
                  NearbyLandmarksState.Failed(NearbyLandmarksFailure.SERVICE),
                  viewModel.nearbyLandmarks.value,
              )
            }
      }

  @Test
  fun aFailureKeepsTheLastLoadedLandmarks() =
      runTest(dispatcher) {
        landmarks.result = listOf(cathedral)
        val viewModel = loadedViewModel()
        landmarks.failure = NearbyLandmarkException.Network()

        location.emit(ouchy)
        runCurrent()

        assertEquals(
            NearbyLandmarksState.Failed(NearbyLandmarksFailure.NETWORK, listOf(cathedral)),
            viewModel.nearbyLandmarks.value,
        )
      }

  @Test
  fun retrySearchesTheSamePositionAgain() =
      runTest(dispatcher) {
        landmarks.failure = NearbyLandmarkException.Network()
        val viewModel = loadedViewModel()
        val states = collect(viewModel)
        landmarks.failure = null
        landmarks.result = listOf(cathedral)

        viewModel.retryNearbyLandmarks()
        runCurrent()

        assertEquals(
            listOf(
                NearbyLandmarksState.Failed(NearbyLandmarksFailure.NETWORK),
                NearbyLandmarksState.Loading,
                NearbyLandmarksState.Loaded(listOf(cathedral)),
            ),
            states,
        )
        assertEquals(listOf(lausanne, lausanne), landmarks.requests)
      }

  @Test
  fun explicitRefreshKeepsCachedPinsWhileRunningAndReleasesTheButtonAfterFailure() =
      runTest(dispatcher) {
        landmarks.result = listOf(cathedral)
        val viewModel = loadedViewModel()
        val gate = CompletableDeferred<Unit>()
        landmarks.gate = gate
        landmarks.failure = NearbyLandmarkException.Network()

        viewModel.refreshNearbyLandmarks()
        viewModel.refreshNearbyLandmarks()
        runCurrent()

        assertTrue(viewModel.nearbyRefreshing.value)
        assertEquals(listOf(lausanne, lausanne), landmarks.requests)
        assertEquals(
            NearbyLandmarksState.Loaded(listOf(cathedral)),
            viewModel.nearbyLandmarks.value,
        )
        gate.complete(Unit)
        runCurrent()
        assertFalse(viewModel.nearbyRefreshing.value)
        assertEquals(
            NearbyLandmarksState.Failed(NearbyLandmarksFailure.NETWORK, listOf(cathedral)),
            viewModel.nearbyLandmarks.value,
        )

        landmarks.failure = null
        landmarks.result = emptyList()
        viewModel.refreshNearbyLandmarks()
        runCurrent()
        assertEquals(NearbyLandmarksState.Loaded(emptyList()), viewModel.nearbyLandmarks.value)
      }

  @Test
  fun refreshCanRecoverPositionAfterTheLocationStreamReportsNoFix() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        collect(viewModel)
        viewModel.refreshNearbyLandmarks()
        runCurrent()
        assertTrue(landmarks.requests.isEmpty())

        grant(viewModel)
        runCurrent()
        location.emit(null)
        runCurrent()
        assertNull(viewModel.nearbyLocation.value)

        landmarks.result = listOf(cathedral)
        viewModel.refreshNearbyLandmarks()
        runCurrent()
        assertEquals(2, location.currentCalls)
        assertEquals(lausanne, viewModel.nearbyLocation.value)
        assertEquals(listOf(lausanne), landmarks.requests)
        assertFalse(viewModel.nearbyRefreshing.value)
        assertEquals(
            NearbyLandmarksState.Loaded(listOf(cathedral)),
            viewModel.nearbyLandmarks.value,
        )
      }

  @Test
  fun retryDoesNothingUnlessTheSearchFailed() =
      runTest(dispatcher) {
        landmarks.result = listOf(cathedral)
        val viewModel = loadedViewModel()

        viewModel.retryNearbyLandmarks()
        runCurrent()

        assertEquals(1, landmarks.requests.size)
        assertEquals(
            NearbyLandmarksState.Loaded(listOf(cathedral)),
            viewModel.nearbyLandmarks.value,
        )
      }

  @Test
  fun revokingPermissionStopsFollowingTheUserAndReturnsToIdle() =
      runTest(dispatcher) {
        landmarks.result = listOf(cathedral)
        val viewModel = loadedViewModel()
        assertEquals(1, location.active)
        assertEquals(lausanne, viewModel.nearbyLocation.value)

        viewModel.onPermissionStateChanged(false, LocationPermissionDecision.DENIED)
        assertNull(viewModel.nearbyLocation.value)
        runCurrent()

        assertEquals(NearbyLandmarksState.Idle, viewModel.nearbyLandmarks.value)
        assertEquals(0, location.active)
      }

  @Test
  fun grantingPermissionAgainFollowsTheUserAgain() =
      runTest(dispatcher) {
        val viewModel = loadedViewModel()
        viewModel.onPermissionStateChanged(false, LocationPermissionDecision.DENIED)
        runCurrent()

        grant(viewModel)
        runCurrent()

        assertEquals(2, location.collections)
        assertEquals(1, location.active)
      }

  @Test
  fun stopsFollowingTheUserShortlyAfterTheUiStopsCollecting() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        grant(viewModel)
        val collector = backgroundScope.launch { viewModel.nearbyLandmarks.collect {} }
        runCurrent()
        assertEquals(1, location.active)

        collector.cancel()
        advanceTimeBy(4_999)
        assertEquals(1, location.active)
        advanceTimeBy(2)

        assertEquals(0, location.active)
      }

  @Test
  fun keepsTheLandmarksWhenTheUiCollectsAgainAfterStopping() =
      runTest(dispatcher) {
        landmarks.result = listOf(cathedral)
        val viewModel = createViewModel()
        grant(viewModel)
        stopCollecting(loadOnceAt(viewModel, lausanne))

        val states = collect(viewModel)
        runCurrent()
        location.emit(null)
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        landmarks.gate = gate
        landmarks.failure = NearbyLandmarkException.Network()
        location.emit(ouchy)
        runCurrent()
        assertEquals(
            NearbyLandmarksState.Loaded(listOf(cathedral)),
            viewModel.nearbyLandmarks.value,
        )
        gate.complete(Unit)
        runCurrent()

        assertEquals(
            listOf(
                NearbyLandmarksState.Loaded(listOf(cathedral)),
                NearbyLandmarksState.Failed(NearbyLandmarksFailure.NETWORK, listOf(cathedral)),
            ),
            states,
        )
      }

  @Test
  fun revokingPermissionForgetsTheLoadedLandmarks() =
      runTest(dispatcher) {
        landmarks.result = listOf(cathedral)
        val viewModel = loadedViewModel()
        viewModel.onPermissionStateChanged(false, LocationPermissionDecision.DENIED)
        runCurrent()
        grant(viewModel)
        runCurrent()
        landmarks.failure = NearbyLandmarkException.Network()

        location.emit(ouchy)
        runCurrent()

        assertEquals(
            NearbyLandmarksState.Failed(NearbyLandmarksFailure.NETWORK),
            viewModel.nearbyLandmarks.value,
        )
      }

  @Test
  fun revokingPermissionWhileTheUiIsAwayForgetsTheLoadedLandmarks() =
      runTest(dispatcher) {
        landmarks.result = listOf(cathedral)
        val viewModel = createViewModel()
        grant(viewModel)
        stopCollecting(loadOnceAt(viewModel, lausanne))
        viewModel.onPermissionStateChanged(false, LocationPermissionDecision.DENIED)
        grant(viewModel)

        collect(viewModel)
        runCurrent()

        assertEquals(NearbyLandmarksState.Idle, viewModel.nearbyLandmarks.value)
      }

  @Test
  fun showsEveryLandmarkEvenWhereTheUserHasSavedMonuments() =
      runTest(dispatcher) {
        // Nearby landmarks are independent of ROAM data: a saved guide at the same place does not
        // hide or change them.
        val savedCathedral =
            Guide(
                id = "guide-1",
                photoBytes = byteArrayOf(1),
                monumentName = "Lausanne Cathedral",
                confidence = 0.9,
                history = "History.",
                facts = emptyList(),
                culture = "Culture.",
                location = cathedral.coordinates,
            )
        landmarks.result = listOf(cathedral, castle)

        val viewModel =
            loadedViewModel(savedGuides = FakeSavedGuideRepository(listOf(savedCathedral)))

        assertEquals(
            NearbyLandmarksState.Loaded(listOf(cathedral, castle)),
            viewModel.nearbyLandmarks.value,
        )
      }

  @Test
  fun doesNotChangeTheOneShotLocationState() =
      runTest(dispatcher) {
        val viewModel = loadedViewModel()

        assertTrue(viewModel.uiState.value is ExploreUiState.LocationAvailable)
        assertEquals(1, location.currentCalls)
      }

  private fun createViewModel(
      repository: NearbyLandmarkRepository? = landmarks,
      savedGuides: FakeSavedGuideRepository = FakeSavedGuideRepository(),
      initialFilterSelection: ExploreFilterSelection = ExploreFilterSelection(),
      saveFilterSelection: (ExploreFilterSelection) -> Unit = {},
  ) =
      ExploreViewModel(
          location,
          savedGuides,
          FakeOfflineBaseMapRepository(),
          friendRepository = mock(),
          publicProfileRepository = mock(),
          monumentSharingRepository = mock(),
          nearbyLandmarkRepository = repository,
          initialFilterSelection = initialFilterSelection,
          saveFilterSelection = saveFilterSelection,
      )

  private fun grant(viewModel: ExploreViewModel) {
    viewModel.onPermissionStateChanged(true, LocationPermissionDecision.GRANTED)
  }

  @Test
  fun selectingFiltersPersistsChangesWithoutRequeryingNearbyAndCanReturnToAll() =
      runTest(dispatcher) {
        val initial = ExploreFilterSelection(setOf(ExploreFilter.NEARBY))
        val writes = mutableListOf<ExploreFilterSelection>()
        val viewModel =
            createViewModel(
                initialFilterSelection = initial,
                saveFilterSelection = { writes += it },
            )
        assertEquals(initial, viewModel.filteredMap.value.selection)
        grant(viewModel)
        backgroundScope.launch { viewModel.filteredMap.collect {} }
        runCurrent()
        landmarks.result = listOf(cathedral)
        location.emit(lausanne)
        runCurrent()
        assertEquals(cathedral, viewModel.filteredMap.value.nearby.single().landmark)

        viewModel.toggleFilter(ExploreFilter.MINE)
        runCurrent()
        assertEquals(cathedral, viewModel.filteredMap.value.nearby.single().landmark)
        viewModel.toggleFilter(ExploreFilter.NEARBY)
        runCurrent()
        assertTrue(viewModel.filteredMap.value.nearby.isEmpty())
        viewModel.toggleFilter(ExploreFilter.ALL)
        runCurrent()
        assertEquals(cathedral, viewModel.filteredMap.value.nearby.single().landmark)
        assertEquals(listOf(lausanne), landmarks.requests)
        assertEquals(
            listOf(
                initial.toggle(ExploreFilter.MINE),
                ExploreFilterSelection(setOf(ExploreFilter.MINE)),
                ExploreFilterSelection(),
            ),
            writes,
        )
      }

  /** A view model with permission, collected by a UI, after one position at [lausanne]. */
  private fun TestScope.loadedViewModel(
      savedGuides: FakeSavedGuideRepository = FakeSavedGuideRepository()
  ): ExploreViewModel {
    val viewModel = createViewModel(savedGuides = savedGuides)
    grant(viewModel)
    collect(viewModel)
    runCurrent()
    location.emit(lausanne)
    runCurrent()
    return viewModel
  }

  /** Collects [viewModel] as a UI that can leave, and loads the landmarks around [position]. */
  private fun TestScope.loadOnceAt(viewModel: ExploreViewModel, position: Coordinates): Job {
    val collector = backgroundScope.launch { viewModel.nearbyLandmarks.collect {} }
    runCurrent()
    location.emit(position)
    runCurrent()
    assertTrue(viewModel.nearbyLandmarks.value is NearbyLandmarksState.Loaded)
    return collector
  }

  /** Stops [collector] and waits until the view model stops following the user. */
  private fun TestScope.stopCollecting(collector: Job) {
    collector.cancel()
    advanceTimeBy(5_001)
    assertEquals(0, location.active)
  }

  /** Collects every nearby state from now on, as the UI would, until the test ends. */
  private fun TestScope.collect(viewModel: ExploreViewModel): List<NearbyLandmarksState> {
    val states = mutableListOf<NearbyLandmarksState>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      viewModel.nearbyLandmarks.toList(states)
    }
    return states
  }

  /** Location provider whose updates are pushed by the test. */
  private class FakeLocationUpdates : LocationProvider {
    private val positions = MutableSharedFlow<Coordinates?>(extraBufferCapacity = 16)
    var collections = 0
    var active = 0
    var currentCalls = 0

    override suspend fun currentCoordinates(): Coordinates? {
      currentCalls++
      return Coordinates(46.5191, 6.6323)
    }

    override fun locationUpdates(): Flow<Coordinates?> = flow {
      collections++
      active++
      try {
        emitAll(positions)
      } finally {
        active--
      }
    }

    fun emit(position: Coordinates?) {
      check(positions.tryEmit(position))
    }
  }

  /** Landmark source that records requests and answers with [result] or [failure]. */
  private class FakeNearbyLandmarks : NearbyLandmarkRepository {
    val requests = mutableListOf<Coordinates>()
    val resultsByPosition = mutableMapOf<Coordinates, List<NearbyLandmark>>()
    var result: List<NearbyLandmark> = emptyList()
    var failure: Exception? = null
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun landmarksAround(center: Coordinates): List<NearbyLandmark> {
      requests += center
      gate?.await()
      failure?.let { throw it }
      return resultsByPosition[center] ?: result
    }
  }
}
