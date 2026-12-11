// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.navigation

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.github.roamswent.roam.model.location.AndroidLocationNameResolver
import com.github.roamswent.roam.model.showcase.FirestoreShowcaseRepository
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.components.RoamLoadingIndicator
import com.github.roamswent.roam.ui.home.HomeScreen
import com.github.roamswent.roam.ui.home.RecentScansViewModel
import com.github.roamswent.roam.ui.profile.EditShowcaseScreen
import com.github.roamswent.roam.ui.profile.EditShowcaseViewModel
import com.github.roamswent.roam.ui.scan.ScanReviewRoute
import com.github.roamswent.roam.ui.scan.ScanRoute
import com.github.roamswent.roam.ui.theme.screenBackground

internal fun NavGraphBuilder.registerHomeAndScanDestinations(
    dependencies: AppNavigationDependencies
) {
  with(dependencies) {
    composable(Routes.Home) { entry ->
      val userName by homeViewModel.userName.collectAsState()
      val avatarBytes by homeViewModel.avatarBytes.collectAsState()
      val recentScansViewModel: RecentScansViewModel = viewModel {
        RecentScansViewModel(savedGuideRepository.value)
      }
      val recentScans by recentScansViewModel.uiState.collectAsStateWithLifecycle()
      val isProfileLoaded by homeViewModel.isProfileLoaded.collectAsState()
      // The ViewModel outlives visits to other tabs, so coming back retries a failed observation.
      LaunchedEffect(recentScansViewModel) { recentScansViewModel.observeRecentScans() }
      // HomeScreen and the dock apply their own status/nav bar insets, so the
      // scaffold only contributes the ScreenBackground behind the status bar.
      Scaffold(
          containerColor = MaterialTheme.screenBackground,
          contentWindowInsets = WindowInsets(0, 0, 0, 0),
      ) { innerPadding ->
        // Home is drawn only once its username, picture and recent scans are ready (#415).
        if (!isProfileLoaded || recentScans.isLoading) {
          Box(
              modifier = Modifier.padding(innerPadding).fillMaxSize(),
              contentAlignment = Alignment.Center,
          ) {
            RoamLoadingIndicator(testTag = C.Tag.home_loading_indicator)
          }
        } else {
          if (exploreAccountUid.value != null && testOverrides == null) {
            val explore = exploreViewModel(entry)
            LaunchedEffect(explore) { explore.prefetchPersonalMonuments() }
          }
          HomeScreen(
              modifier = Modifier.padding(innerPadding).background(MaterialTheme.screenBackground),
              onScanClicked = onScanClick,
              cameraAvailable = cameraAvailable,
              userName = userName,
              avatarBytes = avatarBytes,
              onDockDestinationSelected = onDockDestinationSelected,
              onProfileClicked = onProfileClicked,
              isConnectedToInternet = isOnline,
              recentScans = recentScans,
              onRecentScanClick = { guideId ->
                navController.navigate(Routes.monumentDetail(guideId))
              },
              onPresentationCardClick = {
                navController.navigate(Routes.OnboardingReplay) { launchSingleTop = true }
              },
          )
        }
      }
    }
    composable(Routes.EditShowcase) {
      val showcaseViewModel: EditShowcaseViewModel = viewModel {
        EditShowcaseViewModel(
            overrides.showcaseRepository
                ?: FirestoreShowcaseRepository(
                    savedGuideRepository = savedGuideRepository.value,
                    locationNameResolver = AndroidLocationNameResolver(context),
                ),
            networkStatus = networkStatus,
        )
      }
      EditShowcaseScreen(
          viewModel = showcaseViewModel,
          onBackClick = { navController.popBackStack() },
      )
    }
    composable(Routes.Scan) {
      ScanRoute(navController, galleryImageUriOverride = testOverrides?.galleryImageUri)
    }
    composable(
        "${Routes.ScanReview}?uri={uri}&gallery={gallery}&fromCollection={fromCollection}",
        arguments =
            listOf(
                navArgument("gallery") {
                  type = NavType.BoolType
                  defaultValue = false
                },
                navArgument("fromCollection") {
                  type = NavType.BoolType
                  defaultValue = false
                },
            ),
    ) { backStackEntry ->
      val uri = backStackEntry.arguments?.getString("uri")?.let(Uri::parse)
      if (uri != null) {
        ScanReviewRoute(
            navController,
            uri,
            testOverrides?.captureSender,
            savedGuideRepository = savedGuideRepository.value,
            friendRepository = testOverrides?.friendRepository,
            publicProfileRepository = publicProfileRepository,
            monumentSharingProvider = monumentSharingProvider,
            onStartDiscovery = { proceed ->
              runOfflineAction(OfflineAction.START_DISCOVERY, proceed)
            },
            isGalleryImage = backStackEntry.arguments?.getBoolean("gallery") ?: false,
            fromCollection = backStackEntry.arguments?.getBoolean("fromCollection") ?: false,
            isOnline = isOnline,
            onOpenInExplore = openMonumentInExplore,
        )
      }
    }
  }
}
