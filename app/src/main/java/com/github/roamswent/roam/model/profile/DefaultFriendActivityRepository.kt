// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.profile

import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.achievement.AchievementRepositoryException
import com.github.roamswent.roam.model.achievement.AchievementRepositoryProvider
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Builds a friend's recent activity from the guides they share with the signed-in user and from
 * their unlocked achievements. The Firestore rules already limit both to what the user may read, so
 * scans that the friend keeps private never appear.
 *
 * @param monumentSharingRepository Source of the friend's shared guides.
 * @param achievementRepositoryProvider Source of the friend's achievements, created on first load.
 */
class DefaultFriendActivityRepository(
    private val monumentSharingRepository: MonumentSharingRepository,
    private val achievementRepositoryProvider: AchievementRepositoryProvider,
) : FriendActivityRepository {

  override suspend fun getRecentActivity(friendUid: String): List<FriendActivity> = coroutineScope {
    val guides = async { monumentSharingRepository.getSharedGuidesFrom(friendUid) }
    val achievements = async { loadAchievements(friendUid) }
    (guides.await().flatMap(::activitiesOf) + achievements.await())
        .sortedByDescending { it.occurredAtMillis }
        .take(MAX_ACTIVITIES)
  }

  /** The scan and the share of [guide], without those whose date is unknown, as in old guides. */
  private fun activitiesOf(guide: Guide): List<FriendActivity> =
      listOfNotNull(
          guide.discoveryDate?.let { FriendActivity.Scan(guide.monumentName, it) },
          guide.shareSettings.sharedAtMillis?.let { FriendActivity.Share(guide.monumentName, it) },
      )

  private suspend fun loadAchievements(friendUid: String): List<FriendActivity> =
      try {
        achievementRepositoryProvider
            .repository()
            .getUnlockedAchievementsForUser(friendUid)
            .mapNotNull { unlocked ->
              AchievementCatalog.findById(unlocked.achievementId)?.let {
                FriendActivity.AchievementUnlocked(it, unlocked.unlockedAtMillis)
              }
            }
      } catch (_: AchievementRepositoryException.PermissionDenied) {
        // Not a failure: like a guide that is not shared, the achievements are just not visible.
        emptyList()
      }

  private companion object {
    const val MAX_ACTIVITIES = 5
  }
}
