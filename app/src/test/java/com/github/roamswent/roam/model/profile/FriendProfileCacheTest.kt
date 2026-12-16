// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.profile

import org.junit.Assert.assertEquals
import org.junit.Test

class FriendProfileCacheTest {
  @Test
  fun updatesKeepTheOtherPartsOfTheProfile() {
    val cache = FriendProfileCache()

    cache.update("viewer", "friend") { it.copy(acceptedFriendCount = 3) }
    cache.update("viewer", "friend") { it.copy(showcase = emptyList()) }

    assertEquals(
        CachedFriendProfile(showcase = emptyList(), acceptedFriendCount = 3),
        cache.get("viewer", "friend"),
    )
  }

  @Test
  fun dropsTheProfileUnusedForTheLongest() {
    val cache = FriendProfileCache(maxProfiles = 2)
    cache.update("viewer", "first") { it.copy(acceptedFriendCount = 1) }
    cache.update("viewer", "second") { it.copy(acceptedFriendCount = 2) }
    cache.get("viewer", "first")

    cache.update("viewer", "third") { it.copy(acceptedFriendCount = 3) }

    assertEquals(1, cache.get("viewer", "first").acceptedFriendCount)
    assertEquals(CachedFriendProfile(), cache.get("viewer", "second"))
    assertEquals(3, cache.get("viewer", "third").acceptedFriendCount)
  }
}
