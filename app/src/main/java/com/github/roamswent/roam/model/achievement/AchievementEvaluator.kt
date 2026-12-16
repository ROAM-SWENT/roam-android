// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Mistral Vibe <noreply@mistral.ai>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.achievement

import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.guide.ShareAudience
import java.util.Locale
import kotlinx.coroutines.CancellationException

/** Resolves the set of distinct city identifiers represented across a user's saved [Guide]s. */
fun interface CityResolver {
  /**
   * Resolves distinct normalized city identifiers from [guides].
   *
   * @param guides The user's saved guides to inspect.
   * @return The set of distinct city identifiers found.
   */
  suspend fun resolveDistinctCities(guides: List<Guide>): Set<String>

  /**
   * Returns an upper bound on distinct cities when some guides have a location whose canonical city
   * key is not yet available locally. Defaults to [resolvedCount].
   *
   * @param guides The user's saved guides to inspect.
   * @param resolvedCount The count of already-resolved distinct cities.
   * @return Upper bound used to decide whether to invoke server-side unlock verification.
   */
  fun potentialDistinctCities(guides: List<Guide>, resolvedCount: Int): Int = resolvedCount
}

/** Default [CityResolver] implementation that always returns an empty set. */
object NoOpCityResolver : CityResolver {
  override suspend fun resolveDistinctCities(guides: List<Guide>): Set<String> = emptySet()
}

/**
 * Aggregated user activity counts used to evaluate [AchievementCatalog] conditions.
 *
 * @property savedScans Total number of saved monument scans.
 * @property uniqueMonuments Number of distinct monument names discovered.
 * @property distinctCities Number of distinct cities represented in saved guides.
 * @property sharedMonuments Number of saved guides shared with at least one audience.
 * @property acceptedFriends Number of accepted friendships.
 * @throws IllegalArgumentException if any count is negative.
 */
data class AchievementActivitySnapshot(
    val savedScans: Int = 0,
    val uniqueMonuments: Int = 0,
    val distinctCities: Int = 0,
    val sharedMonuments: Int = 0,
    val acceptedFriends: Int = 0,
) {
  init {
    require(savedScans >= 0) { "savedScans must be non-negative" }
    require(uniqueMonuments >= 0) { "uniqueMonuments must be non-negative" }
    require(distinctCities >= 0) { "distinctCities must be non-negative" }
    require(sharedMonuments >= 0) { "sharedMonuments must be non-negative" }
    require(acceptedFriends >= 0) { "acceptedFriends must be non-negative" }
  }

  /**
   * Returns the activity count corresponding to [metric].
   *
   * @param metric The [AchievementMetric] to look up.
   * @return The current non-negative count for [metric].
   */
  fun countFor(metric: AchievementMetric): Int =
      when (metric) {
        AchievementMetric.SAVED_SCANS -> savedScans
        AchievementMetric.UNIQUE_MONUMENTS -> uniqueMonuments
        AchievementMetric.DISTINCT_CITIES -> distinctCities
        AchievementMetric.SHARED_MONUMENTS -> sharedMonuments
        AchievementMetric.ACCEPTED_FRIENDS -> acceptedFriends
      }

  companion object {
    /**
     * Builds an [AchievementActivitySnapshot] from raw user data.
     *
     * @param guides The user's saved monument guides.
     * @param acceptedFriendCount The number of accepted friendships.
     * @param distinctCities Distinct city identifiers resolved from [guides].
     * @return The computed [AchievementActivitySnapshot].
     * @throws IllegalArgumentException if [acceptedFriendCount] is negative.
     */
    fun from(
        guides: List<Guide>,
        acceptedFriendCount: Int,
        distinctCities: Set<String> = emptySet(),
    ): AchievementActivitySnapshot =
        AchievementActivitySnapshot(
            savedScans = guides.size,
            uniqueMonuments =
                guides
                    .map { it.monumentName.trim().lowercase(Locale.ROOT) }
                    .filter(String::isNotEmpty)
                    .toSet()
                    .size,
            distinctCities = distinctCities.size,
            sharedMonuments = guides.count { it.shareSettings.audience != ShareAudience.NONE },
            acceptedFriends = acceptedFriendCount,
        )
  }
}

/**
 * User activity a caller has already loaded, so that evaluating achievements does not read it
 * again.
 *
 * @property guides The signed-in user's saved guides.
 * @property acceptedFriendCount Number of accepted friendships.
 */
data class AchievementActivity(val guides: List<Guide>, val acceptedFriendCount: Int)

/**
 * Outcome of evaluating all catalog achievements and persisting any newly satisfied unlocks.
 *
 * @property newlyUnlocked Catalog definitions that were newly unlocked during this evaluation.
 * @property progress Full ordered progress list across [AchievementCatalog.all].
 */
