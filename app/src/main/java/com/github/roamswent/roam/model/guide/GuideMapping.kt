// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Mistral Vibe <vibe@mistral.ai>
package com.github.roamswent.roam.model.guide

import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.location.Coordinates

/**
 * Builds the [Guide] to save for this discovery under [id], with its [photoBytes] and
 * [discoveryDate] (Unix epoch milliseconds). The guide starts as not favourite. A blank guide
 * language is saved as null, so legacy documents stay without the field.
 *
 * The scan location is deliberately not copied: a saved guide is on Explore only when its location
 * is set, so the caller passes [location] explicitly, `null` to keep the guide off Explore.
 */
fun MonumentGuide.toSavedGuide(
    id: String,
    photoBytes: ByteArray,
    discoveryDate: Long,
    location: Coordinates?,
    sharingEligibility: SharingEligibility = SharingEligibility.UNKNOWN,
): Guide =
    Guide(
        id = id,
        photoBytes = photoBytes,
        monumentName = monumentName,
        confidence = confidence,
        history = history,
        facts = facts,
        culture = culture,
        sections = sections,
        interestCount = interestCount,
        overview = overview,
        timeline = timeline,
        monumentLocation = monumentLocation,
        location = location,
        discoveryDate = discoveryDate,
        sharingEligibility = sharingEligibility,
        wikidataId = wikidataId,
        language = language.trim().takeIf { it.isNotEmpty() },
    )

/**
 * Builds the [MonumentGuide] the detail screen shows for this saved guide. The saved guide language
 * is passed through as-is, empty when the guide is a legacy one without one. The photo is passed to
 * the screen separately from [Guide.photoBytes].
 */
fun Guide.toMonumentGuide(): MonumentGuide =
    MonumentGuide(
        monumentName = monumentName,
        confidence = confidence,
        history = history,
        facts = facts,
        culture = culture,
        language = language.orEmpty(),
        sections = sections,
        interestCount = interestCount,
        overview = overview,
        timeline = timeline,
        monumentLocation = monumentLocation,
        location = location,
        wikidataId = wikidataId,
    )
