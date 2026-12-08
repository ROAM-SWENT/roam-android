// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.xp

import com.github.roamswent.roam.model.leaderboard.VerifiedMonumentResult

/**
 * XP the Cloud Functions award, mirrored from `XP_REWARDS` in `functions/src/xp.ts`. The app never
 * awards XP itself; it uses these values to predict the gain of a scan and celebrate it at once,
 * before the functions have run.
 */
object XpRewards {
  /** XP for a monument verified in person for the first time. */
  const val MONUMENT_DISCOVERED = 20L

  /** XP for each newly unlocked achievement. */
  const val ACHIEVEMENT_UNLOCKED = 100L

  /**
   * XP a scan earns: [MONUMENT_DISCOVERED] when [verified] counted a new monument, plus
   * [ACHIEVEMENT_UNLOCKED] for each of the [newAchievements] it unlocked. A `null` [verified] means
   * the visit was not verified, so it earns nothing for the monument.
   */
  fun predictedGain(verified: VerifiedMonumentResult?, newAchievements: Int): Long {
    require(newAchievements >= 0) { "newAchievements must not be negative" }
    val monument = if (verified is VerifiedMonumentResult.Counted) MONUMENT_DISCOVERED else 0L
    return monument + newAchievements * ACHIEVEMENT_UNLOCKED
  }
}
