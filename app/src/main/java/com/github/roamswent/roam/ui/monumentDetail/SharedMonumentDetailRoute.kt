// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
package com.github.roamswent.roam.ui.monumentDetail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.rememberAsyncImagePainter
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.guide.toMonumentGuide
import com.github.roamswent.roam.model.wishlist.FirestoreWishlistRepository
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.collection.WishlistViewModel
import com.github.roamswent.roam.ui.components.RoamLoadingIndicator
import kotlinx.coroutines.CancellationException

private sealed interface SharedGuideState {
  data object Loading : SharedGuideState

  data object Missing : SharedGuideState

  data object Error : SharedGuideState

  data class Loaded(val guide: Guide) : SharedGuideState
}

/** Shows the monument [guideId] that [ownerUid] shares with the user. */
@Composable
fun SharedMonumentDetailRoute(
    ownerUid: String,
    guideId: String,
    repository: MonumentSharingRepository,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBackArrow: Boolean = false,
    wishlistRepository: WishlistRepository? = null,
) {
  val resolvedWishlistRepository =
      remember(wishlistRepository) { wishlistRepository ?: FirestoreWishlistRepository() }
  val wishlistViewModel: WishlistViewModel = viewModel {
    WishlistViewModel(resolvedWishlistRepository)
  }
  val wishlistState by wishlistViewModel.uiState.collectAsState()
  LaunchedEffect(wishlistViewModel) { wishlistViewModel.loadWishlistEntries() }
  var attempt by remember(ownerUid, guideId, repository) { mutableIntStateOf(0) }
  val state by
      produceState<SharedGuideState>(
          SharedGuideState.Loading,
          ownerUid,
          guideId,
          repository,
          attempt,
      ) {
        value = SharedGuideState.Loading
        value =
            try {
              repository.getSharedGuideFrom(ownerUid, guideId)?.let { SharedGuideState.Loaded(it) }
                  ?: SharedGuideState.Missing
            } catch (exception: CancellationException) {
              throw exception
            } catch (_: Exception) {
              SharedGuideState.Error
            }
      }

  when (val current = state) {
    is SharedGuideState.Loaded -> {
      val monumentGuide = remember(current.guide) { current.guide.toMonumentGuide() }
      val ttsBinding = rememberGuideTtsBinding(monumentGuide)
      MonumentDetailScreen(
          image = rememberAsyncImagePainter(current.guide.photoBytes),
          guide = monumentGuide,
          onBackClick = {
            ttsBinding.onStopClick()
            onBackClick()
          },
          modifier = modifier,
          showSharingControls = false,
          showBackArrow = showBackArrow,
          isWishlisted = (ownerUid to current.guide.id) in wishlistState.guideKeys,
          isWishlistEnabled = !wishlistState.isLoading && wishlistState.error == null,
          onWishlistClick = { wishlistViewModel.toggleGuide(ownerUid, current.guide) },
          showWishlistError = wishlistState.mutationError != null,
          onWishlistErrorShown = wishlistViewModel::clearMutationError,
          wishlistSuccess = wishlistState.mutationSuccess,
          onWishlistSuccessShown = wishlistViewModel::clearMutationSuccess,
          showWishlistLoadError = wishlistState.error != null,
          onWishlistRetry = wishlistViewModel::retryLoadingWishlist,
          ttsState = ttsBinding.state,
          onTtsPlayPauseClick = ttsBinding.onPlayPauseClick,
          onTtsStopClick = ttsBinding.onStopClick,
          onTtsErrorShown = ttsBinding.onErrorShown,
          ttsRequiresLanguageChoice = ttsBinding.requiresLanguageChoice,
          onTtsSelectLanguage = ttsBinding.onSelectLanguageAndPlay,
          onOpenTtsSettings = ttsBinding.onOpenTtsSettings,
      )
    }
    SharedGuideState.Loading ->
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          RoamLoadingIndicator(
              message = stringResource(R.string.loading_guide),
              testTag = C.Tag.shared_monument_detail_loading,
          )
        }
    SharedGuideState.Error ->
        SavedMonumentDetailMessage(
            messageRes = R.string.saved_monument_detail_error,
            tag = C.Tag.shared_monument_detail_error,
            onBackClick = onBackClick,
            onRetry = { attempt++ },
            modifier = modifier,
            retryTag = C.Tag.shared_monument_detail_retry,
            showBackArrow = showBackArrow,
        )
    SharedGuideState.Missing ->
        SavedMonumentDetailMessage(
            messageRes = R.string.shared_monument_detail_not_found,
            tag = C.Tag.shared_monument_detail_not_found,
            onBackClick = onBackClick,
            onRetry = null,
            modifier = modifier,
            showBackArrow = showBackArrow,
        )
  }
}
