// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.explore

/** A filter store that loads [initial] and reports every saved selection to [onSave]. */
internal fun filterStore(
    initial: ExploreFilterSelection = ExploreFilterSelection(),
    onSave: (ExploreFilterSelection) -> Unit = {},
): ExploreFilterStore =
    object : ExploreFilterStore {
      override fun load() = initial

      override fun save(selection: ExploreFilterSelection) = onSave(selection)
    }
