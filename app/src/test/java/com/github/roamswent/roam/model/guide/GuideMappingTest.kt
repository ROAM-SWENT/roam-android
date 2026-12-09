// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Mistral Vibe <vibe@mistral.ai>
package com.github.roamswent.roam.model.guide

import com.github.roamswent.roam.model.ai.GuideMilestone
import com.github.roamswent.roam.model.ai.GuideSection
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.location.Coordinates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuideMappingTest {

  private val monumentGuide =
      MonumentGuide(
          monumentName = "Eiffel Tower",
          confidence = 0.92,
          history = "Built in 1889.",
          facts = listOf("It grows taller in summer."),
          culture = "A symbol of Paris.",
          language = "fr",
          sections = listOf(GuideSection("Architecture", "A detailed paragraph.")),
          interestCount = 1,
          overview = "An iron landmark.",
          timeline = listOf(GuideMilestone(1889, "Opened.")),
          location = Coordinates(48.85837, 2.29448),
      )

  @Test
  fun copiesGuideContentIdPhotoAndDate() {
    val photo = byteArrayOf(1, 2, 3)

    val saved =
        monumentGuide.toSavedGuide(
            id = "guide-id",
            photoBytes = photo,
            discoveryDate = 1_700_000_000_000L,
            location = null,
        )

    assertEquals(
        Guide(
            id = "guide-id",
            photoBytes = byteArrayOf(1, 2, 3),
            monumentName = "Eiffel Tower",
            confidence = 0.92,
            history = "Built in 1889.",
            facts = listOf("It grows taller in summer."),
            culture = "A symbol of Paris.",
            sections = listOf(GuideSection("Architecture", "A detailed paragraph.")),
            interestCount = 1,
            overview = "An iron landmark.",
            timeline = listOf(GuideMilestone(1889, "Opened.")),
            location = null,
            discoveryDate = 1_700_000_000_000L,
            isFavorite = false,
            language = "fr",
        ),
        saved,
    )
  }

  @Test
  fun scanLocationIsNotCopiedImplicitly() {
    val saved = monumentGuide.toSavedGuide("guide-id", byteArrayOf(1), 0L, location = null)

    assertNull(saved.location)
    // The discovery keeps its scan location for a later Explore opt-in.
    assertEquals(Coordinates(48.85837, 2.29448), monumentGuide.location)
  }

  @Test
  fun usesTheLocationTheCallerChooses() {
    val location = Coordinates(48.85837, 2.29448)

    val saved = monumentGuide.toSavedGuide("guide-id", byteArrayOf(1), 0L, location = location)

    assertEquals(location, saved.location)
  }

  @Test
  fun savedGuideMapsBackToTheContentShownOnTheDetailScreen() {
    val saved =
        monumentGuide.toSavedGuide(
            id = "guide-1",
            photoBytes = byteArrayOf(1, 2, 3),
            discoveryDate = 0L,
            location = monumentGuide.location,
        )

    // The guide language is preserved, so the detail screen shows the guide as generated.
    assertEquals(monumentGuide, saved.toMonumentGuide())
  }

  @Test
  fun blankOrWhitespaceGuideLanguageIsSavedAsNull() {
    listOf("", " ", "\t\n").forEach { language ->
      val saved =
          monumentGuide.copy(language = language).toSavedGuide("guide-id", byteArrayOf(1), 0L, null)

      assertNull("expected null language for \"$language\"", saved.language)
    }
  }

  @Test
  fun legacySavedGuideWithoutLanguageMapsBackToAnEmptyGuideLanguage() {
    val saved = monumentGuide.copy(language = "").toSavedGuide("guide-id", byteArrayOf(1), 0L, null)

    assertEquals("", saved.toMonumentGuide().language)
  }

  @Test
  fun monumentLocationSurvivesSavingAndMappingBack() {
    val landmark = Coordinates(48.85826, 2.29450)
    val withLandmark = monumentGuide.copy(monumentLocation = landmark)

    val saved = withLandmark.toSavedGuide("guide-id", byteArrayOf(1), 0L, location = null)

    // The monument's position is kept even though the guide is not put on Explore.
    assertEquals(landmark, saved.monumentLocation)
    assertNull(saved.location)
    assertEquals(landmark, saved.toMonumentGuide().monumentLocation)
  }

  @Test
  fun wikidataIdSurvivesSavingAndMappingBack() {
    val withQid = monumentGuide.copy(wikidataId = "Q243")

    val saved = withQid.toSavedGuide("guide-id", byteArrayOf(1), 0L, location = null)

    assertEquals("Q243", saved.wikidataId)
    assertEquals("Q243", saved.toMonumentGuide().wikidataId)
  }

  @Test
  fun guidesWithoutWikidataIdStayWithoutOne() {
    val saved = monumentGuide.toSavedGuide("guide-id", byteArrayOf(1), 0L, location = null)

    assertNull(saved.wikidataId)
    assertNull(saved.toMonumentGuide().wikidataId)
  }
}
