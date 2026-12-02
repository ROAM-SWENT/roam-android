// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.profile

import com.github.roamswent.roam.model.achievement.AchievementProgress

/**
 * Achievements partitioned into unlocked and in-progress lists for display in the expanded overlay.
 *
 * @property obtained Unlocked achievements sorted newest-first, with ties broken by achievement ID.
 * @property inProgress Locked achievements sorted by completion ratio descending, then fewest
 *   remaining items, then achievement ID.
 */
data class PartitionedAchievements(
    val obtained: List<AchievementProgress>,
    val inProgress: List<AchievementProgress>,
)

/**
 * Partitions [achievements] into obtained and in-progress groups and sorts each group for display.
 *
 * Obtained achievements are ordered by [AchievementProgress.unlockedAtMillis] descending (with
 * missing timestamps treated as `0L`) and then by [AchievementProgress.definition] ID ascending.
 * In-progress achievements are ordered by completion ratio (`clampedCount / targetCount`)
 * descending, then by remaining count (`targetCount - clampedCount`) ascending, and finally by
 * [AchievementProgress.definition] ID ascending.
 *
 * @param achievements Full list of [AchievementProgress] entries to partition and sort.
 * @return A [PartitionedAchievements] containing sorted obtained and in-progress lists.
 */
fun partitionAndSortAchievements(achievements: List<AchievementProgress>): PartitionedAchievements {
  val obtained =
      achievements
          .filter { it.isUnlocked }
          .sortedWith(
              compareByDescending<AchievementProgress> { it.unlockedAtMillis ?: 0L }
                  .thenBy { it.definition.id }
          )
  val inProgress =
      achievements
          .filterNot { it.isUnlocked }
          .sortedWith(
              compareByDescending<AchievementProgress> {
                    it.clampedCount.toFloat() / it.targetCount.toFloat()
                  }
                  .thenBy { it.targetCount - it.clampedCount }
                  .thenBy { it.definition.id }
          )
  return PartitionedAchievements(obtained = obtained, inProgress = inProgress)
}
