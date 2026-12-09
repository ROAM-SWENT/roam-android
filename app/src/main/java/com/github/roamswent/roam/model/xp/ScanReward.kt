// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.xp

import com.github.roamswent.roam.model.achievement.AchievementDefinition
import com.github.roamswent.roam.model.leaderboard.LeaderboardEntry

/**
 * What a scan earned, celebrated before the guide is shown.
 *
 * @property xpBefore Total XP before the scan.
 * @property xpGained XP the scan earned, see [XpRewards.predictedGain]; never negative.
 * @property newAchievements Achievements the scan unlocked.
 * @property leaderboard How the user moved among friends, or `null` when they have no friends or
 *   did not move up.
 */
data class ScanReward(
    val xpBefore: Long,
    val xpGained: Long,
    val newAchievements: List<AchievementDefinition> = emptyList(),
    val leaderboard: LeaderboardMove? = null,
) {
  init {
    require(xpBefore >= 0L) { "xpBefore must not be negative" }
    require(xpGained >= 0L) { "xpGained must not be negative" }
  }

  /** Total XP after the scan. */
  val xpAfter: Long
    get() = xpBefore + xpGained

  val levelBefore: Int
    get() = LevelCalculator.getLevel(xpBefore)

  val levelAfter: Int
    get() = LevelCalculator.getLevel(xpAfter)

  /** Whether the scan reached a new level. */
  val leveledUp: Boolean
    get() = levelAfter > levelBefore

  /** Progress within [levelBefore] before the scan, from 0 to 1. */
  val progressBefore: Float
    get() = LevelCalculator.getProgress(xpBefore)

  /** Progress within [levelAfter] after the scan, from 0 to 1. */
  val progressAfter: Float
    get() = LevelCalculator.getProgress(xpAfter)

  /** Total XP needed to reach the level after [levelAfter]. */
  val nextLevelXp: Long
    get() = xpAfter + LevelCalculator.getXpForNextLevel(xpAfter)

  /** XP still missing to reach the level after [levelAfter]. */
  val xpToNextLevel: Long
    get() = LevelCalculator.getXpForNextLevel(xpAfter)

  /** Part of [xpGained] earned by the monument itself rather than by [newAchievements]. */
  val discoveryXp: Long
    get() = (xpGained - newAchievements.size * XpRewards.ACHIEVEMENT_UNLOCKED).coerceAtLeast(0L)

  /** Whether there is anything to celebrate. */
  val isWorthCelebrating: Boolean
    get() = xpGained > 0L || newAchievements.isNotEmpty()
}

/**
 * The friends leaderboard before and after a scan, for the user with [userUid].
 *
 * @property before Ranked entries before the scan, including the user.
 * @property after Ranked entries after the scan, including the user.
 */
data class LeaderboardMove(
    val userUid: String,
    val before: List<LeaderboardEntry>,
    val after: List<LeaderboardEntry>,
) {
  init {
    require(before.any { it.uid == userUid }) { "before must contain the user" }
    require(after.any { it.uid == userUid }) { "after must contain the user" }
  }

  val rankBefore: Int
    get() = before.first { it.uid == userUid }.rank

  val rankAfter: Int
    get() = after.first { it.uid == userUid }.rank

  /** Places gained, 0 when the user did not move up. */
  val placesGained: Int
    get() = (rankBefore - rankAfter).coerceAtLeast(0)

  /**
   * Up to [size] entries of [after] around the user: the friend just above, the user, and the
   * friend just below, shifted to stay within the list.
   */
  fun window(size: Int = DEFAULT_WINDOW): List<LeaderboardEntry> {
    require(size > 0) { "size must be positive" }
    val index = after.indexOfFirst { it.uid == userUid }
    val start = (index - size / 2).coerceIn(0, (after.size - size).coerceAtLeast(0))
    return after.subList(start, (start + size).coerceAtMost(after.size))
  }

  companion object {
    const val DEFAULT_WINDOW = 3
  }
}
