// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
package com.github.roamswent.roam.ui.monumentDetail

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.tts.TtsError
import com.github.roamswent.roam.model.tts.TtsPlaybackState
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.collection.CollectionFriend
import com.github.roamswent.roam.ui.collection.WishlistMutationSuccess
import com.github.roamswent.roam.ui.components.ProfilePicture
import com.github.roamswent.roam.ui.loading.ExploreOptInUiState
import com.github.roamswent.roam.ui.loading.ExploreUnavailableReason
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.accentContainer
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.guideCalloutContainer
import com.github.roamswent.roam.ui.theme.guideHeading
import com.github.roamswent.roam.ui.theme.guidePanel
import com.github.roamswent.roam.ui.theme.isDark
import com.github.roamswent.roam.ui.theme.monumentShareUnavailableIcon
import com.github.roamswent.roam.ui.theme.monumentShareUnavailableText
import com.github.roamswent.roam.ui.theme.monumentShareUnavailableTitle
import com.github.roamswent.roam.ui.theme.offlineNoticeContainer
import com.github.roamswent.roam.ui.theme.onAccentContainer
import com.github.roamswent.roam.ui.theme.photoButtonContainer
import com.github.roamswent.roam.ui.theme.profileTabActiveContainer
import com.github.roamswent.roam.ui.theme.profileTabActiveContent
import com.github.roamswent.roam.ui.theme.secondaryText
import kotlinx.coroutines.launch

/** Sharing data rendered below a monument guide. */
data class MonumentDetailSharingState(
    /** Current audience and selected recipients. */
    val settings: MonumentShareSettings = MonumentShareSettings(),
    /** Friends whose names and avatars can be shown in the status panel. */
    val recipients: List<CollectionFriend> = emptyList(),
    /** Whether sharing is unavailable because the photo was too far from the monument. */
    val unavailableBecauseTooFar: Boolean = false,
    /** Whether a sharing write is currently in progress. */
    val isSaving: Boolean = false,
)

private val ACTION_SPACING = 8.dp

/**
 * Whether the end of the guide is reached.
 *
 * Showing Continue shrinks the scroll viewport by [continueExtraPx], so once [wasReached] the end
 * still counts while at most that much remains to scroll. This avoids a show/hide loop, yet hides
 * Continue again if the user scrolls back up or more content loads below.
 */
internal fun isGuideEndReached(
    canScrollForward: Boolean,
    remainingScrollPx: Int,
    wasReached: Boolean,
    continueExtraPx: Int,
): Boolean = !canScrollForward || (wasReached && remainingScrollPx <= continueExtraPx)

/**
 * Shows a scrolling [guide] beneath a fixed [image]. The favourite heart is shown when [isFavorite]
 * is not null, that is once the guide is in the collection, and [showFavoriteError] shows a
 * snackbar that is reported back with [onFavoriteErrorShown]. [showSaveError] likewise tells the
 * user that a scanned guide could not be saved, reported back with [onSaveErrorShown].
 * [showAchievementError] and [showLeaderboardError] show a snackbar when the achievements or the
 * leaderboard could not be updated after the scan, reported back with [onAchievementErrorShown] and
 * [onLeaderboardErrorShown]. The Explore switch is shown only when [exploreOptIn] is not null, and
 * reports changes with [onShowInExploreChange]. Otherwise, when [exploreUnavailableReason] is not
 * null, a message explains why the guide cannot be put on Explore. [isGalleryImage] words both for
 * a gallery photo, located by its own metadata, rather than for a scan located where the user
 * stands.
 *
 * When [isOnline], [onOpenInExplore] is set and nothing blocks Explore, a small map of the
 * monument's own position ([MonumentGuide.monumentLocation]) follows the guide, and tapping it
 * calls [onOpenInExplore] with that position.
 */
