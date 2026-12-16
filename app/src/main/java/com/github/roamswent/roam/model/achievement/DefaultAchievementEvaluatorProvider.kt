// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.achievement

import com.github.roamswent.roam.model.friend.FirestoreFriendRepository
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.guide.FirestoreSavedGuideRepository
import com.github.roamswent.roam.model.guide.SavedGuideRepository

/**
 * Default [AchievementEvaluatorProvider] that reuses any injected repositories and instantiates
 * Firestore-backed defaults lazily on the first [evaluator] call.
 *
 * @param savedGuideRepository Optional pre-built [SavedGuideRepository] to reuse.
 * @param friendRepository Optional pre-built [FriendRepository] to reuse.
 * @param achievementRepository Optional pre-built [AchievementRepository] to reuse.
 * @param cityResolver Strategy resolving distinct cities from saved guides (defaults to
 *   [ResolvedCityKeyResolver]).
 */
class DefaultAchievementEvaluatorProvider(
    private val savedGuideRepository: SavedGuideRepository? = null,
    private val friendRepository: FriendRepository? = null,
    private val achievementRepository: AchievementRepository? = null,
    private val cityResolver: CityResolver = ResolvedCityKeyResolver,
) : AchievementEvaluatorProvider {

  private val instance: AchievementEvaluator by lazy {
    DefaultAchievementEvaluator(
        achievementRepository = achievementRepository ?: FirestoreAchievementRepository(),
        savedGuideRepository = savedGuideRepository ?: FirestoreSavedGuideRepository(),
        friendRepository = friendRepository ?: FirestoreFriendRepository(),
        cityResolver = cityResolver,
    )
  }

  override fun evaluator(): AchievementEvaluator = instance
}

/**
 * Wraps this [AchievementEvaluatorProvider] in a lazy [AchievementEvaluator] that defers creating
 * the underlying evaluator until the first [getProgress], [evaluateAndUnlock] or [warmUp] call.
 *
 * @return A lazy delegating [AchievementEvaluator].
 */
fun AchievementEvaluatorProvider.asLazyEvaluator(): AchievementEvaluator =
    object : AchievementEvaluator {
      private val delegate by lazy { evaluator() }

      override suspend fun getProgress(): List<AchievementProgress> = delegate.getProgress()

      override suspend fun getProgress(activity: AchievementActivity): List<AchievementProgress> =
          delegate.getProgress(activity)

      override suspend fun evaluateAndUnlock(): AchievementEvaluationResult =
          delegate.evaluateAndUnlock()

      override suspend fun evaluateAndUnlock(
          activity: AchievementActivity
      ): AchievementEvaluationResult = delegate.evaluateAndUnlock(activity)

      override suspend fun warmUp() = delegate.warmUp()
    }
