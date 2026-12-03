// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import com.github.roamswent.roam.model.monument.WikidataId
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import java.text.Normalizer
import java.util.Locale

internal data class ExploreSharedPin(val ownerUid: String, val monument: ExploreMonument) {
  val key = ownerUid to monument.guideId
}

/**
 * The single place where Explore derives a wishlist key, the one shared with the wishlist and
 * shared-guide screens: the monument's Wikidata QID when it has one, else the per-guide key.
 */
internal fun ExploreSharedPin.wishlistKey(): String =
    WikidataId.parseOrNull(monument.wikidataId)?.let(WishlistMonumentKey::fromWikidataId)
        ?: guideWishlistKey()

/** Per-guide key (`ref_`/`guide_`) used before QID keys, kept to recognise those entries. */
internal fun ExploreSharedPin.guideWishlistKey(): String =
    try {
      WishlistMonumentKey.forSharedGuide(ownerUid, monument.guideId)
    } catch (_: IllegalArgumentException) {
      legacyWishlistKey()
    }

/** Coordinate-grid key under which entries saved before the key migration are stored. */
internal fun ExploreSharedPin.legacyWishlistKey(): String =
    WishlistMonumentKey.fromCoordinates(monument.coordinates)

/** Every key one of [pins] may have been saved under, whatever the format. */
internal fun ExploreFriendPinGroup.wishlistKeys(): Set<String> =
    pins.flatMapTo(linkedSetOf()) {
      listOf(it.wishlistKey(), it.guideWishlistKey(), it.legacyWishlistKey())
    }

/** Holds the shared guides represented by one pin and its ordered avatar stack. */
internal data class ExploreFriendPinGroup(val pins: List<ExploreSharedPin>) {
  val first = pins.first()
  val ownerUids = pins.map { it.ownerUid }.distinct()
  val visibleOwnerUids = ownerUids.take(MAX_STACKED_AVATARS)
  val additionalOwnerCount = ownerUids.size - visibleOwnerUids.size
}

/**
 * Groups shared pins by Wikidata ID, or by normalized name and proximity when both IDs are absent.
 */
internal fun List<ExploreFriendMonuments>.groupFriendPins(): List<ExploreFriendPinGroup> {
  val groupsById = mutableMapOf<String, MutableList<ExploreSharedPin>>()
  val groupsWithoutIdByName = mutableMapOf<String, MutableList<MutableList<ExploreSharedPin>>>()
  val groups = mutableListOf<MutableList<ExploreSharedPin>>()
  val pins = flatMap { friend -> friend.monuments.map { ExploreSharedPin(friend.ownerUid, it) } }
  for (pin in pins.sortedWith(friendPinOrder)) {
    val monument = pin.monument
    val id = monument.wikidataId
    val group =
        if (id != null) {
          groupsById.getOrPut(id) { mutableListOf<ExploreSharedPin>().also(groups::add) }
        } else {
          val name =
              Normalizer.normalize(monument.name.trim().lowercase(Locale.ROOT), Normalizer.Form.NFC)
          val candidates = groupsWithoutIdByName.getOrPut(name) { mutableListOf() }
          // Compare against the group's stable anchor so a chain of nearby scans cannot extend it.
          candidates.firstOrNull {
            it.first().monument.coordinates.distanceTo(monument.coordinates) <= SAME_MONUMENT_METRES
          }
              ?: mutableListOf<ExploreSharedPin>().also {
                candidates.add(it)
                groups.add(it)
              }
        }
    group.add(pin)
  }
  return groups.map(::ExploreFriendPinGroup)
}

private val friendPinOrder =
    compareBy<ExploreSharedPin>(
        { it.monument.coordinates.latitude },
        { it.monument.coordinates.longitude },
        { it.ownerUid },
        { it.monument.guideId },
    )

private const val SAME_MONUMENT_METRES = 50.0
internal const val MAX_STACKED_AVATARS = 3
