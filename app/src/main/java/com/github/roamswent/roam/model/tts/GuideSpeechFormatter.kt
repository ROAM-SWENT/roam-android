// Co-authored-by: Mistral Vibe <vibe@mistral.ai>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
package com.github.roamswent.roam.model.tts

import com.github.roamswent.roam.model.ai.MonumentGuide
import java.text.BreakIterator
import java.util.Locale

/**
 * Localized labels and formats injected into [GuideSpeechFormatter.format], so the formatter stays
 * pure Kotlin while the spoken section announcements match the app language.
 */
data class GuideSpeechLabels(
    /** Spoken before the guide's history, or null to announce nothing. */
    val historyTitle: String? = null,
    /** Spoken before the guide's facts, or null to announce nothing. */
    val factsTitle: String? = null,
    /** Spoken before the guide's culture, or null to announce nothing. */
    val cultureTitle: String? = null,
    /** Spoken before the guide's timeline, or null to announce nothing. */
    val timelineTitle: String? = null,
    /** Formats the positive year count of a BCE year for speech, such as `44 BCE`. */
    val formatBceYear: (Int) -> String = { "$it BCE" },
)

/**
 * Formats a [MonumentGuide] into plain-text speech chunks for a text-to-speech engine.
 *
 * Markdown headings, list markers and inline emphasis are stripped. Ordinary guide content is
 * segmented by non-blank line so the engine pauses between lines instead of running them together,
 * whereas timeline content is segmented by milestone (joining multi-line event text into one
 * milestone segment). Segments longer than the chunk limit are split on locale-aware sentence
 * boundaries, then word boundaries, so every chunk fits a speech engine's input limit.
 */
object GuideSpeechFormatter {

  /**
   * Default chunk length, deliberately far below Android's `TextToSpeech.getMaxSpeechInputLength()`
   * (~4000 characters) so a chunk always fits.
   */
  const val DEFAULT_MAX_CHUNK_LENGTH: Int = 500

  private val heading = Regex("^#{1,6}\\s+")
  private val listPrefix = Regex("^(?:[-*+\\u2022]|\\d+[.)])\\s+")
  private val bold = Regex("\\*\\*(.+?)\\*\\*")
  private val italicStar = Regex("\\*(.+?)\\*")
  private val italicUnderscore = Regex("_(.+?)_")
  private val code = Regex("`([^`]*)`")
  private val repeatedSpaces = Regex("[ \\t]+")
  private val whitespace = Regex("\\s+")

  /**
   * Formats [guide] into speech chunks in the order the detail screen shows its content.
   *
   * [labels] supplies the localized section announcements and BCE year format; [maxChunkLength]
   * bounds each chunk's character count.
   *
   * @param guide the guide whose content is spoken.
   * @param labels localized announcements injected before each section.
   * @param maxChunkLength maximum number of characters per chunk.
   * @return the speech chunks, in reading order, or an empty list when the guide has no content.
   * @throws IllegalArgumentException if [maxChunkLength] is not positive.
   */
  fun format(
      guide: MonumentGuide,
      labels: GuideSpeechLabels = GuideSpeechLabels(),
      maxChunkLength: Int = DEFAULT_MAX_CHUNK_LENGTH,
  ): List<String> {
    require(maxChunkLength > 0)
    val locale =
        guide.language.trim().takeIf { it.isNotEmpty() }?.let(Locale::forLanguageTag)
            ?: Locale.getDefault()
    return segments(guide, labels)
        .flatMap { segment -> chunkText(segment, maxChunkLength, locale) }
        .filter { chunk -> chunk.isNotBlank() }
  }

  /** Assembles the guide's non-blank cleaned lines in exact screen reading order. */
  private fun segments(guide: MonumentGuide, labels: GuideSpeechLabels): List<String> {
    val result = mutableListOf<String>()
    result += speechLines(guide.monumentName)
    result += speechLines(guide.overview)
    result += titled(speechLines(guide.history), labels.historyTitle)
    result += titled(guide.facts.flatMap(::speechLines), labels.factsTitle)
    result += titled(speechLines(guide.culture), labels.cultureTitle)
    guide.sections.forEach { section ->
      val titleLines = speechLines(section.title)
      val contentLines = speechLines(section.content)
      if (titleLines.isNotEmpty() && contentLines.isNotEmpty()) {
        result += titleLines
        result += contentLines
      }
    }
    result += titled(timelineLines(guide, labels), labels.timelineTitle)
    return result
  }

