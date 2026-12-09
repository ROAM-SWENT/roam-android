// Co-authored-by: Mistral Vibe <vibe@mistral.ai>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
package com.github.roamswent.roam.model.tts

import com.github.roamswent.roam.model.ai.GuideMilestone
import com.github.roamswent.roam.model.ai.GuideSection
import com.github.roamswent.roam.model.ai.MonumentGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GuideSpeechFormatterTest {

  /** A minimal guide builder so each test overrides only the fields it exercises. */
  private fun guide(
      monumentName: String = "Eiffel Tower",
      history: String = "Built in 1889.",
      facts: List<String> = listOf("It grows taller in summer."),
      culture: String = "A symbol of Paris.",
      language: String = "en",
      sections: List<GuideSection> = listOf(GuideSection("Architecture", "An iron lattice.")),
      overview: String? = "An iron landmark.",
      timeline: List<GuideMilestone> = listOf(GuideMilestone(1889, "Opened.")),
  ): MonumentGuide =
      MonumentGuide(
          monumentName = monumentName,
          confidence = 0.92,
          history = history,
          facts = facts,
          culture = culture,
          language = language,
          sections = sections,
          interestCount = 1,
          overview = overview,
          timeline = timeline,
      )

  @Test
  fun assemblesTheGuideSectionsInReadingOrderWithoutDefaultTitles() {
    val chunks = GuideSpeechFormatter.format(guide())

    assertEquals(
        listOf(
            "Eiffel Tower",
            "An iron landmark.",
            "Built in 1889.",
            "It grows taller in summer.",
            "A symbol of Paris.",
            "Architecture",
            "An iron lattice.",
            "1889. Opened.",
        ),
        chunks,
    )
  }

  @Test
  fun customLabelsAnnounceEachSectionBeforeItsContent() {
    val labels =
        GuideSpeechLabels(
            historyTitle = "History:",
            factsTitle = "Facts:",
            cultureTitle = "Culture:",
            timelineTitle = "Timeline:",
            formatBceYear = { "BCE $it" },
        )

    val chunks = GuideSpeechFormatter.format(guide(), labels)

    assertEquals(
        listOf(
            "Eiffel Tower",
            "An iron landmark.",
            "History:",
            "Built in 1889.",
            "Facts:",
            "It grows taller in summer.",
            "Culture:",
            "A symbol of Paris.",
            "Architecture",
            "An iron lattice.",
            "Timeline:",
            "1889. Opened.",
        ),
        chunks,
    )
  }

  @Test
  fun stripsMarkdownMarkersHeadingsBulletsAndRepeatedSpaces() {
    val chunks =
        GuideSpeechFormatter.format(
            guide(
                monumentName = "# **Eiffel** `Tower`",
                overview = "## *An* _iron_   landmark",
                history = "- Built **in** 1889.\n* Second *line*\n• Third line",
                facts = listOf("It\tgrows   taller."),
                culture = "A *symbol* of Paris.",
                sections = listOf(GuideSection("### `Design`", "Not a quote, but **bold** works")),
                timeline = listOf(GuideMilestone(1889, "- Opened **to** the public.")),
            ),
        )

    assertEquals(
        listOf(
            "Eiffel Tower",
            "An iron landmark",
            "Built in 1889.",
            "Second line",
            "Third line",
            "It grows taller.",
            "A symbol of Paris.",
            "Design",
            "Not a quote, but bold works",
            "1889. Opened to the public.",
        ),
        chunks,
    )
  }

  @Test
  fun multiLineParagraphsProduceSeparateSegments() {
    val chunks =
        GuideSpeechFormatter.format(
            guide(
                history = "First line.\nSecond line.\n\n\nThird line after blanks.",
                facts = listOf("One fact.\nAnother fact."),
                sections = listOf(GuideSection("Architecture", "Line one.\nLine two.")),
            ),
        )

    assertEquals(
        listOf(
            "Eiffel Tower",
            "An iron landmark.",
            "First line.",
            "Second line.",
            "Third line after blanks.",
            "One fact.",
            "Another fact.",
            "A symbol of Paris.",
            "Architecture",
            "Line one.",
            "Line two.",
            "1889. Opened.",
        ),
        chunks,
    )
  }

  @Test
  fun multiLineTimelineEventFlattensIntoASingleSegment() {
    val chunks =
        GuideSpeechFormatter.format(
            guide(
                monumentName = "",
                history = "",
                facts = emptyList(),
                culture = "",
                sections = emptyList(),
                overview = null,
                timeline = listOf(GuideMilestone(1889, "Built in 1889.\nOpened to the public.")),
            ),
        )

    assertEquals(listOf("1889. Built in 1889. Opened to the public."), chunks)
  }

  @Test
  fun completelyBlankGuideFormatsToNoChunks() {
    val blank =
        guide(
            monumentName = "",
            history = "",
            facts = listOf(" ", ""),
            culture = "",
            sections = emptyList(),
            overview = " \n\t ",
            timeline = emptyList(),
        )

    assertEquals(emptyList<String>(), GuideSpeechFormatter.format(blank))
  }

  @Test
  fun sectionsMissingTitleOrContentAreSkippedEntirely() {
    val chunks =
        GuideSpeechFormatter.format(
            guide(
                sections =
                    listOf(
                        GuideSection("Only a title", ""),
                        GuideSection("Only a title", " \n\t "),
                        GuideSection("", "Only content"),
                        GuideSection("   ", "Only content"),
                        GuideSection("Real title", "Real content"),
                    ),
            ),
        )

    assertEquals(
        listOf(
            "Eiffel Tower",
            "An iron landmark.",
            "Built in 1889.",
            "It grows taller in summer.",
            "A symbol of Paris.",
            "Real title",
            "Real content",
            "1889. Opened.",
        ),
        chunks,
    )
  }

  @Test
  fun blankSectionsDoNotAnnounceTheirTitle() {
    val labels = GuideSpeechLabels(historyTitle = "History:", cultureTitle = "Culture:")

    // The blank culture is skipped together with its title; the history is still announced.
    val chunks = GuideSpeechFormatter.format(guide(culture = " \n "), labels)

    assertEquals(
        listOf(
            "Eiffel Tower",
            "An iron landmark.",
            "History:",
            "Built in 1889.",
            "It grows taller in summer.",
            "Architecture",
            "An iron lattice.",
            "1889. Opened.",
        ),
        chunks,
    )
  }

  @Test
  fun blankFactsAndTimelineMilestonesAreSkipped() {
    val chunks =
        GuideSpeechFormatter.format(
            guide(
                facts = listOf(" ", "", "A real fact."),
                timeline =
                    listOf(
                        GuideMilestone(1900, ""),
                        GuideMilestone(1910, " \n "),
                        GuideMilestone(1889, "Opened."),
                    ),
            ),
        )

    assertEquals(
        listOf(
            "Eiffel Tower",
            "An iron landmark.",
            "Built in 1889.",
            "A real fact.",
            "A symbol of Paris.",
            "Architecture",
            "An iron lattice.",
            "1889. Opened.",
        ),
        chunks,
    )
  }

  @Test
  fun blankTimelineDoesNotAnnounceItsTitle() {
    val labels = GuideSpeechLabels(timelineTitle = "Timeline:")

    val withoutTimeline = GuideSpeechFormatter.format(guide(timeline = emptyList()), labels)

    assertEquals(
        listOf(
            "Eiffel Tower",
            "An iron landmark.",
            "Built in 1889.",
            "It grows taller in summer.",
            "A symbol of Paris.",
            "Architecture",
            "An iron lattice.",
        ),
        withoutTimeline,
    )
  }

  @Test
  fun timelineSortsChronologicallyAndFormatsYears() {
    val chunks =
        GuideSpeechFormatter.format(
            guide(
                timeline =
                    listOf(
                        GuideMilestone(1889, "The tower opens."),
                        GuideMilestone(-447, "Construction begins."),
                        GuideMilestone(0, "A year zero event."),
                    ),
            ),
        )

    assertEquals(
        listOf(
            "Eiffel Tower",
            "An iron landmark.",
            "Built in 1889.",
            "It grows taller in summer.",
            "A symbol of Paris.",
            "Architecture",
            "An iron lattice.",
            "447 BCE. Construction begins.",
            "0. A year zero event.",
            "1889. The tower opens.",
        ),
        chunks,
    )
  }

  @Test
  fun bceYearsUseTheInjectedLabelFormat() {
    val labels = GuideSpeechLabels(formatBceYear = { "av. J.-C. $it" })

    val chunks =
        GuideSpeechFormatter.format(
            guide(timeline = listOf(GuideMilestone(-447, "Construction begins."))),
            labels,
        )

    assertEquals(
        listOf(
            "Eiffel Tower",
            "An iron landmark.",
            "Built in 1889.",
            "It grows taller in summer.",
            "A symbol of Paris.",
            "Architecture",
            "An iron lattice.",
            "av. J.-C. 447. Construction begins.",
        ),
        chunks,
    )
  }

  @Test
  fun packsSentencesIntoChunksUpToTheChunkLimit() {
    val text = "Sentence one. Sentence two. Sentence three."

    val chunks =
        GuideSpeechFormatter.format(
            guide(
                monumentName = "",
                history = "",
                facts = emptyList(),
                culture = "",
                sections = emptyList(),
                overview = text,
                timeline = emptyList(),
            ),
            maxChunkLength = 30,
        )

    assertEquals(listOf("Sentence one. Sentence two.", "Sentence three."), chunks)
  }

  @Test
  fun splitsOverlongSentencesAtWordBoundaries() {
    val chunks =
        GuideSpeechFormatter.format(
            guide(
                monumentName = "",
                history = "",
                facts = emptyList(),
                culture = "",
                sections = emptyList(),
                overview = "AAAA BBBB CCCC DDDD",
                timeline = emptyList(),
            ),
            maxChunkLength = 10,
        )

    assertEquals(listOf("AAAA BBBB", "CCCC DDDD"), chunks)
  }

  @Test
  fun keepsShortSentencesWholeWhenAnotherSentenceForcesWordSplitting() {
    val chunks =
        GuideSpeechFormatter.format(
            guide(
                monumentName = "",
                history = "",
                facts = emptyList(),
                culture = "",
                sections = emptyList(),
                overview = "Short sentence. WWWWWWWWWWWWWWWWWWWW",
                timeline = emptyList(),
            ),
            maxChunkLength = 15,
        )

    // The short sentence stays whole; the 20-character sentence is hard-split at the limit.
    assertEquals(listOf("Short sentence.", "W".repeat(15), "WWWWW"), chunks)
  }

  @Test
  fun hardSplitsAnOverlongSingleTokenAtTheChunkLimit() {
    val chunks =
        GuideSpeechFormatter.format(
            guide(
                monumentName = "ABCDEFGHIJ",
                history = "",
                facts = emptyList(),
                culture = "",
                sections = emptyList(),
                overview = null,
                timeline = emptyList(),
            ),
            maxChunkLength = 4,
        )

    assertEquals(listOf("ABCD", "EFGH", "IJ"), chunks)
  }

  @Test
  fun rejectsNonPositiveMaxChunkLength() {
    assertThrows(IllegalArgumentException::class.java) {
      GuideSpeechFormatter.format(guide(), maxChunkLength = 0)
    }
    assertThrows(IllegalArgumentException::class.java) {
      GuideSpeechFormatter.format(guide(), maxChunkLength = -1)
    }
  }

  @Test
  fun stripsIndentedHeadingsExtendedListMarkersAndDropsEmptyMarkerLines() {
    val chunks =
        GuideSpeechFormatter.format(
            guide(
                monumentName = "  ## Architecture",
                overview = "- First\n  - Nested\n  + Plus\n  * Star\n  • Dot",
                history = "1. One\n  2) Two\n10. Ten\n  ##   \n  -   \nKept line.",
                facts = emptyList(),
                culture = "",
                sections = emptyList(),
                timeline = emptyList(),
            ),
        )

    assertEquals(
        listOf(
            "Architecture",
            "First",
            "Nested",
            "Plus",
            "Star",
            "Dot",
            "One",
            "Two",
            "Ten",
            "Kept line.",
        ),
        chunks,
    )
  }

  @Test
  fun preservesFrenchDottedAbbreviationsWhenSplittingSentences() {
    val chunks =
        GuideSpeechFormatter.format(
            guide(
                monumentName = "",
                overview = "Fondée en 52 av. J.-C. La ville prospère.",
                history = "",
                facts = emptyList(),
                culture = "",
                language = "fr",
                sections = emptyList(),
                timeline = emptyList(),
            ),
            maxChunkLength = 25,
        )

    assertEquals(listOf("Fondée en 52 av. J.-C.", "La ville prospère."), chunks)
  }

  @Test
  fun splitsCjkSentencesAndFallsBackToDefaultLocaleWhenLanguageIsBlank() {
    val jaChunks =
        GuideSpeechFormatter.format(
            guide(
                monumentName = "",
                overview = "東京タワーは高いです。夜のライトアップが美しいです。",
                history = "",
                facts = emptyList(),
                culture = "",
                language = "ja",
                sections = emptyList(),
                timeline = emptyList(),
            ),
            maxChunkLength = 15,
        )
    assertEquals(listOf("東京タワーは高いです。", "夜のライトアップが美しいです。"), jaChunks)

    val defaultLocaleChunks =
        GuideSpeechFormatter.format(
            guide(
                monumentName = "",
                overview = "First sentence here. Second sentence here.",
                history = "",
                facts = emptyList(),
                culture = "",
                language = "",
                sections = emptyList(),
                timeline = emptyList(),
            ),
            maxChunkLength = 25,
        )
    assertEquals(listOf("First sentence here.", "Second sentence here."), defaultLocaleChunks)
  }
}
