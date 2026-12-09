// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.showcase

/** Provides the saved monuments and showcase selection for the signed-in user. */
interface ShowcaseRepository {
  /** Loads the saved monuments that can be selected for the showcase. */
  suspend fun getAvailableMonuments(): List<ShowcaseMonument>

  /** Loads the IDs currently selected for the showcase in display order. */
  suspend fun getSelectedMonumentIds(): List<String>

  /** Whether the showcase lets the people who see it read the showcased guides. */
  suspend fun isSharingGuides(): Boolean

  /**
   * Persists the selected monument IDs in display order.
   *
   * @param shareGuides Whether the people who see the showcase can read these guides, without the
   *   guides being shared with them.
   */
  suspend fun saveSelectedMonumentIds(monumentIds: List<String>, shareGuides: Boolean)
}
