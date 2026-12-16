/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.profile

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.profile.CachedFriendProfile
import com.github.roamswent.roam.model.profile.FriendActivity
import com.github.roamswent.roam.model.profile.FriendActivityRepository
import com.github.roamswent.roam.model.profile.FriendProfileRepository
import com.github.roamswent.roam.model.profile.FriendShowcaseEntry
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.ui.collection.FakeWishlistRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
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
    val viewModel = createViewModel(FakeRepository(data))

    advanceUntilIdle()

    assertEquals(data.profile, viewModel.uiState.value.profile)
    assertEquals(data.showcase, viewModel.showcase)
    assertEquals(3, viewModel.uiState.value.friendCount)
    assertTrue(!viewModel.uiState.value.isLoading)
    assertEquals(null, viewModel.uiState.value.error)
  }

  @Test
  fun loadPublishesErrors() = runTest {
    val viewModel = createViewModel(FakeRepository(failure = IllegalStateException()))

    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.error is IllegalStateException)
    assertTrue(!viewModel.uiState.value.isLoading)
  }

  @Test
  fun missingProfilePublishesErrorInsteadOfEmptyProfile() = runTest {
    val viewModel = createViewModel(FakeRepository())

    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.error is IllegalStateException)
    assertEquals(null, viewModel.uiState.value.profile)
  }

  @Test
  fun reloadCancelsInitialInFlightLoad() = runTest {
    val started = CompletableDeferred<Unit>()
    val cancelled = CompletableDeferred<Unit>()
    val repository = emptyRepository()
    var calls = 0
    val data = FriendProfileData(PublicProfile("friend-1", "Alice"))
    coEvery { repository.getProfile("friend-1") } coAnswers
        {
          if (calls++ == 0) {
            started.complete(Unit)
            try {
              CompletableDeferred<Unit>().await()
            } finally {
              cancelled.complete(Unit)
            }
          }
          data.profile
        }
    val viewModel = createViewModel(repository)
    started.await()

    viewModel.load()
    advanceUntilIdle()

    assertTrue(cancelled.isCompleted)
    assertEquals(data.profile, viewModel.uiState.value.profile)
  }

  @Test
  fun loadPropagatesCancellation() = runTest {
    val viewModel =
        createViewModel(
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
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )

    advanceUntilIdle()

    assertTrue(viewModel.showcase.single().isWishlisted)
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
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), entries)),
            wishlist,
        )

    advanceUntilIdle()

    assertEquals(ProfileSectionState.Loading, viewModel.uiState.value.showcase)
    assertEquals(null, viewModel.uiState.value.error)
    assertEquals(null, viewModel.uiState.value.wishlistError)

    coEvery { wishlist.isWishlisted("first") } returns true
    viewModel.load()
    advanceUntilIdle()
    assertEquals(
        listOf(true, false),
        viewModel.showcase.map { it.isWishlisted },
    )
  }

  @Test
  fun wishlistStateOfEveryEntryIsReadAtOnce() = runTest {
    val entries =
        listOf("first", "second", "third").map { FriendShowcaseEntry(it, it, "", wishlistKey = it) }
    val started = mutableListOf<String>()
    val answer = CompletableDeferred<Boolean>()
    val wishlist = mockk<WishlistRepository>()
    coEvery { wishlist.isWishlisted(any()) } coAnswers
        {
          started += firstArg<String>()
          answer.await()
        }
    val viewModel =
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), entries)),
            wishlist,
        )

    advanceUntilIdle()
    assertEquals(listOf("first", "second", "third"), started)

    answer.complete(true)
    advanceUntilIdle()
    assertTrue(viewModel.showcase.all { it.isWishlisted })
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
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), entries)),
            wishlist,
        )

    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertTrue(!state.isLoading)
    assertEquals(null, state.error)
    assertEquals(firstError, state.wishlistError)
    assertEquals(entries.take(2), viewModel.showcase.take(2))
    assertTrue(viewModel.showcase.last().isWishlisted)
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
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )
    advanceUntilIdle()

    viewModel.toggleWishlist(entry.id)
    advanceUntilIdle()

    assertTrue(viewModel.showcase.single().isWishlisted)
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
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )
    advanceUntilIdle()

    viewModel.toggleWishlist(entry.id)
    advanceUntilIdle()

    assertTrue(!viewModel.showcase.single().isWishlisted)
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
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )
    advanceUntilIdle()

    viewModel.toggleWishlist(entry.id)
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.wishlistError is IllegalStateException)
    assertTrue(!viewModel.showcase.single().isWishlisted)
  }

  @Test
  fun toggleWishlistCancellationIsNotReportedAsAFailure() = runTest {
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
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )
    advanceUntilIdle()

    viewModel.toggleWishlist(entry.id)

    advanceUntilIdle()
    assertTrue(viewModel.showcase.single().isWishlisted)
    assertEquals(null, viewModel.uiState.value.wishlistError)
    assertEquals(null, viewModel.uiState.value.error)
  }

  @Test
  fun toggleWishlistDoesNothingWhenProfileIsMissing() = runTest {
    val wishlist = mockk<WishlistRepository>(relaxed = true)
    val viewModel = createViewModel(FakeRepository(), wishlist)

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
        createViewModel(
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
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
        )

    advanceUntilIdle()
    viewModel.toggleWishlist(entry.id)
    advanceUntilIdle()

    assertEquals(entry, viewModel.showcase.single())
  }

  @Test
  fun toggleWishlistShowsEachTapAtOnceAndSendsItInOrder() = runTest {
    val entry =
        FriendShowcaseEntry(
            id = "guide-1",
            title = "Tower",
            location = "",
            wishlistKey = "ref_friend-1~guide-1",
        )
    // Offline, Firestore keeps the writes on the device: they do not complete.
    val server = CompletableDeferred<Unit>()
    val writes = mutableListOf<String>()
    val wishlist = mockk<WishlistRepository>()
    coEvery { wishlist.isWishlisted(any()) } returns false
    coEvery { wishlist.addToWishlist(any()) } coAnswers
        {
          writes += "add"
          server.await()
          firstArg()
        }
    coEvery { wishlist.removeFromWishlist(any()) } coAnswers
        {
          writes += "remove"
          server.await()
        }
    val viewModel =
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )
    advanceUntilIdle()

    viewModel.toggleWishlist(entry.id)
    assertTrue(viewModel.showcase.single().isWishlisted)
    viewModel.toggleWishlist(entry.id)
    assertFalse(viewModel.showcase.single().isWishlisted)
    assertEquals(listOf("add", "remove"), writes)

    server.complete(Unit)
    advanceUntilIdle()

    assertFalse(viewModel.showcase.single().isWishlisted)
    assertEquals(null, viewModel.uiState.value.wishlistError)
  }

  @Test
  fun toggleWishlistFailureAfterAWhilePutsBackTheStoredValue() = runTest {
    val entry =
        FriendShowcaseEntry(
            id = "guide-1",
            title = "Tower",
            location = "",
            wishlistKey = "ref_friend-1~guide-1",
        )
    val failure = IllegalStateException("rejected")
    val rejection = CompletableDeferred<Unit>()
    val wishlist = mockk<WishlistRepository>()
    coEvery { wishlist.isWishlisted(any()) } returns false
    coEvery { wishlist.addToWishlist(any()) } coAnswers
        {
          rejection.await()
          throw failure
        }
    val viewModel =
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )
    advanceUntilIdle()

    viewModel.toggleWishlist(entry.id)
    assertTrue(viewModel.showcase.single().isWishlisted)
    rejection.complete(Unit)
    advanceUntilIdle()

    assertFalse(viewModel.showcase.single().isWishlisted)
    assertSame(failure, viewModel.uiState.value.wishlistError)
  }

  @Test
  fun onlyTheLatestToggleRollsBackToTheValueStoredBeforeIt() = runTest {
    val entry =
        FriendShowcaseEntry(
            id = "guide-1",
            title = "Tower",
            location = "",
            wishlistKey = "ref_friend-1~guide-1",
        )
    val addResult = CompletableDeferred<Exception?>()
    val removeResult = CompletableDeferred<Exception?>()
    val wishlist = mockk<WishlistRepository>()
    coEvery { wishlist.isWishlisted(any()) } returns false
    coEvery { wishlist.addToWishlist(any()) } coAnswers
        {
          addResult.await()?.let { throw it }
          firstArg()
        }
    coEvery { wishlist.removeFromWishlist(any()) } coAnswers
        {
          removeResult.await()?.let { throw it }
        }
    val viewModel =
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), listOf(entry))),
            wishlist,
        )
    advanceUntilIdle()

    viewModel.toggleWishlist(entry.id)
    viewModel.toggleWishlist(entry.id)
    // The add fails, but the newer remove decides what is shown.
    addResult.complete(IllegalStateException("add rejected"))
    advanceUntilIdle()
    assertFalse(viewModel.showcase.single().isWishlisted)
    assertEquals(null, viewModel.uiState.value.wishlistError)

    val removeFailure = IllegalStateException("remove rejected")
    removeResult.complete(removeFailure)
    advanceUntilIdle()

    // Neither write was stored, so the monument is still not on the wishlist.
    assertFalse(viewModel.showcase.single().isWishlisted)
    assertSame(removeFailure, viewModel.uiState.value.wishlistError)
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
        createViewModel(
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
    assertTrue(viewModel.showcase.all { it.isWishlisted })

    val failure = IllegalStateException("failed")
    val laterSuccess = CompletableDeferred<Unit>()
    coEvery { wishlist.removeFromWishlist(entries[0].wishlistKey) } throws failure
    coEvery { wishlist.removeFromWishlist(entries[1].wishlistKey) } coAnswers
        {
          laterSuccess.await()
        }
    viewModel.toggleWishlist("second")
    viewModel.toggleWishlist("first")
    advanceUntilIdle()
    assertEquals(failure, viewModel.uiState.value.wishlistError)
    laterSuccess.complete(Unit)
    advanceUntilIdle()
    assertEquals(failure, viewModel.uiState.value.wishlistError)
    assertEquals(
        listOf(true, false),
        viewModel.showcase.map { it.isWishlisted },
    )
  }

  @Test
  fun entriesWithSameWishlistKeyShareMembershipState() = runTest {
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
    coEvery { wishlist.removeFromWishlist(any()) } returns Unit
    val viewModel =
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"), entries)),
            wishlist,
        )
    advanceUntilIdle()
    viewModel.toggleWishlist("first")
    started.await()
    assertTrue(viewModel.showcase.all { it.isWishlisted })
    // The other entry of the same monument is shown saved, so its tap removes it.
    viewModel.toggleWishlist("second")
    assertTrue(viewModel.showcase.none { it.isWishlisted })
    release.complete(Unit)
    advanceUntilIdle()

    coVerify(exactly = 1) { wishlist.addToWishlist(any()) }
    coVerify(exactly = 1) { wishlist.removeFromWishlist("Q243") }
    assertTrue(viewModel.showcase.none { it.isWishlisted })
  }

  @Test
  fun activityLoadsForTheFriendWithoutWaitingForTheProfile() = runTest {
    val scan = FriendActivity.Scan("Louvre", 10L)
    val requested = mutableListOf<String>()
    val viewModel =
        createViewModel(
            pendingProfileRepository(),
            activity = {
              requested += it
              listOf(scan)
            },
        )
    assertEquals(ProfileSectionState.Loading, viewModel.uiState.value.activity)

    advanceUntilIdle()

    assertEquals(listOf("friend-1"), requested)
    assertTrue(viewModel.uiState.value.isLoading)
    assertEquals(ProfileSectionState.Loaded(listOf(scan)), viewModel.uiState.value.activity)
  }

  @Test
  fun activityLoadedBeforeTheProfileIsKept() = runTest {
    val scan = FriendActivity.Scan("Louvre", 10L)
    val profile = CompletableDeferred<PublicProfile?>()
    val viewModel = createViewModel(pendingProfileRepository(profile), activity = { listOf(scan) })
    advanceUntilIdle()

    profile.complete(PublicProfile("friend-1", "Alice"))
    advanceUntilIdle()

    assertEquals("Alice", viewModel.uiState.value.profile?.username)
    assertEquals(ProfileSectionState.Loaded(listOf(scan)), viewModel.uiState.value.activity)
  }

  @Test
  fun activityFailureKeepsTheProfileAndCanBeRetried() = runTest {
    val data = FriendProfileData(PublicProfile("friend-1", "Alice"))
    var failure: Exception? = IllegalStateException("offline")
    val viewModel =
        createViewModel(
            FakeRepository(data),
            activity = {
              failure?.let { throw it }
              emptyList()
            },
        )
    advanceUntilIdle()

    assertEquals(ProfileSectionState.Error, viewModel.uiState.value.activity)
    assertEquals(data.profile, viewModel.uiState.value.profile)
    assertEquals(null, viewModel.uiState.value.error)

    failure = null
    viewModel.loadActivity()
    assertEquals(ProfileSectionState.Loading, viewModel.uiState.value.activity)
    assertEquals(data.profile, viewModel.uiState.value.profile)
    advanceUntilIdle()

    assertEquals(
        ProfileSectionState.Loaded(emptyList<FriendActivity>()),
        viewModel.uiState.value.activity,
    )
  }

  @Test
  fun newerActivityLoadReplacesTheOneStillRunning() = runTest {
    val latest = FriendActivity.Scan("Louvre", 10L)
    val first = CompletableDeferred<List<FriendActivity>>()
    var calls = 0
    val viewModel =
        createViewModel(
            FakeRepository(FriendProfileData(PublicProfile("friend-1", "Alice"))),
            activity = { if (calls++ == 0) first.await() else listOf(latest) },
        )
    advanceUntilIdle()

    viewModel.loadActivity()
    advanceUntilIdle()
    first.complete(emptyList())
    advanceUntilIdle()

    assertEquals(2, calls)
    assertEquals(ProfileSectionState.Loaded(listOf(latest)), viewModel.uiState.value.activity)
  }

  @Test
  fun eachPartIsShownWithoutWaitingForTheSlowerOnes() = runTest {
    val profile = PublicProfile("friend-1", "Alice")
    val entry = FriendShowcaseEntry("guide-1", "Tower", "")
    val showcase = CompletableDeferred<List<FriendShowcaseEntry>>()
    val count = CompletableDeferred<Int>()
    val repository = emptyRepository()
    coEvery { repository.getProfile("friend-1") } returns profile
    coEvery { repository.getShowcase("friend-1") } coAnswers { showcase.await() }
    coEvery { repository.getAcceptedFriendCount("friend-1") } coAnswers { count.await() }
    val viewModel = createViewModel(repository)

    advanceUntilIdle()
    assertEquals(profile, viewModel.uiState.value.profile)
    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(ProfileSectionState.Loading, viewModel.uiState.value.showcase)
    assertEquals(null, viewModel.uiState.value.friendCount)

    showcase.complete(listOf(entry))
    advanceUntilIdle()
    assertEquals(listOf(entry), viewModel.showcase)
    assertEquals(null, viewModel.uiState.value.friendCount)

    count.complete(5)
    advanceUntilIdle()
    assertEquals(5, viewModel.uiState.value.friendCount)
  }

  @Test
  fun friendCountFailureLeavesOnlyTheCountUnknown() = runTest {
    val profile = PublicProfile("friend-1", "Alice")
    val repository = emptyRepository()
    coEvery { repository.getProfile("friend-1") } returns profile
    coEvery { repository.getShowcase("friend-1") } returns emptyList()
    coEvery { repository.getAcceptedFriendCount("friend-1") } throws IllegalStateException("down")
    val viewModel = createViewModel(repository)

    advanceUntilIdle()

    assertEquals(null, viewModel.uiState.value.friendCount)
    assertEquals(profile, viewModel.uiState.value.profile)
    assertEquals(null, viewModel.uiState.value.error)
    assertTrue(viewModel.showcase.isEmpty())
  }

  @Test
  fun showcaseFailureKeepsTheProfileAndCanBeRetried() = runTest {
    val profile = PublicProfile("friend-1", "Alice")
    val entry = FriendShowcaseEntry("guide-1", "Tower", "")
    val repository = emptyRepository()
    coEvery { repository.getProfile("friend-1") } returns profile
    coEvery { repository.getAcceptedFriendCount("friend-1") } returns 2
    coEvery { repository.getShowcase("friend-1") } throws
        IllegalStateException("offline") andThen
        listOf(entry)
    val viewModel = createViewModel(repository)
    advanceUntilIdle()
    assertEquals(ProfileSectionState.Error, viewModel.uiState.value.showcase)
    assertEquals(profile, viewModel.uiState.value.profile)
    assertEquals(null, viewModel.uiState.value.error)

    viewModel.loadShowcase()
    assertEquals(ProfileSectionState.Loading, viewModel.uiState.value.showcase)
    advanceUntilIdle()

    assertEquals(listOf(entry), viewModel.showcase)
    coVerify(exactly = 1) { repository.getProfile("friend-1") }
  }

  @Test
  fun cachedProfileIsShownAtOnceThenRefreshed() = runTest {
    val old = FriendShowcaseEntry("old", "Old", "", wishlistKey = "old")
    val new = FriendShowcaseEntry("new", "New", "", wishlistKey = "new")
    val refresh = CompletableDeferred<Unit>()
    val repository = cachedRepository(listOf(old))
    coEvery { repository.getProfile("friend-1") } coAnswers
        {
          refresh.await()
          PublicProfile("friend-1", "Alicia")
        }
    coEvery { repository.getAcceptedFriendCount("friend-1") } coAnswers
        {
          refresh.await()
          8
        }
    coEvery { repository.getShowcase("friend-1") } coAnswers
        {
          refresh.await()
          listOf(new)
        }
    val wishlist = mockk<WishlistRepository>()
    coEvery { wishlist.isWishlisted(any()) } returns true
    val viewModel = createViewModel(repository, wishlist)

    assertEquals("Alice", viewModel.uiState.value.profile?.username)
    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(7, viewModel.uiState.value.friendCount)
    advanceUntilIdle()
    assertEquals(listOf(old.copy(isWishlisted = true)), viewModel.showcase)

    refresh.complete(Unit)
    advanceUntilIdle()
    assertEquals("Alicia", viewModel.uiState.value.profile?.username)
    assertEquals(8, viewModel.uiState.value.friendCount)
    assertEquals(listOf(new.copy(isWishlisted = true)), viewModel.showcase)
  }

  @Test
  fun failedRefreshKeepsWhatWasCached() = runTest {
    val entry = FriendShowcaseEntry("old", "Old", "")
    val repository = cachedRepository(listOf(entry))
    val failure = IllegalStateException("offline")
    coEvery { repository.getProfile("friend-1") } throws failure
    coEvery { repository.getAcceptedFriendCount("friend-1") } throws failure
    coEvery { repository.getShowcase("friend-1") } throws failure
    val viewModel = createViewModel(repository)

    advanceUntilIdle()

    assertEquals("Alice", viewModel.uiState.value.profile?.username)
    assertEquals(null, viewModel.uiState.value.error)
    assertEquals(7, viewModel.uiState.value.friendCount)
    assertEquals(listOf(entry), viewModel.showcase)
  }

  @Test
  fun refreshClearsTheCachedShowcaseTheUserMayNoLongerSee() = runTest {
    val repository = cachedRepository(listOf(FriendShowcaseEntry("old", "Old", "")))
    coEvery { repository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    coEvery { repository.getShowcase("friend-1") } returns emptyList()
    val viewModel = createViewModel(repository)

    advanceUntilIdle()

    assertTrue(viewModel.showcase.isEmpty())
  }

  @Test
  fun profileThatIsGoneReplacesTheCachedOne() = runTest {
    val repository = cachedRepository(emptyList())
    coEvery { repository.getProfile("friend-1") } returns null
    val viewModel = createViewModel(repository)

    advanceUntilIdle()

    assertEquals(null, viewModel.uiState.value.profile)
    assertTrue(viewModel.uiState.value.error is IllegalStateException)
  }

  @Test
  fun wishlistTapDuringTheRefreshIsNotUndoneByAnOlderRead() = runTest {
    val entry = FriendShowcaseEntry("guide-1", "Tower", "", wishlistKey = "Q243")
    val repository = cachedRepository(listOf(entry))
    coEvery { repository.getProfile("friend-1") } returns PublicProfile("friend-1", "Alice")
    val refresh = CompletableDeferred<Unit>()
    coEvery { repository.getShowcase("friend-1") } coAnswers
        {
          refresh.await()
          listOf(entry)
        }
    val secondRead = CompletableDeferred<Boolean>()
    var reads = 0
    val wishlist = mockk<WishlistRepository>()
    coEvery { wishlist.isWishlisted("Q243") } coAnswers
        {
          if (reads++ == 0) false else secondRead.await()
        }
    coEvery { wishlist.addToWishlist(any()) } coAnswers { firstArg() }
    val viewModel = createViewModel(repository, wishlist)
    advanceUntilIdle()
    refresh.complete(Unit)
    advanceUntilIdle()
    assertEquals(2, reads)

    viewModel.toggleWishlist("guide-1")
    secondRead.complete(false)
    advanceUntilIdle()

    assertTrue(viewModel.showcase.single().isWishlisted)
  }

  private fun cachedRepository(showcase: List<FriendShowcaseEntry>) =
      emptyRepository().apply {
        every { getCachedProfile("friend-1") } returns
            CachedFriendProfile(PublicProfile("friend-1", "Alice"), showcase, 7)
      }

  private fun pendingProfileRepository(
      profile: CompletableDeferred<PublicProfile?> = CompletableDeferred()
  ): FriendProfileRepository =
      emptyRepository().apply { coEvery { getProfile("friend-1") } coAnswers { profile.await() } }

  /** A repository without cached data, showcase or friends, whose profile must be stubbed. */
  private fun emptyRepository(): FriendProfileRepository = mockk {
    every { getCachedProfile("friend-1") } returns CachedFriendProfile()
    coEvery { getShowcase("friend-1") } returns emptyList()
    coEvery { getAcceptedFriendCount("friend-1") } returns 0
  }

  private fun createViewModel(
      repository: FriendProfileRepository,
      wishlist: WishlistRepository? = null,
      activity: FriendActivityRepository = FriendActivityRepository { emptyList() },
  ) = FriendProfileViewModel("friend-1", repository, activity, wishlist)

  private val FriendProfileViewModel.showcase: List<FriendShowcaseEntry>
    get() = (uiState.value.showcase as ProfileSectionState.Loaded<List<FriendShowcaseEntry>>).value

  private data class FriendProfileData(
      val profile: PublicProfile,
      val showcase: List<FriendShowcaseEntry> = emptyList(),
      val acceptedFriendCount: Int = 0,
  )

  private class FakeRepository(
      private val data: FriendProfileData? = null,
      private val failure: Exception? = null,
  ) : FriendProfileRepository {
    override suspend fun getProfile(friendUid: String): PublicProfile? {
      failure?.let { throw it }
      return data?.profile
    }

    override suspend fun getShowcase(friendUid: String) = data?.showcase.orEmpty()

    override suspend fun getAcceptedFriendCount(friendUid: String) = data?.acceptedFriendCount ?: 0

    override suspend fun getShowcasedGuide(friendUid: String, guideId: String): Guide? = null
  }
}
