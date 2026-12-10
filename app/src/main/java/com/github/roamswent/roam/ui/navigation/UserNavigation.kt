/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.navigation

import androidx.navigation.NavHostController

/** Clears saved tab stacks so they cannot be restored for a different signed-in user. */
internal fun NavHostController.clearSavedUserNavigation() {
  listOf(Routes.Settings, Routes.Friends, Routes.Collection, Routes.Explore).forEach {
    clearBackStack(it)
  }
}
