/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.github.roamswent.roam.ui.components.bottomdock.dockContentClearance
import com.github.roamswent.roam.ui.notifications.NotificationCleanup
import com.github.roamswent.roam.ui.settings.SettingsScreen

internal fun NavGraphBuilder.registerSettingsDestinations(dependencies: AppNavigationDependencies) {
  with(dependencies) {
    composable(Routes.Settings) {
      val dockClearance = dockContentClearance()
      DockedScaffold(
          containerColor = dockedScreenBackground,
          selected = currentDestination,
          onDestinationSelected = onDockDestinationSelected,
          onScanClick = onScanClick,
          cameraAvailable = cameraAvailable,
      ) { innerPadding ->
        SettingsScreen(
            modifier =
                Modifier.padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = dockClearance,
                ),
            settingsViewModel = testOverrides?.settingsViewModel,
            profileOverviewViewModel = testOverrides?.profileOverviewViewModel,
            publicProfileRepository = publicProfileRepository,
            cameraPermissionController = permissionController,
            locationPermissionController = locationPermissionController,
            notificationPermissionController = notificationPermissionController,
            notificationInstallationRepository = notificationInstallationRepository,
            themeMode = themeMode,
            onThemeModeSelected = onThemeModeSelected,
            isOnline = isOnline,
            networkStatus = networkStatus,
            onManagePermissionsClick = { permissionController.openAppSettings() },
            onEditShowcaseClick = { navController.navigate(Routes.EditShowcase) },
            onMonumentClick = { guideId -> navController.navigate(Routes.monumentDetail(guideId)) },
            onSignedOut = {
              NotificationCleanup.cancelAccountNotifications(context)
              authViewModel.clearSignedInUser()
              registerProfileViewModel.reset()
              navController.clearSavedUserNavigation()
              navController.navigate(Routes.SignIn) {
                popUpTo(navController.graph.id) { inclusive = true }
              }
            },
        )
      }
    }
  }
}
