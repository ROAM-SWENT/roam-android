/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.achievement.FirestoreAchievementRepository
import com.github.roamswent.roam.model.profile.DefaultFriendActivityRepository
import com.github.roamswent.roam.model.wishlist.FirestoreWishlistRepository
import com.github.roamswent.roam.ui.collection.FriendCollectionRoute
import com.github.roamswent.roam.ui.components.bottomdock.dockContentClearance
import com.github.roamswent.roam.ui.friends.FriendsRoute
import com.github.roamswent.roam.ui.monumentDetail.SharedMonumentDetailRoute
import com.github.roamswent.roam.ui.profile.FriendProfileScreen
import com.github.roamswent.roam.ui.profile.FriendProfileStats
import com.github.roamswent.roam.ui.profile.FriendProfileViewModel
import com.github.roamswent.roam.ui.profile.FriendShowcaseItem

internal fun NavGraphBuilder.registerFriendsDestinations(dependencies: AppNavigationDependencies) {
  with(dependencies) {
    composable(Routes.Friends) {
      val userName by homeViewModel.userName.collectAsState()
      val avatarBytes by homeViewModel.avatarBytes.collectAsState()
      val dockClearance = dockContentClearance()
      DockedScaffold(
          containerColor = dockedScreenBackground,
          selected = currentDestination,
          onDestinationSelected = onDockDestinationSelected,
          onScanClick = onScanClick,
          cameraAvailable = cameraAvailable,
      ) { innerPadding ->
        FriendsRoute(
            modifier =
                Modifier.padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = dockClearance,
                ),
            profileName = userName,
            profileAvatarBytes = avatarBytes,
            onProfileClicked = onProfileClicked,
            onFriendClicked = { friend ->
              navController.currentBackStackEntry
                  ?.savedStateHandle
                  ?.set(
                      Routes.FriendProfileAvatarStateKey,
                      friend.avatarBytes,
                  )
              navController.navigate(Routes.friendProfile(friend.id, friend.username))
            },
            onFriendCollectionClicked = { friend ->
              navController.navigate(Routes.friendCollection(friend.id, friend.username))
            },
            onSharedGuideClicked = { ownerUid, guideId ->
              navController.navigate(Routes.sharedMonumentDetail(ownerUid, guideId))
            },
            friendRepository = testOverrides?.friendRepository,
            publicProfileRepository = publicProfileRepository,
            monumentSharingRepository = monumentSharingRepository,
            wishlistRepository = testOverrides?.wishlistRepository,
            leaderboardRepository = overrides.leaderboardRepository,
            achievementEvaluator = overrides.achievementEvaluator,
            networkStatus = networkStatus,
        )
      }
    }

    composable(
        Routes.FriendProfilePattern,
        arguments =
            listOf(
                navArgument(Routes.FriendUidArg) { type = NavType.StringType },
                navArgument(Routes.FriendNameArg) {
                  type = NavType.StringType
                  defaultValue = ""
                },
            ),
    ) { backStackEntry ->
      val friendUid = backStackEntry.arguments?.getString(Routes.FriendUidArg).orEmpty()
      val friendName = backStackEntry.arguments?.getString(Routes.FriendNameArg).orEmpty()
      val friendProfileViewModel: FriendProfileViewModel = viewModel {
        FriendProfileViewModel(
            friendUid = friendUid,
            repository = friendProfileRepository.value,
            activityRepository =
                testOverrides?.friendActivityRepository
                    ?: DefaultFriendActivityRepository(monumentSharingRepository) {
                      FirestoreAchievementRepository()
                    },
            wishlistRepository =
                testOverrides?.wishlistRepository
                    ?: FirestoreWishlistRepository(
                        publicProfileRepository = publicProfileRepository,
                    ),
        )
      }
      val friendProfileState by friendProfileViewModel.uiState.collectAsStateWithLifecycle()
      val dockClearance = dockContentClearance()
      DockedScaffold(
          containerColor = dockedScreenBackground,
          selected = currentDestination,
          onDestinationSelected = onDockDestinationSelected,
          onScanClick = onScanClick,
          cameraAvailable = cameraAvailable,
      ) { innerPadding ->
        FriendProfileScreen(
            friendName = friendProfileState.profile?.profile?.username ?: friendName,
            avatarBytes =
                if (friendProfileState.profile != null) {
                  friendProfileState.profile?.profile?.avatarBytes
                } else {
                  navController.previousBackStackEntry
                      ?.savedStateHandle
                      ?.get<ByteArray>(Routes.FriendProfileAvatarStateKey)
                },
            stats =
                FriendProfileStats(
                    monumentsScanned =
                        friendProfileState.profile?.profile?.verifiedMonumentCount ?: 0,
                    friendsCount = friendProfileState.profile?.acceptedFriendCount ?: 0,
                ),
            showcase =
                friendProfileState.profile?.showcase.orEmpty().map { entry ->
                  FriendShowcaseItem(
                      id = entry.id,
                      title = entry.title,
                      location = entry.location,
                      discoveryDate = entry.discoveryDate,
                      photoReference = entry.photoReference,
                      photoBytes = entry.photoBytes,
                      isWishlisted = entry.isWishlisted,
                      isPrivate = entry.isPrivate,
                  )
                },
            onReadGuide = { item ->
              navController.navigate(Routes.showcasedGuide(friendUid, item.id))
            },
            onWishlistClick = { item -> friendProfileViewModel.toggleWishlist(item.id) },
            onBackClick = { navController.popBackStack() },
            isLoading = friendProfileState.isLoading,
            errorMessage =
                friendProfileState.error?.let { stringResource(R.string.friend_profile_error) },
            wishlistErrorMessage =
                friendProfileState.wishlistError?.let {
                  stringResource(R.string.friend_profile_wishlist_error)
                },
            onRetry = friendProfileViewModel::load,
            activity = friendProfileState.activity,
            onRetryActivity = friendProfileViewModel::loadActivity,
            modifier =
                Modifier.padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = dockClearance,
                ),
        )
      }
    }

    composable(
        Routes.FriendCollectionPattern,
        arguments =
            listOf(
                navArgument(Routes.FriendUidArg) { type = NavType.StringType },
                navArgument(Routes.FriendNameArg) {
                  type = NavType.StringType
                  defaultValue = ""
                },
            ),
    ) { backStackEntry ->
      val friendUid = backStackEntry.arguments?.getString(Routes.FriendUidArg)
      val friendName = backStackEntry.arguments?.getString(Routes.FriendNameArg).orEmpty()
      if (friendUid != null) {
        val dockClearance = dockContentClearance()
        DockedScaffold(
            containerColor = dockedScreenBackground,
            selected = currentDestination,
            onDestinationSelected = onDockDestinationSelected,
            onScanClick = onScanClick,
            cameraAvailable = cameraAvailable,
        ) { innerPadding ->
          FriendCollectionRoute(
              ownerUid = friendUid,
              ownerName = friendName.ifBlank { friendUid },
              repository = monumentSharingRepository,
              onBackClick = { navController.popBackStack() },
              modifier =
                  Modifier.padding(
                      top = innerPadding.calculateTopPadding(),
                      bottom = dockClearance,
                  ),
              onGuideClick = { guideId ->
                navController.navigate(Routes.sharedMonumentDetail(friendUid, guideId))
              },
              wishlistRepository = testOverrides?.wishlistRepository,
          )
        }
      }
    }
    composable(
        Routes.SharedMonumentDetailPattern,
        arguments =
            listOf(
                navArgument(Routes.FriendUidArg) { type = NavType.StringType },
                navArgument(Routes.MonumentDetailGuideIdArg) { type = NavType.StringType },
            ),
    ) { backStackEntry ->
      val friendUid = backStackEntry.arguments?.getString(Routes.FriendUidArg)
      val guideId = backStackEntry.arguments?.getString(Routes.MonumentDetailGuideIdArg)
      if (friendUid != null && guideId != null) {
        val showBackArrow =
            remember(backStackEntry) {
              navController.previousBackStackEntry?.destination?.route in
                  setOf(Routes.Collection, Routes.FriendCollectionPattern, Routes.Friends)
            }
        SharedMonumentDetailRoute(
            ownerUid = friendUid,
            guideId = guideId,
            repository = monumentSharingRepository,
            onBackClick = { navController.popBackStack() },
            showBackArrow = showBackArrow,
            wishlistRepository = testOverrides?.wishlistRepository,
        )
      }
    }
    composable(
        Routes.ShowcasedGuidePattern,
        arguments =
            listOf(
                navArgument(Routes.FriendUidArg) { type = NavType.StringType },
                navArgument(Routes.MonumentDetailGuideIdArg) { type = NavType.StringType },
            ),
    ) { backStackEntry ->
      // A guide read from a friend's showcase, which may not be shared with the user.
      SharedMonumentDetailRoute(
          ownerUid = backStackEntry.arguments?.getString(Routes.FriendUidArg).orEmpty(),
          guideId = backStackEntry.arguments?.getString(Routes.MonumentDetailGuideIdArg).orEmpty(),
          repository = monumentSharingRepository,
          onBackClick = { navController.popBackStack() },
          showBackArrow = true,
          wishlistRepository = testOverrides?.wishlistRepository,
          loadGuide = friendProfileRepository.value::getShowcasedGuide,
      )
    }
  }
}
