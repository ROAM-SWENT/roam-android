/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.github.roamswent.roam.ui.collection.CollectionRoute
import com.github.roamswent.roam.ui.components.bottomdock.dockContentClearance
import com.github.roamswent.roam.ui.monumentDetail.SavedMonumentDetailRoute
import com.github.roamswent.roam.ui.scan.rememberGalleryImagePicker

internal fun NavGraphBuilder.registerCollectionDestinations(
    dependencies: AppNavigationDependencies
) {
  with(dependencies) {
    composable(Routes.Collection) {
      val userName by homeViewModel.userName.collectAsState()
      val avatarBytes by homeViewModel.avatarBytes.collectAsState()
      val dockClearance = dockContentClearance()
      val onGalleryImagePicked: (Uri?) -> Unit = { uri ->
        uri?.let {
          navController.navigate(
              "${Routes.ScanReview}?uri=${Uri.encode(it.toString())}&gallery=true&fromCollection=true",
          )
        }
      }
      val pickFromGallery = rememberGalleryImagePicker(onGalleryImagePicked)
      DockedScaffold(
          containerColor = dockedScreenBackground,
          selected = currentDestination,
          onDestinationSelected = onDockDestinationSelected,
          onScanClick = onScanClick,
          cameraAvailable = cameraAvailable,
      ) { innerPadding ->
        CollectionRoute(
            repository = savedGuideRepository.value,
            modifier =
                Modifier.padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = dockClearance,
                ),
            onGuideClick = { guideId -> navController.navigate(Routes.monumentDetail(guideId)) },
            onWishlistGuideClick = { ownerUid, guideId ->
              navController.navigate(Routes.sharedMonumentDetail(ownerUid, guideId))
            },
            wishlistRepository = testOverrides?.wishlistRepository,
            friendRepository = testOverrides?.friendRepository,
            publicProfileRepository = publicProfileRepository,
            monumentSharingProvider = monumentSharingProvider,
            profileName = userName,
            profileAvatarBytes = avatarBytes,
            onProfileClicked = onProfileClicked,
            onPickFromGallery = pickFromGallery,
            achievementEvaluator = overrides.achievementEvaluator,
            friendWishlistRepository = overrides.friendWishlistRepository,
            networkStatus = networkStatus,
        )
      }
    }
    composable(
        Routes.MonumentDetailPattern,
        arguments =
            listOf(navArgument(Routes.MonumentDetailGuideIdArg) { type = NavType.StringType }),
    ) { backStackEntry ->
      val guideId = backStackEntry.arguments?.getString(Routes.MonumentDetailGuideIdArg)
      if (guideId != null) {
        SavedMonumentDetailRoute(
            guideId = guideId,
            repository = savedGuideRepository.value,
            onBackClick = { navController.popBackStack() },
            friendRepository = testOverrides?.friendRepository,
            publicProfileRepository = publicProfileRepository,
            monumentSharingProvider = monumentSharingProvider,
            achievementEvaluator = overrides.achievementEvaluator,
            isOnline = isOnline,
            onOpenInExplore = openMonumentInExplore,
            networkStatus = networkStatus,
        )
      }
    }
  }
}
