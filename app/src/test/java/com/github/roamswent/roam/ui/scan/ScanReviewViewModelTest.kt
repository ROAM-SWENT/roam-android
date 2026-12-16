// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.scan

import android.net.Uri
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.ai.BlockedException
import com.github.roamswent.roam.model.ai.ConfigurationException
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.ai.MonumentNotIdentifiedException
import com.github.roamswent.roam.model.ai.NetworkUnavailableException
import com.github.roamswent.roam.model.ai.ParseException
import com.github.roamswent.roam.model.ai.RejectedImageException
import com.github.roamswent.roam.model.ai.RejectionReason
import com.github.roamswent.roam.model.ai.TransientException
import com.github.roamswent.roam.repository.CaptureSender
import com.github.roamswent.roam.repository.CapturedImageManager
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ScanReviewViewModelTest {
  private val capturedImageManager = mockk<CapturedImageManager>()
  private val captureSender = mockk<CaptureSender>()
  private val dispatcher = StandardTestDispatcher()
  private val uri = Uri.parse("content://example/capture.jpg")
  private val guide =
      MonumentGuide(
          monumentName = "Eiffel Tower",
          confidence = 0.95,
          history = "Built in 1889.",
          facts = listOf("330 meters tall"),
          culture = "Symbol of Paris.",
          language = "en",
      )

  @Before
  fun setMainDispatcher() {
    Dispatchers.setMain(dispatcher)
    coEvery { captureSender.prepare(any()) } just Runs
  }

  @After
  fun resetMainDispatcher() {
    Dispatchers.resetMain()
  }

  @Test
  fun setUriStartsReviewingWithoutNavigation() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        val events = collectEvents(viewModel)

        viewModel.setUri(uri)
        advanceUntilIdle()

        assertEquals(ScanReviewUiState.Reviewing(uri), viewModel.state.value)
        assertTrue(events.isEmpty())
      }

  @Test
  fun setUriPreparesThePhotoOnceWithoutSendingIt() =
      runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.setUri(uri)
        viewModel.setUri(uri)
        advanceUntilIdle()

        coVerify(exactly = 1) { captureSender.prepare(uri) }
        coVerify(exactly = 0) { captureSender.send(any()) }
      }

  @Test
  fun reviewStaysUsableWhileThePhotoIsPrepared() =
      runTest(dispatcher) {
        val preparation = CompletableDeferred<Unit>()
        coEvery { captureSender.prepare(uri) } coAnswers { preparation.await() }
        val viewModel = viewModel()

        viewModel.setUri(uri)
        advanceUntilIdle()
        assertEquals(ScanReviewUiState.Reviewing(uri), viewModel.state.value)
        viewModel.onRetake()
        assertEquals(ScanReviewUiState.ConfirmRetake(uri), viewModel.state.value)

        preparation.complete(Unit)
        advanceUntilIdle()
        assertEquals(ScanReviewUiState.ConfirmRetake(uri), viewModel.state.value)
      }

  @Test
  fun cancelRetakeReturnsToReviewingWithoutDeleting() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.setUri(uri)
        viewModel.onRetake()

        assertEquals(ScanReviewUiState.ConfirmRetake(uri), viewModel.state.value)
        viewModel.cancelRetake()

        assertEquals(ScanReviewUiState.Reviewing(uri), viewModel.state.value)
        coVerify(exactly = 0) { capturedImageManager.deleteCapture(any()) }
      }

  @Test
  fun confirmRetakeDeletesAndNavigatesToCapture() =
      runTest(dispatcher) {
        val deleteStarted = CompletableDeferred<Unit>()
        val allowDelete = CompletableDeferred<Boolean>()
        coEvery { capturedImageManager.deleteCapture(uri) } coAnswers
            {
              deleteStarted.complete(Unit)
              allowDelete.await()
            }
        val viewModel = viewModel()
        val events = collectEvents(viewModel)
        viewModel.setUri(uri)
        viewModel.onRetake()

        viewModel.confirmRetake()
        assertEquals(ScanReviewUiState.Deleting(uri), viewModel.state.value)
        runCurrent()
        assertTrue(deleteStarted.isCompleted)
        assertEquals(ScanReviewUiState.Deleting(uri), viewModel.state.value)
        assertTrue(events.isEmpty())

        allowDelete.complete(true)
        advanceUntilIdle()

        coVerify(exactly = 1) { capturedImageManager.deleteCapture(uri) }
        assertEquals(listOf(ScanReviewNavigationEvent.BackToCapture), events)
      }

  @Test
  fun retakeWithFailedDeletionStaysOnReview() =
      runTest(dispatcher) {
        coEvery { capturedImageManager.deleteCapture(uri) } returns false
        val viewModel = viewModel()
        val events = collectEvents(viewModel)
        viewModel.setUri(uri)
        viewModel.onRetake()

        viewModel.confirmRetake()
        advanceUntilIdle()

        coVerify(exactly = 1) { capturedImageManager.deleteCapture(uri) }
        assertEquals(ScanReviewUiState.DeleteFailed(uri), viewModel.state.value)
        assertTrue(events.isEmpty())
      }

  @Test
  fun retakeWithThrowingDeletionStaysOnReview() =
      runTest(dispatcher) {
        coEvery { capturedImageManager.deleteCapture(uri) } throws
            IllegalStateException("delete failed")
        val viewModel = viewModel()
        val events = collectEvents(viewModel)
        viewModel.setUri(uri)
        viewModel.onRetake()

        viewModel.confirmRetake()
        advanceUntilIdle()

        coVerify(exactly = 1) { capturedImageManager.deleteCapture(uri) }
        assertEquals(ScanReviewUiState.DeleteFailed(uri), viewModel.state.value)
        assertTrue(events.isEmpty())
      }

  @Test
  fun confirmRetakeCancellationIsNotTreatedAsDeleteFailed() =
      runTest(dispatcher) {
        coEvery { capturedImageManager.deleteCapture(uri) } throws
            CancellationException("cancelled")
        val viewModel = viewModel()
        viewModel.setUri(uri)
        viewModel.onRetake()

        viewModel.confirmRetake()
        advanceUntilIdle()

        assertEquals(ScanReviewUiState.Deleting(uri), viewModel.state.value)
      }

  @Test
  fun deleteErrorRetrySucceedsAndNavigates() =
      runTest(dispatcher) {
        coEvery { capturedImageManager.deleteCapture(uri) } returnsMany listOf(false, true)
        val viewModel = viewModel()
        val events = collectEvents(viewModel)
        viewModel.setUri(uri)
        viewModel.onRetake()

        viewModel.confirmRetake()
        advanceUntilIdle()
        assertEquals(ScanReviewUiState.DeleteFailed(uri), viewModel.state.value)

        viewModel.onRetryDelete()
        assertEquals(ScanReviewUiState.Deleting(uri), viewModel.state.value)
        advanceUntilIdle()

        coVerify(exactly = 2) { capturedImageManager.deleteCapture(uri) }
        assertEquals(listOf(ScanReviewNavigationEvent.BackToCapture), events)
      }

  @Test
  fun deleteErrorDismissReturnsToReviewing() =
      runTest(dispatcher) {
        coEvery { capturedImageManager.deleteCapture(uri) } returns false
        val viewModel = viewModel()
        val events = collectEvents(viewModel)
        viewModel.setUri(uri)
        viewModel.onRetake()

        viewModel.confirmRetake()
        advanceUntilIdle()
        assertEquals(ScanReviewUiState.DeleteFailed(uri), viewModel.state.value)

        viewModel.onDismissDeleteError()
        advanceUntilIdle()

        assertEquals(ScanReviewUiState.Reviewing(uri), viewModel.state.value)
        assertTrue(events.isEmpty())
      }

  @Test
  fun sendSuccessTransitionsToSentWithGuide() =
      runTest(dispatcher) {
        coEvery { captureSender.send(uri) } returns Result.success(guide)
        val viewModel = viewModel()
        val events = collectEvents(viewModel)
        viewModel.setUri(uri)

        viewModel.onSend()
        assertEquals(ScanReviewUiState.Sending(uri), viewModel.state.value)
        coVerify(exactly = 0) { captureSender.send(any()) }

        advanceUntilIdle()

        coVerify(exactly = 1) { captureSender.send(uri) }
        assertEquals(ScanReviewUiState.Sent(uri, guide), viewModel.state.value)
        assertTrue(events.isEmpty())
      }

  @Test
  fun sendingLocksAllActionsUntilSenderCompletes() =
      runTest(dispatcher) {
        val sendStarted = CompletableDeferred<Unit>()
        val allowSend = CompletableDeferred<Result<MonumentGuide>>()
        coEvery { captureSender.send(uri) } coAnswers
            {
              sendStarted.complete(Unit)
              allowSend.await()
            }
        val viewModel = viewModel()
        val events = collectEvents(viewModel)
        viewModel.setUri(uri)

        viewModel.onSend()
        advanceUntilIdle()
        assertEquals(ScanReviewUiState.Sending(uri), viewModel.state.value)
        assertTrue(sendStarted.isCompleted)

        viewModel.onSend()
        viewModel.onRetake()
        viewModel.confirmRetake()
        advanceUntilIdle()

        coVerify(exactly = 1) { captureSender.send(uri) }
        coVerify(exactly = 0) { capturedImageManager.deleteCapture(any()) }
        assertEquals(ScanReviewUiState.Sending(uri), viewModel.state.value)
        assertTrue(events.isEmpty())

        allowSend.complete(Result.success(guide))
        advanceUntilIdle()

        assertEquals(ScanReviewUiState.Sent(uri, guide), viewModel.state.value)
        assertTrue(events.isEmpty())
      }

  @Test
  fun sendFailureShowsSendFailedWithGenericMessage() =
      runTest(dispatcher) {
        coEvery { captureSender.send(uri) } returns
            Result.failure(IllegalStateException("send failed"))
        val viewModel = viewModel()
        val events = collectEvents(viewModel)
        viewModel.setUri(uri)

        viewModel.onSend()
        advanceUntilIdle()

        coVerify(exactly = 1) { captureSender.send(uri) }
        assertEquals(
            ScanReviewUiState.SendFailed(uri, R.string.scan_review_error_generic),
            viewModel.state.value,
        )
        assertTrue(events.isEmpty())
      }

  private fun assertSendFailureMapsToResource(
      exception: Throwable,
      expectedMessageRes: Int,
  ) =
      runTest(dispatcher) {
        coEvery { captureSender.send(uri) } returns Result.failure(exception)
        val viewModel = viewModel()
        viewModel.setUri(uri)

        viewModel.onSend()
        advanceUntilIdle()

        assertEquals(ScanReviewUiState.SendFailed(uri, expectedMessageRes), viewModel.state.value)
      }

  @Test
  fun sendFailure_monumentNotIdentified_mapsToNotIdentifiedResource_regressionDetectsSwappedMapping() =
      assertSendFailureMapsToResource(
          MonumentNotIdentifiedException(),
          R.string.scan_review_error_not_identified,
      )

  @Test
  fun sendFailure_rejectedImage_mapsToRejectedImageResource_regressionDetectsSwappedMapping() =
      assertSendFailureMapsToResource(
          RejectedImageException(RejectionReason.Oversized),
          R.string.scan_review_error_rejected_image,
      )

  @Test
  fun sendFailure_blocked_mapsToBlockedResource_regressionDetectsSwappedMapping() =
      assertSendFailureMapsToResource(
          BlockedException("safety filter triggered"),
          R.string.scan_review_error_blocked,
      )

  @Test
  fun sendFailure_networkUnavailable_mapsToNetworkResource_regressionDetectsSwappedMapping() =
      assertSendFailureMapsToResource(
          NetworkUnavailableException(),
          R.string.scan_review_error_network,
      )

  @Test
  fun sendFailure_transient_mapsToTransientResource_regressionDetectsSwappedMapping() =
      assertSendFailureMapsToResource(
          TransientException("server busy"),
          R.string.scan_review_error_transient,
      )

  @Test
  fun sendFailure_parse_mapsToParseResource_regressionDetectsSwappedMapping() =
      assertSendFailureMapsToResource(
          ParseException(),
          R.string.scan_review_error_parse,
      )

  @Test
  fun sendFailure_configuration_mapsToConfigurationResource_regressionDetectsSwappedMapping() =
      assertSendFailureMapsToResource(
          ConfigurationException("missing api key"),
          R.string.scan_review_error_configuration,
      )

  @Test
  fun sendFailure_genericException_mapsToGenericResource_regressionDetectsSwappedMapping() =
      assertSendFailureMapsToResource(
          IllegalStateException("generic failure"),
          R.string.scan_review_error_generic,
      )

  @Test
  fun sendExceptionShowsSendFailed() =
      runTest(dispatcher) {
        coEvery { captureSender.send(uri) } throws IllegalStateException("sender crashed")
        val viewModel = viewModel()
        val events = collectEvents(viewModel)
        viewModel.setUri(uri)

        viewModel.onSend()
        advanceUntilIdle()

        coVerify(exactly = 1) { captureSender.send(uri) }
        assertEquals(
            ScanReviewUiState.SendFailed(uri, R.string.scan_review_error_generic),
            viewModel.state.value,
        )
        assertTrue(events.isEmpty())
      }

  @Test
  fun sendCancellationIsNotTreatedAsSendFailed() =
      runTest(dispatcher) {
        coEvery { captureSender.send(uri) } throws CancellationException("cancelled")
        val viewModel = viewModel()
        viewModel.setUri(uri)

        viewModel.onSend()
        advanceUntilIdle()

        assertEquals(ScanReviewUiState.Sending(uri), viewModel.state.value)
      }

  @Test
  fun retrySendAfterFailureCanSucceed() =
      runTest(dispatcher) {
        coEvery { captureSender.send(uri) } returns
            Result.failure(IllegalStateException("send failed"))
        val viewModel = viewModel()
        viewModel.setUri(uri)
        viewModel.onSend()
        advanceUntilIdle()
        assertEquals(
            ScanReviewUiState.SendFailed(uri, R.string.scan_review_error_generic),
            viewModel.state.value,
        )

        coEvery { captureSender.send(uri) } returns Result.success(guide)
        viewModel.onRetrySend()
        assertEquals(ScanReviewUiState.Sending(uri), viewModel.state.value)
        advanceUntilIdle()

        coVerify(exactly = 2) { captureSender.send(uri) }
        assertEquals(ScanReviewUiState.Sent(uri, guide), viewModel.state.value)
      }

  @Test
  fun dismissSendErrorReturnsToReviewing() =
      runTest(dispatcher) {
        coEvery { captureSender.send(uri) } returns
            Result.failure(IllegalStateException("send failed"))
        val viewModel = viewModel()
        viewModel.setUri(uri)
        viewModel.onSend()
        advanceUntilIdle()

        viewModel.onDismissSendError()

        assertEquals(ScanReviewUiState.Reviewing(uri), viewModel.state.value)
        coVerify(exactly = 1) { captureSender.send(uri) }
      }

  @Test
  fun setUriIsIgnoredWhenStateIsAlreadySet() =
      runTest(dispatcher) {
        val otherUri = Uri.parse("content://example/other.jpg")
        val viewModel = viewModel()
        val events = collectEvents(viewModel)
        viewModel.setUri(uri)

        viewModel.setUri(otherUri)
        advanceUntilIdle()

        assertEquals(ScanReviewUiState.Reviewing(uri), viewModel.state.value)
        assertTrue(events.isEmpty())
      }

  @Test
  fun cancelRetakeIsIgnoredWhenNotConfirmingRetake() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        val events = collectEvents(viewModel)
        viewModel.setUri(uri)

        viewModel.cancelRetake()
        advanceUntilIdle()

        assertEquals(ScanReviewUiState.Reviewing(uri), viewModel.state.value)
        assertTrue(events.isEmpty())
      }

  @Test
  fun confirmRetakeIsIdempotent() =
      runTest(dispatcher) {
        coEvery { capturedImageManager.deleteCapture(uri) } returns true
        val viewModel = viewModel()
        val events = collectEvents(viewModel)
        viewModel.setUri(uri)
        viewModel.onRetake()

        viewModel.confirmRetake()
        advanceUntilIdle()
        viewModel.confirmRetake()
        advanceUntilIdle()

        coVerify(exactly = 1) { capturedImageManager.deleteCapture(uri) }
        assertEquals(listOf(ScanReviewNavigationEvent.BackToCapture), events)
      }

  private fun viewModel() = ScanReviewViewModel(capturedImageManager, captureSender, dispatcher)

  private fun TestScope.collectEvents(
      viewModel: ScanReviewViewModel
  ): MutableList<ScanReviewNavigationEvent> {
    val events = mutableListOf<ScanReviewNavigationEvent>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      viewModel.navigationEvents.collect { events += it }
    }
    return events
  }
}
