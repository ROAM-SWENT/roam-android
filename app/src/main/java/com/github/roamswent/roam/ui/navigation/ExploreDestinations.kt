// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.navigation

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.github.roamswent.roam.appVersionName
import com.github.roamswent.roam.model.basemap.AssetOfflineBaseMapRepository
import com.github.roamswent.roam.model.friend.FirestoreFriendRepository
import com.github.roamswent.roam.model.location.AndroidLocationProvider
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.CachingNearbyLandmarkRepository
import com.github.roamswent.roam.model.nearby.WikidataNearbyLandmarkRepository
import com.github.roamswent.roam.model.permission.SharedPreferencesLocationPermissionDecisionRepository
import com.github.roamswent.roam.model.wishlist.FirestoreWishlistRepository
import com.github.roamswent.roam.ui.components.bottomdock.dockContentClearance
import com.github.roamswent.roam.ui.explore.ExploreFilterPreferences
import com.github.roamswent.roam.ui.explore.ExploreFilterSelection
import com.github.roamswent.roam.ui.explore.ExploreFriendMonumentsSource
import com.github.roamswent.roam.ui.explore.ExploreScreen
import com.github.roamswent.roam.ui.explore.ExploreViewModel
import com.github.roamswent.roam.ui.explore.exploreViewModelKey
import com.github.roamswent.roam.ui.permission.rememberLocationPermissionController
import com.github.roamswent.roam.ui.theme.screenBackground
import kotlinx.coroutines.Dispatchers

internal fun NavGraphBuilder.registerExploreDestinations(dependencies: AppNavigationDependencies) {
  with(dependencies) {
    composable(Routes.Explore) { entry ->
      val position by
          entry.savedStateHandle
              .getStateFlow<DoubleArray?>(Routes.ExploreMonumentLocation, null)
              .collectAsState()
      val monumentLocation = position?.let { Coordinates(it[0], it[1]) }
      val userName by homeViewModel.userName.collectAsState()
      val avatarBytes by homeViewModel.avatarBytes.collectAsState()
      val homeEntry =
          remember(entry) {
            runCatching { navController.getBackStackEntry(Routes.Home) }.getOrNull()
          }
      val exploreViewModel = exploreViewModel(homeEntry ?: entry)
      val explorePermissionController =
          testOverrides?.exploreLocationPermissionController
              ?: rememberLocationPermissionController(
                  remember(context.applicationContext) {
                    SharedPreferencesLocationPermissionDecisionRepository(
                        context.applicationContext
                    )
                  },
              )
      val dockClearance = dockContentClearance()
      DockedScaffold(
          containerColor = MaterialTheme.screenBackground,
          selected = currentDestination,
          onDestinationSelected = onDockDestinationSelected,
          onScanClick = onScanClick,
          cameraAvailable = cameraAvailable,
      ) { innerPadding ->
        Box(
            modifier =
                Modifier.padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = dockClearance,
                )
        ) {
          ExploreScreen(
              onProfileClicked = onProfileClicked,
              profileName = userName,
              profileAvatarBytes = avatarBytes,
              isOnline = isOnline,
              exploreViewModel = exploreViewModel,
              locationPermissionController = explorePermissionController,
              onSharedMonumentClick = { ownerUid, guideId ->
                navController.navigate(Routes.sharedMonumentDetail(ownerUid, guideId))
              },
              onPersonalMonumentClick = { guideId ->
                navController.navigate(Routes.monumentDetail(guideId))
              },
              monumentLocation = monumentLocation,
          )
        }
      }
    }
  }
}

/** Shares account-specific Explore state between the Home and Explore routes. */
@Composable
internal fun AppNavigationDependencies.exploreViewModel(
    owner: ViewModelStoreOwner
): ExploreViewModel {
  val accountUid = exploreAccountUid.value
  return viewModel(viewModelStoreOwner = owner, key = exploreViewModelKey(accountUid)) {
    val filterPreferences =
        accountUid
            ?.takeIf { testOverrides == null }
            ?.let {
              ExploreFilterPreferences(
                  context.getSharedPreferences("explore_filters", Context.MODE_PRIVATE),
                  it,
              )
            }
    ExploreViewModel(
        testOverrides?.exploreLocationProvider
            ?: AndroidLocationProvider(context.applicationContext),
        savedGuideRepository.value,
        AssetOfflineBaseMapRepository(context.applicationContext),
        ExploreFriendMonumentsSource(
            testOverrides?.friendRepository ?: FirestoreFriendRepository(),
            monumentSharingRepository,
            publicProfileRepository,
            mapComputationContext = Dispatchers.Default,
        ),
        wishlistRepository =
            if (testOverrides == null)
                FirestoreWishlistRepository(
                    publicProfileRepository = publicProfileRepository,
                )
            else testOverrides.wishlistRepository,
        nearbyLandmarkRepository =
            if (testOverrides == null) {
              CachingNearbyLandmarkRepository(
                  WikidataNearbyLandmarkRepository(
                      WikidataNearbyLandmarkRepository.userAgent(appVersionName(context))
                  )
              )
            } else testOverrides.nearbyLandmarkRepository,
        initialFilterSelection = filterPreferences?.load() ?: ExploreFilterSelection(),
        saveFilterSelection = { filterPreferences?.save(it) },
    )
  }
}