data class AchievementEvaluationResult(
    val newlyUnlocked: List<AchievementDefinition>,
    val progress: List<AchievementProgress>,
)

/** Evaluates user activity against [AchievementCatalog] and persists newly unlocked entries. */
interface AchievementEvaluator {
  /**
   * Computes current progress across all catalog achievements without performing any writes.
   *
   * @return Ordered [AchievementProgress] entries matching [AchievementCatalog.all].
   */
  suspend fun getProgress(): List<AchievementProgress>

  /**
   * Same as [getProgress], from [activity] the caller has already loaded. By default [activity] is
   * ignored and loaded again.
   */
  suspend fun getProgress(activity: AchievementActivity): List<AchievementProgress> = getProgress()

  /**
   * Evaluates current activity, idempotently unlocks any newly satisfied achievements, and returns
   * both the newly unlocked definitions and the updated progress list.
   *
   * @return The [AchievementEvaluationResult] containing newly unlocked definitions and progress.
   */
  suspend fun evaluateAndUnlock(): AchievementEvaluationResult

  /**
   * Same as [evaluateAndUnlock], from [activity] the caller has already loaded. Guides are read
   * again only when the server may have changed them meanwhile. By default [activity] is ignored
   * and loaded again.
   */
  suspend fun evaluateAndUnlock(activity: AchievementActivity): AchievementEvaluationResult =
      evaluateAndUnlock()

  /**
   * Prepares the next [evaluateAndUnlock] by starting what unlocks achievements, without evaluating
   * or unlocking anything. Does nothing by default.
   */
  suspend fun warmUp() = Unit
}

/** Provides access to an [AchievementEvaluator] instance. */
fun interface AchievementEvaluatorProvider {
  /**
   * Returns the [AchievementEvaluator] implementation to use.
   *
   * @return An [AchievementEvaluator] instance.
   */
  fun evaluator(): AchievementEvaluator
}

/**
 * Default [AchievementEvaluator] combining [SavedGuideRepository], [FriendRepository],
 * [CityResolver], and [AchievementRepository].
 *
 * @param achievementRepository Repository storing unlocked achievements.
 * @param savedGuideRepository Repository providing the signed-in user's saved guides.
 * @param friendRepository Repository providing the signed-in user's accepted friendships.
 * @param cityResolver Strategy resolving distinct cities from saved guides.
 * @param clock Supplies the wall-clock time in milliseconds used to timestamp achievements the
 *   Cloud Function confirmed as unlocked but that a follow-up Firestore read may still miss due to
 *   stale local cache.
 */
