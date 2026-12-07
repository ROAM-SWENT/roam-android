// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.location.Coordinates

/** A saved monument shown on the Explore map, holding only the data the map needs. */
data class ExploreMonument(
    /** Identifier of the saved guide this monument comes from. */
    val guideId: String,
    /** Monument name, used as the marker title. */
    val name: String,
    /** Where the marker is placed. */
    val coordinates: Coordinates,
    /** The saved guide's history, shown in the monument preview. */
    val description: String = "",
    /** Existing photo shown when the monument marker is selected. */
    val photoBytes: ByteArray = ByteArray(0),
    /** The guide's Wikidata identity, when the scan supplied one. */
    val wikidataId: String? = null,
    /** General description shown before the history in the expanded personal preview. */
    val overview: String? = null,
    /** The saved scan time in epoch milliseconds, when available. */
    val scanDate: Long? = null,
) {
  /**
   * Changes to position, label, or Wikidata identity invalidate derived map state. Overview,
   * history, photo, and scan date are display payload and do not affect marker-list change
   * detection.
   */
  override fun equals(other: Any?): Boolean =
      other is ExploreMonument &&
          guideId == other.guideId &&
          name == other.name &&
          coordinates == other.coordinates &&
          wikidataId == other.wikidataId

  override fun hashCode(): Int {
    var result = guideId.hashCode()
    result = 31 * result + name.hashCode()
    result = 31 * result + coordinates.hashCode()
    result = 31 * result + (wikidataId?.hashCode() ?: 0)
    return result
  }
}

/**
 * Keeps the guides that are on Explore, which are the ones with a location, in their original
 * order. Guides without a location stay in the collection only.
 */
fun List<Guide>.toExploreMonuments(): List<ExploreMonument> = mapNotNull { guide ->
  guide.location?.let {
    ExploreMonument(
        guideId = guide.id,
        name = guide.monumentName,
        description = guide.history,
        photoBytes = guide.photoBytes,
        coordinates = it,
        wikidataId = guide.wikidataId,
        overview = guide.overview,
        scanDate = guide.discoveryDate,
    )
  }
}
