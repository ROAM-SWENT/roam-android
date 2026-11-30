// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.github.roamswent.roam.ui.collection

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.wishlist.ResolvedWishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WishlistMembershipViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val repository = FakeWishlistRepository()

  private fun createViewModel(repository: WishlistRepository) =
      WishlistMembershipViewModel(repository)

  private val guide =
      Guide(
          id = "guide",
          photoBytes = byteArrayOf(1, 2),
          monumentName = "Louvre",
          confidence = 1.0,
          history = "",
          facts = emptyList(),
          culture = "",
          location = Coordinates(48.86, 2.34),
      )
  private val key = WishlistMonumentKey.forGuide("friend", guide)
  private val item = WishlistItem(key, "friend", "guide", "Louvre", 10, guide.location)

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun entriesOnlyModeReportsLoadErrorAndRetriesInTheSameMode() =
      runTest(dispatcher) {
        repository.loadError = IllegalStateException("offline")
        var resolved = 0
        val counting =
            object : WishlistRepository by repository {
              override suspend fun getResolvedWishlist(): List<ResolvedWishlistItem> {
                resolved++
                return repository.getResolvedWishlist()
              }
            }
        val viewModel = createViewModel(counting)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.error)

        repository.loadError = null
        repository.items.value = listOf(item)
        viewModel.retryLoadingWishlist()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.error)
        assertEquals(setOf(key), viewModel.uiState.value.wishlistedKeys)
        assertEquals(0, resolved)
      }

  @Test
  fun unknownWishlistItemIsReportedAsAnError() =
      runTest(dispatcher) {
        val viewModel = createViewModel(repository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.setWishlisted("missing", true)
        assertNotNull(viewModel.uiState.value.mutationError)
      }

  @Test
  fun invalidGuideIdentityIsReportedAsAnError() =
      runTest(dispatcher) {
        val viewModel = createViewModel(repository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("bad/owner", guide)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.mutationError)
        assertTrue(repository.items.value.isEmpty())
      }

  @Test
  fun missingCoordinatesUseTheSourceReference() =
      runTest(dispatcher) {
        val viewModel = createViewModel(repository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide.copy(location = null))
        advanceUntilIdle()
        assertEquals("ref_friend~guide", repository.items.value.single().monumentKey)
      }

  @Test
  fun legacyCoordinateEntryCanBeRemovedAndRestored() =
      runTest(dispatcher) {
        repository.items.value = listOf(item)
        val viewModel = createViewModel(repository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        assertEquals(key, viewModel.uiState.value.guideKeys["friend" to "guide"])
        viewModel.toggleGuide("friend", guide)
        advanceUntilIdle()
        assertTrue(repository.items.value.isEmpty())
        viewModel.setWishlisted(key, true)
        advanceUntilIdle()
        assertEquals(item, repository.items.value.single())
      }

  @Test
  fun mutationsAreBlockedWhileLoadingOrAfterLoadFailure() =
      runTest(dispatcher) {
        val viewModel = createViewModel(repository)
        viewModel.loadWishlistEntries()
        viewModel.toggleGuide("friend", guide)
        advanceUntilIdle()
        assertTrue(repository.items.value.isEmpty())

        repository.loadError = IllegalStateException("offline")
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.error)
        assertTrue(repository.items.value.isEmpty())
      }

  @Test
  fun successFeedbackIsShownAtOnceAndCanBeConsumed() =
      runTest(dispatcher) {
        val viewModel = createViewModel(repository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        assertTrue(("friend" to guide.id) in viewModel.uiState.value.guideKeys)
        val success = viewModel.uiState.value.mutationSuccess
        assertEquals(true, success?.added)
        advanceUntilIdle()
        assertEquals(1, repository.items.value.size)
        viewModel.clearMutationSuccess(checkNotNull(success).id)
        assertNull(viewModel.uiState.value.mutationSuccess)
      }

  @Test
  fun optimisticAdditionRollsBackOnFailure() =
      runTest(dispatcher) {
        val release = CompletableDeferred<Unit>()
        val delayedRepository =
            object : WishlistRepository by repository {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem {
                release.await()
                throw IllegalStateException("write failed")
              }
            }
        val viewModel = createViewModel(delayedRepository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        assertTrue(("friend" to guide.id) in viewModel.uiState.value.guideKeys)
        release.complete(Unit)
        advanceUntilIdle()
        assertFalse(("friend" to guide.id) in viewModel.uiState.value.guideKeys)
        assertNotNull(viewModel.uiState.value.mutationError)
      }

  @Test
  fun confirmedMutationRemainsVisibleUntilSnapshotCatchesUp() =
      runTest(dispatcher) {
        val delayedSnapshotRepository =
            object : WishlistRepository by repository {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem = item
            }
        val viewModel = createViewModel(delayedSnapshotRepository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        advanceUntilIdle()
        val addedKey = WishlistMonumentKey.forSharedGuide("friend", guide.id)
        assertTrue(addedKey in viewModel.uiState.value.wishlistedKeys)

        repository.items.value = listOf(item)
        advanceUntilIdle()
        assertTrue(addedKey in viewModel.uiState.value.wishlistedKeys)
        val added = WishlistItem(addedKey, "friend", guide.id, guide.monumentName, 20)
        repository.items.value = listOf(added)
        advanceUntilIdle()
        assertTrue(addedKey in viewModel.uiState.value.wishlistedKeys)
        repository.items.value = emptyList()
        advanceUntilIdle()
        assertFalse(addedKey in viewModel.uiState.value.wishlistedKeys)
      }

  @Test
  fun cancelledMutationClearsPendingStateWithoutReportingFailure() =
      runTest(dispatcher) {
        val cancelledRepository =
            object : WishlistRepository by repository {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem {
                throw CancellationException("cancelled")
              }
            }
        val viewModel = createViewModel(cancelledRepository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.mutationError)
        assertTrue(repository.items.value.isEmpty())
      }

  @Test
  fun writeConfirmedAfterTheSnapshotLeavesNothingPending() =
      runTest(dispatcher) {
        repository.guides[key] = guide
        val gate = CompletableDeferred<Unit>()
        val gated =
            object : WishlistRepository by repository {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem {
                gate.await()
                return item
              }
            }
        val viewModel = createViewModel(gated)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        val savedKey = viewModel.uiState.value.guideKeys.values.single()
        repository.items.value = listOf(item.copy(monumentKey = savedKey))
        advanceUntilIdle()

        gate.complete(Unit)
        advanceUntilIdle()
        repository.items.value = emptyList()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.wishlistedKeys.isEmpty())
      }

  @Test
  fun olderWriteConfirmationDoesNotAffectANewerChange() =
      runTest(dispatcher) {
        repository.guides[key] = guide
        val gate = CompletableDeferred<Unit>()
        val gated =
            object : WishlistRepository by repository {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem {
                gate.await()
                return item
              }
            }
        val viewModel = createViewModel(gated)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        viewModel.toggleGuide("friend", guide)
        advanceUntilIdle()

        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.wishlistedKeys.isEmpty())
        assertNull(viewModel.uiState.value.mutationError)
      }

  @Test
  fun staleSuccessConfirmationIsIgnored() =
      runTest(dispatcher) {
        repository.items.value = listOf(item)
        repository.guides[key] = guide
        val viewModel = createViewModel(repository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.setWishlisted(key, false)
        val id = viewModel.uiState.value.mutationSuccess!!.id

        viewModel.clearMutationSuccess(id + 1)
        assertNotNull(viewModel.uiState.value.mutationSuccess)
        viewModel.clearMutationSuccess(id)
        assertNull(viewModel.uiState.value.mutationSuccess)
      }
}