@Composable
fun MonumentDetailScreen(
    image: Painter,
    guide: MonumentGuide,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean? = null,
    showSaveError: Boolean = false,
    onSaveErrorShown: () -> Unit = {},
    onFavoriteClick: () -> Unit = {},
    showFavoriteError: Boolean = false,
    onFavoriteErrorShown: () -> Unit = {},
    showRewardUnavailable: Boolean = false,
    onRewardUnavailableShown: () -> Unit = {},
    showAchievementError: Boolean = false,
    onAchievementErrorShown: () -> Unit = {},
    showLeaderboardError: Boolean = false,
    onLeaderboardErrorShown: () -> Unit = {},
    exploreOptIn: ExploreOptInUiState? = null,
    onShowInExploreChange: (Boolean) -> Unit = {},
    exploreUnavailableReason: ExploreUnavailableReason? = null,
    isGalleryImage: Boolean = false,
    isOnline: Boolean = true,
    onOpenInExplore: ((Coordinates) -> Unit)? = null,
    sharingState: MonumentDetailSharingState = MonumentDetailSharingState(),
    onShareClick: () -> Unit = {},
    showSharingError: Boolean = false,
    onSharingErrorShown: () -> Unit = {},
    showSharingControls: Boolean = true,
    showSharingAction: Boolean = true,
    showBackArrow: Boolean = false,
    isWishlisted: Boolean? = null,
    isWishlistEnabled: Boolean = true,
    onWishlistClick: () -> Unit = {},
    showWishlistError: Boolean = false,
    onWishlistErrorShown: () -> Unit = {},
    wishlistSuccess: WishlistMutationSuccess? = null,
    onWishlistSuccessShown: (Long) -> Unit = {},
    showWishlistLoadError: Boolean = false,
    onWishlistRetry: () -> Unit = {},
    ttsBinding: GuideTtsBinding? = null,
) {
  val cornerRadius = 24.dp
  val scrollState = rememberScrollState()
  var isAtGuideEnd by remember { mutableStateOf(false) }
  var continueExtraPx by remember { mutableIntStateOf(0) }
  val spacingPx = with(LocalDensity.current) { ACTION_SPACING.roundToPx() }
  // Tracks the live scroll position, so content that loads late or a new guide un-shows Continue.
  LaunchedEffect(Unit) {
    snapshotFlow {
      isGuideEndReached(
          canScrollForward = scrollState.canScrollForward,
          remainingScrollPx = scrollState.maxValue - scrollState.value,
          wasReached = isAtGuideEnd,
          continueExtraPx = continueExtraPx,
      )
    }
        .collect { isAtGuideEnd = it }
  }

  BoxWithConstraints(
      modifier =
          modifier.fillMaxSize().semantics { testTag = C.Tag.monument_detail_screen_container }
  ) {
    val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val maximumPanelFraction = (1f - (topInset + 64.dp) / maxHeight).coerceIn(0.5f, 0.85f)
    val minimumPanelFraction = (200.dp / maxHeight).coerceIn(0.2f, maximumPanelFraction)
    val panelFraction = 0.65f.coerceIn(minimumPanelFraction, maximumPanelFraction)

    Image(
        painter = image,
        contentDescription = stringResource(R.string.monument_detail_picture_description),
        contentScale = ContentScale.Crop,
        modifier =
            Modifier.fillMaxWidth()
                .height(maxHeight * (1f - panelFraction) + cornerRadius)
                .align(Alignment.TopCenter)
                .semantics { testTag = C.Tag.monument_detail_picture },
    )

    Column(
        modifier =
            Modifier.fillMaxWidth()
                .fillMaxHeight(panelFraction)
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius))
                .background(MaterialTheme.guidePanel)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                    )
                )
                .semantics { testTag = C.Tag.monument_detail_panel },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentAlignment = Alignment.TopCenter,
      ) {
        Column(
            modifier =
                Modifier.widthIn(max = 640.dp)
                    .fillMaxSize()
                    .verticalScroll(state = scrollState, overscrollEffect = null)
                    .padding(horizontal = 24.dp, vertical = 24.dp)
                    .semantics { testTag = C.Tag.monument_detail_text },
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
          Box(
              modifier =
                  Modifier.fillMaxWidth().padding(end = if (ttsBinding != null) 56.dp else 0.dp)
          ) {
            GuideHeader(guide)
          }
          if (exploreOptIn != null) {
            ShowInExploreRow(
                optIn = exploreOptIn,
                onCheckedChange = onShowInExploreChange,
                isGalleryImage = isGalleryImage,
            )
          } else if (
              exploreUnavailableReason != null &&
                  !(exploreUnavailableReason == ExploreUnavailableReason.TOO_FAR &&
                      sharingState.unavailableBecauseTooFar)
          ) {
            ExploreUnavailableMessage(
                reason = exploreUnavailableReason,
                isGalleryImage = isGalleryImage,
            )
          }
          GuideContent(guide)
          val monumentLocation = guide.monumentLocation
          if (
              isOnline &&
                  monumentLocation != null &&
                  onOpenInExplore != null &&
                  exploreUnavailableReason == null &&
                  exploreOptIn?.error == null
          ) {
            GuideMiniMap(
                monumentName = guide.monumentName,
                location = monumentLocation,
                onOpen = { onOpenInExplore(monumentLocation) },
            )
          }
          if (showSharingControls) {
            MonumentDetailSharingStatus(
                state = sharingState,
                monumentName = guide.monumentName,
            )
          }
        }
        if (ttsBinding != null) {
          GuideTtsControls(
              state = ttsBinding.state,
              onPlayPauseClick = ttsBinding.onPlayPauseClick,
              onStopClick = ttsBinding.onStopClick,
              requiresLanguageChoice = ttsBinding.requiresLanguageChoice,
              onSelectLanguage = ttsBinding.onSelectLanguageAndPlay,
              modifier = Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 16.dp),
          )
        }
      }
      if (showSharingControls && showSharingAction) {
        val isShared = sharingState.settings.audience != ShareAudience.NONE
        val showContinue = (isAtGuideEnd || isShared) && !sharingState.unavailableBecauseTooFar
        Column(
            modifier =
                Modifier.widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(ACTION_SPACING),
        ) {
          if (showContinue) {
            MonumentDetailContinueButton(
                onClick = onBackClick,
                enabled = !sharingState.isSaving,
                modifier = Modifier.onSizeChanged { continueExtraPx = it.height + spacingPx },
            )
          }
          MonumentDetailSharingButton(
              state = sharingState,
              onBackClick = onBackClick,
              onShareClick = onShareClick,
              isSecondary = showContinue,
          )
        }
      }
    }

    MonumentDetailBackButton(
        onClick = onBackClick,
        modifier = Modifier.align(Alignment.TopStart),
        showBackArrow = showBackArrow,
    )

    isFavorite?.let {
      MonumentDetailFavoriteButton(
          isFavorite = it,
          onClick = onFavoriteClick,
          modifier = Modifier.align(Alignment.TopEnd),
      )
    }

    isWishlisted?.let {
      MonumentDetailWishlistButton(
          isWishlisted = it,
          onClick = onWishlistClick,
          enabled = isWishlistEnabled,
          modifier = Modifier.align(Alignment.TopEnd),
      )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val favoriteErrorMessage = stringResource(R.string.collection_favorite_error)
    val saveErrorMessage = stringResource(R.string.monument_detail_save_error)
    val sharingErrorMessage = stringResource(R.string.collection_share_error)
    val rewardUnavailableMessage = stringResource(R.string.scan_reward_unavailable)
    val wishlistErrorMessage = stringResource(R.string.collection_wishlist_update_error)
    val wishlistAddedMessage = stringResource(R.string.collection_wishlist_added)
    val wishlistRemovedMessage = stringResource(R.string.collection_wishlist_removed)
    val achievementErrorMessage = stringResource(R.string.achievements_update_error)
    val leaderboardErrorMessage = stringResource(R.string.scan_leaderboard_record_error)
    val snackbarScope = rememberCoroutineScope()
    LaunchedEffect(wishlistSuccess) {
      wishlistSuccess?.let { success ->
        onWishlistSuccessShown(success.id)
        snackbarScope.launch {
          snackbarHostState.currentSnackbarData?.dismiss()
          snackbarHostState.showSnackbar(
              if (success.added) wishlistAddedMessage else wishlistRemovedMessage
          )
        }
      }
    }
    val wishlistLoadErrorMessage = stringResource(R.string.collection_wishlist_load_error)
    val wishlistRetryLabel = stringResource(R.string.saved_monument_detail_retry)
    LaunchedEffect(showWishlistLoadError) {
      if (showWishlistLoadError) {
        val result =
            snackbarHostState.showSnackbar(
                message = wishlistLoadErrorMessage,
                actionLabel = wishlistRetryLabel,
                duration = SnackbarDuration.Indefinite,
            )
        if (result == SnackbarResult.ActionPerformed) onWishlistRetry()
      } else {
        snackbarHostState.currentSnackbarData?.dismiss()
      }
    }
    LaunchedEffect(showWishlistError) {
      if (showWishlistError) {
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(wishlistErrorMessage)
        onWishlistErrorShown()
      }
    }
    LaunchedEffect(showSaveError) {
      if (showSaveError) {
        snackbarHostState.showSnackbar(saveErrorMessage)
        onSaveErrorShown()
      }
    }
    LaunchedEffect(showFavoriteError) {
      if (showFavoriteError) {
        snackbarHostState.showSnackbar(favoriteErrorMessage)
        onFavoriteErrorShown()
      }
    }
    LaunchedEffect(showRewardUnavailable) {
      if (showRewardUnavailable) {
        snackbarHostState.showSnackbar(rewardUnavailableMessage)
        onRewardUnavailableShown()
      }
    }
    LaunchedEffect(showSharingError) {
      if (showSharingError) {
        snackbarHostState.showSnackbar(sharingErrorMessage)
        onSharingErrorShown()
      }
    }
    LaunchedEffect(showAchievementError) {
      if (showAchievementError) {
        snackbarHostState.showSnackbar(achievementErrorMessage)
        onAchievementErrorShown()
      }
    }
    LaunchedEffect(showLeaderboardError) {
      if (showLeaderboardError) {
        snackbarHostState.showSnackbar(leaderboardErrorMessage)
        onLeaderboardErrorShown()
      }
    }
    val ttsLanguageFallbackMessage = stringResource(R.string.monument_detail_tts_language_fallback)
    LaunchedEffect(ttsBinding?.state) {
      val state = ttsBinding?.state
      if (
          state != null &&
              state.playbackState != TtsPlaybackState.IDLE &&
              state.error == TtsError.LANGUAGE_UNSUPPORTED
      ) {
        snackbarHostState.showSnackbar(ttsLanguageFallbackMessage)
        ttsBinding.onErrorShown()
      }
    }
    if (ttsBinding != null && ttsBinding.state.playbackState == TtsPlaybackState.IDLE) {
      ttsBinding.state.error?.let { ttsError ->
        val errorMessageRes =
            when (ttsError) {
              TtsError.LANGUAGE_UNSUPPORTED -> R.string.monument_detail_tts_missing_voice_message
              TtsError.SYNTHESIS_ERROR -> R.string.monument_detail_tts_playback_error
              TtsError.INIT_FAILED -> R.string.monument_detail_tts_init_error
            }
        AlertDialog(
            onDismissRequest = ttsBinding.onErrorShown,
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.guidePanel,
            titleContentColor = MaterialTheme.guideHeading,
            textContentColor = MaterialTheme.secondaryText,
            title = {
              Text(
                  text = stringResource(R.string.monument_detail_tts_missing_voice_title),
                  style = MaterialTheme.typography.titleMedium,
              )
            },
            text = {
              Text(
                  text = stringResource(errorMessageRes),
                  style = MaterialTheme.typography.bodyMedium,
              )
            },
            confirmButton = {
              Button(
                  onClick = {
                    ttsBinding.onErrorShown()
                    ttsBinding.onOpenTtsSettings()
                  },
                  modifier = Modifier.heightIn(min = 48.dp),
                  colors =
                      ButtonDefaults.buttonColors(
                          containerColor = MaterialTheme.profileTabActiveContainer,
                          contentColor = MaterialTheme.profileTabActiveContent,
                      ),
              ) {
                Text(stringResource(R.string.monument_detail_tts_open_settings))
              }
            },
            dismissButton = {
              TextButton(
                  onClick = ttsBinding.onErrorShown,
                  modifier = Modifier.heightIn(min = 48.dp),
                  colors =
                      ButtonDefaults.textButtonColors(
                          contentColor = MaterialTheme.guideHeading,
                      ),
              ) {
                Text(stringResource(R.string.monument_detail_tts_dismiss))
              }
            },
            modifier = Modifier.testTag(C.Tag.monument_detail_tts_missing_voice_dialog),
        )
      }
    }
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
    )
  }
}

