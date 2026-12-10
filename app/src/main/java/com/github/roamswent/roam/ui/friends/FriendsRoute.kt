/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.ui.friends

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.DefaultAchievementEvaluatorProvider
import com.github.roamswent.roam.model.achievement.SharedPreferencesPendingAchievementEvaluationStore
import com.github.roamswent.roam.model.achievement.asLazyEvaluator
import com.github.roamswent.roam.model.friend.FirestoreFriendRepository
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.guide.FirestoreMonumentSharingRepository
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.leaderboard.FirestoreLeaderboardRepository
import com.github.roamswent.roam.model.leaderboard.LeaderboardRepository
import com.github.roamswent.roam.model.location.geocoderLocalityResolver
import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.profile.FirestorePublicProfileRepository
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.wishlist.FirestoreWishlistRepository
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.ui.components.OfflineActionDialog
import com.github.roamswent.roam.ui.home.rememberNetworkStatus

private val NO_PROFILE_CLICK: () -> Unit = {}
private val NO_FRIEND_CLICK: (FriendUser) -> Unit = {}
private val NO_SHARED_GUIDE_CLICK: (ownerUid: String, guideId: String) -> Unit = { _, _ -> }

/**
 * Friends tab: builds the repositories that were not injected and connects [FriendsViewModel] to
 * [FriendsScreen]. The default leaderboard repository reuses the route's friend and profile
 * repositories rather than building its own.
 *
 * The Shared with you segment is only set up, and its monuments only loaded, once it is first
 * shown. [onSharedGuideClicked] receives the owner and the id of the guide to open. Without an
 * [achievementEvaluator], achievements are evaluated against Firestore, created on first use.
 * [networkStatus] is checked before every friend change: offline, the change is refused with the
 * offline dialog.
 */
