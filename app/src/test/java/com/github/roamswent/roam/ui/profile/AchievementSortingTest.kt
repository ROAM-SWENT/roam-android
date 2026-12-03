// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.profile

import com.github.roamswent.roam.model.achievement.AchievementCondition
import com.github.roamswent.roam.model.achievement.AchievementDefinition
import com.github.roamswent.roam.model.achievement.AchievementMetric
import com.github.roamswent.roam.model.achievement.AchievementProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementSortingTest {

  private fun progress(
      id: String,
      target: Int,
      current: Int = 0,
      unlockedAtMillis: Long? = null,
  ): AchievementProgress =
      AchievementProgress(
          definition =
              AchievementDefinition(
                  id = id,
                  titleRes = 0,
                  descriptionRes = 0,
                  condition = AchievementCondition(AchievementMetric.UNIQUE_MONUMENTS, target),
              ),
          currentCount = current,
          unlockedAtMillis = unlockedAtMillis,
      )

  @Test
  fun partitionAndSortAchievements_partitionsUnlockedAndLockedAccurately() {
    val unlockedA = progress(id = "a", target = 1, current = 1, unlockedAtMillis = 1_000L)
    val lockedB = progress(id = "b", target = 5, current = 2, unlockedAtMillis = null)
    val unlockedC = progress(id = "c", target = 3, current = 3, unlockedAtMillis = 2_000L)
    val lockedD = progress(id = "d", target = 10, current = 0, unlockedAtMillis = null)

    val result = partitionAndSortAchievements(listOf(unlockedA, lockedB, unlockedC, lockedD))

    assertEquals(listOf("c", "a"), result.obtained.map { it.definition.id })
    assertEquals(listOf("b", "d"), result.inProgress.map { it.definition.id })
  }

  @Test
  fun partitionAndSortAchievements_sortsObtainedNewestFirstThenByIdAscending() {
    val oldest = progress(id = "a_oldest", target = 1, current = 1, unlockedAtMillis = 1_000L)
    val tieSecond = progress(id = "c_tie", target = 1, current = 1, unlockedAtMillis = 2_000L)
    val tieFirst = progress(id = "b_tie", target = 1, current = 1, unlockedAtMillis = 2_000L)
    val newest = progress(id = "z_newest", target = 1, current = 1, unlockedAtMillis = 3_000L)

    val result = partitionAndSortAchievements(listOf(oldest, tieSecond, tieFirst, newest))

    assertEquals(
        listOf("z_newest", "b_tie", "c_tie", "a_oldest"),
        result.obtained.map { it.definition.id },
    )
    assertTrue(result.inProgress.isEmpty())
  }

  @Test
  fun partitionAndSortAchievements_sortsInProgressByRatioDescThenRemainingAscThenIdAsc() {
    val oneOfTen = progress(id = "ratio_010", target = 10, current = 1)
    val fiveOfTen = progress(id = "ratio_050_rem_5", target = 10, current = 5)
    val twoOfFourB = progress(id = "ratio_050_rem_2_b", target = 4, current = 2)
    val twoOfFourA = progress(id = "ratio_050_rem_2_a", target = 4, current = 2)
    val threeOfFive = progress(id = "ratio_060", target = 5, current = 3)
    val fourOfFive = progress(id = "ratio_080", target = 5, current = 4)

    val result =
        partitionAndSortAchievements(
            listOf(oneOfTen, fiveOfTen, twoOfFourB, twoOfFourA, threeOfFive, fourOfFive)
        )

    assertTrue(result.obtained.isEmpty())
    assertEquals(
        listOf(
            "ratio_080",
            "ratio_060",
            "ratio_050_rem_2_a",
            "ratio_050_rem_2_b",
            "ratio_050_rem_5",
            "ratio_010",
        ),
        result.inProgress.map { it.definition.id },
    )
  }

  @Test
  fun partitionAndSortAchievements_handlesEmptyAllUnlockedAndAllLockedLists() {
    val empty = partitionAndSortAchievements(emptyList())
    assertTrue(empty.obtained.isEmpty())
    assertTrue(empty.inProgress.isEmpty())

    val allUnlocked =
        partitionAndSortAchievements(
            listOf(
                progress(id = "u1", target = 1, current = 1, unlockedAtMillis = 500L),
                progress(id = "u2", target = 5, current = 5, unlockedAtMillis = 900L),
            )
        )
    assertEquals(listOf("u2", "u1"), allUnlocked.obtained.map { it.definition.id })
    assertTrue(allUnlocked.inProgress.isEmpty())

    val allLocked =
        partitionAndSortAchievements(
            listOf(
                progress(id = "l1", target = 10, current = 1),
                progress(id = "l2", target = 5, current = 4),
            )
        )
    assertTrue(allLocked.obtained.isEmpty())
    assertEquals(listOf("l2", "l1"), allLocked.inProgress.map { it.definition.id })
  }
}
