// Co-authored-by: ChatGPT (OpenAI)
package com.github.roamswent.roam.model.xp

/** Computes levels and progression from a user's total XP. */
object LevelCalculator {

  private const val BASE_XP = 100L

  private const val MAX_LEVEL = 13_421_773

  /** Must be strictly increasing for the binary search in getLevel. */
  private val XP_FORMULA: (Int) -> Long = { level -> (level.toLong() * (level - 1) / 2) * BASE_XP }
  private val MAX_XP = XP_FORMULA(MAX_LEVEL)

  /**
   * Returns the total XP required to reach a given level.
   *
   * @param level Target level, must be between 1 and [MAX_LEVEL].
   * @return Total XP required to reach the level.
   */
  fun getRequiredXp(level: Int): Long {
    require(level in 1..MAX_LEVEL) { "Level must be in 1..$MAX_LEVEL, got $level" }
    return XP_FORMULA(level)
  }

  /**
   * Determines the current level from the total accumulated XP.
   *
   * @param totalXp Total accumulated XP, must be non-negative.
   * @return Current level, starting at 1.
   */
  fun getLevel(totalXp: Long): Int {
    require(totalXp in 0..MAX_XP) { "Total XP must be in 0..$MAX_XP, got $totalXp" }
    var low = 1
    var high = MAX_LEVEL

    while (low < high) {
      val mid = low + (high - low + 1) / 2

      if (getRequiredXp(mid) <= totalXp) {
        low = mid
      } else {
        high = mid - 1
      }
    }

    return low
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
    val level = getLevel(totalXp)
    return if (level == MAX_LEVEL) 0L else getRequiredXp(level + 1) - totalXp
  }

  /**
   * Calculates the progression towards the next level.
   *
   * @param totalXp Total accumulated XP, must be non-negative.
   * @return Progress towards the next level as a fraction between 0 and 1.
   */
  fun getProgress(totalXp: Long): Float {
    val level = getLevel(totalXp)
    if (level == MAX_LEVEL) return 1f

    val currentThreshold = getRequiredXp(level)
    val nextThreshold = getRequiredXp(level + 1)

    return (totalXp - currentThreshold).toFloat() / (nextThreshold - currentThreshold)
  }
}
