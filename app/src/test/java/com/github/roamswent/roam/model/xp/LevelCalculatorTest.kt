package com.github.roamswent.roam.model.xp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LevelCalculatorTest {

  @Test
  fun getRequiredXp_returnsCorrectThresholds() {
    assertEquals(0L, LevelCalculator.getRequiredXp(1))
    assertEquals(100L, LevelCalculator.getRequiredXp(2))
    assertEquals(300L, LevelCalculator.getRequiredXp(3))
    assertEquals(600L, LevelCalculator.getRequiredXp(4))
    assertEquals(1000L, LevelCalculator.getRequiredXp(5))
  }

  @Test
  fun getLevel_returnsCorrectLevelAtBoundaries() {
    assertEquals(1, LevelCalculator.getLevel(0L))
    assertEquals(1, LevelCalculator.getLevel(99L))
    assertEquals(2, LevelCalculator.getLevel(100L))
    assertEquals(2, LevelCalculator.getLevel(299L))
    assertEquals(3, LevelCalculator.getLevel(300L))
    assertEquals(3, LevelCalculator.getLevel(599L))
    assertEquals(4, LevelCalculator.getLevel(600L))
  }

  @Test
  fun getXpInCurrentLevel_returnsAccumulatedXp() {
    assertEquals(0L, LevelCalculator.getXpInCurrentLevel(0L))
    assertEquals(50L, LevelCalculator.getXpInCurrentLevel(50L))
    assertEquals(0L, LevelCalculator.getXpInCurrentLevel(100L))
    assertEquals(50L, LevelCalculator.getXpInCurrentLevel(150L))
    assertEquals(0L, LevelCalculator.getXpInCurrentLevel(300L))
  }

  @Test
  fun getXpForNextLevel_returnsRemainingXp() {
    assertEquals(100L, LevelCalculator.getXpForNextLevel(0L))
    assertEquals(1L, LevelCalculator.getXpForNextLevel(99L))
    assertEquals(200L, LevelCalculator.getXpForNextLevel(100L))
    assertEquals(150L, LevelCalculator.getXpForNextLevel(150L))
    assertEquals(300L, LevelCalculator.getXpForNextLevel(300L))
  }

  @Test
  fun getProgress_returnsCorrectFraction() {
    assertEquals(0f, LevelCalculator.getProgress(0L), 0.0001f)
    assertEquals(0.5f, LevelCalculator.getProgress(50L), 0.0001f)
    assertEquals(0f, LevelCalculator.getProgress(100L), 0.0001f)
    assertEquals(0.25f, LevelCalculator.getProgress(150L), 0.0001f)
    assertEquals(0.5f, LevelCalculator.getProgress(200L), 0.0001f)
    assertEquals(0f, LevelCalculator.getProgress(300L), 0.0001f)
  }

  @Test
  fun getRequiredXp_rejectsInvalidLevels() {
    for (level in listOf(0, -1, Int.MIN_VALUE)) {
      val exception =
          try {
            LevelCalculator.getRequiredXp(level)
            null
          } catch (e: IllegalArgumentException) {
            e
          }

      assertNotNull(exception)
    }
  }

  @Test
  fun getLevel_rejectsNegativeXp() {
    val exception =
        try {
          LevelCalculator.getLevel(-1L)
          null
        } catch (e: IllegalArgumentException) {
          e
        }

    assertNotNull(exception)
  }

  @Test
  fun getLevel_rejectsInvalidXp() {
    for (xp in listOf(-1L, Long.MAX_VALUE)) {
      val exception =
          try {
            LevelCalculator.getLevel(xp)
            null
          } catch (e: IllegalArgumentException) {
            e
          }

      assertNotNull(exception)
    }
  }

  @Test
  fun handlesMaximumLevel() {
    val maxLevel = 13_421_773
    val maxXp = 9_007_198_852_087_800L

    assertEquals(maxXp, LevelCalculator.getRequiredXp(maxLevel))
    assertEquals(maxLevel - 1, LevelCalculator.getLevel(maxXp - 1))
    assertEquals(maxLevel, LevelCalculator.getLevel(maxXp))
    assertEquals(1L, LevelCalculator.getXpForNextLevel(maxXp - 1))
    assertEquals(0L, LevelCalculator.getXpForNextLevel(maxXp))
    assertEquals(0L, LevelCalculator.getXpInCurrentLevel(maxXp))
    assertEquals(1f, LevelCalculator.getProgress(maxXp), 0.0001f)
  }
}
