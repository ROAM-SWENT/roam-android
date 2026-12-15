// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import com.github.roamswent.roam.model.monument.WikidataId
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import java.text.Normalizer
import java.util.Locale

/** A visible scan. A null owner identifies a guide from the signed-in user's collection. */
internal sealed interface ExploreMonumentPin {
  val ownerUid: String?
  val monument: ExploreMonument
  val key: Pair<String?, String>
    get() = ownerUid to monument.guideId
}

/** A pin for a guide saved in the signed-in user's collection. */
internal data class ExplorePersonalPin(override val monument: ExploreMonument) :
    ExploreMonumentPin {
  override val ownerUid: String? = null
}

/** A pin for a guide shared by a friend. */
internal data class ExploreSharedPin(
    override val ownerUid: String,
    override val monument: ExploreMonument,
) : ExploreMonumentPin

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

/** Every key one of the shared guides may have been saved under, whatever the format. */
internal fun ExploreMonumentPinGroup.wishlistKeys(): Set<String> =
    sharedPins.flatMapTo(linkedSetOf()) {
      listOf(it.wishlistKey(), it.guideWishlistKey(), it.legacyWishlistKey())
    }

/** Holds matching scans in display order, with any personal scans first. */
internal data class ExploreMonumentPinGroup(val pins: List<ExploreMonumentPin>) {
  val first = pins.first()
  val hasPersonal = first is ExplorePersonalPin
  val sharedPins = pins.filterIsInstance<ExploreSharedPin>()
  val ownerUids = pins.map { it.ownerUid }.distinct()
  val visibleOwnerUids = ownerUids.take(MAX_STACKED_AVATARS)
  val additionalOwnerCount = ownerUids.size - visibleOwnerUids.size
}

/**
 * Groups scans by Wikidata ID. A scan without an ID joins a known group only when its name and
 * position identify a single candidate. Remaining scans use legacy name-and-distance grouping.
 */
internal fun List<ExploreFriendMonuments>.groupMonumentPins(
    personal: List<ExploreMonument> = emptyList()
): List<ExploreMonumentPinGroup> {
  val groupsById = mutableMapOf<String, MutableList<ExploreMonumentPin>>()
  val groupsWithoutIdByName = mutableMapOf<String, MutableList<MutableList<ExploreMonumentPin>>>()
  val groups = mutableListOf<MutableList<ExploreMonumentPin>>()
  val pins =
      personal.map(::ExplorePersonalPin) +
          flatMap { friend -> friend.monuments.map { ExploreSharedPin(friend.ownerUid, it) } }
  val identifiedByName =
      pins.filter { it.monument.wikidataId != null }.groupBy { normalizedMapName(it.monument.name) }
  for (pin in pins.sortedWith(monumentPinOrder)) {
    val monument = pin.monument
    val name = normalizedMapName(monument.name)
    val id =
        monument.wikidataId
            ?: identifiedByName[name]
                .orEmpty()
                .filter { monument.matchesMapMonument(it.monument) }
                .mapNotNull { it.monument.wikidataId }
                .distinct()
                .singleOrNull()
    val group =
        if (id != null) {
          groupsById.getOrPut(id) { mutableListOf<ExploreMonumentPin>().also(groups::add) }
        } else {
          val candidates = groupsWithoutIdByName.getOrPut(name) { mutableListOf() }
          // Compare against the group's stable anchor so a chain of nearby scans cannot extend it.
          candidates.firstOrNull {
            it.first().monument.coordinates.distanceTo(monument.coordinates) <= SAME_MONUMENT_METRES
          }
              ?: mutableListOf<ExploreMonumentPin>().also {
                candidates.add(it)
                groups.add(it)
              }
        }
    group.add(pin)
  }
  return groups.map(::ExploreMonumentPinGroup)
}

private val monumentPinOrder =
    compareBy<ExploreMonumentPin>(
        { it.ownerUid != null },
        { it.monument.coordinates.latitude },
        { it.monument.coordinates.longitude },
        { it.ownerUid },
        { it.monument.guideId },
    )

private const val SAME_MONUMENT_METRES = 50.0
internal const val MAX_STACKED_AVATARS = 3

/** Matches marker identities across sources, including older entries without a Wikidata ID. */
internal fun ExploreMonument.matchesMapMonument(other: ExploreMonument): Boolean =
    if (wikidataId != null && other.wikidataId != null) wikidataId == other.wikidataId
    else
        normalizedMapName(name) == normalizedMapName(other.name) &&
            coordinates.distanceTo(other.coordinates) <= SAME_MONUMENT_METRES

internal fun normalizedMapName(name: String): String =
    Normalizer.normalize(name.trim().lowercase(Locale.ROOT), Normalizer.Form.NFC)
