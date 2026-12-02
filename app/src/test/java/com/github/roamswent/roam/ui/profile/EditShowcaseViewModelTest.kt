// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.ui.profile

import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.model.showcase.ShowcaseRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
            selectedIds = setOf("m1", "m2", "m3", "unknown"),
        )
    val viewModel = EditShowcaseViewModel(repository)

    advanceUntilIdle()

    assertEquals(monuments, viewModel.uiState.value.monuments)
    assertEquals(listOf("m1", "m2", "m3"), viewModel.uiState.value.selectedMonumentIds)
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
  fun reorderSelectedMonument_updatesSelectionOrder() = runTest {
    val repository =
        FakeShowcaseRepository(
            monuments = monuments(3),
            selectedIds = setOf("m1", "m2", "m3"),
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
  }

  private fun monuments(count: Int): List<ShowcaseMonument> =
      (1..count).map { ShowcaseMonument(id = "m$it", name = "Monument $it") }

  private class FakeShowcaseRepository(
      private val monuments: List<ShowcaseMonument>,
      private val selectedIds: Set<String> = emptySet(),
  ) : ShowcaseRepository {
    var savedIds: List<String> = emptyList()

    override suspend fun getAvailableMonuments(): List<ShowcaseMonument> = monuments

    override suspend fun getSelectedMonumentIds(): Set<String> = selectedIds

    override suspend fun saveSelectedMonumentIds(monumentIds: List<String>) {
      savedIds = monumentIds
    }
  }
}