/** Shows the current sharing audience at the bottom of the scrollable guide content. */
@Composable
private fun MonumentDetailSharingStatus(
    state: MonumentDetailSharingState,
    monumentName: String,
    modifier: Modifier = Modifier,
) {
  Column(
      modifier = modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (!state.unavailableBecauseTooFar && state.settings.audience == ShareAudience.NONE) {
      Spacer(Modifier.height(8.dp))
    }

    when {
      state.unavailableBecauseTooFar -> {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.offlineNoticeContainer)
                    .padding(start = 12.dp, top = 16.dp, end = 16.dp, bottom = 16.dp)
                    .semantics { testTag = C.Tag.monument_detail_share_unavailable },
            verticalAlignment = Alignment.Top,
        ) {
          Icon(
              imageVector = if (MaterialTheme.isDark) Icons.Filled.Info else Icons.Outlined.Info,
              contentDescription = null,
              tint = MaterialTheme.monumentShareUnavailableIcon,
          )
          Spacer(Modifier.width(10.dp))
          Column {
            Text(
                text = stringResource(R.string.monument_detail_share_unavailable_title),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.monumentShareUnavailableTitle,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text =
                    stringResource(
                        R.string.monument_detail_share_unavailable_message,
                        monumentName,
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.monumentShareUnavailableText,
            )
          }
        }
      }
      state.settings.audience == ShareAudience.NONE -> {
        Row(
            modifier =
                Modifier.fillMaxWidth().semantics { testTag = C.Tag.monument_detail_share_status },
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = null,
              tint = MaterialTheme.secondaryText,
          )
          Spacer(Modifier.width(8.dp))
          Text(
              text = stringResource(R.string.monument_detail_not_shared),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.secondaryText,
          )
        }
      }
      else -> {
        SharedRecipientsStatus(
            recipients = state.recipients,
            modifier = Modifier.semantics { testTag = C.Tag.monument_detail_share_status },
        )
      }
    }
  }
}

