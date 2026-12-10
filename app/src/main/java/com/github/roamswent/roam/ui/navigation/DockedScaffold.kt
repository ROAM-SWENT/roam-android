/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.ui.components.bottomdock.AppBottomDock
import com.github.roamswent.roam.ui.components.bottomdock.DockDestination
import com.github.roamswent.roam.ui.components.bottomdock.dockContentClearance

/** Provides the app's shared content scaffold and bottom navigation dock. */
@Composable
internal fun DockedScaffold(
    containerColor: Color,
    selected: DockDestination?,
    onDestinationSelected: (DockDestination) -> Unit,
    onScanClick: () -> Unit,
    cameraAvailable: Boolean,
    content: @Composable (PaddingValues) -> Unit,
) {
  Scaffold(
      containerColor = containerColor,
      contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, dockContentClearance()),
      bottomBar = {
        AppBottomDock(
            selected = selected,
            onDestinationSelected = onDestinationSelected,
            onScanClick = onScanClick,
            cameraAvailable = cameraAvailable,
        )
      },
  ) { innerPadding ->
    content(innerPadding)
  }
}
