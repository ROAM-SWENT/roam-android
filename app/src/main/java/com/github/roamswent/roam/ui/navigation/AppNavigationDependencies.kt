/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.navigation

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavHostController
import com.github.roamswent.roam.RoamAppTestOverrides
import com.github.roamswent.roam.model.guide.MonumentSharingProvider
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.NearbyLandmarkRepository
import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.notification.NotificationInstallationRepository
import com.github.roamswent.roam.model.profile.FriendProfileRepository
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.theme.ThemeMode
import com.github.roamswent.roam.ui.authentication.AuthUIState
import com.github.roamswent.roam.ui.authentication.SignInViewModel
import com.github.roamswent.roam.ui.components.bottomdock.DockDestination
import com.github.roamswent.roam.ui.home.HomeViewModel
import com.github.roamswent.roam.ui.permission.CameraPermissionController
import com.github.roamswent.roam.ui.permission.LocationPermissionController
import com.github.roamswent.roam.ui.permission.NotificationPermissionController
import com.github.roamswent.roam.ui.profile.RegisterProfileViewModel

/** Dependencies shared by registered app destinations. */
internal data class AppNavigationDependencies(
    val navController: NavHostController,
    val context: Context,
    val authViewModel: SignInViewModel,
    val registerProfileViewModel: RegisterProfileViewModel,
    val homeViewModel: HomeViewModel,
    val authUiState: AuthUIState,
    val testOverrides: RoamAppTestOverrides?,
    val overrides: RoamAppTestOverrides,
    val savedGuideRepository: Lazy<SavedGuideRepository>,
    val friendProfileRepository: Lazy<FriendProfileRepository>,
    val publicProfileRepository: PublicProfileRepository,
    val monumentSharingRepository: MonumentSharingRepository,
    val monumentSharingProvider: MonumentSharingProvider,
    val nearbyLandmarkRepository: NearbyLandmarkRepository?,
    val notificationInstallationRepository: NotificationInstallationRepository,
    val locationPermissionController: LocationPermissionController,
    val notificationPermissionController: NotificationPermissionController,
    val permissionController: CameraPermissionController,
    val cameraAvailable: Boolean,
    val isOnline: Boolean,
    /** Checked by ViewModels before a write that needs the server. */
    val networkStatus: NetworkStatus,
    val themeMode: ThemeMode,
    val onThemeModeSelected: (ThemeMode) -> Unit,
    val currentDestination: DockDestination?,
    val dockedScreenBackground: Color,
    val onScanClick: () -> Unit,
    val onDockDestinationSelected: (DockDestination) -> Unit,
    val onProfileClicked: () -> Unit,
    val openMonumentInExplore: (Coordinates) -> Unit,
    val requestPostSignInPermissions: () -> Unit,
    val cancelProfileRegistration: () -> Unit,
    val runOfflineAction: (OfflineAction, () -> Unit) -> Unit,
)
