// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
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

  private fun createViewModel(repository: WishlistRepository) = WishlistViewModel(repository)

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

  private val aliceEiffel = guide.copy(id = "alice-eiffel", wikidataId = "Q243")
  private val bobEiffel =
      guide.copy(id = "bob-eiffel", wikidataId = "Q243", location = Coordinates(48.85, 2.29))
  private val savedFromAlice = WishlistItem("Q243", "alice", "alice-eiffel", "Eiffel Tower", 1)
  private val otherMonument = WishlistItem("Q19675", "carol", "louvre", "Louvre", 1)

  @Test
  fun guidesOfTheSameMonumentFromDifferentFriendsShareTheWishlistState() =
      runTest(dispatcher) {
        repository.items.value = listOf(savedFromAlice)
        val viewModel = createViewModel(repository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.isGuideWishlisted("alice", aliceEiffel))
        assertTrue(state.isGuideWishlisted("bob", bobEiffel))
        assertFalse(state.isGuideWishlisted("bob", bobEiffel.copy(wikidataId = "Q90")))
      }

  @Test
  fun togglingAnotherFriendsGuideOfASavedMonumentRemovesOnlyThatMonument() =
      runTest(dispatcher) {
        repository.items.value = listOf(savedFromAlice, otherMonument)
        val viewModel = createViewModel(repository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()

        viewModel.toggleGuide("bob", bobEiffel)
        advanceUntilIdle()

        assertEquals(listOf(otherMonument), repository.items.value)
        val state = viewModel.uiState.value
        assertFalse(state.isGuideWishlisted("alice", aliceEiffel))
        assertFalse(state.isGuideWishlisted("bob", bobEiffel))
      }

  @Test
  fun guidesWithoutWikidataIdKeepTheirOwnWishlistState() =
      runTest(dispatcher) {
        val aliceGuide = guide.copy(id = "alice-guide")
        val bobGuide = guide.copy(id = "bob-guide")
        val aliceKey = WishlistMonumentKey.forSharedGuide("alice", aliceGuide)
        val savedAlice = WishlistItem(aliceKey, "alice", "alice-guide", "Louvre", 1)
        repository.items.value = listOf(savedAlice)
        val viewModel = createViewModel(repository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isGuideWishlisted("bob", bobGuide))

        viewModel.toggleGuide("bob", bobGuide)
        advanceUntilIdle()

        assertEquals(
            setOf(aliceKey, WishlistMonumentKey.forSharedGuide("bob", bobGuide)),
            repository.items.value.map { it.monumentKey }.toSet(),
        )
        assertTrue(viewModel.uiState.value.isGuideWishlisted("alice", aliceGuide))
        assertTrue(viewModel.uiState.value.isGuideWishlisted("bob", bobGuide))
      }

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

              override suspend fun resolveWishlistItems(
                  items: List<WishlistItem>
              ): List<ResolvedWishlistItem> {
                resolved++
                return repository.resolveWishlistItems(items)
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

        viewModel.clearMutationError()

        assertNull(viewModel.uiState.value.mutationError)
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
  fun mutationsAreBlockedWhenReloadFailsAfterAnInitialSnapshot() =
      runTest(dispatcher) {
        repository.items.value = listOf(item)
        val viewModel = createViewModel(repository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()

        repository.loadError = IllegalStateException("offline")
        viewModel.retryLoadingWishlist()
        advanceUntilIdle()
        viewModel.setWishlisted(key, false)
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.error)
        assertEquals(listOf(item), repository.items.value)
      }

  @Test
  fun reloadingCancelsThePreviousWishlistObservation() =
      runTest(dispatcher) {
        var observations = 0
        val observingRepository =
            object : WishlistRepository by repository {
              override fun observeWishlist(): Flow<List<WishlistItem>> = flow {
                observations++
                emit(repository.items.value)
                suspendCancellableCoroutine<Unit> {}
              }
            }
        val viewModel = createViewModel(observingRepository)

        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        assertEquals(1, observations)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()

        assertEquals(2, observations)
        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.error)
      }

  @Test
  fun changesAreBlockedBeforeFirstSnapshot() =
      runTest(dispatcher) {
        repository.items.value = listOf(item)
        val viewModel = createViewModel(repository)
        assertTrue(viewModel.uiState.value.isLoading)
        viewModel.toggleGuide("friend", guide)
        viewModel.setWishlisted(key, false)
        advanceUntilIdle()
        assertEquals(listOf(item), repository.items.value)

        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        assertEquals(setOf(key), viewModel.uiState.value.wishlistedKeys)
        viewModel.toggleGuide("friend", guide)
        advanceUntilIdle()
        assertTrue(repository.items.value.isEmpty())
      }

  @Test
  fun togglingRemovesAllEntriesForTheSameGuide() =
      runTest(dispatcher) {
        val referenceKey = WishlistMonumentKey.forSharedGuide("friend", guide.id)
        val duplicate = item.copy(monumentKey = referenceKey)
        repository.items.value = listOf(item, duplicate)
        val gate = CompletableDeferred<Unit>()
        val delayed =
            object : WishlistRepository by repository {
              override suspend fun removeFromWishlist(monumentKey: String) {
                gate.await()
                repository.removeFromWishlist(monumentKey)
              }
            }
        val viewModel = createViewModel(delayed)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        assertTrue(viewModel.uiState.value.wishlistedKeys.isEmpty())
        assertFalse(("friend" to guide.id) in viewModel.uiState.value.guideKeys)
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(repository.items.value.isEmpty())
        assertTrue(viewModel.uiState.value.wishlistedKeys.isEmpty())
      }

  @Test
  fun failedDuplicateRemovalsRestoreAllEntries() =
      runTest(dispatcher) {
        val duplicate =
            item.copy(monumentKey = WishlistMonumentKey.forSharedGuide("friend", guide.id))
        repository.items.value = listOf(item, duplicate)
        repository.writeError = IllegalStateException("write failed")
        val viewModel = createViewModel(repository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        assertTrue(viewModel.uiState.value.wishlistedKeys.isEmpty())
        advanceUntilIdle()
        assertEquals(setOf(key, duplicate.monumentKey), viewModel.uiState.value.wishlistedKeys)
        assertTrue(("friend" to guide.id) in viewModel.uiState.value.guideKeys)
        assertNotNull(viewModel.uiState.value.mutationError)
      }

  @Test
  fun partialDuplicateRemovalRestoresOnlyFailedEntry() =
      runTest(dispatcher) {
        val duplicate =
            item.copy(monumentKey = WishlistMonumentKey.forSharedGuide("friend", guide.id))
        repository.items.value = listOf(item, duplicate)
        val partial =
            object : WishlistRepository by repository {
              override suspend fun removeFromWishlist(monumentKey: String) {
                if (monumentKey == key) throw IllegalStateException("write failed")
                repository.removeFromWishlist(monumentKey)
              }
            }
        val viewModel = createViewModel(partial)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        advanceUntilIdle()
        assertEquals(listOf(item), repository.items.value)
        assertEquals(setOf(key), viewModel.uiState.value.wishlistedKeys)
        assertEquals(key, viewModel.uiState.value.guideKeys["friend" to guide.id])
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
        assertTrue(viewModel.uiState.value.wishlistedKeys.isEmpty())
        assertFalse(("friend" to guide.id) in viewModel.uiState.value.guideKeys)
        repository.items.value = listOf(item)
        advanceUntilIdle()
        repository.items.value = emptyList()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.wishlistedKeys.isEmpty())
      }

  @Test
  fun twoFailedWritesRestoreLastConfirmedState() =
      runTest(dispatcher) {
        val addGate = CompletableDeferred<Unit>()
        val removeGate = CompletableDeferred<Unit>()
        val delayed =
            object : WishlistRepository by repository {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem {
                addGate.await()
                throw IllegalStateException("add failed")
              }

              override suspend fun removeFromWishlist(monumentKey: String) {
                removeGate.await()
                throw IllegalStateException("remove failed")
              }
            }
        val viewModel = createViewModel(delayed)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        viewModel.toggleGuide("friend", guide)
        advanceUntilIdle()
        addGate.complete(Unit)
        advanceUntilIdle()
        removeGate.complete(Unit)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.wishlistedKeys.isEmpty())
        assertFalse(("friend" to guide.id) in viewModel.uiState.value.guideKeys)
        assertNotNull(viewModel.uiState.value.mutationError)
      }

  @Test
  fun olderSuccessfulWriteBecomesRollbackStateForNewerFailure() =
      runTest(dispatcher) {
        val addGate = CompletableDeferred<Unit>()
        val removeGate = CompletableDeferred<Unit>()
        val delayed =
            object : WishlistRepository by repository {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem {
                addGate.await()
                return item
              }

              @Test
              fun olderSuccessAfterNewerFailureReplacesRollbackOverlay() =
                  runTest(dispatcher) {
                    val addGate = CompletableDeferred<Unit>()
                    val removeGate = CompletableDeferred<Unit>()
                    val delayed =
                        object : WishlistRepository by repository {
                          override suspend fun addToWishlist(item: WishlistItem): WishlistItem {
                            addGate.await()
                            return item
                          }

                          override suspend fun removeFromWishlist(monumentKey: String) {
                            removeGate.await()
                            throw IllegalStateException("remove failed")
                          }
                        }
                    val viewModel = createViewModel(delayed)
                    viewModel.loadWishlistEntries()
                    advanceUntilIdle()
                    viewModel.toggleGuide("friend", guide)
                    val addedKey = viewModel.uiState.value.wishlistedKeys.single()
                    viewModel.toggleGuide("friend", guide)
                    advanceUntilIdle()
                    repository.items.value = listOf(item.copy(monumentKey = addedKey))
                    advanceUntilIdle()
                    removeGate.complete(Unit)
                    advanceUntilIdle()
                    assertTrue(viewModel.uiState.value.wishlistedKeys.isEmpty())
                    addGate.complete(Unit)
                    advanceUntilIdle()
                    assertEquals(setOf(addedKey), viewModel.uiState.value.wishlistedKeys)
                  }

              override suspend fun removeFromWishlist(monumentKey: String) {
                removeGate.await()
                throw IllegalStateException("remove failed")
              }
            }
        val viewModel = createViewModel(delayed)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        val addedKey = viewModel.uiState.value.wishlistedKeys.single()
        viewModel.toggleGuide("friend", guide)
        advanceUntilIdle()
        addGate.complete(Unit)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.wishlistedKeys.isEmpty())
        removeGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(setOf(addedKey), viewModel.uiState.value.wishlistedKeys)
        assertEquals(addedKey, viewModel.uiState.value.guideKeys["friend" to guide.id])
      }

  @Test
  fun changesAreBlockedAfterTheObservedWishlistFails() =
      runTest(dispatcher) {
        val failing =
            object : WishlistRepository by repository {
              override fun observeWishlist() = flow {
                emit(emptyList<WishlistItem>())
                throw IllegalStateException("stream closed")
              }
            }
        val viewModel = createViewModel(failing)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.error)
        viewModel.toggleGuide("friend", guide)
        advanceUntilIdle()
        assertTrue(repository.items.value.isEmpty())
        assertNull(viewModel.uiState.value.mutationSuccess)
      }

  @Test
  fun clearingAnUnknownSuccessKeepsTheCurrentOne() =
      runTest(dispatcher) {
        val viewModel = createViewModel(repository)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.clearMutationSuccess(42)
        assertNull(viewModel.uiState.value.mutationSuccess)
        viewModel.toggleGuide("friend", guide)
        val success = viewModel.uiState.value.mutationSuccess
        viewModel.clearMutationSuccess(checkNotNull(success).id + 1)
        assertEquals(success, viewModel.uiState.value.mutationSuccess)
      }

  @Test
  fun cancelledOlderWriteKeepsTheNewerChangeAndItsFeedback() =
      runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val delayed =
            object : WishlistRepository by repository {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem {
                if (item.sourceGuideId == guide.id) {
                  gate.await()
                  throw CancellationException("cancelled")
                }
                return repository.addToWishlist(item)
              }
            }
        val viewModel = createViewModel(delayed)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        viewModel.toggleGuide("friend", guide.copy(id = "other"))
        val success = viewModel.uiState.value.mutationSuccess
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(success, viewModel.uiState.value.mutationSuccess)
        assertEquals(
            setOf(WishlistMonumentKey.forSharedGuide("friend", "other")),
            viewModel.uiState.value.wishlistedKeys,
        )
      }

  @Test
  fun cancelledWriteClearsItsOwnSuccessFeedback() =
      runTest(dispatcher) {
        val cancelled =
            object : WishlistRepository by repository {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem =
                  throw CancellationException("cancelled")
            }
        val viewModel = createViewModel(cancelled)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        assertNotNull(viewModel.uiState.value.mutationSuccess)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.mutationSuccess)
      }

  @Test
  fun failedWriteDoesNotClearAnotherGuidesSuccess() =
      runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val delayed =
            object : WishlistRepository by repository {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem {
                if (item.sourceGuideId == guide.id) {
                  gate.await()
                  throw IllegalStateException("write failed")
                }
                return repository.addToWishlist(item)
              }
            }
        val viewModel = createViewModel(delayed)
        viewModel.loadWishlistEntries()
        advanceUntilIdle()
        viewModel.toggleGuide("friend", guide)
        viewModel.toggleGuide("friend", guide.copy(id = "other"))
        val success = viewModel.uiState.value.mutationSuccess
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(success, viewModel.uiState.value.mutationSuccess)
        assertNotNull(viewModel.uiState.value.mutationError)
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
        viewModel.clearMutationSuccess(id)
        assertNull(viewModel.uiState.value.mutationSuccess)
      }
}
