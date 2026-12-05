// Co-authored-by: ChatGPT (OpenAI)
package com.github.roamswent.roam.model.xp

/** Computes levels and progression from a user's total XP. */
object LevelCalculator {

  private const val BASE_XP = 100L
  private val XP_FORMULA: (Int) -> Long = { level -> BASE_XP * level * (level - 1) / 2 }

  /**
   * Returns the total XP required to reach a given level.
   *
   * @param level Target level, must be at least 1.
   * @return Total XP required to reach the level.
   */
  fun getRequiredXp(level: Int): Long {
    require(level >= 1)
    return XP_FORMULA(level)
  }

  /**
   * Determines the current level from the total accumulated XP.
   *
   * @param totalXp Total accumulated XP, must be non-negative.
   * @return Current level, starting at 1.
   */
  fun getLevel(totalXp: Long): Int {
    require(totalXp >= 0)

    var level = 1

    while (getRequiredXp(level + 1) <= totalXp) {
      level++
    }

    return level
  }

  /**
   * Calculates the XP accumulated since reaching the current level.
   *
   * @param totalXp Total accumulated XP, must be non-negative.
   * @return XP accumulated within the current level.
   */
  fun getXpInCurrentLevel(totalXp: Long): Long {
    return totalXp - getRequiredXp(getLevel(totalXp))
  }

  /**
   * Calculates the remaining XP required to reach the next level.
   *
   * @param totalXp Total accumulated XP, must be non-negative.
   * @return Remaining XP until the next level.
   */
  fun getXpForNextLevel(totalXp: Long): Long {
    return getRequiredXp(getLevel(totalXp) + 1) - totalXp
  }

  /**
   * Calculates the progression towards the next level.
   *
   * @param totalXp Total accumulated XP, must be non-negative.
   * @return Progress towards the next level as a fraction between 0 and 1.
   */
  fun getProgress(totalXp: Long): Float {
    val level = getLevel(totalXp)
    val currentThreshold = getRequiredXp(level)
    val nextThreshold = getRequiredXp(level + 1)

    return (totalXp - currentThreshold).toFloat() / (nextThreshold - currentThreshold)
  }
}
