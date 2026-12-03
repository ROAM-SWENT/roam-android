// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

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

/** Groups shared pins by Wikidata ID, keeping each unidentified guide in its own group. */
internal fun List<ExploreFriendMonuments>.groupFriendPins(): List<ExploreFriendPinGroup> {
  val groupsById = mutableMapOf<String, MutableList<ExploreSharedPin>>()
  val groups = mutableListOf<MutableList<ExploreSharedPin>>()
  val pins = flatMap { friend -> friend.monuments.map { ExploreSharedPin(friend.ownerUid, it) } }
  for (pin in pins.sortedWith(friendPinOrder)) {
    val id = pin.monument.wikidataId
    val group =
        if (id == null) mutableListOf<ExploreSharedPin>().also(groups::add)
        else groupsById.getOrPut(id) { mutableListOf<ExploreSharedPin>().also(groups::add) }
    group.add(pin)
  }
  return groups.map(::ExploreFriendPinGroup)
}

/** Counts each Wikidata ID once and each unidentified shared guide separately. */
internal fun List<ExploreFriendMonuments>.countDistinctSharedMonuments(): Int {
  val ids = flatMap { friend -> friend.monuments.map { it.wikidataId } }
  return ids.filterNotNull().toSet().size + ids.count { it == null }
}

private val friendPinOrder =
    compareBy<ExploreSharedPin>(
        { it.monument.coordinates.latitude },
        { it.monument.coordinates.longitude },
        { it.ownerUid },
        { it.monument.guideId },
    )

internal const val MAX_STACKED_AVATARS = 3
