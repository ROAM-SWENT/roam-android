// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import java.text.Normalizer
import java.util.Locale

internal data class ExploreSharedPin(val ownerUid: String, val monument: ExploreMonument) {
  val key = ownerUid to monument.guideId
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