@Composable
fun FriendsRoute(
    modifier: Modifier = Modifier,
    profileName: String? = null,
    profileAvatarBytes: ByteArray? = null,
    onProfileClicked: () -> Unit = NO_PROFILE_CLICK,
    onFriendClicked: (FriendUser) -> Unit = NO_FRIEND_CLICK,
    onFriendCollectionClicked: (FriendUser) -> Unit = NO_FRIEND_CLICK,
    friendRepository: FriendRepository? = null,
    publicProfileRepository: PublicProfileRepository? = null,
    leaderboardRepository: LeaderboardRepository? = null,
    monumentSharingRepository: MonumentSharingRepository? = null,
    wishlistRepository: WishlistRepository? = null,
    onSharedGuideClicked: (ownerUid: String, guideId: String) -> Unit = NO_SHARED_GUIDE_CLICK,
    achievementEvaluator: AchievementEvaluator? = null,
    networkStatus: NetworkStatus = rememberNetworkStatus(),
) {
  val resolvedFriendRepository =
      remember(friendRepository) { friendRepository ?: FirestoreFriendRepository() }
  val resolvedProfileRepository =
      remember(publicProfileRepository) {
        publicProfileRepository ?: FirestorePublicProfileRepository()
      }
  val resolvedLeaderboardRepository =
      remember(leaderboardRepository, resolvedFriendRepository, resolvedProfileRepository) {
        leaderboardRepository
            ?: FirestoreLeaderboardRepository(
                friendRepository = resolvedFriendRepository,
                publicProfileRepository = resolvedProfileRepository,
            )
      }
  val context = LocalContext.current
  val pendingAchievementStore =
      remember(context.applicationContext) {
        SharedPreferencesPendingAchievementEvaluationStore(context.applicationContext)
      }
  val defaultAchievementEvaluator =
      remember(resolvedFriendRepository) {
        DefaultAchievementEvaluatorProvider(friendRepository = resolvedFriendRepository)
            .asLazyEvaluator()
      }
  val resolvedAchievementEvaluator = achievementEvaluator ?: defaultAchievementEvaluator
  val viewModel: FriendsViewModel = viewModel {
    FriendsViewModel(
        resolvedFriendRepository,
        resolvedProfileRepository,
        resolvedLeaderboardRepository,
        achievementEvaluator = resolvedAchievementEvaluator,
        pendingAchievementEvaluationStore = pendingAchievementStore,
        networkStatus = networkStatus,
    )
  }
  val state by viewModel.uiState.collectAsState()

  var isSharedRequested by rememberSaveable { mutableStateOf(false) }
  val sharedViewModel: SharedMonumentsViewModel? =
      if (isSharedRequested) {
        viewModel {
          SharedMonumentsViewModel(
              resolvedFriendRepository,
              resolvedProfileRepository,
              monumentSharingRepository ?: FirestoreMonumentSharingRepository(),
              wishlistRepository ?: FirestoreWishlistRepository(),
              geocoderLocalityResolver(context),
          )
        }
      } else {
        null
      }
  val sharedState = sharedViewModel?.uiState?.collectAsState()?.value ?: SharedMonumentsUiState()
  val sharedActions =
      SharedMonumentsActions(
          onVisibilityChanged = { if (it) isSharedRequested = true },
          onRefresh = { sharedViewModel?.refresh() },
          onPageSelected = { sharedViewModel?.goToPage(it) },
          onToggleWishlist = { sharedViewModel?.toggleWishlist(it) },
          onReadGuide = { onSharedGuideClicked(it.ownerUid, it.guideId) },
      )
  // The raw exception text is technical and untranslated, so only a generic message is shown.
  val errorMessage = state.error?.let { stringResource(R.string.friends_error_generic) }
  val successMessage = state.message?.let { stringResource(it) }
  val achievementErrorMessage =
      state.achievementError?.let { stringResource(R.string.achievements_update_error) }
  val sharedPartialMessage =
      if (sharedState.partialLoadError) stringResource(R.string.friends_shared_partial_error)
      else null
  val wishlistErrorMessage =
      if (sharedState.wishlistError) stringResource(R.string.friends_shared_wishlist_error)
      else null

  LaunchedEffect(viewModel) { viewModel.loadFriends() }

  FriendsScreen(
      modifier = modifier,
      friends = state.friends,
      friendRequests = state.incomingRequests,
      searchResults = state.searchResults,
      profileName = profileName,
      profileAvatarBytes = profileAvatarBytes,
      onProfileClicked = onProfileClicked,
      onFriendClicked = onFriendClicked,
      onFriendCollectionClicked = onFriendCollectionClicked,
      onUserSearchChanged = viewModel::searchUsers,
      onAcceptRequest = viewModel::acceptRequest,
      onRejectRequest = viewModel::rejectRequest,
      onCancelRequest = viewModel::cancelRequest,
      onSendRequest = viewModel::sendRequest,
      onRemoveFriend = viewModel::removeFriend,
      blockedUsers = state.blockedUsers,
      onBlockUser = viewModel::blockUser,
      onUnblockUser = viewModel::unblockUser,
      isMutating = state.isMutating,
      isSearching = state.isSearching,
      isLoading = state.isLoading,
      isRefreshing = state.isRefreshing,
      hasLoaded = state.hasLoaded,
      onRefresh = viewModel::refresh,
      errorMessage = errorMessage,
      // One message is shown at a time, in this order; dismissing it shows the next one.
      message =
          successMessage ?: achievementErrorMessage ?: sharedPartialMessage ?: wishlistErrorMessage,
      onMessageDismiss = {
        when {
          state.error != null -> viewModel.clearError()
          successMessage != null -> viewModel.clearMessage()
          achievementErrorMessage != null -> viewModel.clearAchievementError()
          sharedPartialMessage != null -> sharedViewModel?.clearPartialLoadError()
          wishlistErrorMessage != null -> sharedViewModel?.clearWishlistError()
        }
      },
      leaderboard = state.leaderboard,
      currentUserUid = state.currentUserUid,
      hasLeaderboardError = state.leaderboardError != null,
      isLeaderboardRefreshing = state.isLeaderboardRefreshing,
      hasLoadedLeaderboard = state.hasLoadedLeaderboard,
      onLeaderboardVisibilityChanged = viewModel::setLeaderboardVisible,
      sharedMonuments = sharedState,
      sharedMonumentsActions = sharedActions,
  )

  if (state.showOfflineDialog) {
    OfflineActionDialog(onDismiss = viewModel::dismissOfflineDialog)
  }
}
