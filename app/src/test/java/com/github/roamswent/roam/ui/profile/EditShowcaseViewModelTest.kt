// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.network.WriteNotConfirmedException
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.model.showcase.ShowcaseRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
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

@OptIn(ExperimentalCoroutinesApi::class)
class EditShowcaseViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun load_filtersUnknownAndExcessSelections() = runTest {
    val monuments = monuments(4)
    val repository =
        FakeShowcaseRepository(
            monuments = monuments,
            selectedIds = listOf("m3", "m1", "m2", "m4", "m2", "unknown"),
        )
    val viewModel = EditShowcaseViewModel(repository)

    advanceUntilIdle()

    assertEquals(monuments, viewModel.uiState.value.monuments)
    assertEquals(listOf("m3", "m1", "m2"), viewModel.uiState.value.selectedMonumentIds)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun toggleSelection_enforcesMaximumOfThreeAndAllowsDeselecting() = runTest {
    val repository = FakeShowcaseRepository(monuments = monuments(4))
    val viewModel = EditShowcaseViewModel(repository)
    advanceUntilIdle()

    viewModel.toggleSelection("m1")
    viewModel.toggleSelection("m2")
    viewModel.toggleSelection("m3")
    viewModel.toggleSelection("m4")
    assertEquals(listOf("m1", "m2", "m3"), viewModel.uiState.value.selectedMonumentIds)

    viewModel.toggleSelection("m2")
    viewModel.toggleSelection("m4")
    assertEquals(listOf("m1", "m3", "m4"), viewModel.uiState.value.selectedMonumentIds)
  }

  @Test
  fun toggleSelection_ignoresUnknownMonument() = runTest {
    val viewModel = EditShowcaseViewModel(FakeShowcaseRepository(monuments = monuments(1)))
    advanceUntilIdle()

    viewModel.toggleSelection("unknown")

    assertTrue(viewModel.uiState.value.selectedMonumentIds.isEmpty())
  }

  @Test
  fun searchQueryUsesCollectionMatchingForNamesAndLocations() = runTest {
    val viewModel =
        EditShowcaseViewModel(
            FakeShowcaseRepository(
                monuments =
                    listOf(
                        ShowcaseMonument("tower", "Eiffel Tower", "Paris, France"),
                        ShowcaseMonument("bridge", "Tower Bridge", "London, United Kingdom"),
                    )
            )
        )
    advanceUntilIdle()

    viewModel.onSearchQueryChange("paris")

    assertEquals(listOf("tower"), viewModel.uiState.value.filteredMonuments.map { it.id })
  }

  @Test
  fun reorderSelectedMonument_ignoresInvalidAndUnchangedPositions() = runTest {
    val viewModel =
        EditShowcaseViewModel(
            FakeShowcaseRepository(
                monuments = monuments(3),
                selectedIds = listOf("m1", "m2", "m3"),
            )
        )
    advanceUntilIdle()

    viewModel.reorderSelectedMonument(fromIndex = -1, toIndex = 0)
    viewModel.reorderSelectedMonument(fromIndex = 0, toIndex = 3)
    viewModel.reorderSelectedMonument(fromIndex = 1, toIndex = 1)

    assertEquals(listOf("m1", "m2", "m3"), viewModel.uiState.value.selectedMonumentIds)
  }

  @Test
  fun reorderSelectedMonument_updatesSelectionOrder() = runTest {
    val repository =
        FakeShowcaseRepository(
            monuments = monuments(3),
            selectedIds = listOf("m1", "m2", "m3"),
        )
    val viewModel = EditShowcaseViewModel(repository)
    advanceUntilIdle()

    viewModel.reorderSelectedMonument(fromIndex = 2, toIndex = 0)

    assertEquals(listOf("m3", "m1", "m2"), viewModel.uiState.value.selectedMonumentIds)

    viewModel.save()
    advanceUntilIdle()

    assertEquals(listOf("m3", "m1", "m2"), repository.savedIds)
  }

