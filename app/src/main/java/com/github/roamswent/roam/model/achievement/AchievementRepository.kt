// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.model.achievement

import kotlinx.coroutines.flow.Flow

/** Manages reading, observing, and idempotently unlocking user achievements. */
interface AchievementRepository {
  /**
   * Unlocks the achievement identified by [achievementId] for the signed-in user. If already
   * unlocked, performs no write and preserves the original unlock timestamp.
   *
   * @param achievementId The catalog identifier of the achievement to unlock.
   * @return [UnlockAchievementResult.UNLOCKED] if newly unlocked, or
   *   [UnlockAchievementResult.ALREADY_UNLOCKED] if it was already unlocked.
   */
  suspend fun unlockAchievement(achievementId: String): UnlockAchievementResult

  /**
   * Starts the server that unlocks achievements, so the next [unlockAchievement] does not wait for
   * it to start. Unlocks nothing. Does nothing by default, for repositories without such a server.
   */
  suspend fun warmUp() = Unit

  /**
   * Requests server-side resolution and backfill of missing `resolvedCityKey` fields on the
   * signed-in user's geolocated saved guides, independent of achievement eligibility.
   *
   * @return The number of saved guides updated with a newly resolved city key.
   */
  suspend fun backfillResolvedCityKeys(): Int = 0

  /**
   * Loads all valid unlocked achievements for the signed-in user.
   *
   * @return Unlocked achievements sorted by ascending unlock timestamp and achievement ID.
   */
  suspend fun getUnlockedAchievements(): List<UnlockedAchievement>

  /**
   * Observes the signed-in user's unlocked achievements as a real-time stream. Reacts to
   * authentication state changes by re-subscribing when the signed-in user changes, and fails with
   * [AchievementRepositoryException.UnauthenticatedUser] upon collection or sign-out when no valid
   * user is signed in.
   *
   * @return A [Flow] emitting sorted [UnlockedAchievement] lists whenever changes occur.
   */
  fun observeUnlockedAchievements(): Flow<List<UnlockedAchievement>>

  /**
   * Loads all valid unlocked achievements for the user identified by [userUid].
   *
   * @param userUid The UID of the user whose unlocked achievements are requested.
   * @return Unlocked achievements sorted by ascending unlock timestamp and achievement ID.
   */
  suspend fun getUnlockedAchievementsForUser(userUid: String): List<UnlockedAchievement>
}

/** Provides access to an [AchievementRepository] instance. */
fun interface AchievementRepositoryProvider {
  /**
   * Returns the [AchievementRepository] implementation to use.
   *
   * @return An [AchievementRepository] instance.
   */
  fun repository(): AchievementRepository
}
