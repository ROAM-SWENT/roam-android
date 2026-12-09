// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini 3.8 Flash <noreply@google.com>
// Co-authored-by: Mistral Vibe <vibe@mistral.ai>
package com.github.roamswent.roam.model.guide

import com.github.roamswent.roam.model.location.Coordinates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Test

class GuideTest {
  private val guide =
      Guide(
          id = "guide-id",
          photoBytes = byteArrayOf(1, 2, 3),
          monumentName = "Eiffel Tower",
          confidence = 0.92,
          history = "Built in 1889.",
          facts = listOf("330 meters tall"),
          culture = "A symbol of Paris.",
          location = Coordinates(48.8584, 2.2945),
          discoveryDate = 1_798_000_000_000,
      )

  @Test
  fun equalityAndHashCodeUsePhotoContentsAndAllGuideFields() {
    val equalGuide = guide.copy(photoBytes = byteArrayOf(1, 2, 3))

    assertNotSame(guide.photoBytes, equalGuide.photoBytes)
    assertEquals(guide, equalGuide)
    assertEquals(guide.hashCode(), equalGuide.hashCode())
  }

  @Test
  fun equalityRejectsNullAndDifferencesInEveryField() {
    assertNotEquals(guide, null)
    assertNotEquals(guide, guide.copy(id = "another-id"))
    assertNotEquals(guide, guide.copy(photoBytes = byteArrayOf(1, 2, 4)))
    assertNotEquals(guide, guide.copy(monumentName = "Colosseum"))
    assertNotEquals(guide, guide.copy(confidence = 0.91))
    assertNotEquals(guide, guide.copy(history = "Different history"))
    assertNotEquals(guide, guide.copy(facts = listOf("Different fact")))
    assertNotEquals(guide, guide.copy(culture = "Different culture"))
    assertNotEquals(guide, guide.copy(location = null))
    assertNotEquals(guide, guide.copy(discoveryDate = null))
    assertNotEquals(guide, guide.copy(isFavorite = true))
    assertNotEquals(guide, guide.copy(wikidataId = "Q243"))
    assertNotEquals(
        guide.copy(wikidataId = "Q243"),
        guide.copy(wikidataId = "Q244"),
    )
    assertNotEquals(
        guide,
        guide.copy(shareSettings = MonumentShareSettings(audience = ShareAudience.ALL_FRIENDS)),
    )
    assertNotEquals(
        guide,
        guide.copy(
            shareSettings = guide.shareSettings.copy(sharedWithUids = setOf("user-1")),
        ),
    )
    assertNotEquals(
        guide,
        guide.copy(
            shareSettings = guide.shareSettings.copy(dismissedByUids = setOf("user-2")),
        ),
    )
  }

  @Test
  fun newGuidesDefaultShareSettingsAndShareSettingsAffectsEqualityAndHashCode() {
    assertEquals(MonumentShareSettings(), guide.shareSettings)

    val changedAudience =
        guide.copy(shareSettings = guide.shareSettings.copy(audience = ShareAudience.ALL_FRIENDS))
    assertNotEquals(guide, changedAudience)
    assertNotEquals(guide.hashCode(), changedAudience.hashCode())

    val changedSharedWith =
        guide.copy(shareSettings = guide.shareSettings.copy(sharedWithUids = setOf("uid-1")))
    assertNotEquals(guide, changedSharedWith)
    assertNotEquals(guide.hashCode(), changedSharedWith.hashCode())

    val changedDismissedBy =
        guide.copy(shareSettings = guide.shareSettings.copy(dismissedByUids = setOf("uid-2")))
    assertNotEquals(guide, changedDismissedBy)
    assertNotEquals(guide.hashCode(), changedDismissedBy.hashCode())
  }

  @Test
  fun newGuidesAreNotFavoritesAndFavoriteChangesTheHashCode() {
    assertEquals(false, guide.isFavorite)
    assertNotEquals(guide.hashCode(), guide.copy(isFavorite = true).hashCode())
  }

  @Test
  fun guidesHaveNoWikidataIdByDefault() {
    assertNull(guide.wikidataId)
  }

  @Test
  fun wikidataIdParticipatesInEqualityAndHashCode() {
    val withQid = guide.copy(wikidataId = "Q243")
    val equalWithQid = withQid.copy(photoBytes = byteArrayOf(1, 2, 3))

    assertEquals(withQid, equalWithQid)
    assertEquals(withQid.hashCode(), equalWithQid.hashCode())
  }

  @Test
  fun languageParticipatesInEqualityAndHashCode() {
    assertNull(guide.language)

    val english = guide.copy(language = "en")
    val french = guide.copy(language = "fr")

    // null vs "en" vs "fr" are all distinct guides.
    assertNotEquals(guide, english)
    assertNotEquals(english, french)
    assertNotEquals(guide.hashCode(), english.hashCode())
    assertNotEquals(english.hashCode(), french.hashCode())

    val equalEnglish = english.copy(photoBytes = byteArrayOf(1, 2, 3))
    assertEquals(english, equalEnglish)
    assertEquals(english.hashCode(), equalEnglish.hashCode())
  }

  @Test
  fun hashCodeSupportsMissingOptionalFields() {
    val guideWithoutOptionalFields = guide.copy(location = null, discoveryDate = null)
    val equivalentGuide = guideWithoutOptionalFields.copy(photoBytes = byteArrayOf(1, 2, 3))

    assertEquals(guideWithoutOptionalFields, equivalentGuide)
    assertEquals(guideWithoutOptionalFields.hashCode(), equivalentGuide.hashCode())
  }
}
