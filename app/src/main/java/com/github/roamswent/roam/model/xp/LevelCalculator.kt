package com.github.roamswent.roam.model.xp

object LevelCalculator {

  private const val BASE_XP = 100L
  private val XP_FORMULA: (Int) -> Long = { level -> BASE_XP * level * (level - 1) / 2 }

  fun getRequiredXp(level: Int): Long {
    require(level >= 1)
    return XP_FORMULA(level)
  }

  fun getLevel(totalXp: Long): Int {
    require(totalXp >= 0)

    var level = 1

    while (getRequiredXp(level + 1) <= totalXp) {
      level++
    }

    return level
  }

  fun getXpInCurrentLevel(totalXp: Long): Long {
    return totalXp - getRequiredXp(getLevel(totalXp))
  }

  fun getXpForNextLevel(totalXp: Long): Long {
    return getRequiredXp(getLevel(totalXp) + 1) - totalXp
  }

  fun getProgress(totalXp: Long): Float {
    val level = getLevel(totalXp)
    val currentThreshold = getRequiredXp(level)
    val nextThreshold = getRequiredXp(level + 1)

    return (totalXp - currentThreshold).toFloat() / (nextThreshold - currentThreshold)
  }
}