  @Test
  fun save_persistsSelectionAndSignalsCompletion() = runTest {
    val repository = FakeShowcaseRepository(monuments = monuments(1))
    val viewModel = EditShowcaseViewModel(repository)
    advanceUntilIdle()

    viewModel.toggleSelection("m1")
    viewModel.save()
    advanceUntilIdle()

    assertEquals(listOf("m1"), repository.savedIds)
    assertTrue(viewModel.uiState.value.saveCompleted)
    assertFalse(viewModel.uiState.value.isSaving)

    viewModel.clearSaveCompleted()
    assertFalse(viewModel.uiState.value.saveCompleted)
  }

  @Test
  fun shareGuides_isLoadedAndSavedWithTheSelection() = runTest {
    val repository =
        FakeShowcaseRepository(
            monuments = monuments(1),
            selectedIds = listOf("m1"),
            sharesGuides = true,
        )
    val viewModel = EditShowcaseViewModel(repository)
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.shareGuides)

    viewModel.setShareGuides(false)
    assertFalse(viewModel.uiState.value.shareGuides)
    viewModel.save()
    advanceUntilIdle()

    assertEquals(false, repository.savedShareGuides)
    assertEquals(listOf("m1"), repository.savedIds)
  }

  @Test
  fun setShareGuides_isIgnoredWhileSaving() = runTest {
    val saveGate = CompletableDeferred<Unit>()
    val repository = FakeShowcaseRepository(monuments = monuments(1), saveGate = saveGate)
    val viewModel = EditShowcaseViewModel(repository)
    advanceUntilIdle()

    viewModel.save()
    runCurrent()
    viewModel.setShareGuides(true)

    assertFalse(viewModel.uiState.value.shareGuides)
    saveGate.complete(Unit)
    advanceUntilIdle()
    assertEquals(false, repository.savedShareGuides)
  }

  @Test
  fun load_reportsRepositoryError() = runTest {
    val viewModel =
        EditShowcaseViewModel(
            FakeShowcaseRepository(
                monuments = emptyList(),
                loadException = IllegalStateException("load failed"),
            )
        )

    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals("load failed", viewModel.uiState.value.loadingError?.message)
  }

  @Test
  fun save_reportsRepositoryError() = runTest {
    val repository =
        FakeShowcaseRepository(
            monuments = monuments(1),
            saveException = IllegalStateException("save failed"),
        )
    val viewModel = EditShowcaseViewModel(repository)
    advanceUntilIdle()

    viewModel.toggleSelection("m1")
    viewModel.save()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isSaving)
    assertEquals(listOf("m1"), viewModel.uiState.value.selectedMonumentIds)
    assertEquals("save failed", viewModel.uiState.value.saveError?.message)
  }

  @Test
  fun save_ignoresSecondRequestWhileSaving() = runTest {
    val saveGate = CompletableDeferred<Unit>()
    val repository =
        FakeShowcaseRepository(
            monuments = monuments(2),
            selectedIds = listOf("m1", "m2"),
            saveGate = saveGate,
        )
    val viewModel = EditShowcaseViewModel(repository)
    advanceUntilIdle()

    viewModel.save()
    viewModel.save()
    viewModel.reorderSelectedMonument(fromIndex = 0, toIndex = 1)
    runCurrent()

    assertTrue(viewModel.uiState.value.isSaving)
    assertEquals(1, repository.saveCalls)
    assertEquals(listOf("m1", "m2"), viewModel.uiState.value.selectedMonumentIds)

    saveGate.complete(Unit)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isSaving)
    assertTrue(viewModel.uiState.value.saveCompleted)
  }

  @Test
  fun save_ignoresRequestsWhileLoadingOrAfterLoadingError() = runTest {
    val loadingRepository = FakeShowcaseRepository(monuments = monuments(1), blockLoading = true)
    val loadingViewModel = EditShowcaseViewModel(loadingRepository)

    loadingViewModel.save()
    runCurrent()

    assertEquals(0, loadingRepository.saveCalls)

    val errorRepository =
        FakeShowcaseRepository(
            monuments = emptyList(),
            loadException = IllegalStateException("load failed"),
        )
    val errorViewModel = EditShowcaseViewModel(errorRepository)
    advanceUntilIdle()

    errorViewModel.save()

    assertEquals(0, errorRepository.saveCalls)
  }

  @Test
  fun save_offlineWritesNothingAndShowsTheOfflineDialog() = runTest {
    var isOnline = false
    val repository = FakeShowcaseRepository(monuments = monuments(1))
    val viewModel = EditShowcaseViewModel(repository, networkStatus = NetworkStatus { isOnline })
    advanceUntilIdle()

    viewModel.toggleSelection("m1")
    viewModel.save()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(0, repository.saveCalls)
    assertTrue(state.showOfflineDialog)
    assertFalse(state.isSaving)
    assertFalse(state.saveCompleted)
    assertNull(state.saveError)
    // The selection is kept, so the user can save it once back online.
    assertEquals(listOf("m1"), state.selectedMonumentIds)

    viewModel.dismissOfflineDialog()
    assertFalse(viewModel.uiState.value.showOfflineDialog)

    isOnline = true
    viewModel.save()
    advanceUntilIdle()
    assertEquals(listOf("m1"), repository.savedIds)
    assertTrue(viewModel.uiState.value.saveCompleted)
    assertFalse(viewModel.uiState.value.showOfflineDialog)
  }

  @Test
  fun save_notConfirmedByTheServerCompletesAsPending() = runTest {
    val repository =
        FakeShowcaseRepository(
            monuments = monuments(1),
            saveException = WriteNotConfirmedException(),
        )
    val viewModel = EditShowcaseViewModel(repository)
    advanceUntilIdle()

    viewModel.toggleSelection("m1")
    viewModel.save()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertTrue(state.saveCompleted)
    assertTrue(state.savePending)
    assertFalse(state.isSaving)
    assertNull(state.saveError)

    viewModel.clearSaveCompleted()
    assertFalse(viewModel.uiState.value.saveCompleted)
    assertFalse(viewModel.uiState.value.savePending)
  }

  @Test
  fun save_confirmedByTheServerIsNotPending() = runTest {
    val viewModel =
        EditShowcaseViewModel(
            FakeShowcaseRepository(monuments = monuments(1)),
            networkStatus = NetworkStatus { true },
        )
    advanceUntilIdle()

    viewModel.save()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.saveCompleted)
    assertFalse(viewModel.uiState.value.savePending)
  }

  private fun monuments(count: Int): List<ShowcaseMonument> =
      (1..count).map { ShowcaseMonument(id = "m$it", name = "Monument $it") }

  private class FakeShowcaseRepository(
      private val monuments: List<ShowcaseMonument>,
      private val selectedIds: List<String> = emptyList(),
      private val blockLoading: Boolean = false,
      private val loadException: Exception? = null,
      private val saveException: Exception? = null,
      private val saveGate: CompletableDeferred<Unit>? = null,
      private val sharesGuides: Boolean = false,
  ) : ShowcaseRepository {
    var savedIds: List<String> = emptyList()
    var savedShareGuides: Boolean? = null
    var saveCalls = 0

    override suspend fun getAvailableMonuments(): List<ShowcaseMonument> {
      loadException?.let { throw it }
      if (blockLoading) kotlinx.coroutines.awaitCancellation()
      return monuments
    }

    override suspend fun getSelectedMonumentIds(): List<String> = selectedIds

    override suspend fun isSharingGuides(): Boolean = sharesGuides

    override suspend fun saveSelectedMonumentIds(monumentIds: List<String>, shareGuides: Boolean) {
      saveCalls++
      saveException?.let { throw it }
      saveGate?.await()
      savedIds = monumentIds
      savedShareGuides = shareGuides
    }
  }
}
