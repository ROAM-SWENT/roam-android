// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.wishlist

import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Monument scanned by accepted friends, derived from guides they share with the signed-in user.
 *
 * @property key The Wikidata QID when the guides have one, else the normalized name (trimmed,
 *   whitespace-collapsed and lowercased). Use it to match.
 * @property wikidataId The QID of the monument, or null when it is matched by name.
 * @property displayName Name as first seen (trimmed, whitespace-collapsed), ordered by friend UID.
 * @property friends Unique friends who scanned it, ordered by UID; a friend without a public
 *   profile is kept with a null [FriendScanner.profile].
 */
data class FriendScannedMonument(
    val key: String,
    val displayName: String,
    val friends: List<FriendScanner>,
    val wikidataId: String? = null,
) {
  val friendCount: Int
    get() = friends.size
}

/**
 * A friend who scanned a monument, with their public profile when one exists. [guideIds] are the
 * shared guides of that monument, so a change of access is seen even when the name stays grouped.
 */
data class FriendScanner(
    val uid: String,
    val profile: PublicProfile?,
    val guideIds: Set<String> = emptySet(),
)

fun normalizeSharedMonumentName(name: String): String =
    name.trim().replace(Regex("\\s+"), " ").lowercase()

/** Supplies live friend-scanned monuments for wishlist "scanned by" aggregation. */
class FriendScannedMonumentsSource(
    friendRepository: FriendRepository,
    private val monumentSharingRepository: MonumentSharingRepository,
    publicProfileRepository: PublicProfileRepository,
) {
  private val aggregator = FriendMonumentAggregator(friendRepository, publicProfileRepository)

  /**
   * Emits the aggregated monuments whenever any friend's shared guides change. Emits an empty list
   * when there are no friends. A friend whose guides cannot be observed counts as sharing none, and
   * a failing profile counts as missing; only a failure to load the friend list is propagated to
   * the collector. Profiles are loaded once per friend, only when that friend shares a named guide.
   */
  fun observe(): Flow<List<FriendScannedMonument>> =
      aggregator.observe(
          namesOf = { uid ->
            monumentSharingRepository.observeSharedGuidesFrom(uid).map { guides ->
              guides.map { FriendMonumentRef(it.monumentName, it.id, it.wikidataId) }
            }
          }
      ) { key, displayName, wikidataId, friends ->
        FriendScannedMonument(
            key,
            displayName,
            friends.map { FriendScanner(it.uid, it.profile, it.ids) },
            wikidataId,
        )
      }
}
