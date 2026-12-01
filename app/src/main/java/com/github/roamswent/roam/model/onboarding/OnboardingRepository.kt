/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.onboarding

import kotlinx.coroutines.flow.Flow

/** Remembers which users have already completed or skipped the first-launch onboarding. */
interface OnboardingRepository {
  /** Emits whether the user identified by [userId] has completed or skipped onboarding. */
  fun isCompleted(userId: String): Flow<Boolean>

  /** Records that the user identified by [userId] has completed or skipped onboarding. */
  suspend fun markCompleted(userId: String)
}
