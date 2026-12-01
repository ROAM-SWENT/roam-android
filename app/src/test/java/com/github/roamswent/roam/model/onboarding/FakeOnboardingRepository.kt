/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.onboarding

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** In-memory [OnboardingRepository]; [markCompletedFailure] makes every write fail. */
class FakeOnboardingRepository(
    completedUserIds: Set<String> = emptySet(),
    var markCompletedFailure: Exception? = null,
) : OnboardingRepository {
  val completedUserIds = MutableStateFlow(completedUserIds)
  var markCompletedCalls = 0
    private set

  override fun isCompleted(userId: String): Flow<Boolean> = completedUserIds.map { userId in it }

  override suspend fun markCompleted(userId: String) {
    markCompletedCalls++
    markCompletedFailure?.let { throw it }
    completedUserIds.value = completedUserIds.value + userId
  }
}