class DefaultAchievementEvaluator(
    private val achievementRepository: AchievementRepository,
    private val savedGuideRepository: SavedGuideRepository,
    private val friendRepository: FriendRepository,
    private val cityResolver: CityResolver = NoOpCityResolver,
    private val clock: () -> Long = System::currentTimeMillis,
) : AchievementEvaluator {

  override suspend fun warmUp() = achievementRepository.warmUp()

  override suspend fun getProgress(): List<AchievementProgress> = getProgress(loadActivity())

  override suspend fun getProgress(activity: AchievementActivity): List<AchievementProgress> {
    val inputs = loadEvaluationInputs(activity)
    return buildProgress(inputs.snapshot, inputs.unlockedById)
  }

  override suspend fun evaluateAndUnlock(): AchievementEvaluationResult =
      evaluateAndUnlock(loadActivity())

  override suspend fun evaluateAndUnlock(
      activity: AchievementActivity
  ): AchievementEvaluationResult {
    var inputs = loadEvaluationInputs(activity)
    if (inputs.potentialDistinctCities > inputs.snapshot.distinctCities) {
      val backfilledCount =
          try {
            achievementRepository.backfillResolvedCityKeys()
          } catch (cancellation: CancellationException) {
            throw cancellation
          } catch (_: Exception) {
            0
          }
      if (backfilledCount > 0) {
        inputs = reloadGuidesAndSnapshot(inputs)
      }
    }
    val initialUnlockedById = inputs.unlockedById
    val candidates =
        AchievementCatalog.all.filter { def ->
          val effectiveCount =
              if (def.condition.metric == AchievementMetric.DISTINCT_CITIES) {
                inputs.potentialDistinctCities
              } else {
                inputs.snapshot.countFor(def.condition.metric)
              }
          def.id !in initialUnlockedById && effectiveCount >= def.condition.targetCount
        }
    val cities3AttemptedWithUnresolved =
        inputs.potentialDistinctCities > inputs.snapshot.distinctCities &&
            candidates.any { it.id == AchievementCatalog.ID_CITIES_3 }
    val newlyUnlocked = mutableListOf<AchievementDefinition>()
    val confirmedUnlockedIds = mutableSetOf<String>()
    var firstFailure: AchievementRepositoryException.FirestoreFailure? = null
    for (definition in candidates) {
      val result =
          try {
            achievementRepository.unlockAchievement(definition.id)
          } catch (_: AchievementRepositoryException.RequirementsNotMet) {
            continue
          } catch (exception: AchievementRepositoryException.FirestoreFailure) {
            if (firstFailure == null) {
              firstFailure = exception
            }
            continue
          }
      confirmedUnlockedIds += definition.id
      if (result == UnlockAchievementResult.UNLOCKED) {
        newlyUnlocked += definition
      }
    }
    val finalUnlockedById =
        when {
          confirmedUnlockedIds.isNotEmpty() -> {
            val refreshedUnlockedById =
                try {
                  achievementRepository.getUnlockedAchievements().associateBy { it.achievementId }
                } catch (cancellation: CancellationException) {
                  throw cancellation
                } catch (_: AchievementRepositoryException.FirestoreFailure) {
                  initialUnlockedById
                }
            val mergedUnlockedById = initialUnlockedById + refreshedUnlockedById
            mergedUnlockedById +
                confirmedUnlockedIds
                    .filterNot { it in mergedUnlockedById }
                    .associate { id ->
                      id to UnlockedAchievement(achievementId = id, unlockedAtMillis = clock())
                    }
          }
          firstFailure != null -> throw firstFailure
          else -> initialUnlockedById
        }
    if (cities3AttemptedWithUnresolved) {
      inputs = reloadGuidesAndSnapshot(inputs)
    }
    return AchievementEvaluationResult(
        newlyUnlocked = newlyUnlocked,
        progress = buildProgress(inputs.snapshot, finalUnlockedById),
    )
  }

  private data class EvaluationInputs(
      val snapshot: AchievementActivitySnapshot,
      val unlockedById: Map<String, UnlockedAchievement>,
      val potentialDistinctCities: Int,
  )

  private suspend fun loadActivity(): AchievementActivity =
      AchievementActivity(
          guides = savedGuideRepository.getSavedGuides(),
          acceptedFriendCount = friendRepository.getFriends().size,
      )

  private suspend fun loadEvaluationInputs(activity: AchievementActivity): EvaluationInputs {
    val guides = activity.guides
    val cities = cityResolver.resolveDistinctCities(guides)
    val unlockedById =
        achievementRepository.getUnlockedAchievements().associateBy { it.achievementId }
    val snapshot = AchievementActivitySnapshot.from(guides, activity.acceptedFriendCount, cities)
    val potentialDistinctCities =
        cityResolver.potentialDistinctCities(guides, snapshot.distinctCities)
    return EvaluationInputs(
        snapshot = snapshot,
        unlockedById = unlockedById,
        potentialDistinctCities = potentialDistinctCities,
    )
  }

  private suspend fun reloadGuidesAndSnapshot(previous: EvaluationInputs): EvaluationInputs =
      try {
        val guides = savedGuideRepository.getSavedGuides()
        val cities = cityResolver.resolveDistinctCities(guides)
        val snapshot =
            AchievementActivitySnapshot.from(guides, previous.snapshot.acceptedFriends, cities)
        val potentialDistinctCities =
            cityResolver.potentialDistinctCities(guides, snapshot.distinctCities)
        previous.copy(
            snapshot = snapshot,
            potentialDistinctCities = potentialDistinctCities,
        )
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        previous
      }

  private fun buildProgress(
      snapshot: AchievementActivitySnapshot,
      unlockedById: Map<String, UnlockedAchievement>,
  ): List<AchievementProgress> =
      AchievementCatalog.all.map { def ->
        AchievementProgress(
            definition = def,
            currentCount = snapshot.countFor(def.condition.metric),
            unlockedAtMillis = unlockedById[def.id]?.unlockedAtMillis,
        )
      }
}

/**
 * Evaluates achievements non-blockingly when this [AchievementEvaluator] is non-null. Rethrows
 * [CancellationException] and delegates any other failure to [onError].
 *
 * @param onStart Invoked immediately before evaluation (e.g. to clear a previous error).
 * @param onUnlocked Invoked with newly unlocked definitions when non-empty.
 * @param onError Invoked with any non-cancellation [Exception] thrown during evaluation.
 * @param onSuccess Invoked right after evaluation succeeds, even when no new achievements unlocked.
 */
suspend fun AchievementEvaluator?.evaluateSafely(
    onStart: () -> Unit = {},
    onUnlocked: (List<AchievementDefinition>) -> Unit,
    onError: (Exception) -> Unit,
    onSuccess: () -> Unit = {},
) {
  if (this == null) return
  try {
    onStart()
    val result = evaluateAndUnlock()
    onSuccess()
    if (result.newlyUnlocked.isNotEmpty()) {
      onUnlocked(result.newlyUnlocked)
    }
  } catch (exception: CancellationException) {
    throw exception
  } catch (exception: Exception) {
    onError(exception)
  }
}
