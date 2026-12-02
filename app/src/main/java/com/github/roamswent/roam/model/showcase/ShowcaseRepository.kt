// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.showcase

/** Provides the saved monuments and showcase selection for the signed-in user. */
interface ShowcaseRepository {
  /** Loads the saved monuments that can be selected for the showcase. */
  suspend fun getAvailableMonuments(): List<ShowcaseMonument>

  /** Loads the IDs currently selected for the showcase in display order. */
  suspend fun getSelectedMonumentIds(): List<String>

  /** Persists the selected monument IDs in display order. */
  suspend fun saveSelectedMonumentIds(monumentIds: List<String>)
}
