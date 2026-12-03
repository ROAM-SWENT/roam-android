/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.profile

import com.github.roamswent.roam.model.profile.FriendProfileData
import com.github.roamswent.roam.model.profile.FriendProfileRepository
import com.github.roamswent.roam.model.profile.FriendShowcaseEntry
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.ui.collection.FakeWishlistRepository
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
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
        )
    val viewModel = FriendProfileViewModel("friend-1", FakeRepository(data))

    advanceUntilIdle()

    assertEquals(data, viewModel.uiState.value.profile)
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

    assertTrue(viewModel.uiState.value.error is IllegalStateException)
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

  private class FakeRepository(
      private val data: FriendProfileData? = null,
      private val failure: Exception? = null,
  ) : FriendProfileRepository {
    override suspend fun getFriendProfile(friendUid: String): FriendProfileData? {
      failure?.let { throw it }
      return data
    }
  }
}
