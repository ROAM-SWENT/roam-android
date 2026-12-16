/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.friends

import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.MonumentLocality
import com.github.roamswent.roam.model.location.MonumentLocalityResolver
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
class SharedMonumentsViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val friends = mockk<FriendRepository>()
  private val profiles = mockk<PublicProfileRepository>()
  private val sharing = mockk<MonumentSharingRepository>()
  private val wishlist = mockk<WishlistRepository>(relaxed = true)
  private val wishlistItems = MutableStateFlow<List<WishlistItem>>(emptyList())
  private val resolved = mutableListOf<Coordinates>()
  private var locality: MonumentLocality? = MonumentLocality("Paris", "France")
  private val resolver = MonumentLocalityResolver {
    resolved += it
    locality
  }

  private fun guide(id: String, date: Long?, location: Coordinates? = Coordinates(48.8, 2.3)) =
      Guide(
          id = id,
          photoBytes = byteArrayOf(1),
          monumentName = "Monument $id",
          confidence = 1.0,
          history = "",
          facts = emptyList(),
          culture = "",
          location = location,
          discoveryDate = date,
      )

  private fun viewModel(pageSize: Int = 10) =
      SharedMonumentsViewModel(
          friends,
          profiles,
          sharing,
          wishlist,
          resolver,
          pageSize,
          clockMillis = { 42L },
      )

  private fun shareFrom(uid: String, vararg guides: Guide) {
    coEvery { sharing.getSharedGuidesFrom(uid) } returns guides.toList()
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    coEvery { friends.getFriends() } returns
        listOf(Friendship("f1", "ada"), Friendship("f2", "grace"))
    coEvery { profiles.getProfile(any()) } coAnswers
        {
          PublicProfile(firstArg(), "name-${firstArg<String>()}", avatarBytes = byteArrayOf(9))
        }
    coEvery { wishlist.observeWishlist() } returns wishlistItems
    shareFrom("ada", guide("a1", 100), guide("a2", 300))
    shareFrom("grace", guide("g1", 200))
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun buildsCardsFromAllFriendsInRepositoryOrderWithoutUsingDiscoveryDate() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.isLoading)

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertEquals(listOf("ada/a1", "ada/a2", "grace/g1"), state.cards.map { it.id })
        val first = state.cards.first()
        assertEquals("name-ada", first.friendName)
        assertNull(first.sharedAtMillis)
        assertEquals("Monument a1", first.monumentName)
        assertEquals(listOf<Byte>(9), first.friendAvatarBytes?.toList())
        assertEquals(listOf<Byte>(1), first.photoBytes?.toList())
        assertFalse(first.isWishlisted)
      }

  @Test
  fun discoveryDatesDoNotAffectShareDateOrOrder() =
      runTest(dispatcher) {
        shareFrom("ada", guide("a1", 1), guide("a2", 400L * 24 * 60 * 60 * 1000))
        val viewModel = viewModel()

        advanceUntilIdle()

        assertEquals(
            listOf("ada/a1", "ada/a2", "grace/g1"),
            viewModel.uiState.value.cards.map { it.id },
        )
        assertTrue(viewModel.uiState.value.cards.all { it.sharedAtMillis == null })
      }

  @Test
  fun sharedDatesOrderCardsAndLeaveLegacySharesUndated() =
      runTest(dispatcher) {
        val now = 1_000_000_000_000L
        shareFrom(
            "ada",
            guide("old-scan", now - 400L * 24 * 60 * 60 * 1000).let {
              it.copy(shareSettings = it.shareSettings.copy(sharedAtMillis = now))
            },
            guide("legacy", now),
        )
        shareFrom(
            "grace",
            guide("older-share", now).let {
              it.copy(shareSettings = it.shareSettings.copy(sharedAtMillis = now - 1))
            },
        )
        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(
            listOf("ada/old-scan", "grace/older-share", "ada/legacy"),
            viewModel.uiState.value.cards.map { it.id },
        )
        assertEquals(
            listOf(now, now - 1, null),
            viewModel.uiState.value.cards.map { it.sharedAtMillis },
        )
      }

  @Test
  fun noFriendsGivesOneEmptyPage() =
      runTest(dispatcher) {
        coEvery { friends.getFriends() } returns emptyList()
        val viewModel = viewModel()

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.cards.isEmpty())
        assertEquals(1, state.pageCount)
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertFalse(state.hasPrevious)
        assertFalse(state.hasNext)
      }

  @Test
  fun splitsCardsIntoPagesAndNavigates() =
      runTest(dispatcher) {
        shareFrom("ada", guide("a1", 100), guide("a2", 300))
        shareFrom("grace", guide("g1", 200), guide("g2", 400), guide("g3", 50))
        val viewModel = viewModel(pageSize = 2)
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertEquals(3, state.pageCount)
        assertEquals(listOf("ada/a1", "ada/a2"), state.cards.map { it.id })
        assertFalse(state.hasPrevious)
        assertTrue(state.hasNext)

        viewModel.nextPage()
        state = viewModel.uiState.value
        assertEquals(1, state.pageIndex)
        assertEquals(listOf("grace/g1", "grace/g2"), state.cards.map { it.id })
        assertTrue(state.hasPrevious)

        viewModel.nextPage()
        state = viewModel.uiState.value
        assertEquals(listOf("grace/g3"), state.cards.map { it.id })
        assertFalse(state.hasNext)

        viewModel.nextPage()
        assertEquals(2, viewModel.uiState.value.pageIndex)

        viewModel.previousPage()
        assertEquals(1, viewModel.uiState.value.pageIndex)

        viewModel.goToPage(0)
        assertEquals(0, viewModel.uiState.value.pageIndex)
        viewModel.goToPage(0)
        viewModel.goToPage(-1)
        viewModel.previousPage()
        viewModel.goToPage(3)
        assertEquals(0, viewModel.uiState.value.pageIndex)
      }

  @Test
  fun reloadingKeepsPageInRangeWhenFewerCardsRemain() =
      runTest(dispatcher) {
        val viewModel = viewModel(pageSize = 1)
        advanceUntilIdle()
        viewModel.goToPage(2)
        shareFrom("ada", guide("a1", 100))
        coEvery { friends.getFriends() } returns listOf(Friendship("f1", "ada"))

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.pageIndex)
        assertEquals(1, viewModel.uiState.value.pageCount)
      }

  @Test
  fun reportsFailureToListFriendsAndRecoversOnRefresh() =
      runTest(dispatcher) {
        val failure = IllegalStateException("offline")
        coEvery { friends.getFriends() } throws failure
        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(failure, viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)

        coEvery { friends.getFriends() } returns listOf(Friendship("f2", "grace"))
        viewModel.refresh()
        assertNull(viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.isLoading)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.error)
        assertEquals(listOf("grace/g1"), viewModel.uiState.value.cards.map { it.id })
      }

  @Test
  fun firstLoadIsNotARefreshButAReloadIs() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.isRefreshing)
        advanceUntilIdle()

        viewModel.refresh()
        assertTrue(viewModel.uiState.value.isRefreshing)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isRefreshing)
        assertFalse(viewModel.uiState.value.isLoading)
      }

  @Test
  fun refreshDuringTheFirstLoadIsIgnored() =
      runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.refresh()

        assertFalse(viewModel.uiState.value.isRefreshing)
        advanceUntilIdle()
      }

  @Test
  fun refreshIsClearedWhenTheReloadFails() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        coEvery { friends.getFriends() } throws IllegalStateException("offline")

        viewModel.refresh()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isRefreshing)
        assertNotNull(viewModel.uiState.value.error)
      }

  @Test
  fun cancellationWhileLoadingIsNotReportedAsAnError() =
      runTest(dispatcher) {
        coEvery { friends.getFriends() } throws CancellationException("cancelled")
        val viewModel = viewModel()

        advanceUntilIdle()

        assertNull(viewModel.uiState.value.error)
      }

  @Test
  fun cancellationWhileReadingAFriendsGuidesIsNotConvertedToAFailure() =
      runTest(dispatcher) {
        coEvery { sharing.getSharedGuidesFrom(any()) } throws CancellationException("cancelled")
        val viewModel = viewModel()

        advanceUntilIdle()

        assertNull(viewModel.uiState.value.error)
      }

  @Test
  fun skipsAFriendWhoseGuidesCannotBeRead() =
      runTest(dispatcher) {
        coEvery { sharing.getSharedGuidesFrom("ada") } throws IllegalStateException("denied")
        val viewModel = viewModel()

        advanceUntilIdle()

        assertNull(viewModel.uiState.value.error)
        assertEquals(listOf("grace/g1"), viewModel.uiState.value.cards.map { it.id })
        assertTrue(viewModel.uiState.value.partialLoadError)
      }

  @Test
  fun reportsAPartialLoadUntilClearedOrReloaded() =
      runTest(dispatcher) {
        coEvery { sharing.getSharedGuidesFrom("ada") } throws IllegalStateException("denied")
        val viewModel = viewModel()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.partialLoadError)

        viewModel.clearPartialLoadError()
        assertFalse(viewModel.uiState.value.partialLoadError)
        assertEquals(listOf("grace/g1"), viewModel.uiState.value.cards.map { it.id })

        shareFrom("ada", guide("a1", 100))
        viewModel.refresh()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.partialLoadError)
        assertEquals(
            setOf("ada/a1", "grace/g1"),
            viewModel.uiState.value.cards.map { it.id }.toSet(),
        )
      }

  @Test
  fun aCompleteLoadIsNotReportedAsPartial() =
      runTest(dispatcher) {
        val viewModel = viewModel()

        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.partialLoadError)
      }

  @Test
  fun failsWhenNoFriendCanBeRead() =
      runTest(dispatcher) {
        val failure = IllegalStateException("denied")
        coEvery { sharing.getSharedGuidesFrom(any()) } throws failure
        val viewModel = viewModel()

        advanceUntilIdle()

        assertEquals(failure, viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.cards.isEmpty())
        // A load that failed as a whole is an error, not a partial load.
        assertFalse(viewModel.uiState.value.partialLoadError)
      }

  @Test
  fun leavesNameUnavailableWhenProfileFailsOrIsMissing() =
      runTest(dispatcher) {
        coEvery { profiles.getProfile("ada") } throws IllegalStateException("no profile")
        coEvery { profiles.getProfile("grace") } returns null
        val viewModel = viewModel()

        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.cards.all { it.friendName == null })
      }

  @Test
  fun skipsProfileWithoutGuidesAndLeavesBlankNamesUnavailable() =
      runTest(dispatcher) {
        coEvery { profiles.getProfile("ada") } returns PublicProfile("ada", " ")
        shareFrom("grace")
        val viewModel = viewModel()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.cards.all { it.friendName == null })
        coVerify(exactly = 0) { profiles.getProfile("grace") }
      }

  @Test
  fun ignoresRefreshWhileLoading() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.refresh()
        advanceUntilIdle()

        coVerify(exactly = 1) { friends.getFriends() }
      }

  @Test
  fun cardsFollowTheWishlist() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        wishlistItems.value =
            listOf(
                WishlistItem(
                    WishlistMonumentKey.fromCoordinates(Coordinates(48.8, 2.3)),
                    "ada",
                    "a2",
                    "Monument",
                    1L,
                )
            )
        advanceUntilIdle()

        assertEquals(
            listOf(false, true, false),
            viewModel.uiState.value.cards.map { it.isWishlisted },
        )
      }

  @Test
  fun keepsWorkingWhileWishlistObservationRecovers() =
      runTest(dispatcher) {
        var subscriptions = 0
        coEvery { wishlist.observeWishlist() } returns
            flow {
              subscriptions++
              if (subscriptions == 1) throw IllegalStateException("denied")
              emit(emptyList())
              awaitCancellation()
            }
        val viewModel = viewModel()

        runCurrent()
        advanceTimeBy(1_000)
        runCurrent()

        assertEquals(2, subscriptions)
        assertEquals(3, viewModel.uiState.value.cards.size)
        assertFalse(viewModel.uiState.value.cards.any { it.isWishlisted })
      }

  @Test
  fun retriesWishlistObservationAfterItsListenerFails() =
      runTest(dispatcher) {
        val item =
            WishlistItem(
                WishlistMonumentKey.forSharedGuide("ada", guide("a2", 300)),
                "ada",
                "a2",
                "Monument a2",
                42L,
            )
        var subscriptions = 0
        coEvery { wishlist.observeWishlist() } returns
            flow {
              subscriptions++
              if (subscriptions == 1) throw IllegalStateException("listener failed")
              emit(listOf(item))
              awaitCancellation()
            }
        val viewModel = viewModel()
        runCurrent()

        assertTrue(viewModel.uiState.value.wishlistError)
        assertFalse(viewModel.uiState.value.cards.first { it.guideId == "a2" }.isWishlisted)
        advanceTimeBy(1_000)
        runCurrent()

        assertEquals(2, subscriptions)
        assertFalse(viewModel.uiState.value.wishlistError)
        assertTrue(viewModel.uiState.value.cards.first { it.guideId == "a2" }.isWishlisted)
      }

  @Test
  fun togglingAddsAnUnsavedMonumentToTheWishlist() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        val added = slot<WishlistItem>()
        coEvery { wishlist.addToWishlist(capture(added)) } answers { firstArg() }

        viewModel.toggleWishlist(viewModel.uiState.value.cards.first { it.guideId == "a2" })
        advanceUntilIdle()

        assertEquals("ada", added.captured.sourceOwnerUid)
        assertEquals("a2", added.captured.sourceGuideId)
        assertEquals("Monument a2", added.captured.monumentName)
        assertEquals(42L, added.captured.addedAt)
        assertEquals(Coordinates(48.8, 2.3), added.captured.location)
        assertEquals(
            WishlistMonumentKey.forSharedGuide("ada", "a2"),
            added.captured.monumentKey,
        )
      }

  @Test
  fun twoWishlistTapsWhileTheFirstWriteIsPendingToggleBackOff() =
      runTest(dispatcher) {
        val addGate = CompletableDeferred<Unit>()
        coEvery { wishlist.addToWishlist(any()) } coAnswers
            {
              val item = firstArg<WishlistItem>()
              addGate.await()
              wishlistItems.value =
                  wishlistItems.value.filterNot { it.monumentKey == item.monumentKey } + item
              item
            }
        coEvery { wishlist.removeFromWishlist(any()) } coAnswers
            {
              val key = firstArg<String>()
              wishlistItems.value = wishlistItems.value.filterNot { it.monumentKey == key }
            }
        val viewModel = viewModel()
        advanceUntilIdle()
        val card = viewModel.uiState.value.cards.first { it.guideId == "a2" }

        viewModel.toggleWishlist(card)
        runCurrent()
        viewModel.toggleWishlist(card)
        runCurrent()
        addGate.complete(Unit)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.cards.first { it.guideId == "a2" }.isWishlisted)
        coVerify(exactly = 1) { wishlist.addToWishlist(any()) }
        coVerify(exactly = 1) {
          wishlist.removeFromWishlist(WishlistMonumentKey.forSharedGuide("ada", guide("a2", 300)))
        }
      }

  @Test
  fun togglingRemovesAWishlistedMonument() =
      runTest(dispatcher) {
        val key = WishlistMonumentKey.fromCoordinates(Coordinates(48.8, 2.3))
        wishlistItems.value = listOf(WishlistItem(key, "ada", "a2", "Monument", 1L))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.toggleWishlist(viewModel.uiState.value.cards.first { it.guideId == "a2" })
        advanceUntilIdle()

        coVerify { wishlist.removeFromWishlist(key) }
      }

  private fun shareTheSameMonumentFromBothFriends() {
    shareFrom("ada", guide("a1", 100).copy(wikidataId = "Q243"))
    shareFrom(
        "grace",
        guide("g1", 200, Coordinates(48.85, 2.29)).copy(wikidataId = "Q243"),
        guide("g2", 300).copy(wikidataId = "Q19675"),
    )
  }

  @Test
  fun anotherFriendsGuideOfASavedMonumentIsShownAsSaved() =
      runTest(dispatcher) {
        shareTheSameMonumentFromBothFriends()
        wishlistItems.value = listOf(WishlistItem("Q243", "ada", "a1", "Monument", 1L))
        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(
            mapOf("ada/a1" to true, "grace/g1" to true, "grace/g2" to false),
            viewModel.uiState.value.cards.associate { it.id to it.isWishlisted },
        )
      }

  @Test
  fun togglingAnotherFriendsGuideOfASavedMonumentRemovesOnlyThatMonument() =
      runTest(dispatcher) {
        shareTheSameMonumentFromBothFriends()
        wishlistItems.value =
            listOf(
                WishlistItem("Q243", "ada", "a1", "Monument", 1L),
                WishlistItem("Q19675", "carol", "c1", "Other", 1L),
            )
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.toggleWishlist(viewModel.uiState.value.cards.first { it.id == "grace/g1" })
        advanceUntilIdle()

        coVerify(exactly = 1) { wishlist.removeFromWishlist("Q243") }
        coVerify(exactly = 0) { wishlist.removeFromWishlist("Q19675") }
        coVerify(exactly = 0) { wishlist.addToWishlist(any()) }
      }

  @Test
  fun guidesWithoutWikidataIdKeepTheirOwnWishlistState() =
      runTest(dispatcher) {
        val adaKey = WishlistMonumentKey.forSharedGuide("ada", "a1")
        wishlistItems.value = listOf(WishlistItem(adaKey, "ada", "a1", "Monument", 1L))
        val viewModel = viewModel()
        advanceUntilIdle()
        val added = slot<WishlistItem>()
        coEvery { wishlist.addToWishlist(capture(added)) } answers { firstArg() }

        assertEquals(
            mapOf("ada/a1" to true, "ada/a2" to false, "grace/g1" to false),
            viewModel.uiState.value.cards.associate { it.id to it.isWishlisted },
        )
        viewModel.toggleWishlist(viewModel.uiState.value.cards.first { it.id == "grace/g1" })
        advanceUntilIdle()

        assertEquals(WishlistMonumentKey.forSharedGuide("grace", "g1"), added.captured.monumentKey)
        coVerify(exactly = 0) { wishlist.removeFromWishlist(any()) }
      }

  @Test
  fun reportsWishlistFailureUntilCleared() =
      runTest(dispatcher) {
        coEvery { wishlist.addToWishlist(any()) } throws IllegalStateException("offline")
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.toggleWishlist(viewModel.uiState.value.cards.first())
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.wishlistError)

        viewModel.clearWishlistError()
        assertFalse(viewModel.uiState.value.wishlistError)
      }

  @Test
  fun cancellationWhileUpdatingWishlistIsNotReportedAsAFailure() =
      runTest(dispatcher) {
        coEvery { wishlist.addToWishlist(any()) } throws CancellationException("cancelled")
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.toggleWishlist(viewModel.uiState.value.cards.first())
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.wishlistError)
      }

  @Test
  fun togglingUnknownCardsIsIgnoredAndInvalidKeysReportError() =
      runTest(dispatcher) {
        shareFrom("ada", guide("bad/id", 100, location = null))
        val viewModel = viewModel()
        advanceUntilIdle()
        val unknown = viewModel.uiState.value.cards.first().copy(guideId = "other")

        viewModel.toggleWishlist(unknown)
        viewModel.toggleWishlist(viewModel.uiState.value.cards.first { it.guideId == "bad/id" })
        advanceUntilIdle()

        coVerify(exactly = 0) { wishlist.addToWishlist(any()) }
        coVerify(exactly = 0) { wishlist.removeFromWishlist(any()) }
        assertTrue(viewModel.uiState.value.wishlistError)
      }

  @Test
  fun nearbyGuidesAreSavedIndependentlyAndLegacyEntriesRemoveOnlyTheirOwner() =
      runTest(dispatcher) {
        val firstLocation = Coordinates(48.8581, 2.2941)
        val secondLocation = Coordinates(48.8583, 2.2943)
        shareFrom("ada", guide("a1", 1, firstLocation), guide("a2", 2, secondLocation))
        shareFrom("grace")
        val legacyKey = WishlistMonumentKey.fromCoordinates(firstLocation)
        assertEquals(legacyKey, WishlistMonumentKey.fromCoordinates(secondLocation))
        wishlistItems.value = listOf(WishlistItem(legacyKey, "ada", "a1", "first", 1L))
        val added = slot<WishlistItem>()
        coEvery { wishlist.addToWishlist(capture(added)) } coAnswers
            {
              firstArg<WishlistItem>().also { wishlistItems.value += it }
            }
        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(listOf(true, false), viewModel.uiState.value.cards.map { it.isWishlisted })
        viewModel.toggleWishlist(viewModel.uiState.value.cards.last())
        advanceUntilIdle()
        assertEquals(WishlistMonumentKey.forSharedGuide("ada", "a2"), added.captured.monumentKey)
        assertEquals(listOf(true, true), viewModel.uiState.value.cards.map { it.isWishlisted })
        coVerify(exactly = 0) { wishlist.removeFromWishlist(any()) }

        viewModel.toggleWishlist(viewModel.uiState.value.cards.first())
        advanceUntilIdle()
        coVerify(exactly = 1) { wishlist.removeFromWishlist(legacyKey) }
        coVerify(exactly = 0) { wishlist.removeFromWishlist(added.captured.monumentKey) }
      }

  @Test
  fun removingGuideDeletesAllLegacyAndPerGuideEntriesForItsSourceOnly() =
      runTest(dispatcher) {
        val legacy = WishlistMonumentKey.fromCoordinates(Coordinates(48.8, 2.3))
        val modern = WishlistMonumentKey.forSharedGuide("ada", "a1")
        val other = WishlistMonumentKey.forSharedGuide("grace", "g1")
        wishlistItems.value =
            listOf(
                WishlistItem(legacy, "ada", "a1", "first", 1),
                WishlistItem(modern, "ada", "a1", "first", 2),
                WishlistItem(other, "grace", "g1", "other", 3),
            )
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.toggleWishlist(viewModel.uiState.value.cards.first())
        advanceUntilIdle()
        coVerify(exactly = 1) { wishlist.removeFromWishlist(legacy) }
        coVerify(exactly = 1) { wishlist.removeFromWishlist(modern) }
        coVerify(exactly = 0) { wishlist.removeFromWishlist(other) }
      }

  @Test
  fun resolvesThePlaceOfVisibleCardsOnly() =
      runTest(dispatcher) {
        val viewModel = viewModel(pageSize = 1)

        advanceUntilIdle()

        assertEquals(1, resolved.size)
        assertEquals("Paris", viewModel.uiState.value.cards.single().city)
        assertEquals("France", viewModel.uiState.value.cards.single().country)

        viewModel.nextPage()
        advanceUntilIdle()
        assertEquals(2, resolved.size)

        viewModel.previousPage()
        advanceUntilIdle()
        assertEquals(2, resolved.size)
      }

  @Test
  fun leavesPlaceUnknownWhenItCannotBeResolved() =
      runTest(dispatcher) {
        locality = null
        shareFrom("ada", guide("a1", 100, location = null), guide("a2", 300))
        val viewModel = viewModel()

        advanceUntilIdle()

        val cards = viewModel.uiState.value.cards
        assertTrue(cards.all { it.city == null && it.country == null })
        assertEquals(2, resolved.size)
      }

  @Test
  fun survivesAResolverFailure() =
      runTest(dispatcher) {
        val failing = MonumentLocalityResolver { throw IllegalStateException("geocoder") }
        val viewModel = SharedMonumentsViewModel(friends, profiles, sharing, wishlist, failing)

        advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.cards.size)
        assertNull(viewModel.uiState.value.cards.first().city)
      }

  @Test
  fun refreshRetriesNullAndFailedLookups() =
      runTest(dispatcher) {
        val attempts = mutableMapOf<Coordinates, Int>()
        val first = Coordinates(48.8, 2.3)
        val second = Coordinates(48.9, 2.4)
        val retrying = MonumentLocalityResolver { coordinates ->
          val attempt = (attempts[coordinates] ?: 0) + 1
          attempts[coordinates] = attempt
          if (attempt == 1) {
            if (coordinates == first) null else throw IllegalStateException("offline")
          } else MonumentLocality("Paris", "France")
        }
        shareFrom("ada", guide("a1", 100, first), guide("a2", 200, second))
        shareFrom("grace")
        val viewModel = SharedMonumentsViewModel(friends, profiles, sharing, wishlist, retrying)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.cards.all { it.city == null })

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf("Paris", "Paris"), viewModel.uiState.value.cards.map { it.city })
        assertEquals(2, attempts[first])
        assertEquals(2, attempts[second])
      }

  @Test
  fun refreshRetriesEmptyPlacesAndNormalizesPartialResults() =
      runTest(dispatcher) {
        var attempts = 0
        val retrying = MonumentLocalityResolver {
          attempts++
          if (attempts == 1) MonumentLocality(" ", null) else MonumentLocality(" ", " Hong Kong ")
        }
        shareFrom("ada", guide("a1", 1))
        shareFrom("grace")
        val viewModel = SharedMonumentsViewModel(friends, profiles, sharing, wishlist, retrying)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.cards.single().country)
        viewModel.refresh()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.cards.single().city)
        assertEquals("Hong Kong", viewModel.uiState.value.cards.single().country)
        assertEquals(2, attempts)
      }

  @Test
  fun resolvesCityOnlyAndCountryOnlyLocalities() =
      runTest(dispatcher) {
        val cityCoordinates = Coordinates(48.8, 2.3)
        val countryCoordinates = Coordinates(48.9, 2.4)
        shareFrom(
            "ada",
            guide("city-only", 1, cityCoordinates),
            guide("country-only", 2, countryCoordinates),
        )
        shareFrom("grace")
        val partialResolver = MonumentLocalityResolver { coordinates ->
          if (coordinates == cityCoordinates) MonumentLocality("Paris", null)
          else MonumentLocality(null, "France")
        }
        val viewModel =
            SharedMonumentsViewModel(friends, profiles, sharing, wishlist, partialResolver)

        advanceUntilIdle()

        val cards = viewModel.uiState.value.cards
        assertEquals(listOf("Paris", null), cards.map { it.city })
        assertEquals(listOf(null, "France"), cards.map { it.country })
      }

  @Test
  fun returningToCachedPageCancelsAllPendingLookupsOnOtherPage() =
      runTest(dispatcher) {
        val first = Coordinates(48.8, 2.3)
        val firstCompanion = Coordinates(48.7, 2.2)
        val second = Coordinates(48.9, 2.4)
        val third = Coordinates(49.0, 2.5)
        val gate = CompletableDeferred<MonumentLocality?>()
        val attempts = mutableListOf<Coordinates>()
        val slow = MonumentLocalityResolver { coordinates ->
          attempts += coordinates
          if (coordinates == first || coordinates == firstCompanion)
              MonumentLocality("Paris", "France")
          else gate.await()
        }
        shareFrom(
            "ada",
            guide("a1", 1, first),
            guide("a2", 2, firstCompanion),
            guide("a3", 3, second),
            guide("a4", 4, third),
        )
        shareFrom("grace")
        val viewModel = SharedMonumentsViewModel(friends, profiles, sharing, wishlist, slow, 2)
        advanceUntilIdle()
        viewModel.nextPage()
        advanceUntilIdle()
        viewModel.previousPage()
        gate.complete(MonumentLocality("Rome", "Italy"))
        advanceUntilIdle()
        assertEquals(listOf(first, firstCompanion, second), attempts)
        assertTrue(viewModel.uiState.value.cards.all { it.city == "Paris" })
        viewModel.nextPage()
        advanceUntilIdle()
        assertEquals(listOf(first, firstCompanion, second, second, third), attempts)
      }

  @Test
  fun leavingPageCancelsPendingPlaceLookup() =
      runTest(dispatcher) {
        val gate = CompletableDeferred<MonumentLocality?>()
        val slow = MonumentLocalityResolver { gate.await() }
        val viewModel =
            SharedMonumentsViewModel(friends, profiles, sharing, wishlist, slow, pageSize = 1)
        advanceUntilIdle()

        viewModel.nextPage()
        advanceUntilIdle()
        gate.complete(MonumentLocality("Rome", "Italy"))
        advanceUntilIdle()

        assertEquals("Rome", viewModel.uiState.value.cards.single().city)
      }

  @Test(expected = IllegalArgumentException::class)
  fun rejectsNonPositivePageSize() {
    viewModel(pageSize = 0)
  }
}
