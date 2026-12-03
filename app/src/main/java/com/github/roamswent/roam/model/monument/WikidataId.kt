// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.monument

/**
 * Validates Wikidata QIDs, the stable identifiers of Wikidata items such as `Q243`.
 *
 * Validation is strict: a QID is `Q` followed by a positive integer without leading zeros. Input is
 * never normalised, so surrounding whitespace, a lowercase `q` or a full Wikidata URL is invalid.
 * Only the format is checked; whether the item exists, or is the right monument, is not.
 */
object WikidataId {

  private val QID_PATTERN = Regex("^Q[1-9][0-9]*$")

  /** Whether [value] is a well-formed QID. */
  fun isValid(value: String): Boolean = QID_PATTERN.matches(value)

  /**
   * Returns [raw] when it is a string holding a well-formed QID, or null for anything else: a
   * missing value, a non-string or a malformed QID. It never throws.
   */
  fun parseOrNull(raw: Any?): String? = (raw as? String)?.takeIf(::isValid)
}
