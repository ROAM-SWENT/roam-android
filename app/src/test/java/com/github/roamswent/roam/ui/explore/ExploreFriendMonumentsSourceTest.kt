// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.explore

import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreFriendMonumentsSourceTest {
  private val friends = mockk<FriendRepository>()
  private val sharing = mockk<MonumentSharingRepository>()
  private val profiles = mockk<PublicProfileRepository>()
  private val source = ExploreFriendMonumentsSource(friends, sharing, profiles)

  private fun setFriends(vararg uids: String) {
    coEvery { friends.getFriends() } returns uids.map { Friendship("friendship-$it", it) }
  }

  @Test
  fun withoutFriendsTheFriendsAreLoadedAndEmpty() = runTest {
    setFriends()

    assertEquals(
        listOf(ExploreFriendsState(status = ExploreFriendsStatus.LOADED)),
        source.observe().toList(),
    )
  }

  @Test
  fun pinsLocatedSharesWithTheOwnerProfileAndKeepsOthersWhenOneFriendFails() = runTest {
    val located = sharedExploreGuide("located", Coordinates(45.0, 6.0), discoveryDate = 7L)
    val alice = PublicProfile("alice", "Alice")
    setFriends("alice", "bob", "carol")
    every { sharing.observeSharedGuidesFrom("alice") } returns flowOf(listOf(located))
    every { sharing.observeSharedGuidesFrom("bob") } returns
        flowOf(listOf(sharedExploreGuide("unlocated", null)))
    every { sharing.observeSharedGuidesFrom("carol") } returns
        flow { throw IllegalStateException("denied") }
    coEvery { profiles.getProfile("alice") } returns alice

    val state = source.observe().toList().last()

    assertEquals(ExploreFriendsStatus.FAILED, state.status)
    assertEquals(
        listOf(
            ExploreFriendMonuments(
                "alice",
                alice,
                listOf(located).toExploreMonuments(),
                mapOf("located" to 7L),
            )
        ),
        state.friends,
    )
  }

  @Test
  fun aFailureToLoadTheFriendListReachesTheCollector() = runTest {
    coEvery { friends.getFriends() } throws IllegalStateException("offline")

    val error = runCatching { source.observe().first() }.exceptionOrNull()

    assertTrue(error is IllegalStateException)
  }
}
