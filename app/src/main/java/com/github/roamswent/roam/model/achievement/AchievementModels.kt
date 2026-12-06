// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.model.achievement

import androidx.annotation.StringRes

/** Activity metric tracked to evaluate achievement progress and unlock conditions. */
enum class AchievementMetric {
  /** Total number of saved monument scans. */
  SAVED_SCANS,

  /** Number of distinct monuments discovered. */
  UNIQUE_MONUMENTS,

  /** Number of distinct cities where monuments have been discovered. */
  DISTINCT_CITIES,

  /** Number of monuments shared with friends. */
  SHARED_MONUMENTS,

  /** Number of accepted friend connections. */
  ACCEPTED_FRIENDS,
}

/**
 * Threshold condition required to unlock an achievement.
 *
 * @property metric The [AchievementMetric] measured for this condition.
 * @property targetCount The positive threshold required to satisfy the condition.
 * @throws IllegalArgumentException if [targetCount] is not positive.
 */
data class AchievementCondition(
    val metric: AchievementMetric,
    val targetCount: Int,
) {
  init {
    require(targetCount > 0) { "targetCount must be positive" }
  }
}

/**
 * Static definition of an achievement from the catalog.
 *
 * @property id Stable identifier matching the Firestore document ID.
 * @property titleRes Localized string resource ID for the achievement title.
 * @property descriptionRes Localized string resource ID for the achievement description.
 * @property condition The [AchievementCondition] required to unlock this achievement.
 */
data class AchievementDefinition(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val condition: AchievementCondition,
)

/**
 * Record of an achievement unlocked by a user.
 *
 * @property achievementId Stable identifier of the unlocked achievement.
 * @property unlockedAtMillis Server-assigned unlock timestamp in epoch milliseconds.
 */
data class UnlockedAchievement(
    val achievementId: String,
    val unlockedAtMillis: Long,
)

/**
 * Combined catalog definition, current metric count, and optional unlock timestamp for display.
 *
 * @property definition The static [AchievementDefinition] from the catalog.
 * @property currentCount The user's current count for [AchievementDefinition.condition].
 * @property unlockedAtMillis Epoch milliseconds when unlocked, or `null` if still locked.
 */
data class AchievementProgress(
    val definition: AchievementDefinition,
    val currentCount: Int,
    val unlockedAtMillis: Long?,
) {
  /** Whether this achievement has been unlocked. */
  val isUnlocked: Boolean
    get() = unlockedAtMillis != null

  /** Target count required to complete this achievement. */
  val targetCount: Int
    get() = definition.condition.targetCount

  /** Current progress count clamped to the range `0..targetCount`. */
  val clampedCount: Int
    get() = currentCount.coerceIn(0, targetCount)
}

/** Result of attempting to unlock an achievement for the signed-in user. */
enum class UnlockAchievementResult {
  /** The achievement was newly unlocked and persisted. */
  UNLOCKED,

  /** The achievement was already unlocked; no write was performed. */
  ALREADY_UNLOCKED,
}

/**
 * Base exception for errors raised by [AchievementRepository] operations.
 *
 * @param message Human-readable description of the error.
 * @param cause Optional underlying cause.
 */
sealed class AchievementRepositoryException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
  /** Thrown when an operation requires a signed-in user with a valid UID. */
  class UnauthenticatedUser : AchievementRepositoryException("User must be signed in")

  /** Thrown when a target user UID does not match the expected UID format. */
  class InvalidUid : AchievementRepositoryException("Invalid user UID")

  /**
   * Thrown when an achievement ID is not present in [AchievementCatalog].
   *
   * @property achievementId The unrecognized achievement identifier.
   */
  class UnknownAchievementId(val achievementId: String) :
      AchievementRepositoryException("Unknown achievement ID: $achievementId")

  /** Thrown when the signed-in user is not permitted to read another user's achievements. */
  class PermissionDenied :
      AchievementRepositoryException("Permission denied while reading achievements")

  /**
   * The server verified that the signed-in user does not yet meet the unlock requirements for
   * [achievementId] (or unlocking is currently disallowed by server precondition).
   *
   * @property achievementId The achievement identifier that failed server verification.
   */
  class RequirementsNotMet(val achievementId: String, cause: Throwable? = null) :
      AchievementRepositoryException(
          "Server unlock requirements are not met for achievement '$achievementId'.",
          cause,
      )

  /**
   * Thrown when an underlying Firestore operation fails unexpectedly.
   *
   * @param cause The underlying Firestore or runtime exception.
   */
  class FirestoreFailure(cause: Throwable) :
      AchievementRepositoryException("Firestore achievement operation failed", cause)
}
