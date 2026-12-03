// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.wishlist

import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Monument present in accepted friends' wishlists.
 *
 * @property key The Wikidata QID when friends' entries have one, else the normalized name (see
 *   [normalizeSharedMonumentName]). Use it to match.
 * @property wikidataId The QID of the monument, or null when it is matched by name.
 * @property displayName Name as first seen (trimmed, whitespace-collapsed), ordered by friend UID.
 * @property friends Unique friends who wishlisted it, ordered by UID; a friend without a public
 *   profile is kept with a null [FriendWishlister.profile].
 */
data class FriendWishlistedMonument(
    val key: String,
    val displayName: String,
    val friends: List<FriendWishlister>,
    val wikidataId: String? = null,
) {
  val friendCount: Int
    get() = friends.size
}

/** A friend who wishlisted a monument, with their public profile when one exists. */
data class FriendWishlister(val uid: String, val profile: PublicProfile?)

/**
 * Supplies live friend-wishlisted monuments, matched by Wikidata QID, or by normalized name without
 * one.
 */
class FriendWishlistedMonumentsSource(
    friendRepository: FriendRepository,
    private val friendWishlistRepository: FriendWishlistRepository,
    publicProfileRepository: PublicProfileRepository,
) {
  private val aggregator = FriendMonumentAggregator(friendRepository, publicProfileRepository)

  /**
   * Emits the aggregated monuments whenever any friend's wishlist changes. Emits an empty list when
   * there are no friends. A friend whose wishlist cannot be observed counts as having none, and a
   * failing profile counts as missing; only a failure to load the friend list or to start observing
   * a wishlist is propagated to the collector. Profiles are loaded once per friend, only when that
   * friend wishlists a named monument.
   */
  fun observe(): Flow<List<FriendWishlistedMonument>> =
      aggregator.observe(
          namesOf = { uid ->
            friendWishlistRepository.observeWishlistedMonuments(uid).map { entries ->
              entries.map { FriendMonumentRef(it.name, wikidataId = it.wikidataId) }
            }
          }
      ) { key, displayName, wikidataId, friends ->
        FriendWishlistedMonument(
            key,
            displayName,
            friends.map { FriendWishlister(it.uid, it.profile) },
            wikidataId,
        )
      }
}
