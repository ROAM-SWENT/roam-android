// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.wishlist

import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FriendWishlistedMonumentsSourceTest {
  private val friends = mockk<FriendRepository>()
  private val wishlists = mockk<FriendWishlistRepository>()
  private val profiles = mockk<PublicProfileRepository>()
  private val source = FriendWishlistedMonumentsSource(friends, wishlists, profiles)

  private fun friend(vararg uids: String) {
    coEvery { friends.getFriends() } returns uids.map { Friendship("id-$it", it) }
  }

  private fun wishes(uid: String, vararg names: String) {
    wishes(uid, MutableStateFlow(names.toList()))
  }

  private fun wishes(uid: String, flow: Flow<List<String>>) {
    every { wishlists.observeWishlistedMonuments(uid) } returns
        flow.map { names -> names.map(::FriendWishlistEntry) }
  }

  private fun profile(uid: String) {
    coEvery { profiles.getProfile(uid) } returns PublicProfile(uid, "user_$uid")
  }

  @Test
  fun noFriendsEmitsEmptyList() = runTest {
    friend()
    assertEquals(listOf(emptyList<FriendWishlistedMonument>()), source.observe().toList())
  }

  @Test
  fun matchesDifferentReferencesByNormalizedName() = runTest {
    friend("b", "a")
    wishes("a", "  Eiffel   Tower ", "eiffel tower")
    wishes("b", "EIFFEL\tTOWER", "Louvre")
    profile("a")
    profile("b")

    val result = source.observe().first()

    assertEquals(listOf("eiffel tower", "louvre"), result.map { it.key })
    val eiffel = result.first()
    assertEquals("Eiffel Tower", eiffel.displayName)
    assertEquals(2, eiffel.friendCount)
    assertEquals(listOf("a", "b"), eiffel.friends.map { it.uid })
    assertEquals("user_a", eiffel.friends[0].profile?.username)
    assertEquals(1, result[1].friendCount)
  }

  @Test
  fun blankNamesAreIgnored() = runTest {
    friend("a")
    wishes("a", "   ", "")
    assertTrue(source.observe().first().isEmpty())
  }

  @Test
  fun friendWithoutProfileIsKeptWithNullProfile() = runTest {
    friend("a", "b")
    wishes("a", "Louvre")
    wishes("b", "Louvre")
    profile("a")
    coEvery { profiles.getProfile("b") } returns null

    val result = source.observe().first().single()

    assertEquals(listOf("a", "b"), result.friends.map { it.uid })
    assertEquals(null, result.friends[1].profile)
  }

  @Test
  fun profilesAreLoadedOncePerFriendAndOnlyForWishers() = runTest {
    friend("a", "b")
    wishes("a", "Louvre")
    wishes("b")
    profile("a")

    source.observe().first()

    coVerify(exactly = 1) { profiles.getProfile("a") }
    coVerify(exactly = 0) { profiles.getProfile("b") }
  }

  @Test
  fun liveUpdatesAreEmitted() =
      runTest(UnconfinedTestDispatcher()) {
        friend("a")
        val live = MutableStateFlow(listOf("Louvre"))
        wishes("a", live)
        profile("a")
        val emissions = mutableListOf<List<String>>()
        val job = launch { source.observe().collect { emissions += it.map { m -> m.displayName } } }

        live.value = listOf("Louvre", "Big  Ben")
        live.value = emptyList()
        job.cancel()

        assertEquals(listOf(listOf("Louvre"), listOf("Louvre", "Big Ben"), emptyList()), emissions)
      }

  @Test
  fun friendLoadErrorIsPropagated() = runTest {
    coEvery { friends.getFriends() } throws IllegalStateException("friends")
    assertPropagated("friends") { source.observe().toList() }
  }

  @Test
  fun failingFriendDoesNotHideWorkingFriend() = runTest {
    friend("a", "b")
    wishes("a", flow { throw IllegalStateException("wishlist") })
    wishes("b", "Louvre")
    profile("b")

    val result = source.observe().first().single()

    assertEquals(listOf("b"), result.friends.map { it.uid })
  }

  @Test
  fun wishlistObservationSetupErrorIsPropagated() = runTest {
    friend("a")
    every { wishlists.observeWishlistedMonuments("a") } throws
        WishlistRepositoryException.UnauthenticatedUser()
    try {
      source.observe().toList()
      fail("expected exception")
    } catch (_: WishlistRepositoryException.UnauthenticatedUser) {}
  }

  @Test
  fun failingProfileKeepsFriendWithNullProfile() = runTest {
    friend("a", "b")
    wishes("a", "Louvre")
    wishes("b", "Louvre")
    coEvery { profiles.getProfile("a") } throws IllegalStateException("profile")
    profile("b")

    val result = source.observe().first().single()

    assertEquals(listOf("a", "b"), result.friends.map { it.uid })
    assertEquals(null, result.friends[0].profile)
    assertEquals("user_b", result.friends[1].profile?.username)
  }

  @Test
  fun failedProfileLoadIsNotCached() = runTest {
    friend("a")
    wishes("a", "Louvre")
    coEvery { profiles.getProfile("a") } throws
        IllegalStateException("profile") andThen
        PublicProfile("a", "user_a")

    assertEquals(null, source.observe().first().single().friends.single().profile)
    assertEquals("user_a", source.observe().first().single().friends.single().profile?.username)
  }

  @Test
  fun profilesAreCachedAcrossObservations() = runTest {
    friend("a")
    wishes("a", "Louvre")
    profile("a")

    source.observe().first()
    source.observe().first()

    coVerify(exactly = 1) { profiles.getProfile("a") }
  }

  @Test
  fun cancellationWhileLoadingAProfileIsNotSwallowed() = runTest {
    friend("a")
    wishes("a", "Louvre")
    coEvery { profiles.getProfile("a") } throws CancellationException("stop")
    try {
      source.observe().first()
      fail("expected cancellation")
    } catch (_: CancellationException) {}
  }

  private suspend fun assertPropagated(message: String, block: suspend () -> Unit) {
    try {
      block()
      fail("expected exception")
    } catch (e: IllegalStateException) {
      assertEquals(message, e.message)
    }
  }

  private fun wishEntries(uid: String, vararg entries: FriendWishlistEntry) {
    every { wishlists.observeWishlistedMonuments(uid) } returns MutableStateFlow(entries.toList())
  }

  @Test
  fun matchesFriendsByQidWhateverTheName() = runTest {
    friend("a", "b")
    wishEntries("a", FriendWishlistEntry("Eiffel Tower", "Q243"))
    wishEntries("b", FriendWishlistEntry("Tour Eiffel", "Q243"))
    profile("a")
    profile("b")

    val result = source.observe().first().single()

    assertEquals("Q243", result.key)
    assertEquals("Q243", result.wikidataId)
    assertEquals(listOf("a", "b"), result.friends.map { it.uid })
  }

  @Test
  fun sameNameWithDifferentQidsStaysSeparate() = runTest {
    friend("a", "b")
    wishEntries("a", FriendWishlistEntry("Saint Mary", "Q1"))
    wishEntries("b", FriendWishlistEntry("Saint Mary", "Q2"))
    profile("a")
    profile("b")

    assertEquals(listOf("Q1", "Q2"), source.observe().first().map { it.key })
  }

  @Test
  fun legacyEntryJoinsTheQidGroupOfTheSameName() = runTest {
    friend("a", "b")
    wishEntries("a", FriendWishlistEntry("Eiffel Tower", "Q243"))
    wishEntries("b", FriendWishlistEntry("  eiffel   TOWER "))
    profile("a")
    profile("b")

    val result = source.observe().first().single()

    assertEquals("Q243", result.key)
    assertEquals(listOf("a", "b"), result.friends.map { it.uid })
  }

  @Test
  fun legacyEntriesWithoutQidStayMatchedByName() = runTest {
    friend("a")
    wishEntries("a", FriendWishlistEntry("Louvre"))
    profile("a")

    val result = source.observe().first().single()

    assertEquals("louvre", result.key)
    assertEquals(null, result.wikidataId)
  }

  @Test
  fun blankNamedQidEntryIsIgnoredAndRepeatedQidStillMatchesLegacyName() = runTest {
    friend("a", "b", "c")
    wishEntries("a", FriendWishlistEntry("  ", "Q9"), FriendWishlistEntry("Eiffel Tower", "Q243"))
    wishEntries("b", FriendWishlistEntry("eiffel tower", "Q243"))
    wishEntries("c", FriendWishlistEntry("Eiffel  Tower"))
    profile("a")
    profile("b")
    profile("c")

    val result = source.observe().first().single()

    assertEquals("Q243", result.key)
    assertEquals(listOf("a", "b", "c"), result.friends.map { it.uid })
  }
}
