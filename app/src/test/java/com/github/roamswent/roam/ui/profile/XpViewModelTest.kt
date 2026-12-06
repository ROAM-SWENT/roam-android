// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.ui.profile

import com.github.roamswent.roam.model.xp.UserXp
import com.github.roamswent.roam.model.xp.XpRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class XpViewModelTest {
  private val repository = mockk<XpRepository>()

  @Test
  fun loadExposesSuccessAndErrorStates() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    try {
      val viewModel = XpViewModel(repository)
      val failure = IllegalStateException("read failed")
      coEvery { repository.getXp() } returns UserXp(31L) andThenThrows failure

      viewModel.load()
      runCurrent()
      assertEquals(UserXp(31L), viewModel.uiState.value.xp)
      assertEquals(false, viewModel.uiState.value.isLoading)
      assertNull(viewModel.uiState.value.error)

      viewModel.load()
      runCurrent()
      assertEquals(UserXp(31L), viewModel.uiState.value.xp)
      assertEquals(failure, viewModel.uiState.value.error)
      assertEquals(false, viewModel.uiState.value.isLoading)
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun observeExposesLatestBalanceAndLoadingState() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    try {
      coEvery { repository.observeXp() } returns flowOf(UserXp(2L), UserXp(8L))
      val viewModel = XpViewModel(repository)

      viewModel.observe()
      runCurrent()

      assertEquals(UserXp(8L), viewModel.uiState.value.xp)
      assertEquals(false, viewModel.uiState.value.isLoading)
      assertNull(viewModel.uiState.value.error)
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun observeHandlesErrorsAndCancellation() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    try {
      val failure = IllegalStateException("Observation failed")
      every { repository.observeXp() } returns
          flow { throw failure } andThen
          flow { throw CancellationException() } andThen
          emptyFlow()

      val viewModel = XpViewModel(repository)

      viewModel.observe()
      runCurrent()
      assertEquals(failure, viewModel.uiState.value.error)
      assertEquals(false, viewModel.uiState.value.isLoading)

      viewModel.observe()
      runCurrent()
      assertNull(viewModel.uiState.value.error)
      assertEquals(false, viewModel.uiState.value.isLoading)

      viewModel.observe()
      runCurrent()
      assertEquals(false, viewModel.uiState.value.isLoading)
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun loadHandlesCancellation() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    try {
      coEvery { repository.getXp() } throws CancellationException()
      val viewModel = XpViewModel(repository)
      viewModel.load()
      runCurrent()
      assertNull(viewModel.uiState.value.error)
      assertEquals(false, viewModel.uiState.value.isLoading)
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun observeCancelsActiveObservation() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    try {
      var cancelled = false

      every { repository.observeXp() } returns
          flow {
            try {
              awaitCancellation()
            } finally {
              cancelled = true
            }
          } andThen
          flowOf(UserXp(42L))

      val viewModel = XpViewModel(repository)

      viewModel.observe()
      runCurrent()
      assertEquals(false, cancelled)

      viewModel.observe()
      runCurrent()
      assertEquals(true, cancelled)
      assertEquals(UserXp(42L), viewModel.uiState.value.xp)
      assertEquals(false, viewModel.uiState.value.isLoading)
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun observeCancelsActiveLoad() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    try {
      var cancelled = false

      coEvery { repository.getXp() } coAnswers
          {
            try {
              awaitCancellation()
            } finally {
              cancelled = true
            }
          }

      every { repository.observeXp() } returns flowOf(UserXp(42L))

      val viewModel = XpViewModel(repository)

      viewModel.load()
      runCurrent()
      assertEquals(false, cancelled)
      assertEquals(true, viewModel.uiState.value.isLoading)

      viewModel.observe()
      runCurrent()

      assertEquals(true, cancelled)
      assertEquals(UserXp(42L), viewModel.uiState.value.xp)
      assertEquals(false, viewModel.uiState.value.isLoading)
      assertNull(viewModel.uiState.value.error)
    } finally {
      Dispatchers.resetMain()
    }
  }
}
