// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.explore

import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.basemap.FakeOfflineBaseMapRepository
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.FakeMonumentSharingRepository
import com.github.roamswent.roam.model.guide.FakeSavedGuideRepository
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationProvider
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.wishlist.ResolvedWishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.model.wishlist.WishlistUnavailableReason
import com.github.roamswent.roam.ui.collection.FakeWishlistRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreFriendMonumentsTest {
  private val dispatcher = StandardTestDispatcher()
  private val friends = mock<FriendRepository>()
  private val profiles = mock<PublicProfileRepository>()
  private val first = guide("first", Coordinates(45.0, 6.0))
  private val second = guide("second", Coordinates(46.0, 7.0))
  private lateinit var viewModel: ExploreViewModel

  @Before fun setMain() = Dispatchers.setMain(dispatcher)

  @After
  fun resetMain() {
    if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun showsLocatedSharesPerOwnerAndKeepsProfilesWhenSharesChange() =
      runTest(dispatcher) {
        val alice = PublicProfile("alice", "Alice", avatarBytes = byteArrayOf(1))
        val sharing =
            FakeMonumentSharingRepository(
                mapOf("alice" to listOf(first, guide("unlocated", null)), "bob" to listOf(first))
            )
        setFriends("alice", "alice", "bob", "empty")
        whenever(profiles.getProfile("alice")).thenReturn(alice)
        observe(sharing)

        assertEquals(
            mapOf("alice" to pins("alice", alice, first), "bob" to pins("bob", null, first)),
            viewModel.friendMonuments.value.friends.associateBy { it.ownerUid },
        )
        sharing.guidesByOwner.value = mapOf("alice" to listOf(second))
        runCurrent()

        assertEquals(listOf(pins("alice", alice, second)), viewModel.friendMonuments.value.friends)
        verify(profiles).getProfile("alice")
        verify(profiles).getProfile("bob")
        verifyNoMoreInteractions(profiles)
      }

  @Test
  fun changingOnlyTheShareAudienceUpdatesNearbyWithoutReloadingTheProfile() =
      runTest(dispatcher) {
        val direct =
            first.copy(
                shareSettings =
                    first.shareSettings.copy(
                        audience = ShareAudience.SELECTED_FRIENDS,
                        sharedWithUids = setOf("viewer"),
                    )
            )
        val sharing =
            FakeMonumentSharingRepository(
                mapOf("alice" to listOf(direct, second)),
                currentUserId = "viewer",
            )
        setFriends("alice")
        observe(sharing)

        val before = viewModel.friendMonuments.value.friends.single()
        assertEquals(setOf(first.id), before.directShareIds)
        sharing.guidesByOwner.value = mapOf("alice" to listOf(first, second))
        runCurrent()

        assertEquals(
            before.copy(directShareIds = emptySet()),
            viewModel.friendMonuments.value.friends.single(),
        )
        verify(profiles).getProfile("alice")
      }

  @Test
  fun multipleFriendSelectionsPersistAndResetWithoutReloadingFriends() =
      runTest(dispatcher) {
        val sharing =
            FakeMonumentSharingRepository(mapOf("alice" to listOf(first), "bob" to listOf(second)))
        setFriends("alice", "bob")
        val savedSelections = mutableListOf<ExploreFilterSelection>()
        viewModel = createViewModel(sharing, saveFilterSelection = { savedSelections += it })
        backgroundScope.launch { viewModel.filteredMap.collect {} }
        runCurrent()

        viewModel.toggleFilter(ExploreFilter.FRIENDS)
        viewModel.toggleFriend("bob")
        runCurrent()
        assertEquals(listOf("bob"), viewModel.filteredMap.value.summaryOwners)
        assertEquals(1, viewModel.filteredMap.value.summaryMonumentCount)

        viewModel.toggleFriend("alice")
        runCurrent()
        assertEquals(setOf("alice", "bob"), viewModel.filteredMap.value.selection.friendUids)
        assertEquals(listOf("alice", "bob"), viewModel.filteredMap.value.summaryOwners)

        viewModel.toggleFriend(null)
        runCurrent()
        assertTrue(viewModel.filteredMap.value.selection.friendUids.isEmpty())
        assertEquals(listOf("alice", "bob"), viewModel.filteredMap.value.summaryOwners)
        assertEquals(2, viewModel.filteredMap.value.summaryMonumentCount)
        assertEquals(
            listOf(
                ExploreFilterSelection(setOf(ExploreFilter.FRIENDS)),
                ExploreFilterSelection(setOf(ExploreFilter.FRIENDS), setOf("bob")),
                ExploreFilterSelection(setOf(ExploreFilter.FRIENDS), setOf("alice", "bob")),
                ExploreFilterSelection(setOf(ExploreFilter.FRIENDS)),
            ),
            savedSelections,
        )
        verify(friends).getFriends()
      }

  @Test
  fun emptyFriendListLeavesOnlyPersonalMonuments() =
      runTest(dispatcher) {
        val sharing = mock<MonumentSharingRepository>()
        setFriends()
        observe(sharing)
        backgroundScope.launch { viewModel.monuments.collect {} }
        runCurrent()

        assertTrue(viewModel.friendMonuments.value.friends.isEmpty())
        assertEquals(listOf(first).toExploreMonuments(), viewModel.monuments.value)
        verifyNoInteractions(sharing, profiles)
      }

  @Test
  fun failedFriendListLeavesSharedPinsEmpty() =
      runTest(dispatcher) {
        val sharing = mock<MonumentSharingRepository>()
        whenever(friends.getFriends()).thenThrow(IllegalStateException("Friend list unavailable"))
        observe(sharing)

        assertTrue(viewModel.friendMonuments.value.friends.isEmpty())
        verifyNoInteractions(sharing, profiles)
      }

  @Test
  fun failedShareStreamRemovesOnlyThatOwnersPins() =
      runTest(dispatcher) {
        val sharing = mock<MonumentSharingRepository>()
        val loseAccess = CompletableDeferred<Unit>()
        setFriends("alice", "bob")
        whenever(sharing.observeSharedGuidesFrom("alice"))
            .thenReturn(
                flow {
                  emit(listOf(first))
                  loseAccess.await()
                  error("Sharing access revoked")
                }
            )
        whenever(sharing.observeSharedGuidesFrom("bob")).thenReturn(flow { emit(listOf(second)) })
        observe(sharing)

        assertEquals(
            setOf("alice", "bob"),
            viewModel.friendMonuments.value.friends.map { it.ownerUid }.toSet(),
        )
        loseAccess.complete(Unit)
        runCurrent()

        assertEquals(listOf(pins("bob", null, second)), viewModel.friendMonuments.value.friends)
      }

  @Test
  fun failedProfileLookupLeavesSharedPinAvailable() =
      runTest(dispatcher) {
        setFriends("alice")
        whenever(profiles.getProfile("alice"))
            .thenThrow(IllegalStateException("Profile unavailable"))
        observe(FakeMonumentSharingRepository(mapOf("alice" to listOf(first))))

        assertEquals(listOf(pins("alice", null, first)), viewModel.friendMonuments.value.friends)
      }

  @Test
  fun returningQuicklyReplacesPinsFromRemovedFriendsWithPinsFromNewFriends() =
      runTest(dispatcher) {
        val sharing =
            FakeMonumentSharingRepository(mapOf("alice" to listOf(first), "bob" to listOf(second)))
        setFriends("alice")
        val subscription = observe(sharing)
        assertEquals(listOf(pins("alice", null, first)), viewModel.friendMonuments.value.friends)

        subscription.cancel()
        advanceTimeBy(1_000)
        setFriends("bob")
        backgroundScope.launch { viewModel.friendMonuments.collect {} }
        runCurrent()

        assertEquals(listOf(pins("bob", null, second)), viewModel.friendMonuments.value.friends)
      }

  @Test
  fun leavingExploreCancelsPendingProfileAndReturningRefreshesShares() =
      runTest(dispatcher) {
        val sharing = FakeMonumentSharingRepository(mapOf("alice" to listOf(first)))
        val profile = PublicProfile("alice", "Alice")
        val pending = CompletableDeferred<PublicProfile?>()
        var lookupCancelled = false
        val slowProfiles =
            object : PublicProfileRepository by profiles {
              override suspend fun getProfile(uid: String): PublicProfile? =
                  try {
                    pending.await()
                  } finally {
                    lookupCancelled = !pending.isCompleted
                  }
            }
        setFriends("alice")
        val subscription = observe(sharing, slowProfiles)
        assertEquals(listOf(pins("alice", null, first)), viewModel.friendMonuments.value.friends)

        subscription.cancel()
        advanceTimeBy(5_001)
        runCurrent()
        assertTrue(lookupCancelled)
        assertEquals(listOf(pins("alice", null, first)), viewModel.friendMonuments.value.friends)

        sharing.guidesByOwner.value = mapOf("alice" to listOf(second))
        pending.complete(profile)
        backgroundScope.launch { viewModel.friendMonuments.collect {} }
        runCurrent()

        assertEquals(
            listOf(pins("alice", profile, second)),
            viewModel.friendMonuments.value.friends,
        )
      }

  @Test
  fun reloadRetainsSelectedFriendUntilTheirSharesAreConfirmedEmpty() =
      runTest(dispatcher) {
        val sharing = mock<MonumentSharingRepository>()
        val firstLoad = CompletableDeferred<List<Guide>>()
        val reload = CompletableDeferred<List<Guide>>()
        setFriends("alice", "bob")
        whenever(sharing.observeSharedGuidesFrom("alice"))
            .thenReturn(flow { emit(firstLoad.await()) }, flow { emit(reload.await()) })
        whenever(sharing.observeSharedGuidesFrom("bob")).thenReturn(flow { emit(listOf(second)) })
        val selected = ExploreFilterSelection(setOf(ExploreFilter.FRIENDS), setOf("alice"))
        val savedSelections = mutableListOf<ExploreFilterSelection>()
        viewModel =
            createViewModel(
                sharing,
                initialFilterSelection = selected,
                saveFilterSelection = { savedSelections += it },
            )
        val subscription = backgroundScope.launch { viewModel.filteredMap.collect {} }
        runCurrent()
        assertEquals(ExploreFriendsStatus.LOADING, viewModel.filteredMap.value.friendsStatus)
        assertEquals(selected, viewModel.filteredMap.value.selection)

        firstLoad.complete(listOf(first))
        runCurrent()
        val loaded = viewModel.filteredMap.value
        assertEquals(ExploreFriendsStatus.LOADED, loaded.friendsStatus)
        assertEquals(listOf("alice"), loaded.summaryOwners)
        subscription.cancel()
        runCurrent()
        backgroundScope.launch { viewModel.filteredMap.collect {} }
        runCurrent()

        val refreshing = viewModel.filteredMap.value
        assertEquals(ExploreFriendsStatus.LOADING, refreshing.friendsStatus)
        assertEquals(selected, refreshing.selection)
        assertEquals(loaded.monumentGroups, refreshing.monumentGroups)
        assertEquals(loaded.summaryMonumentCount, refreshing.summaryMonumentCount)
        assertTrue(savedSelections.isEmpty())

        reload.complete(emptyList())
        runCurrent()
        val updated = viewModel.filteredMap.value
        assertEquals(ExploreFriendsStatus.LOADED, updated.friendsStatus)
        assertTrue(updated.selection.friendUids.isEmpty())
        assertEquals(listOf("bob"), updated.summaryOwners)
        assertEquals(listOf(ExploreFilterSelection(setOf(ExploreFilter.FRIENDS))), savedSelections)
      }

  @Test
  fun failedFriendListReloadRetainsTheSelectedFriendAndTheirPins() =
      runTest(dispatcher) {
        setFriends("alice")
        val selected = ExploreFilterSelection(setOf(ExploreFilter.FRIENDS), setOf("alice"))
        viewModel =
            createViewModel(
                FakeMonumentSharingRepository(mapOf("alice" to listOf(first))),
                initialFilterSelection = selected,
            )
        val subscription = backgroundScope.launch { viewModel.filteredMap.collect {} }
        runCurrent()
        assertEquals(listOf("alice"), viewModel.filteredMap.value.summaryOwners)
        subscription.cancel()
        runCurrent()

        whenever(friends.getFriends()).thenThrow(IllegalStateException("Friend list unavailable"))
        backgroundScope.launch { viewModel.filteredMap.collect {} }
        runCurrent()
        val failed = viewModel.filteredMap.value
        assertEquals(ExploreFriendsStatus.FAILED, failed.friendsStatus)
        assertEquals(selected, failed.selection)
        assertEquals(listOf("alice"), failed.summaryOwners)
      }

  @Test
  fun wishlistWritePreservesTheSharedGuideReferenceAndSuppressesDuplicateTaps() =
      runTest(dispatcher) {
        val release = CompletableDeferred<Unit>()
        val items = mutableListOf<WishlistItem>()
        val backend = mock<WishlistRepository>()
        whenever(backend.isWishlisted(any())).thenReturn(false)
        val repository =
            object : WishlistRepository by backend {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem {
                items += item
                release.await()
                return item
              }
            }
        viewModel = createViewModel(wishlist = repository)
        val pin = ExploreSharedPin("alice", listOf(first).toExploreMonuments().single())
        val key = pin.wishlistKey()

        viewModel.addToWishlist(pin)
        runCurrent()
        assertEquals(
            ExploreWishlistWriteStatus.PENDING,
            viewModel.wishlistWrites.value[key],
        )
        viewModel.addToWishlist(pin)
        release.complete(Unit)
        runCurrent()
        assertEquals(
            ExploreWishlistWriteStatus.SAVED,
            viewModel.wishlistWrites.value[key],
        )
        viewModel.addToWishlist(pin)
        runCurrent()

        val item = items.single()
        assertEquals(key, item.monumentKey)
        assertEquals(pin.ownerUid, item.sourceOwnerUid)
        assertEquals(pin.monument.guideId, item.sourceGuideId)
        assertEquals(pin.monument.name, item.monumentName)
        assertEquals(pin.monument.coordinates, item.location)
      }

  @Test
  fun wishlistWritesOfDifferentMonumentsDoNotWaitForEachOther() =
      runTest(dispatcher) {
        // Offline, Firestore keeps the writes on the device: they do not complete.
        val server = CompletableDeferred<Unit>()
        val items = mutableListOf<WishlistItem>()
        val backend = mock<WishlistRepository>()
        whenever(backend.isWishlisted(any())).thenReturn(false)
        val repository =
            object : WishlistRepository by backend {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem {
                items += item
                server.await()
                return item
              }
            }
        viewModel = createViewModel(wishlist = repository)
        val (firstPin, secondPin) =
            listOf(first, second).toExploreMonuments().map { ExploreSharedPin("alice", it) }

        viewModel.addToWishlist(firstPin)
        runCurrent()
        viewModel.addToWishlist(secondPin)
        runCurrent()

        assertEquals(
            mapOf(
                firstPin.wishlistKey() to ExploreWishlistWriteStatus.PENDING,
                secondPin.wishlistKey() to ExploreWishlistWriteStatus.PENDING,
            ),
            viewModel.wishlistWrites.value,
        )
        assertEquals(
            listOf(firstPin.wishlistKey(), secondPin.wishlistKey()),
            items.map { it.monumentKey },
        )

        server.complete(Unit)
        runCurrent()

        assertEquals(
            setOf(ExploreWishlistWriteStatus.SAVED),
            viewModel.wishlistWrites.value.values.toSet(),
        )
      }

  @Test
  fun rejectedWishlistWriteCanBeRetried() =
      runTest(dispatcher) {
        val repository = mock<WishlistRepository>()
        whenever(repository.isWishlisted(any())).thenReturn(false)
        whenever(repository.addToWishlist(any()))
            .thenThrow(IllegalStateException("Write rejected"))
            .thenAnswer { it.getArgument(0) }
        viewModel = createViewModel(wishlist = repository)
        val pin = ExploreSharedPin("alice", listOf(first).toExploreMonuments().single())
        val key = pin.wishlistKey()
        viewModel.addToWishlist(pin)
        runCurrent()
        assertEquals(
            ExploreWishlistWriteStatus.FAILED,
            viewModel.wishlistWrites.value[key],
        )
        viewModel.addToWishlist(pin)
        runCurrent()
        assertEquals(
            ExploreWishlistWriteStatus.SAVED,
            viewModel.wishlistWrites.value[key],
        )
        verify(repository, times(2)).addToWishlist(any())
      }

  @Test
  fun removedWishlistMonumentCanBeSavedAgainWithTheSameViewModel() =
      runTest(dispatcher) {
        val repository = FakeWishlistRepository()
        viewModel = createViewModel(wishlist = repository)
        val pin = ExploreSharedPin("alice", listOf(first).toExploreMonuments().single())
        val key = pin.wishlistKey()
        viewModel.addToWishlist(pin)
        runCurrent()
        assertEquals(ExploreWishlistWriteStatus.SAVED, viewModel.wishlistWrites.value[key])

        repository.removeFromWishlist(key)
        assertEquals(ExploreWishlistStatus.NOT_SAVED, viewModel.checkWishlist(key))
        assertEquals(null, viewModel.wishlistWrites.value[key])
        viewModel.addToWishlist(pin)
        runCurrent()
        assertTrue(repository.isWishlisted(key))
      }

  @Test
  fun wishlistLookupsReturnResultsAndDegradeGracefullyWhenReadsFail() =
      runTest(dispatcher) {
        val repository = mock<WishlistRepository>()
        val key =
            ExploreSharedPin("alice", listOf(first).toExploreMonuments().single()).wishlistKey()
        val alice = PublicProfile("alice", "Alice")
        whenever(repository.isWishlisted(key))
            .thenReturn(true)
            .thenThrow(IllegalStateException("Unavailable"))
            .thenReturn(false)
        whenever(repository.getFriendsWhoWishlisted(key))
            .thenReturn(listOf(alice))
            .thenThrow(IllegalStateException("Unavailable"))
        viewModel = createViewModel(wishlist = repository)
        assertEquals(ExploreWishlistStatus.SAVED, viewModel.checkWishlist(key))
        assertEquals(listOf(alice), viewModel.friendsWhoWishlisted(key))
        assertEquals(ExploreWishlistStatus.CHECK_FAILED, viewModel.checkWishlist(key))
        assertEquals(ExploreWishlistStatus.NOT_SAVED, viewModel.checkWishlist(key))
        assertTrue(viewModel.friendsWhoWishlisted(key).isEmpty())
      }

  @Test
  fun wishlistKeyIsThePerGuideKeyNotTheCoordinateKey() {
    val pin = ExploreSharedPin("alice", listOf(first).toExploreMonuments().single())

    assertEquals(
        WishlistMonumentKey.forSharedGuide("alice", pin.monument.guideId),
        pin.wishlistKey(),
    )
    assertEquals(
        WishlistMonumentKey.fromCoordinates(pin.monument.coordinates),
        pin.legacyWishlistKey(),
    )
    assertTrue(pin.wishlistKey() != pin.legacyWishlistKey())
  }

  @Test
  fun wishlistKeyFallsBackToTheCoordinateKeyForAnUnusableGuideId() {
    val monument = listOf(first).toExploreMonuments().single().copy(guideId = "a/b")
    val pin = ExploreSharedPin("alice", monument)

    assertEquals(pin.legacyWishlistKey(), pin.wishlistKey())
  }

  @Test
  fun wishlistKeyIsTheQidWhenTheMonumentHasOne() {
    val monument = listOf(first).toExploreMonuments().single().copy(wikidataId = "Q243")
    val pin = ExploreSharedPin("alice", monument)

    assertEquals("Q243", pin.wishlistKey())
    assertEquals(
        WishlistMonumentKey.forSharedGuide("alice", monument.guideId),
        pin.guideWishlistKey(),
    )
  }

  @Test
  fun wishlistKeyIgnoresAMalformedQid() {
    val monument = listOf(first).toExploreMonuments().single().copy(wikidataId = "not-a-qid")
    val pin = ExploreSharedPin("alice", monument)

    assertEquals(pin.guideWishlistKey(), pin.wishlistKey())
  }

  @Test
  fun qidKeyMatchesTheWishlistAndSharedGuideKeyOfTheSameGuide() {
    val guide = first.copy(wikidataId = "Q243")
    val pin = ExploreSharedPin("alice", listOf(guide).toExploreMonuments().single())

    assertEquals(WishlistMonumentKey.forSharedGuide("alice", guide), pin.wishlistKey())
  }

  @Test
  fun qidMonumentSavedUnderItsQidShowsAsSavedAndIsNotDuplicated() =
      runTest(dispatcher) {
        val repository = mock<WishlistRepository>()
        whenever(repository.isWishlisted(any())).thenReturn(false)
        whenever(repository.isWishlisted("Q243")).thenReturn(true)
        viewModel = createViewModel(wishlist = repository)
        val monument = listOf(first).toExploreMonuments().single().copy(wikidataId = "Q243")
        val pin = ExploreSharedPin("alice", monument)

        assertEquals(
            ExploreWishlistStatus.SAVED,
            viewModel.checkWishlist(pin.wishlistKey(), setOf(pin.guideWishlistKey())),
        )
        viewModel.addToWishlist(pin)
        runCurrent()

        assertEquals(
            ExploreWishlistWriteStatus.SAVED,
            viewModel.wishlistWrites.value["Q243"],
        )
        verify(repository, never()).addToWishlist(any())
      }

  @Test
  fun qidMonumentSavedUnderItsGuideKeyIsNotDuplicated() =
      runTest(dispatcher) {
        val repository = mock<WishlistRepository>()
        val monument = listOf(first).toExploreMonuments().single().copy(wikidataId = "Q243")
        val pin = ExploreSharedPin("alice", monument)
        whenever(repository.isWishlisted(any())).thenReturn(false)
        whenever(repository.isWishlisted(pin.guideWishlistKey())).thenReturn(true)
        viewModel = createViewModel(wishlist = repository)

        viewModel.addToWishlist(pin)
        runCurrent()

        verify(repository, never()).addToWishlist(any())
      }

  @Test
  fun qidMonumentIsWrittenUnderItsQid() =
      runTest(dispatcher) {
        val items = mutableListOf<WishlistItem>()
        val backend = mock<WishlistRepository>()
        whenever(backend.isWishlisted(any())).thenReturn(false)
        val repository =
            object : WishlistRepository by backend {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem {
                items += item
                return item
              }
            }
        viewModel = createViewModel(wishlist = repository)
        val monument = listOf(first).toExploreMonuments().single().copy(wikidataId = "Q243")

        viewModel.addToWishlist(ExploreSharedPin("alice", monument))
        runCurrent()

        assertEquals("Q243", items.single().monumentKey)
        assertEquals(monument.guideId, items.single().sourceGuideId)
      }

  @Test
  fun legacyCoordinateEntryStillShowsAsSavedAndIsNotDuplicated() =
      runTest(dispatcher) {
        val repository = mock<WishlistRepository>()
        viewModel = createViewModel(wishlist = repository)
        val pin = ExploreSharedPin("alice", listOf(first).toExploreMonuments().single())
        whenever(repository.isWishlisted(pin.wishlistKey())).thenReturn(false)
        whenever(repository.isWishlisted(pin.legacyWishlistKey())).thenReturn(true)

        assertEquals(
            ExploreWishlistStatus.SAVED,
            viewModel.checkWishlist(pin.wishlistKey(), setOf(pin.legacyWishlistKey())),
        )
        viewModel.addToWishlist(pin)
        runCurrent()

        assertEquals(
            ExploreWishlistWriteStatus.SAVED,
            viewModel.wishlistWrites.value[pin.wishlistKey()],
        )
        verify(repository, never()).addToWishlist(any())
      }

  @Test
  fun alreadySavedCanonicalEntryIsNotWrittenAgain() =
      runTest(dispatcher) {
        val repository = mock<WishlistRepository>()
        viewModel = createViewModel(wishlist = repository)
        val pin = ExploreSharedPin("alice", listOf(first).toExploreMonuments().single())
        whenever(repository.isWishlisted(pin.wishlistKey())).thenReturn(true)

        viewModel.addToWishlist(pin)
        runCurrent()

        verify(repository, never()).addToWishlist(any())
      }

  @Test
  fun friendLookupPassesTheAlternateKeys() =
      runTest(dispatcher) {
        val repository = mock<WishlistRepository>()
        val alice = PublicProfile("alice", "Alice")
        val pin = ExploreSharedPin("alice", listOf(first).toExploreMonuments().single())
        val alternates = setOf(pin.legacyWishlistKey())
        whenever(repository.getFriendsWhoWishlisted(pin.wishlistKey(), alternates))
            .thenReturn(listOf(alice))
        viewModel = createViewModel(wishlist = repository)

        assertEquals(listOf(alice), viewModel.friendsWhoWishlisted(pin.wishlistKey(), alternates))
      }

  @Test
  fun groupWishlistKeysCoverEveryPinInEveryFormat() {
    val monument = listOf(first).toExploreMonuments().single().copy(wikidataId = "Q243")
    val a = ExploreSharedPin("alice", monument)
    val b = ExploreSharedPin("bob", monument)

    assertEquals(
        setOf("Q243", a.guideWishlistKey(), b.guideWishlistKey(), a.legacyWishlistKey()),
        ExploreMonumentPinGroup(listOf(a, b)).wishlistKeys(),
    )
  }

  @Test
  fun cancelledWishlistLookupsPropagateCancellation() =
      runTest(dispatcher) {
        val repository = mock<WishlistRepository>()
        val key =
            ExploreSharedPin("alice", listOf(first).toExploreMonuments().single()).wishlistKey()
        whenever(repository.isWishlisted(key)).thenThrow(CancellationException())
        whenever(repository.getFriendsWhoWishlisted(key)).thenThrow(CancellationException())
        viewModel = createViewModel(wishlist = repository)
        assertThrows(CancellationException::class.java) {
          runBlocking { viewModel.checkWishlist(key) }
        }
        assertThrows(CancellationException::class.java) {
          runBlocking { viewModel.friendsWhoWishlisted(key) }
        }
      }

  @Test
  fun pendingWishlistWriteIsCancelledWithExplore() =
      runTest(dispatcher) {
        val cancelled = CompletableDeferred<Unit>()
        val backend = mock<WishlistRepository>()
        whenever(backend.isWishlisted(any())).thenReturn(false)
        val repository =
            object : WishlistRepository by backend {
              override suspend fun addToWishlist(item: WishlistItem): WishlistItem =
                  try {
                    awaitCancellation()
                  } finally {
                    cancelled.complete(Unit)
                  }
            }
        viewModel = createViewModel(wishlist = repository)
        val pin = ExploreSharedPin("alice", listOf(first).toExploreMonuments().single())
        viewModel.addToWishlist(pin)
        runCurrent()

        viewModel.viewModelScope.cancel()
        runCurrent()

        assertTrue(cancelled.isCompleted)
        assertEquals(
            ExploreWishlistWriteStatus.PENDING,
            viewModel.wishlistWrites.value[pin.wishlistKey()],
        )
      }

  @Test
  fun wishlistIsUnavailableWhenExploreHasNoWishlistBackend() =
      runTest(dispatcher) {
        viewModel = createViewModel()
        val pin = ExploreSharedPin("alice", listOf(first).toExploreMonuments().single())
        val key = pin.wishlistKey()

        assertEquals(ExploreWishlistStatus.UNAVAILABLE, viewModel.checkWishlist(key))
        assertTrue(viewModel.friendsWhoWishlisted(key).isEmpty())
        viewModel.addToWishlist(pin)
        runCurrent()
        assertTrue(viewModel.wishlistWrites.value.isEmpty())
      }

  @Test
  fun exploreRetainsWishlistPinsWhenObservationFailsOnReturn() =
      runTest(dispatcher) {
        setFriends()
        val repository = FakeWishlistRepository()
        val wish = WishlistItem("Q123", "alice", "museum", "Museum", 0, Coordinates(45.1, 6.1))
        viewModel = createViewModel(wishlist = repository)
        val firstVisit = backgroundScope.launch { viewModel.filteredMap.collect {} }
        runCurrent()
        repository.addToWishlist(wish)
        runCurrent()
        assertEquals(wish, viewModel.filteredMap.value.wishlist.single().item)

        firstVisit.cancel()
        advanceTimeBy(10_000)
        runCurrent()
        repository.loadError = IllegalStateException("Wishlist temporarily unavailable")
        backgroundScope.launch { viewModel.filteredMap.collect {} }
        runCurrent()

        assertEquals(wish, viewModel.filteredMap.value.wishlist.single().item)
        assertEquals(listOf(first.id), viewModel.filteredMap.value.personal.map { it.guideId })
      }

  @Test
  fun wishlistObservationRecoversWithoutLeavingExplore() =
      runTest(dispatcher) {
        setFriends()
        val repository = FakeWishlistRepository()
        repository.loadError = IllegalStateException("Wishlist temporarily unavailable")
        viewModel = createViewModel(wishlist = repository)
        backgroundScope.launch { viewModel.filteredMap.collect {} }
        runCurrent()
        assertTrue(viewModel.filteredMap.value.wishlist.isEmpty())

        repository.loadError = null
        val wish = WishlistItem("Q123", "alice", "museum", "Museum", 0, Coordinates(45.1, 6.1))
        repository.addToWishlist(wish)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(wish, viewModel.filteredMap.value.wishlist.single().item)
      }

  @Test
  fun wishlistGuideCheckDistinguishesConfirmedUnavailabilityFromTransientErrors() =
      runTest(dispatcher) {
        val item = WishlistItem("Q123", "alice", first.id, first.monumentName, 0)
        val repository = mock<WishlistRepository>()
        viewModel = createViewModel(wishlist = repository)
        val requested = listOf(item)
        whenever(repository.resolveWishlistItems(requested))
            .thenReturn(
                listOf(ResolvedWishlistItem.Available(item, first)),
                listOf(
                    ResolvedWishlistItem.Unavailable(item, WishlistUnavailableReason.GUIDE_DELETED)
                ),
                listOf(
                    ResolvedWishlistItem.Unavailable(item, WishlistUnavailableReason.ACCESS_REVOKED)
                ),
                listOf(ResolvedWishlistItem.Unavailable(item, WishlistUnavailableReason.UNKNOWN)),
            )
        assertEquals(false, viewModel.isWishlistGuideUnavailable(item))
        assertTrue(viewModel.isWishlistGuideUnavailable(item))
        assertTrue(viewModel.isWishlistGuideUnavailable(item))
        assertEquals(false, viewModel.isWishlistGuideUnavailable(item))
      }

  private suspend fun setFriends(vararg uids: String) {
    whenever(friends.getFriends()).thenReturn(uids.map { Friendship("friendship-$it", it) })
  }

  private fun TestScope.observe(
      sharing: MonumentSharingRepository,
      publicProfiles: PublicProfileRepository = profiles,
  ): Job {
    viewModel = createViewModel(sharing, publicProfiles)
    return backgroundScope.launch { viewModel.friendMonuments.collect {} }.also { runCurrent() }
  }

  private fun createViewModel(
      sharing: MonumentSharingRepository = FakeMonumentSharingRepository(),
      publicProfiles: PublicProfileRepository = profiles,
      wishlist: WishlistRepository? = null,
      initialFilterSelection: ExploreFilterSelection = ExploreFilterSelection(),
      saveFilterSelection: (ExploreFilterSelection) -> Unit = {},
  ): ExploreViewModel =
      ExploreViewModel(
          mock<LocationProvider>(),
          FakeSavedGuideRepository(listOf(first)),
          FakeOfflineBaseMapRepository(),
          ExploreFriendMonumentsSource(friends, sharing, publicProfiles),
          wishlist,
          initialFilterSelection = initialFilterSelection,
          saveFilterSelection = saveFilterSelection,
      )

  private fun pins(owner: String, profile: PublicProfile?, guide: Guide) =
      ExploreFriendMonuments(
          owner,
          profile,
          listOf(guide).toExploreMonuments(),
          guide.discoveryDate?.let { mapOf(guide.id to it) }.orEmpty(),
      )

  private fun guide(id: String, location: Coordinates?) =
      sharedExploreGuide(
          id,
          location,
          discoveryDate = if (id == "first") 1_700_000_000_000L else null,
      )
}
