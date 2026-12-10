/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.navigation

import androidx.navigation.NavHostController
import com.github.roamswent.roam.ui.components.bottomdock.DockDestination

/** Maps a route to its selected dock item, keeping secondary screens unselected. */
internal fun dockDestinationForRoute(route: String?): DockDestination? =
    when (route) {
      Routes.Friends -> DockDestination.FRIENDS
      Routes.Settings -> null
      Routes.FriendProfilePattern -> null
      Routes.FriendCollectionPattern -> null
      Routes.Collection -> DockDestination.COLLECTION
      Routes.Explore -> DockDestination.EXPLORE
      else -> DockDestination.HOME
    }

/**
 * Handles dock navigation while preserving tab stacks and offline restrictions.
 *
 * @param navController the app's navigation controller
 * @param runOfflineAction runs a navigation action when its connectivity policy allows it
 * @return the callback used by dock items
 */
internal fun dockDestinationClickHandler(
    navController: NavHostController,
    runOfflineAction: (OfflineAction, () -> Unit) -> Unit,
): (DockDestination) -> Unit = { destination ->
  val navigate = {
    if (navController.currentDestination?.route == Routes.Settings) {
      navController.popBackStack()
    }
    if (navController.currentDestination?.route == Routes.FriendProfilePattern) {
      navController.popBackStack(Routes.Friends, inclusive = false)
    }

    if (destination.route != navController.currentDestination?.route) {
      if (destination.route == Routes.Home) {
        navController.popBackStack(Routes.Home, inclusive = false)
      } else {
        navController.navigate(destination.route) {
          popUpTo(Routes.Home) {
            inclusive = false
            saveState = true
          }
          launchSingleTop = true
          restoreState = true
        }
      }
    }
  }
  val offlineAction =
      when (destination) {
        DockDestination.EXPLORE -> OfflineAction.OPEN_EXPLORE
        DockDestination.FRIENDS -> OfflineAction.OPEN_FRIENDS
        else -> null
      }
  if (offlineAction == null) navigate() else runOfflineAction(offlineAction, navigate)
}