/** Primary filled button shown at the end of the guide; acts like the back button. */
@Composable
private fun MonumentDetailContinueButton(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier,
) {
  MonumentDetailActionButton(
      label = stringResource(R.string.monument_detail_continue),
      testTag = C.Tag.monument_detail_continue_button,
      onClick = onClick,
      enabled = enabled,
      containerColor = MaterialTheme.accentContainer,
      contentColor = MaterialTheme.onAccentContainer,
      icon = null,
      modifier = modifier,
  )
}

/** Shared full-width action button used by the Continue and sharing actions. */
@Composable
private fun MonumentDetailActionButton(
    label: String,
    testTag: String,
    onClick: () -> Unit,
    enabled: Boolean,
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector?,
    modifier: Modifier,
) {
  Button(
      onClick = onClick,
      enabled = enabled,
      modifier = modifier.fillMaxWidth().heightIn(min = 52.dp).semantics { this.testTag = testTag },
      colors =
          ButtonDefaults.buttonColors(containerColor = containerColor, contentColor = contentColor),
  ) {
    if (icon != null) {
      Icon(imageVector = icon, contentDescription = null)
      Spacer(Modifier.width(16.dp))
    }
    Text(text = label, style = MaterialTheme.typography.labelLarge)
  }
}

/**
 * Share / manage-sharing action. When [isSecondary] (Continue is the primary action) it uses the
 * muted container instead of the accent one.
 */
