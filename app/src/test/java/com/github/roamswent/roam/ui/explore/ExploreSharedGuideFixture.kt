// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.model.location.Coordinates

/** Creates a guide visible to all of its owner's friends. */
internal fun sharedExploreGuide(
    id: String,
    location: Coordinates?,
    name: String = id,
    history: String = "",
    discoveryDate: Long? = null,
): Guide =
    Guide(
        id = id,
        photoBytes = byteArrayOf(),
        monumentName = name,
        confidence = 1.0,
        history = history,
        facts = emptyList(),
        culture = "",
        location = location,
        discoveryDate = discoveryDate,
        shareSettings = MonumentShareSettings(audience = ShareAudience.ALL_FRIENDS),
    )
