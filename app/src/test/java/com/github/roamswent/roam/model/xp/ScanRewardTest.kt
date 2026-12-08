// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.xp

import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.leaderboard.LeaderboardEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanRewardTest {

  @Test
  fun gainWithinALevelKeepsTheLevel() {
    val reward = ScanReward(xpBefore = 330, xpGained = 120)

    assertEquals(450L, reward.xpAfter)
    assertEquals(3, reward.levelBefore)
    assertEquals(3, reward.levelAfter)
    assertFalse(reward.leveledUp)
    assertEquals(0.1f, reward.progressBefore, 0.001f)
    assertEquals(0.5f, reward.progressAfter, 0.001f)
    assertEquals(600L, reward.nextLevelXp)
    assertEquals(150L, reward.xpToNextLevel)
  }

  @Test
  fun reachingAThresholdExactlyLevelsUp() {
    val reward = ScanReward(xpBefore = 80, xpGained = 20)

    assertEquals(1, reward.levelBefore)
    assertEquals(2, reward.levelAfter)
    assertTrue(reward.leveledUp)
    assertEquals(0f, reward.progressAfter, 0.001f)
  }

  @Test
  fun crossingAThresholdLevelsUp() {
    val reward = ScanReward(xpBefore = 280, xpGained = 40)

    assertTrue(reward.leveledUp)
    assertEquals(3, reward.levelAfter)
    assertEquals(280L, reward.xpToNextLevel)
  }

  @Test
  fun onlyAGainOrABadgeIsWorthCelebrating() {
    val badge = AchievementCatalog.all.first()

    assertFalse(ScanReward(xpBefore = 10, xpGained = 0).isWorthCelebrating)
    assertTrue(ScanReward(xpBefore = 10, xpGained = 20).isWorthCelebrating)
    assertTrue(
        ScanReward(xpBefore = 10, xpGained = 0, newAchievements = listOf(badge)).isWorthCelebrating
    )
  }

  @Test(expected = IllegalArgumentException::class)
  fun negativeGainIsRejected() {
    ScanReward(xpBefore = 10, xpGained = -1)
  }

  @Test
  fun leaderboardMoveCountsPlacesGained() {
    val move =
        LeaderboardMove(
            userUid = "me",
            before = listOf(entry("a", 1), entry("b", 2), entry("me", 3)),
            after = listOf(entry("me", 1), entry("a", 2), entry("b", 3)),
        )

    assertEquals(3, move.rankBefore)
    assertEquals(1, move.rankAfter)
    assertEquals(2, move.placesGained)
  }

  @Test
  fun leaderboardMoveDownCountsNoPlaces() {
    val move =
        LeaderboardMove(
            userUid = "me",
            before = listOf(entry("me", 1), entry("a", 2)),
            after = listOf(entry("a", 1), entry("me", 2)),
        )

    assertEquals(0, move.placesGained)
  }

  @Test
  fun windowCentersOnTheUserAndStaysInBounds() {
    val after = listOf("a", "b", "me", "c", "d").mapIndexed { i, uid -> entry(uid, i + 1) }
    val move = LeaderboardMove("me", before = after, after = after)

    assertEquals(listOf("b", "me", "c"), move.window().map { it.uid })

    val first = LeaderboardMove("a", before = after, after = after)
    assertEquals(listOf("a", "b", "me"), first.window().map { it.uid })

    val last = LeaderboardMove("d", before = after, after = after)
    assertEquals(listOf("me", "c", "d"), last.window().map { it.uid })
  }

  @Test
  fun windowOfAShortListIsTheWholeList() {
    val after = listOf(entry("me", 1), entry("a", 2))

    assertEquals(after, LeaderboardMove("me", after, after).window())
  }

  @Test(expected = IllegalArgumentException::class)
  fun leaderboardMoveRequiresTheUser() {
    LeaderboardMove("me", before = listOf(entry("a", 1)), after = listOf(entry("a", 1)))
  }

  private fun entry(uid: String, rank: Int) = LeaderboardEntry(uid, uid, 1, rank)
}
