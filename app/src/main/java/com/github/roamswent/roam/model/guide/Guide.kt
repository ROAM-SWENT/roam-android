// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini 3.8 Flash <noreply@google.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Mistral Vibe <vibe@mistral.ai>
package com.github.roamswent.roam.model.guide

import com.github.roamswent.roam.model.ai.GuideMilestone
import com.github.roamswent.roam.model.ai.GuideSection
import com.github.roamswent.roam.model.location.Coordinates

/** A saved guide, including the photo and all information shown on the detail screen. */
data class Guide(
    val id: String = "",
    val photoBytes: ByteArray,
    val monumentName: String,
    val confidence: Double,
    val history: String,
    val facts: List<String>,
    val culture: String,
    val sections: List<GuideSection> = emptyList(),
    val interestCount: Int = 0,
    /** Coordinates where the guide was discovered, if location was available. */
    val location: Coordinates? = null,
    /** Discovery time as Unix epoch milliseconds; null if not available. */
    val discoveryDate: Long? = System.currentTimeMillis(),
    /** Whether the user marked this guide as a favourite. */
    val isFavorite: Boolean = false,
    val shareSettings: MonumentShareSettings = MonumentShareSettings(),
    /** Whether this guide may be shared, or [SharingEligibility.UNKNOWN] for legacy guides. */
    val sharingEligibility: SharingEligibility = SharingEligibility.UNKNOWN,
    val overview: String? = null,
    val timeline: List<GuideMilestone> = emptyList(),
    /**
     * The monument's Wikidata QID from the AI, such as `Q243`, or null for guides without a valid
     * one, including every guide saved before this field existed. Only its format is validated, so
     * it may still name the wrong item.
     */
    val wikidataId: String? = null,
    /**
     * The BCP-47 language tag the AI generated this guide in, such as `en-US`, or null for legacy
     * guides saved before this field existed.
     */
    val language: String? = null,
    /**
     * Where the monument itself stands, according to the AI, or null when it gave no trustworthy
     * position or for guides saved before this field existed. Unlike [location], it never says
     * where the user was.
     */
    val monumentLocation: Coordinates? = null,
    /**
     * Server-resolved canonical city key (e.g., `"lausanne|switzerland"`), read-only from Firestore
     * and never written by the client. Null when not yet resolved or when the guide has no
     * location.
     */
    val resolvedCityKey: String? = null,
) {
  override fun equals(other: Any?): Boolean =
      other is Guide &&
          id == other.id &&
          photoBytes.contentEquals(other.photoBytes) &&
          monumentName == other.monumentName &&
          confidence == other.confidence &&
          history == other.history &&
          facts == other.facts &&
          culture == other.culture &&
          sections == other.sections &&
          interestCount == other.interestCount &&
          location == other.location &&
          discoveryDate == other.discoveryDate &&
          isFavorite == other.isFavorite &&
          shareSettings == other.shareSettings &&
          sharingEligibility == other.sharingEligibility &&
          overview == other.overview &&
          timeline == other.timeline &&
          wikidataId == other.wikidataId &&
          language == other.language &&
          monumentLocation == other.monumentLocation &&
          resolvedCityKey == other.resolvedCityKey

  override fun hashCode(): Int {
    var result = id.hashCode()
    result = 31 * result + photoBytes.contentHashCode()
    result = 31 * result + monumentName.hashCode()
    result = 31 * result + confidence.hashCode()
    result = 31 * result + history.hashCode()
    result = 31 * result + facts.hashCode()
    result = 31 * result + culture.hashCode()
    result = 31 * result + sections.hashCode()
    result = 31 * result + interestCount
    result = 31 * result + (location?.hashCode() ?: 0)
    result = 31 * result + (discoveryDate?.hashCode() ?: 0)
    result = 31 * result + isFavorite.hashCode()
    result = 31 * result + shareSettings.hashCode()
    result = 31 * result + sharingEligibility.hashCode()
    result = 31 * result + (overview?.hashCode() ?: 0)
    result = 31 * result + timeline.hashCode()
    result = 31 * result + (wikidataId?.hashCode() ?: 0)
    result = 31 * result + (language?.hashCode() ?: 0)
    result = 31 * result + (monumentLocation?.hashCode() ?: 0)
    result = 31 * result + (resolvedCityKey?.hashCode() ?: 0)
    return result
  }
}
