/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.profile

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.profile.FriendProfileData
import com.github.roamswent.roam.model.profile.FriendProfileRepository
import com.github.roamswent.roam.model.profile.FriendShowcaseEntry
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.ui.collection.FakeWishlistRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FriendProfileViewModelTest {
  private val dispatcher = kotlinx.coroutines.test.StandardTestDispatcher()

  @org.junit.Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @org.junit.After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun loadPublishesProfileAndShowcase() = runTest {
    val data =
        FriendProfileData(
            PublicProfile("friend-1", "Alice", verifiedMonumentCount = 4),
            listOf(FriendShowcaseEntry("guide-1", "Tower", "Geneva, Switzerland")),
            acceptedFriendCount = 3,
        )
    val viewModel = FriendProfileViewModel("friend-1", FakeRepository(data))

    advanceUntilIdle()

    assertEquals(data, viewModel.uiState.value.profile)
    assertEquals(3, viewModel.uiState.value.profile?.acceptedFriendCount)
    assertTrue(!viewModel.uiState.value.isLoading)
    assertEquals(null, viewModel.uiState.value.error)
  }

  @Test
  fun loadPublishesErrors() = runTest {
    val viewModel =
        FriendProfileViewModel("friend-1", FakeRepository(failure = IllegalStateException()))

    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.error is IllegalStateException)
    assertTrue(!viewModel.uiState.value.isLoading)
  }

  @Test
  fun missingProfilePublishesErrorInsteadOfEmptyProfile() = runTest {
    val viewModel = FriendProfileViewModel("friend-1", FakeRepository())

    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.error is IllegalStateException)
    assertEquals(null, viewModel.uiState.value.profile)
  }

  @Test
  fun reloadCancelsInitialInFlightLoad() = runTest {
    val started = CompletableDeferred<Unit>()
    val cancelled = CompletableDeferred<Unit>()
    val repository = mockk<FriendProfileRepository>()
    var calls = 0
    val data = FriendProfileData(PublicProfile("friend-1", "Alice"))
    coEvery { repository.getFriendProfile("friend-1") } coAnswers
        {
          if (calls++ == 0) {
            started.complete(Unit)
            try {
              CompletableDeferred<Unit>().await()
            } finally {
              cancelled.complete(Unit)
            }
          }
          data
        }
    val viewModel = FriendProfileViewModel("friend-1", repository)
    started.await()

    viewModel.load()
    advanceUntilIdle()

    assertTrue(cancelled.isCompleted)
    assertEquals(data, viewModel.uiState.value.profile)
  }

  @Test
  fun loadPropagatesCancellation() = runTest {
    val viewModel =
        FriendProfileViewModel(
            "friend-1",
            FakeRepository(failure = CancellationException("cancelled")),
        )

    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isLoading)
    assertEquals(null, viewModel.uiState.value.error)
  }

  @Test
  fun loadPublishesWishlistMembership() = runTest {
    val entry =
        FriendShowcaseEntry(
            id = "guide-1",
            title = "Tower",
            location = "Geneva, Switzerland",
            wishlistKey = "ref_friend-1~guide-1",
        )
    val wishlist = FakeWishlistRepository()
    wishlist.items.value =
        listOf(
            WishlistItem(
                monumentKey = entry.wishlistKey,
                sourceOwnerUid = "friend-1",
                sourceGuideId = entry.id,
                monumentName = entry.title,
                addedAt = 1L,
            )
        )
    val viewModel =
        FriendProfileViewModel(
            "friend-1",
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )

    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.profile!!.showcase.single().isWishlisted)
  }

  @Test
  fun wishlistReadCancellationStopsLoadingAndCanBeRetried() = runTest {
    val entries =
        listOf(
            FriendShowcaseEntry("first", "First", "", wishlistKey = "first"),
            FriendShowcaseEntry("second", "Second", "", wishlistKey = "second"),
        )
    val wishlist = mockk<WishlistRepository>()
    coEvery { wishlist.isWishlisted("first") } throws CancellationException("cancelled")
    coEvery { wishlist.isWishlisted("second") } returns false
    val viewModel =
        FriendProfileViewModel(
            "friend-1",
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), entries)),
            wishlist,
        )

    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isLoading)
    assertEquals(null, viewModel.uiState.value.profile)
    assertEquals(null, viewModel.uiState.value.error)
    assertEquals(null, viewModel.uiState.value.wishlistError)
    coVerify(exactly = 0) { wishlist.isWishlisted("second") }

    coEvery { wishlist.isWishlisted("first") } returns true
    viewModel.load()
    advanceUntilIdle()
    assertEquals(
        listOf(true, false),
        viewModel.uiState.value.profile!!.showcase.map { it.isWishlisted },
    )
  }

  @Test
  fun wishlistReadErrorsKeepFirstFailureAndStillLoadProfile() = runTest {
    val entries =
        listOf(
            FriendShowcaseEntry("first", "First", "", wishlistKey = "first"),
            FriendShowcaseEntry("second", "Second", "", wishlistKey = "second"),
            FriendShowcaseEntry("third", "Third", "", wishlistKey = "third"),
        )
    val firstError = IllegalStateException("first failure")
    val wishlist = mockk<WishlistRepository>()
    coEvery { wishlist.isWishlisted("first") } throws firstError
    coEvery { wishlist.isWishlisted("second") } throws IllegalStateException("second failure")
    coEvery { wishlist.isWishlisted("third") } returns true
    val viewModel =
        FriendProfileViewModel(
            "friend-1",
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), entries)),
            wishlist,
        )

    advanceUntilIdle()

    val state = viewModel.uiState.value
    val profile = checkNotNull(state.profile)
    assertTrue(!state.isLoading)
    assertEquals(null, state.error)
    assertEquals(firstError, state.wishlistError)
    assertEquals(entries.take(2), profile.showcase.take(2))
    assertTrue(profile.showcase.last().isWishlisted)
  }

  @Test
  fun toggleWishlistAddsAndUpdatesState() = runTest {
    val entry =
        FriendShowcaseEntry(
            id = "guide-1",
            title = "Tower",
            location = "",
            wishlistKey = "ref_friend-1~guide-1",
        )
    val wishlist = FakeWishlistRepository()
    val viewModel =
        FriendProfileViewModel(
            "friend-1",
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )
    advanceUntilIdle()

    viewModel.toggleWishlist(entry.id)
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.profile!!.showcase.single().isWishlisted)
    assertEquals(entry.wishlistKey, wishlist.items.value.single().monumentKey)
    assertEquals("friend-1", wishlist.items.value.single().sourceOwnerUid)
  }

  @Test
  fun toggleWishlistRemovesAndUpdatesState() = runTest {
    val entry =
        FriendShowcaseEntry(
            id = "guide-1",
            title = "Tower",
            location = "",
            wishlistKey = "ref_friend-1~guide-1",
            isWishlisted = true,
        )
    val wishlist = FakeWishlistRepository()
    wishlist.items.value =
        listOf(
            WishlistItem(
                monumentKey = entry.wishlistKey,
                sourceOwnerUid = "friend-1",
                sourceGuideId = entry.id,
                monumentName = entry.title,
                addedAt = 1L,
            )
        )
    val viewModel =
        FriendProfileViewModel(
            "friend-1",
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )
    advanceUntilIdle()

    viewModel.toggleWishlist(entry.id)
    advanceUntilIdle()

    assertTrue(!viewModel.uiState.value.profile!!.showcase.single().isWishlisted)
    assertTrue(wishlist.items.value.isEmpty())
  }

  @Test
  fun toggleWishlistPublishesMutationErrors() = runTest {
    val entry =
        FriendShowcaseEntry(
            id = "guide-1",
            title = "Tower",
            location = "",
            wishlistKey = "ref_friend-1~guide-1",
        )
    val wishlist = FakeWishlistRepository().apply { writeError = IllegalStateException("failed") }
    val viewModel =
        FriendProfileViewModel(
            "friend-1",
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )
    advanceUntilIdle()

    viewModel.toggleWishlist(entry.id)
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.wishlistError is IllegalStateException)
    assertTrue(!viewModel.uiState.value.profile!!.showcase.single().isWishlisted)
  }

  @Test
  fun toggleWishlistPropagatesCancellation() = runTest {
    val entry =
        FriendShowcaseEntry(
            id = "guide-1",
            title = "Tower",
            location = "",
            wishlistKey = "ref_friend-1~guide-1",
        )
    val wishlist =
        FakeWishlistRepository().apply { writeError = CancellationException("cancelled") }
    val viewModel =
        FriendProfileViewModel(
            "friend-1",
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )
    advanceUntilIdle()

    viewModel.toggleWishlist(entry.id)

    advanceUntilIdle()
    assertTrue(!viewModel.uiState.value.profile!!.showcase.single().isWishlisted)
    assertEquals(null, viewModel.uiState.value.error)
  }

  @Test
  fun toggleWishlistDoesNothingWhenProfileIsMissing() = runTest {
    val wishlist = mockk<WishlistRepository>(relaxed = true)
    val viewModel = FriendProfileViewModel("friend-1", FakeRepository(), wishlist)

    advanceUntilIdle()
    viewModel.toggleWishlist("missing")
    advanceUntilIdle()

    coVerify(exactly = 0) { wishlist.addToWishlist(any()) }
    coVerify(exactly = 0) { wishlist.removeFromWishlist(any()) }
  }

  @Test
  fun toggleWishlistDoesNothingForAnUnknownEntry() = runTest {
    val knownEntry = FriendShowcaseEntry("known", "Tower", "")
    val wishlist = mockk<WishlistRepository>(relaxed = true)
    val viewModel =
        FriendProfileViewModel(
            "friend-1",
            FakeRepository(
                FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(knownEntry))
            ),
            wishlist,
        )

    advanceUntilIdle()
    viewModel.toggleWishlist("missing")
    advanceUntilIdle()

    coVerify(exactly = 0) { wishlist.addToWishlist(any()) }
    coVerify(exactly = 0) { wishlist.removeFromWishlist(any()) }
  }

  @Test
  fun toggleWishlistDoesNothingWithoutWishlistRepository() = runTest {
    val entry = FriendShowcaseEntry("guide-1", "Tower", "")
    val viewModel =
        FriendProfileViewModel(
            "friend-1",
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
        )

    advanceUntilIdle()
    viewModel.toggleWishlist(entry.id)
    advanceUntilIdle()

    assertEquals(entry, viewModel.uiState.value.profile!!.showcase.single())
  }

  @Test
  fun toggleWishlistIgnoresDuplicateClicksWhileWriteIsPending() = runTest {
    val entry =
        FriendShowcaseEntry(
            id = "guide-1",
            title = "Tower",
            location = "",
            wishlistKey = "ref_friend-1~guide-1",
        )
    val writeStarted = CompletableDeferred<Unit>()
    val releaseWrite = CompletableDeferred<Unit>()
    val wishlist = mockk<WishlistRepository>()
    coEvery { wishlist.isWishlisted(any()) } returns false
    coEvery { wishlist.addToWishlist(any()) } coAnswers
        {
          writeStarted.complete(Unit)
          releaseWrite.await()
          firstArg()
        }
    val viewModel =
        FriendProfileViewModel(
            "friend-1",
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )
    advanceUntilIdle()

    viewModel.toggleWishlist(entry.id)
    writeStarted.await()
    viewModel.toggleWishlist(entry.id)
    releaseWrite.complete(Unit)
    advanceUntilIdle()

    coVerify(exactly = 1) { wishlist.addToWishlist(any()) }
    assertTrue(viewModel.uiState.value.profile!!.showcase.single().isWishlisted)
  }

  @Test
  fun concurrentTogglesPreserveBothResultsAndDoNotEraseFailures() = runTest {
    val entries =
        listOf(
            FriendShowcaseEntry("first", "First", "", wishlistKey = "ref_friend-1~first"),
            FriendShowcaseEntry("second", "Second", "", wishlistKey = "ref_friend-1~second"),
        )
    val releases = entries.associate { it.id to CompletableDeferred<Unit>() }
    val wishlist = mockk<WishlistRepository>()
    coEvery { wishlist.isWishlisted(any()) } returns false
    coEvery { wishlist.addToWishlist(any()) } coAnswers
        {
          val item = firstArg<WishlistItem>()
          releases.getValue(item.sourceGuideId).await()
          item
        }
    val viewModel =
        FriendProfileViewModel(
            "friend-1",
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), entries)),
            wishlist,
        )
    advanceUntilIdle()
    viewModel.toggleWishlist("first")
    viewModel.toggleWishlist("second")
    releases.getValue("first").complete(Unit)
    advanceUntilIdle()
    releases.getValue("second").complete(Unit)
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.profile!!.showcase.all { it.isWishlisted })

    val failure = IllegalStateException("failed")
    val laterSuccess = CompletableDeferred<Unit>()
    coEvery { wishlist.removeFromWishlist(entries[0].wishlistKey) } throws failure
    coEvery { wishlist.removeFromWishlist(entries[1].wishlistKey) } coAnswers
        {
          laterSuccess.await()
        }
    viewModel.toggleWishlist("first")
    viewModel.toggleWishlist("second")
    advanceUntilIdle()
    assertEquals(failure, viewModel.uiState.value.wishlistError)
    laterSuccess.complete(Unit)
    advanceUntilIdle()
    assertEquals(failure, viewModel.uiState.value.wishlistError)
    assertEquals(
        listOf(true, false),
        viewModel.uiState.value.profile!!.showcase.map { it.isWishlisted },
    )
  }

  @Test
  fun entriesWithSameWishlistKeySharePendingAndMembershipState() = runTest {
    val entries =
        listOf(
            FriendShowcaseEntry("first", "First", "", wishlistKey = "Q243"),
            FriendShowcaseEntry("second", "Second", "", wishlistKey = "Q243"),
        )
    val started = CompletableDeferred<Unit>()
    val release = CompletableDeferred<Unit>()
    val wishlist = mockk<WishlistRepository>()
    coEvery { wishlist.isWishlisted(any()) } returns false
    coEvery { wishlist.addToWishlist(any()) } coAnswers
        {
          started.complete(Unit)
          release.await()
          firstArg()
        }
    val viewModel =
        FriendProfileViewModel(
            "friend-1",
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), entries)),
            wishlist,
        )
    advanceUntilIdle()
    viewModel.toggleWishlist("first")
    started.await()
    assertEquals(setOf("first", "second"), viewModel.uiState.value.pendingWishlistEntryIds)
    viewModel.toggleWishlist("second")
    release.complete(Unit)
    advanceUntilIdle()

    coVerify(exactly = 1) { wishlist.addToWishlist(any()) }
    assertTrue(viewModel.uiState.value.profile!!.showcase.all { it.isWishlisted })
  }

  private class FakeRepository(
      private val data: FriendProfileData? = null,
      private val failure: Exception? = null,
  ) : FriendProfileRepository {
    override suspend fun getFriendProfile(friendUid: String): FriendProfileData? {
      failure?.let { throw it }
      return data
    }

    override suspend fun getShowcasedGuide(friendUid: String, guideId: String): Guide? = null
  }
}
