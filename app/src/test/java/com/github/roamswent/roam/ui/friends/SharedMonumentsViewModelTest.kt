/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
  fun buildsCardsFromAllFriendsNewestFirst() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.isLoading)

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertEquals(listOf("ada/a2", "grace/g1", "ada/a1"), state.cards.map { it.id })
        val first = state.cards.first()
        assertEquals("name-ada", first.friendName)
        assertEquals(300L, first.sharedAtMillis)
        assertEquals("Monument a2", first.monumentName)
        assertEquals(listOf<Byte>(9), first.friendAvatarBytes?.toList())
        assertEquals(listOf<Byte>(1), first.photoBytes?.toList())
        assertFalse(first.isWishlisted)
      }

  @Test
  fun guidesWithoutDateComeLast() =
      runTest(dispatcher) {
        shareFrom("ada", guide("a1", null), guide("a2", 300))
        val viewModel = viewModel()

        advanceUntilIdle()

        assertEquals(
            listOf("ada/a2", "grace/g1", "ada/a1"),
            viewModel.uiState.value.cards.map { it.id },
        )
        assertNull(viewModel.uiState.value.cards.last().sharedAtMillis)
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
        assertEquals(listOf("grace/g2", "ada/a2"), state.cards.map { it.id })
        assertFalse(state.hasPrevious)
        assertTrue(state.hasNext)

        viewModel.nextPage()
        state = viewModel.uiState.value
        assertEquals(1, state.pageIndex)
        assertEquals(listOf("grace/g1", "ada/a1"), state.cards.map { it.id })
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
  fun skipsAFriendWhoseGuidesCannotBeRead() =
      runTest(dispatcher) {
        coEvery { sharing.getSharedGuidesFrom("ada") } throws IllegalStateException("denied")
        val viewModel = viewModel()

        advanceUntilIdle()

        assertNull(viewModel.uiState.value.error)
        assertEquals(listOf("grace/g1"), viewModel.uiState.value.cards.map { it.id })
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
      }

  @Test
  fun fallsBackToUidWhenProfileIsUnavailableAndSkipsProfileWithoutGuides() =
      runTest(dispatcher) {
        coEvery { profiles.getProfile("ada") } throws IllegalStateException("no profile")
        coEvery { profiles.getProfile("grace") } returns null
        shareFrom("grace")
        val viewModel = viewModel()

        advanceUntilIdle()

        assertEquals(listOf("ada", "ada"), viewModel.uiState.value.cards.map { it.friendName })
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

        assertTrue(viewModel.uiState.value.cards.all { it.isWishlisted })
      }

  @Test
  fun keepsWorkingWhenTheWishlistCannotBeObserved() =
      runTest(dispatcher) {
        coEvery { wishlist.observeWishlist() } returns
            flow { throw IllegalStateException("denied") }
        val viewModel = viewModel()

        advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.cards.size)
        assertFalse(viewModel.uiState.value.cards.any { it.isWishlisted })
      }

  @Test
  fun togglingAddsAnUnsavedMonumentToTheWishlist() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        val added = slot<WishlistItem>()
        coEvery { wishlist.addToWishlist(capture(added)) } answers { firstArg() }

        viewModel.toggleWishlist(viewModel.uiState.value.cards.first())
        advanceUntilIdle()

        assertEquals("ada", added.captured.sourceOwnerUid)
        assertEquals("a2", added.captured.sourceGuideId)
        assertEquals("Monument a2", added.captured.monumentName)
        assertEquals(42L, added.captured.addedAt)
        assertEquals(Coordinates(48.8, 2.3), added.captured.location)
        assertEquals(
            WishlistMonumentKey.fromCoordinates(Coordinates(48.8, 2.3)),
            added.captured.monumentKey,
        )
      }

  @Test
  fun togglingRemovesAWishlistedMonument() =
      runTest(dispatcher) {
        val key = WishlistMonumentKey.fromCoordinates(Coordinates(48.8, 2.3))
        wishlistItems.value = listOf(WishlistItem(key, "ada", "a2", "Monument", 1L))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.toggleWishlist(viewModel.uiState.value.cards.first())
        advanceUntilIdle()

        coVerify { wishlist.removeFromWishlist(key) }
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
  fun togglingIgnoresUnknownCardsAndMonumentsWithoutValidKey() =
      runTest(dispatcher) {
        shareFrom("ada", guide("bad id", 100, location = null))
        val viewModel = viewModel()
        advanceUntilIdle()
        val unknown = viewModel.uiState.value.cards.first().copy(guideId = "other")

        viewModel.toggleWishlist(unknown)
        viewModel.toggleWishlist(viewModel.uiState.value.cards.first { it.guideId == "bad id" })
        advanceUntilIdle()

        coVerify(exactly = 0) { wishlist.addToWishlist(any()) }
        coVerify(exactly = 0) { wishlist.removeFromWishlist(any()) }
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