@Composable
private fun MonumentDetailSharingButton(
    state: MonumentDetailSharingState,
    onBackClick: () -> Unit,
    onShareClick: () -> Unit,
    isSecondary: Boolean,
) {
  val isPrimary = state.settings.audience == ShareAudience.NONE && !isSecondary
  MonumentDetailActionButton(
      label =
          stringResource(
              when {
                state.unavailableBecauseTooFar -> R.string.monument_detail_continue
                state.settings.audience == ShareAudience.NONE ->
                    R.string.monument_detail_share_with_friends
                else -> R.string.monument_detail_manage_sharing
              }
          ),
      testTag = C.Tag.monument_detail_share_button,
      onClick = if (state.unavailableBecauseTooFar) onBackClick else onShareClick,
      enabled = !state.isSaving,
      containerColor =
          if (isPrimary) MaterialTheme.accentContainer else MaterialTheme.guideCalloutContainer,
      contentColor = if (isPrimary) MaterialTheme.onAccentContainer else MaterialTheme.accentIcon,
      icon = if (state.unavailableBecauseTooFar) null else Icons.Filled.Share,
      modifier = Modifier,
  )
}

@Composable
private fun SharedRecipientsStatus(
    recipients: List<CollectionFriend>,
    modifier: Modifier = Modifier,
) {
  val names = recipients.map { it.username }
  val text =
      when (names.size) {
        0 -> stringResource(R.string.monument_detail_shared_with_friends)
        1 -> stringResource(R.string.monument_detail_shared_with_one, names[0])
        2 -> stringResource(R.string.monument_detail_shared_with_two, names[0], names[1])
        else ->
            if (names.size == 3) {
              stringResource(
                  R.string.monument_detail_shared_with_one_other,
                  names[0],
                  names[1],
              )
            } else {
              stringResource(
                  R.string.monument_detail_shared_with_others,
                  names[0],
                  names[1],
                  names.size - 2,
              )
            }
      }
  Row(
      modifier =
          modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(16.dp))
              .background(MaterialTheme.guideCalloutContainer)
              .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(modifier = Modifier.widthIn(max = 88.dp)) {
      recipients.take(2).forEachIndexed { index, friend ->
        ProfilePicture(
            name = friend.username,
            avatarBytes = friend.avatarBytes,
            modifier =
                Modifier.offset(x = (-12 * index).dp).size(32.dp).semantics {
                  testTag = "${C.Tag.monument_detail_share_avatar}_$index"
                },
            textStyle = MaterialTheme.typography.labelSmall,
        )
      }
    }
    Spacer(Modifier.width(8.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.accentIcon,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.weight(1f),
    )
  }
}

