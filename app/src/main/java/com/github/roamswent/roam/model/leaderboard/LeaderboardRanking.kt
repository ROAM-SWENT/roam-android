// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.github.roamswent.roam.model.leaderboard

import com.github.roamswent.roam.model.profile.PublicProfile
import java.util.Locale

/** Level of a user whose level is unknown or below 1. */
internal const val DEFAULT_LEVEL = 1

/**
 * Ranks [profiles], which must have distinct UIDs, by level, then by verified monument count.
 *
 * [levels] maps a UID to its level; a missing or non-positive level counts as [DEFAULT_LEVEL].
 * Higher levels come first, and within a level higher counts come first. Users with the same level
 * and count share a rank and the ranks after them are skipped (1, 1, 3), so the rank depends only
 * on level and count. Within a tie the order is by username ignoring case, then by UID, so it is
 * the same on every load.
 */
internal fun rankLeaderboard(
    profiles: List<PublicProfile>,
    levels: Map<String, Int> = emptyMap(),
): List<LeaderboardEntry> {
  fun levelOf(profile: PublicProfile) =
      (levels[profile.uid] ?: DEFAULT_LEVEL).coerceAtLeast(DEFAULT_LEVEL)
  val ordered =
      profiles.sortedWith(
          compareByDescending<PublicProfile> { levelOf(it) }
              .thenByDescending { it.verifiedMonumentCount }
              .thenBy { it.username.lowercase(Locale.ROOT) }
              .thenBy { it.uid }
      )
  var rank = 0
  return ordered.mapIndexed { index, profile ->
    val previous = ordered.getOrNull(index - 1)
    if (
        previous == null ||
            levelOf(profile) != levelOf(previous) ||
            profile.verifiedMonumentCount != previous.verifiedMonumentCount
    ) {
      rank = index + 1
    }
    LeaderboardEntry(
        profile.uid,
        profile.username,
        profile.verifiedMonumentCount,
        rank,
        levelOf(profile),
        avatarBytes = profile.avatarBytes,
    )
  }
}

/**
 * Re-ranks [entries] as if the user with [uid] had [level] and [verifiedMonumentCount], with the
 * same ordering as [rankLeaderboard]. Used to preview where a scan moves the user among friends
 * before the server has updated their XP. [entries] is returned unchanged when it has no [uid].
 */
internal fun projectLeaderboard(
    entries: List<LeaderboardEntry>,
    uid: String,
    level: Int,
    verifiedMonumentCount: Int,
): List<LeaderboardEntry> {
  if (entries.none { it.uid == uid }) return entries
  val profiles = entries.map { entry ->
    PublicProfile(
        uid = entry.uid,
        username = entry.username,
        verifiedMonumentCount =
            if (entry.uid == uid) verifiedMonumentCount else entry.verifiedMonumentCount,
        avatarBytes = entry.avatarBytes,
    )
  }
  val levels = entries.associate { it.uid to if (it.uid == uid) level else it.level }
  return rankLeaderboard(profiles, levels)
}
