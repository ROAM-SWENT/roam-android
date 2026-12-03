/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.collection

import org.apache.commons.text.similarity.LevenshteinDistance

/** Whether [text] contains [query], or a word is within the collection typo tolerance. */
internal fun matchesText(text: String, query: String): Boolean {
  if (query.isBlank()) return true
  val trimmedQuery = query.trim()
  if (text.contains(trimmedQuery, ignoreCase = true)) return true
  return text.split("\\s+".toRegex()).any { matchesTier2Word(trimmedQuery, it) }
}

/** Matches the typo tolerance used by the collection search field. */
internal fun matchesTier2Word(query: String, word: String): Boolean {
  val cleanQuery = query.trim().lowercase()
  if (cleanQuery.length < 3) return false
  if (cleanQuery.any { it.isDigit() }) return false
  val maxDistance = if (cleanQuery.length <= 4) 1 else 2
  val cleanWord = word.trim { !it.isLetterOrDigit() }.lowercase()
  if (cleanWord.isEmpty()) return false
  val distance = LevenshteinDistance.getDefaultInstance().apply(cleanQuery, cleanWord)
  return distance in 0..maxDistance
}