  /** Prepends the cleaned [title] lines before [body], or nothing when [body] is empty. */
  private fun titled(body: List<String>, title: String?): List<String> =
      if (body.isEmpty()) emptyList() else speechLines(title) + body

  /** Formats the timeline sorted by ascending year, one segment per milestone. */
  private fun timelineLines(guide: MonumentGuide, labels: GuideSpeechLabels): List<String> =
      guide.timeline
          .sortedBy { milestone -> milestone.year }
          .mapNotNull { milestone ->
            val event = speechLines(milestone.event).joinToString(" ")
            if (event.isEmpty()) return@mapNotNull null
            "${yearText(milestone.year, labels)}. $event"
          }

  /** Renders a timeline year: BCE years via [GuideSpeechLabels.formatBceYear], others as-is. */
  private fun yearText(year: Int, labels: GuideSpeechLabels): String =
      if (year < 0) labels.formatBceYear(-year) else year.toString()

  /**
   * Cleans one text field into non-blank lines: each line is a segment break, so the engine pauses
   * between lines. Leading whitespace is trimmed before stripping Markdown headings and unordered
   * or ordered list markers, inline markers are unwrapped, and runs of spaces or tabs collapse to
   * one space.
   */
  private fun speechLines(raw: String?): List<String> =
      raw.orEmpty()
          .lines()
          .map { line ->
            line
                .trimStart()
                .replace(heading, "")
                .replace(listPrefix, "")
                .replace(bold, "$1")
                .replace(italicStar, "$1")
                .replace(italicUnderscore, "$1")
                .replace(code, "$1")
                .replace(repeatedSpaces, " ")
                .trim()
          }
          .filter { line -> line.isNotEmpty() }

  /**
   * Splits [text] into chunks of at most [maxChunkLength] characters, first on locale-aware
   * sentence boundaries, then on word boundaries for sentences that are still too long.
   */
  private fun chunkText(text: String, maxChunkLength: Int, locale: Locale): List<String> {
    if (text.length <= maxChunkLength) return listOf(text)
    val sentences = splitSentences(text, locale)
    val units =
        if (sentences.all { sentence -> sentence.length <= maxChunkLength }) {
          sentences
        } else {
          sentences.flatMap { sentence ->
            if (sentence.length <= maxChunkLength) listOf(sentence)
            else sentence.split(whitespace).filter { word -> word.isNotBlank() }
          }
        }
    return packUnits(units, maxChunkLength)
  }

  /**
   * Splits [text] into trimmed non-empty sentences using a locale-aware [BreakIterator], without
   * breaking inside dotted tokens such as `J.-C.`.
   */
  private fun splitSentences(text: String, locale: Locale): List<String> {
    val iterator = BreakIterator.getSentenceInstance(locale)
    iterator.setText(text)
    val sentences = mutableListOf<String>()
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE) {
      if (end < text.length && text[end - 1] == '.' && !text[end].isWhitespace()) {
        end = iterator.next()
        continue
      }
      val sentence = text.substring(start, end).trim()
      if (sentence.isNotEmpty()) sentences += sentence
      start = end
      end = iterator.next()
    }
    return sentences
  }

  /**
   * Packs [units] into chunks joined by single spaces up to [maxChunkLength] characters; a unit
   * longer than the limit is split at exactly that many characters.
   */
  private fun packUnits(units: List<String>, maxChunkLength: Int): List<String> {
    val chunks = mutableListOf<String>()
    var current = ""
    units.forEach { unit ->
      when {
        unit.length > maxChunkLength -> {
          if (current.isNotEmpty()) {
            chunks += current
            current = ""
          }
          chunks += unit.chunked(maxChunkLength)
        }
        current.isEmpty() -> current = unit
        current.length + 1 + unit.length <= maxChunkLength -> current += " $unit"
        else -> {
          chunks += current
          current = unit
        }
      }
    }
    if (current.isNotEmpty()) chunks += current
    return chunks
  }
}
