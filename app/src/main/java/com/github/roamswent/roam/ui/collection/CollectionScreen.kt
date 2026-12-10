// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Google Antigravity <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.collection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.guide.SavedGuidesUiState
import com.github.roamswent.roam.ui.home.HomeViewModel
import com.github.roamswent.roam.ui.theme.ScreenBackground
import com.github.roamswent.roam.ui.theme.isDark
import kotlinx.coroutines.launch

/**
 * Shows the user's saved guides as a two-column grid of cards, newest first. Guides already loaded
 * stay visible while the collection reloads or fails to refresh. Each card has a heart that calls
 * [onToggleFavorite], a delete button that asks for confirmation and then calls [onDeleteGuide],
 * and the All/Favourites chips call [onShowFavoritesOnlyChange].
 *
 * Unliking a guide while only favourites are shown hides its card, so a snackbar offers to undo it
 * through [onRestoreFavorite]. A [SavedGuidesUiState.favoriteError] is shown in the same snackbar,
 * then reported through [onFavoriteErrorShown] so it is not shown again. A
 * [SavedGuidesUiState.achievementError] is shown and reported through [onAchievementErrorShown] the
 * same way.
 */
@Composable
fun CollectionScreen(
    state: SavedGuidesUiState,
    modifier: Modifier = Modifier,
    onGuideClick: (String) -> Unit = {},
    profileName: String = HomeViewModel.DEFAULT_USER_NAME,
    profileAvatarBytes: ByteArray? = null,
    onProfileClicked: () -> Unit = {},
    onDeleteGuide: (String) -> Unit = {},
    onDeleteErrorShown: () -> Unit = {},
    onToggleFavorite: (String) -> Unit = {},
    isGuideWishlisted: (Guide) -> Boolean = { false },
    isGuideWishlistEnabled: (Guide) -> Boolean = { true },
    onToggleWishlist: ((Guide) -> Unit)? = null,
    onRestoreFavorite: (String) -> Unit = {},
    onFavoriteErrorShown: () -> Unit = {},
    onAchievementErrorShown: () -> Unit = {},
    onShowFavoritesOnlyChange: (Boolean) -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    title: String? = null,
    readOnly: Boolean = false,
    onBackClick: (() -> Unit)? = null,
    onRetryGuides: (() -> Unit)? = null,
    onOpenSharing: () -> Unit = {},
    friends: List<CollectionFriend> = emptyList(),
    isLoadingFriends: Boolean = false,
    friendsError: Exception? = null,
    onRetryLoadingFriends: () -> Unit = {},
    onSetShareAudience: (String, ShareAudience, Set<String>) -> Unit = { _, _, _ -> },
    onSharingErrorShown: () -> Unit = {},
    onPickFromGallery: () -> Unit = {},
    wishlistState: WishlistUiState = WishlistUiState(),
    onSetWishlisted: (String, Boolean) -> Unit = { _, _ -> },
    onRetryWishlist: () -> Unit = {},
    onWishlistErrorShown: () -> Unit = {},
    onWishlistSuccessShown: (Long) -> Unit = {},
    onWishlistGuideClick: (String, String) -> Unit = { _, _ -> },
    onRetryWishlistFriends: () -> Unit = {},
    onRetryWishlistGuides: () -> Unit = {},
    onWishlistAvailabilityErrorShown: () -> Unit = {},
    onWishlistShown: () -> Unit = {},
    onWishlistHidden: () -> Unit = {},
    initialShowWishlist: Boolean = false,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  var showWishlist by rememberSaveable { mutableStateOf(initialShowWishlist) }
  DisposableEffect(showWishlist, readOnly) {
    val observing = showWishlist && !readOnly
    if (observing) onWishlistShown()
    onDispose { if (observing) onWishlistHidden() }
  }
  val scope = rememberCoroutineScope()
  val removedMessage = stringResource(R.string.collection_favorite_removed)
  val undoLabel = stringResource(R.string.collection_favorite_undo)
  val errorMessage = stringResource(R.string.collection_favorite_error)
  val deleteErrorMessage = stringResource(R.string.collection_delete_error)
  val sharingErrorMessage = stringResource(R.string.collection_share_error)
  val wishlistErrorMessage = stringResource(R.string.collection_wishlist_update_error)
  val wishlistRefreshErrorMessage = stringResource(R.string.collection_wishlist_guide_refresh_error)
  val wishlistAddedMessage = stringResource(R.string.collection_wishlist_added)
  val wishlistRemovedMessage = stringResource(R.string.collection_wishlist_removed)
  val achievementErrorMessage = stringResource(R.string.achievements_update_error)

  // Showing a message replaces the current one, so taps never queue up stale snackbars.
  fun showMessage(message: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    scope.launch {
      snackbarHostState.currentSnackbarData?.dismiss()
      val result = snackbarHostState.showSnackbar(message, actionLabel = actionLabel)
      if (result == SnackbarResult.ActionPerformed) onAction()
    }
  }

  LaunchedEffect(state.favoriteError) {
    if (state.favoriteError != null) {
      showMessage(errorMessage)
      // Cleared at once so the error is not shown again after a rotation or a tab switch.
      onFavoriteErrorShown()
    }
  }

  LaunchedEffect(state.achievementError) {
    if (state.achievementError != null) {
      showMessage(achievementErrorMessage)
      onAchievementErrorShown()
    }
  }

  LaunchedEffect(state.deleteError) {
    if (state.deleteError != null) {
      showMessage(deleteErrorMessage)
      onDeleteErrorShown()
    }
  }

  LaunchedEffect(state.sharingError) {
    if (state.sharingError != null) {
      showMessage(sharingErrorMessage)
      onSharingErrorShown()
    }
  }

  LaunchedEffect(wishlistState.mutationError) {
    if (wishlistState.mutationError != null) {
      showMessage(wishlistErrorMessage)
      onWishlistErrorShown()
    }
  }

  LaunchedEffect(wishlistState.availabilityError) {
    if (wishlistState.availabilityError != null) {
      showMessage(wishlistRefreshErrorMessage)
      onWishlistAvailabilityErrorShown()
    }
  }

  LaunchedEffect(wishlistState.mutationSuccess) {
    wishlistState.mutationSuccess?.let { success ->
      showMessage(if (success.added) wishlistAddedMessage else wishlistRemovedMessage)
      onWishlistSuccessShown(success.id)
    }
  }

  val toggleFavorite: (Guide) -> Unit = { guide ->
    onToggleFavorite(guide.id)
    // In All mode the heart stays visible and can simply be tapped again.
    if (state.showFavoritesOnly && guide.isFavorite) {
      showMessage(removedMessage, undoLabel) { onRestoreFavorite(guide.id) }
    }
  }

  Scaffold(
      modifier = modifier.fillMaxSize().semantics { testTag = C.Tag.collection_screen },
      contentWindowInsets =
          ScaffoldDefaults.contentWindowInsets.only(
              WindowInsetsSides.Top + WindowInsetsSides.Horizontal
          ),
      snackbarHost = { SnackbarHost(snackbarHostState) },
      containerColor =
          if (MaterialTheme.isDark) MaterialTheme.colorScheme.background else ScreenBackground,
  ) { contentPadding ->
    Column(modifier = Modifier.padding(contentPadding).fillMaxSize()) {
      CollectionHeader(
          title = title,
          profileName = profileName,
          profileAvatarBytes = profileAvatarBytes,
          onProfileClicked = onProfileClicked,
          onBackClick = onBackClick,
          query = state.searchQuery,
          hasGuides = state.guides.isNotEmpty(),
          onQueryChange = onSearchQueryChange,
          readOnly = readOnly,
          showWishlist = showWishlist,
          showFavoritesOnly = state.showFavoritesOnly,
          onShowFavoritesOnlyChange = onShowFavoritesOnlyChange,
          onShowWishlist = { showWishlist = it },
          onPickFromGallery = onPickFromGallery,
      )
      if (state.guides.isNotEmpty() && state.guidesError != null && onRetryGuides != null) {
        CollectionRetryError(onRetryGuides, Modifier.padding(horizontal = 20.dp))
      }
      if (readOnly && wishlistState.error != null) {
        WishlistRetryError(onRetryWishlist, Modifier.padding(horizontal = 20.dp))
      }
      when {
        !readOnly && showWishlist -> {
          WishlistContent(
              wishlistState = wishlistState,
              query = state.searchQuery,
              onSetWishlisted = onSetWishlisted,
              onRetry = onRetryWishlist,
              onGuideClick = onWishlistGuideClick,
              onRetryFriends = onRetryWishlistFriends,
              onRetryGuides = onRetryWishlistGuides,
          )
        }
        state.guides.isNotEmpty() -> {
          val guides = visibleGuides(state.guides, state.showFavoritesOnly, state.searchQuery)
          when {
            guides.isEmpty() && state.searchQuery.isNotBlank() -> {
              CollectionMessage(C.Tag.collection_search_no_matches) { CollectionSearchNoMatches() }
            }
            guides.isEmpty() && state.showFavoritesOnly -> {
              CollectionMessage(C.Tag.collection_favorites_empty) { FavoritesEmpty() }
            }
            guides.isEmpty() -> {
              CollectionMessage(C.Tag.collection_empty_state) { CollectionEmpty() }
            }
            else -> {
              GuideGrid(
                  guides = guides,
                  onGuideClick = onGuideClick,
                  onDeleteGuide = onDeleteGuide,
                  deletingGuideIds = state.deletingGuideIds,
                  onToggleFavorite = toggleFavorite,
                  readOnly = readOnly,
                  isGuideWishlisted = isGuideWishlisted,
                  isGuideWishlistEnabled = isGuideWishlistEnabled,
                  onToggleWishlist = onToggleWishlist,
                  sharingGuideIds = state.sharingGuideIds,
                  friends = friends,
                  isLoadingFriends = isLoadingFriends,
                  friendsError = friendsError,
                  onRetryLoadingFriends = onRetryLoadingFriends,
                  onOpenSharing = onOpenSharing,
                  onSetShareAudience = onSetShareAudience,
              )
            }
          }
        }
        state.isLoadingGuides -> CollectionLoading()
        state.guidesError != null ->
            CollectionMessage(C.Tag.collection_error) {
              if (onRetryGuides != null) CollectionRetryError(onRetryGuides) else CollectionError()
            }
        state.showFavoritesOnly && !readOnly ->
            CollectionMessage(C.Tag.collection_favorites_empty) { FavoritesEmpty() }
        else -> {
          CollectionMessage(C.Tag.collection_empty_state) { CollectionEmpty(readOnly) }
        }
      }
    }
  }
}
