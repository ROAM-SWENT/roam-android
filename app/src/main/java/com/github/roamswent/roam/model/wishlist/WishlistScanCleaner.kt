// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.wishlist

import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.monument.WikidataId

/**
 * Removes a monument from the wishlist once the user has scanned it.
 *
 * Entries are matched by Wikidata QID. Entries saved before QIDs existed use coordinate or
 * reference keys, so they are also matched by the coarsened cell of the monument's position.
 *
 * @param repository Created on the first scan of a monument, not with the cleaner.
 */
class WishlistScanCleaner(private val repository: () -> WishlistRepository) {
  /**
   * Removes every wishlist entry that stands for the scanned monument and returns how many it
   * removed.
   *
   * @param wikidataId The QID of the scanned monument, or null when unknown.
   * @param monumentLocation Where the monument stands (never where the user stood), or null.
   */
  suspend fun removeScanned(wikidataId: String?, monumentLocation: Coordinates?): Int {
    val qid = WikidataId.parseOrNull(wikidataId)
    val cellKey = monumentLocation?.let(WishlistMonumentKey::fromCoordinates)
    if (qid == null && cellKey == null) return 0
    val wishlist = repository()
    val matches =
        wishlist.getWishlist().filter { item ->
          val itemQid = WishlistMonumentKey.wikidataIdOf(item.monumentKey)
          when {
            itemQid != null -> itemQid == qid
            cellKey == null -> false
            else ->
                item.monumentKey == cellKey ||
                    item.location?.let(WishlistMonumentKey::fromCoordinates) == cellKey
          }
        }
    matches.forEach { wishlist.removeFromWishlist(it.monumentKey) }
    return matches.size
  }
}