/** Heart over the photo, styled like the one on collection cards: filled when [isFavorite]. */
@Composable
private fun MonumentDetailFavoriteButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  IconButton(
      onClick = onClick,
      modifier =
          modifier
              .windowInsetsPadding(
                  WindowInsets.safeDrawing.only(
                      WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                  )
              )
              .padding(16.dp)
              .size(44.dp)
              .semantics { testTag = C.Tag.monument_detail_favorite_button },
      colors =
          IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.photoButtonContainer),
  ) {
    Icon(
        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
        contentDescription =
            stringResource(
                if (isFavorite) R.string.collection_favorite_remove
                else R.string.collection_favorite_add
            ),
        tint = MaterialTheme.accentIcon,
    )
  }
}

@Composable
private fun MonumentDetailWishlistButton(
    isWishlisted: Boolean,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
  IconButton(
      onClick = onClick,
      enabled = enabled,
      modifier =
          modifier
              .windowInsetsPadding(
                  WindowInsets.safeDrawing.only(
                      WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                  )
              )
              .padding(16.dp)
              .size(44.dp)
              .semantics { testTag = C.Tag.monument_detail_wishlist_button },
      colors =
          IconButtonDefaults.iconButtonColors(
              containerColor = MaterialTheme.photoButtonContainer,
              disabledContainerColor = MaterialTheme.photoButtonContainer,
          ),
  ) {
    Icon(
        imageVector = if (isWishlisted) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
        contentDescription =
            stringResource(
                if (isWishlisted) R.string.collection_wishlist_remove
                else R.string.collection_wishlist_add
            ),
        tint = MaterialTheme.accentIcon,
    )
  }
}

/**
 * Switch that puts the saved guide on Explore at the place it was scanned, or for a gallery photo
 * ([isGalleryImage]) at the place the photo was taken.
 */
