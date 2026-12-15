// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.profile

import com.github.roamswent.roam.model.achievement.AchievementDefinition

/** Something a friend did recently that the signed-in user is allowed to see. */
sealed interface FriendActivity {
  /** When it happened, as Unix epoch milliseconds. */
  val occurredAtMillis: Long

  /** The friend scanned [monumentName]. Only known for guides shared with the signed-in user. */
  data class Scan(val monumentName: String, override val occurredAtMillis: Long) : FriendActivity

  /** The friend shared their guide of [monumentName] with the signed-in user. */
  data class Share(val monumentName: String, override val occurredAtMillis: Long) : FriendActivity

  /** The friend unlocked [achievement]. */
  data class AchievementUnlocked(
      val achievement: AchievementDefinition,
      override val occurredAtMillis: Long,
  ) : FriendActivity
}

/** Loads what a friend did recently. */
fun interface FriendActivityRepository {
  /**
   * Loads the latest activities of [friendUid], newest first.
   *
   * Content the signed-in user may not see is left out, so a friend who shares nothing has no
   * activity. Any other failure is thrown, so it is never mistaken for an absence of activity.
   */
  suspend fun getRecentActivity(friendUid: String): List<FriendActivity>
}
