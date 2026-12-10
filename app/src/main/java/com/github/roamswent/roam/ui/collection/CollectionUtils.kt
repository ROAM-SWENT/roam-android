// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Google Antigravity <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.collection

import com.github.roamswent.roam.model.guide.Guide
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val discoveryDateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy")

/** Formats [epochMillis] like "12 Oct 2026", in [zone] and [locale]. */
internal fun formatDiscoveryDate(
    epochMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): String =
    discoveryDateFormatter.withLocale(locale).format(Instant.ofEpochMilli(epochMillis).atZone(zone))

private fun guideSearchableText(guide: Guide): String {
  val formattedDate = guide.discoveryDate?.let { formatDiscoveryDate(it) }.orEmpty()
  val joinedFacts = guide.facts.joinToString(" ")
  return listOf(guide.monumentName, formattedDate, guide.history, guide.culture, joinedFacts)
      .joinToString(" ")
}

private fun matchesGuide(guide: Guide, query: String): Boolean =
    matchesText(guideSearchableText(guide), query)

/** The guides to show: only favourites when [favoritesOnly], newest first. */
internal fun visibleGuides(
    guides: List<Guide>,
    favoritesOnly: Boolean,
    query: String = "",
): List<Guide> {
  val favoriteFiltered = if (favoritesOnly) guides.filter { it.isFavorite } else guides
  val queryFiltered =
      if (query.isBlank()) favoriteFiltered else favoriteFiltered.filter { matchesGuide(it, query) }
  return newestFirst(queryFiltered)
}

/** Sorts [guides] by discovery date, most recent first; guides without a date come last. */
internal fun newestFirst(guides: List<Guide>): List<Guide> =
    guides.sortedWith(compareByDescending(nullsFirst()) { it.discoveryDate })
