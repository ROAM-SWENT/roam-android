// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.showcase

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.GuideFirestoreMapper

/**
 * The guides a showcase lets its audience read, independently of monument sharing. When the owner
 * shows their guides, each showcased guide is copied next to the showcase selection, and whoever
 * can see the showcase can read the copy. The copy keeps only what the guide screen shows: never
 * the guide's location, favourite flag or sharing state.
 */
internal object ShowcasedGuides {
  /** Subcollection of the showcase selection document that holds one copy per guide. */
  const val COLLECTION = "guides"

  /** Field of the showcase selection document: whether its guides can be read. */
  const val SHARE_GUIDES_FIELD = "shareGuides"

  /** The guide fields a copy keeps. The Firestore rules allow exactly these. */
  private val COPIED_FIELDS =
      setOf(
          "photo",
          "monumentName",
          "confidence",
          "history",
          "facts",
          "culture",
          "sections",
          "interestCount",
          "overview",
          "timeline",
          "discoveryDate",
          "wikidataId",
          "language",
      )

  /** The fields of the copy of [guide]. */
  fun toFields(guide: Guide): Map<String, Any> =
      GuideFirestoreMapper.toFields(guide).filterKeys(COPIED_FIELDS::contains)

  /** Reads the copy of guide [id] from its [fields]. */
  fun fromFields(id: String, fields: Map<String, Any>): Guide =
      GuideFirestoreMapper.fromFields(id, fields)
}