@Composable
private fun ShowInExploreRow(
    optIn: ExploreOptInUiState,
    onCheckedChange: (Boolean) -> Unit,
    isGalleryImage: Boolean,
    modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = optIn.isShownInExplore,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                )
                .semantics { testTag = C.Tag.monument_detail_show_in_explore },
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
        Text(
            text = stringResource(R.string.monument_detail_show_in_explore),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text =
                stringResource(
                    if (isGalleryImage) R.string.monument_detail_show_in_explore_supporting_photo
                    else R.string.monument_detail_show_in_explore_supporting
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      // The row handles the toggle, so the switch is only its visual state.
      Switch(checked = optIn.isShownInExplore, onCheckedChange = null)
    }
    if (optIn.error != null) {
      Text(
          text = stringResource(R.string.monument_detail_show_in_explore_error),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.semantics { testTag = C.Tag.monument_detail_show_in_explore_error },
      )
    }
  }
}

/**
 * Explains why the guide cannot be put on Explore, shown in place of the Explore switch. For a
 * gallery photo ([isGalleryImage]) the observed location is the photo's, not the user's.
 */
@Composable
private fun ExploreUnavailableMessage(
    reason: ExploreUnavailableReason,
    isGalleryImage: Boolean,
    modifier: Modifier = Modifier,
) {
  val message =
      when (reason) {
        ExploreUnavailableReason.NO_OBSERVED_LOCATION ->
            if (isGalleryImage) R.string.monument_detail_explore_unavailable_no_photo_location
            else R.string.monument_detail_explore_unavailable_no_location
        ExploreUnavailableReason.NO_MONUMENT_LOCATION ->
            R.string.monument_detail_explore_unavailable_no_monument_location
        ExploreUnavailableReason.TOO_FAR ->
            if (isGalleryImage) R.string.monument_detail_explore_unavailable_photo_too_far
            else R.string.monument_detail_explore_unavailable_too_far
      }
  Text(
      text = stringResource(message),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier =
          modifier.fillMaxWidth().semantics { testTag = C.Tag.monument_detail_explore_unavailable },
  )
}

@Composable
fun MonumentDetailBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBackArrow: Boolean = false,
) {
  IconButton(
      onClick = onClick,
      modifier =
          modifier
              .windowInsetsPadding(
                  WindowInsets.safeDrawing.only(
                      WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                  )
              )
              .padding(16.dp)
              .size(44.dp)
              .semantics { testTag = C.Tag.monument_detail_back_button },
      colors =
          IconButtonDefaults.iconButtonColors(
              containerColor = MaterialTheme.photoButtonContainer,
              contentColor = MaterialTheme.accentIcon,
          ),
  ) {
    Icon(
        imageVector = if (showBackArrow) Icons.AutoMirrored.Filled.ArrowBack else Icons.Filled.Home,
        contentDescription =
            stringResource(
                if (showBackArrow) R.string.collection_back_description
                else R.string.monument_detail_home_description
            ),
    )
  }
}

@Preview(showBackground = true)
@Composable
fun PreviewMonumentDetailScreen() {
  SampleAppTheme(darkTheme = false, dynamicColor = false) {
    MonumentDetailScreen(
        image = painterResource(id = android.R.drawable.ic_menu_gallery),
        guide =
            MonumentGuide(
                monumentName = "Eiffel Tower",
                confidence = 0.92,
                history =
                    "Built in 1889 as the entrance arch for the World's Fair, the Eiffel Tower " +
                        "was designed by Gustave Eiffel's engineering company and was initially " +
                        "criticized before becoming an enduring icon of Paris.",
                facts =
                    listOf(
                        "330 meters tall, the tallest structure in the world until 1930.",
                        "Repainted every seven years with around 60 tonnes of paint.",
                        "Grows up to 15 centimeters taller in summer due to thermal expansion.",
                    ),
                culture =
                    "The globally recognized symbol of Paris and France, epitomizing romance, " +
                        "elegance, and 19th-century industrial architecture.",
                language = "en",
            ),
        onBackClick = {},
        isFavorite = true,
    )
  }
}
