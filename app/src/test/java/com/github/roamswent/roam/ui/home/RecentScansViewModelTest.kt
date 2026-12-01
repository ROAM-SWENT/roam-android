/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.home

import androidx.lifecycle.ViewModelStore
import com.github.roamswent.roam.model.guide.FakeSavedGuideRepository
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecentScansViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val store = ViewModelStore()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    store.clear()
    Dispatchers.resetMain()
  }

  private fun viewModel(repository: FakeSavedGuideRepository) =
      RecentScansViewModel(repository).also { store.put("recent", it) }

  @Test
  fun startsLoadingUntilTheCollectionArrives() =
      runTest(dispatcher) {
        val viewModel = viewModel(FakeSavedGuideRepository())
        assertTrue(viewModel.uiState.value.isLoading)

        runCurrent()

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.guides.isEmpty())
        assertFalse(viewModel.uiState.value.hasError)
      }

  @Test
  fun ordersGuidesNewestFirstWithUndatedGuidesLast() =
      runTest(dispatcher) {
        val repository =
            FakeSavedGuideRepository(
                listOf(guide("old", 1_000), guide("undated", null), guide("new", 3_000))
            )
        val viewModel = viewModel(repository)
        runCurrent()

        assertEquals(listOf("new", "old", "undated"), viewModel.uiState.value.guides.map { it.id })
      }

  @Test
  fun keepsOnlyTheMostRecentGuides() =
      runTest(dispatcher) {
        val repository = FakeSavedGuideRepository((1..15).map { guide("g$it", it.toLong()) })
        val viewModel = viewModel(repository)
        runCurrent()

        val ids = viewModel.uiState.value.guides.map { it.id }
        assertEquals(RECENT_SCANS_LIMIT, ids.size)
        assertEquals("g15", ids.first())
        assertEquals("g6", ids.last())
      }

  @Test
  fun asksTheRepositoryForTheRecentScansLimit() =
      runTest(dispatcher) {
        var requestedLimit: Int? = null
        val repository =
            object : SavedGuideRepository by FakeSavedGuideRepository() {
              override fun observeRecentGuides(limit: Int): Flow<List<Guide>> {
                requestedLimit = limit
                return flow { emit(emptyList()) }
              }
            }
        RecentScansViewModel(repository).also { store.put("limit", it) }
        runCurrent()

        assertEquals(RECENT_SCANS_LIMIT, requestedLimit)
      }

  @Test
  fun updatesWhenAGuideIsScannedOrDeleted() =
      runTest(dispatcher) {
        val repository = FakeSavedGuideRepository(listOf(guide("old", 1_000)))
        val viewModel = viewModel(repository)
        runCurrent()

        repository.addGuide(guide("new", 2_000))
        runCurrent()
        assertEquals(listOf("new", "old"), viewModel.uiState.value.guides.map { it.id })

        repository.removeGuide("new")
        runCurrent()
        assertEquals(listOf("old"), viewModel.uiState.value.guides.map { it.id })
      }

  @Test
  fun streamErrorKeepsTheLastListAndReportsIt() =
      runTest(dispatcher) {
        val repository =
            object : SavedGuideRepository by FakeSavedGuideRepository() {
              override fun observeRecentGuides(limit: Int): Flow<List<Guide>> = flow {
                emit(listOf(guide("kept", 1_000)))
                throw IllegalStateException("listener failed")
              }
            }
        val viewModel = RecentScansViewModel(repository).also { store.put("failing", it) }
        runCurrent()

        val state = viewModel.uiState.value
        assertTrue(state.hasError)
        assertFalse(state.isLoading)
        assertEquals(listOf("kept"), state.guides.map { it.id })
      }

  @Test
  fun failingRepositoryReportsAnErrorWithoutGuides() =
      runTest(dispatcher) {
        val repository = FakeSavedGuideRepository().apply { loadError = IllegalStateException() }
        val viewModel = viewModel(repository)
        runCurrent()

        assertTrue(viewModel.uiState.value.hasError)
        assertTrue(viewModel.uiState.value.guides.isEmpty())
      }

  @Test
  fun observingAgainAfterAnErrorRecovers() =
      runTest(dispatcher) {
        val repository =
            FakeSavedGuideRepository(listOf(guide("old", 1_000))).apply {
              loadError = IllegalStateException()
            }
        val viewModel = viewModel(repository)
        runCurrent()

        repository.loadError = null
        viewModel.observeRecentScans()
        runCurrent()
        repository.addGuide(guide("new", 2_000))
        runCurrent()

        assertFalse(viewModel.uiState.value.hasError)
        assertEquals(listOf("new", "old"), viewModel.uiState.value.guides.map { it.id })
      }

  @Test
  fun observingAgainWhileActiveKeepsTheSameSubscription() =
      runTest(dispatcher) {
        var subscriptions = 0
        val repository =
            object : SavedGuideRepository by FakeSavedGuideRepository() {
              override fun observeRecentGuides(limit: Int): Flow<List<Guide>> = flow {
                subscriptions++
                awaitCancellation()
              }
            }
        val viewModel = RecentScansViewModel(repository).also { store.put("active", it) }
        runCurrent()

        viewModel.observeRecentScans()
        runCurrent()

        assertEquals(1, subscriptions)
      }

  private fun guide(id: String, discoveryDate: Long?) =
      Guide(
          id = id,
          photoBytes = ByteArray(0),
          monumentName = id,
          confidence = 0.9,
          history = "",
          facts = emptyList(),
          culture = "",
          discoveryDate = discoveryDate,
      )
}
