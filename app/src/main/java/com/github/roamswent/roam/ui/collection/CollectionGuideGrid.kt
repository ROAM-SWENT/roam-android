// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Google Antigravity <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.collection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.model.guide.SharingEligibility
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.LoadingTextPrimary
import com.github.roamswent.roam.ui.theme.LoadingTextSecondary
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.isDark
import com.github.roamswent.roam.ui.theme.photoButtonContainer
import com.github.roamswent.roam.ui.theme.secondaryText
import kotlinx.coroutines.launch

@Composable
internal fun GuideGrid(
    guides: List<Guide>,
    onGuideClick: (String) -> Unit,
    onDeleteGuide: (String) -> Unit,
    deletingGuideIds: Set<String>,
    onToggleFavorite: (Guide) -> Unit,
    readOnly: Boolean,
    isGuideWishlisted: (Guide) -> Boolean,
    isGuideWishlistEnabled: (Guide) -> Boolean,
    onToggleWishlist: ((Guide) -> Unit)?,
    sharingGuideIds: Set<String>,
    friends: List<CollectionFriend>,
    isLoadingFriends: Boolean,
    friendsError: Exception?,
    onRetryLoadingFriends: () -> Unit,
    onOpenSharing: () -> Unit,
    onSetShareAudience: (String, ShareAudience, Set<String>) -> Unit,
) {
  LazyVerticalGrid(
      columns = GridCells.Fixed(2),
      contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxSize().semantics { testTag = C.Tag.collection_grid },
  ) {
    items(guides, key = { it.id }) { guide ->
      GuideCard(
          guide,
          onClick = { onGuideClick(guide.id) },
          onDelete = { onDeleteGuide(guide.id) },
          isDeleting = guide.id in deletingGuideIds,
          onToggleFavorite = { onToggleFavorite(guide) },
          readOnly = readOnly,
          isWishlisted = isGuideWishlisted(guide),
          isWishlistEnabled = isGuideWishlistEnabled(guide),
          onToggleWishlist = onToggleWishlist?.let { toggle -> { toggle(guide) } },
          isSharing = guide.id in sharingGuideIds,
          friends = friends,
          isLoadingFriends = isLoadingFriends,
          friendsError = friendsError,
          onRetryLoadingFriends = onRetryLoadingFriends,
          onOpenSharing = onOpenSharing,
          onSetShareAudience = { audience, friendUids ->
            onSetShareAudience(guide.id, audience, friendUids)
          },
      )
    }
  }
}

@Composable
private fun GuideCard(
    guide: Guide,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    isDeleting: Boolean,
    onToggleFavorite: () -> Unit,
    readOnly: Boolean,
    isWishlisted: Boolean,
    isWishlistEnabled: Boolean,
    onToggleWishlist: (() -> Unit)?,
    isSharing: Boolean,
    friends: List<CollectionFriend>,
    isLoadingFriends: Boolean,
    friendsError: Exception?,
    onRetryLoadingFriends: () -> Unit,
    onOpenSharing: () -> Unit,
    onSetShareAudience: (ShareAudience, Set<String>) -> Unit,
) {
  var isShareDialogOpen by remember(guide.id) { mutableStateOf(false) }
  var isDeleteDialogOpen by remember(guide.id) { mutableStateOf(false) }
  Card(
      onClick = onClick,
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
      modifier = Modifier.fillMaxWidth().semantics { testTag = C.Tag.collection_card },
  ) {
    Box {
      GuidePhoto(guide)
      if (readOnly && onToggleWishlist != null) {
        WishlistButton(
            isWishlisted = isWishlisted,
            onClick = onToggleWishlist,
            modifier =
                Modifier.align(Alignment.TopEnd)
                    .padding(6.dp)
                    .background(MaterialTheme.photoButtonContainer, CircleShape),
            tag = C.Tag.collection_card_wishlist,
            enabled = isWishlistEnabled,
        )
      }
      if (!readOnly) {
        DeleteButton(
            onClick = { isDeleteDialogOpen = true },
            enabled = !isDeleting,
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
        )
        FavoriteButton(
            isFavorite = guide.isFavorite,
            onClick = onToggleFavorite,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
        )
        if (guide.sharingEligibility == SharingEligibility.TOO_FAR) {
          UnavailableShareButton(
              modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
          )
        } else {
          ShareButton(
              isSharing = isSharing,
              onClick = {
                isShareDialogOpen = true
                onOpenSharing()
              },
              modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
          )
        }
      }
    }
    Column(modifier = Modifier.padding(12.dp)) {
      Text(
          text = guide.monumentName,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Bold,
          color =
              if (MaterialTheme.isDark) MaterialTheme.colorScheme.onSurface else LoadingTextPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.semantics { testTag = C.Tag.collection_card_name },
      )
      guide.discoveryDate?.let { date ->
        Text(
            text = formatDiscoveryDate(date),
            style = MaterialTheme.typography.labelSmall,
            color =
                if (MaterialTheme.isDark) MaterialTheme.colorScheme.onSurfaceVariant
                else LoadingTextSecondary,
            modifier =
                Modifier.padding(top = 4.dp).semantics { testTag = C.Tag.collection_card_date },
        )
      }
      if (!readOnly) {
        Text(
            text = shareStatusText(guide.shareSettings),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.secondaryText,
            modifier =
                Modifier.padding(top = 4.dp).semantics { testTag = C.Tag.collection_share_status },
        )
      }
    }
  }
  if (!readOnly && isShareDialogOpen) {
    GuideSharingDialog(
        guideId = guide.id,
        monumentName = guide.monumentName,
        shareSettings = guide.shareSettings,
        friends = friends,
        isLoadingFriends = isLoadingFriends,
        friendsError = friendsError,
        isSaving = isSharing,
        onRetryLoadingFriends = onRetryLoadingFriends,
        onDismiss = { isShareDialogOpen = false },
        onConfirm = { audience, friendUids ->
          onSetShareAudience(audience, friendUids)
          isShareDialogOpen = false
        },
    )
  }
  if (!readOnly && isDeleteDialogOpen) {
    DeleteGuideDialog(
        monumentName = guide.monumentName,
        onConfirm = {
          isDeleteDialogOpen = false
          onDelete()
        },
        onDismiss = { isDeleteDialogOpen = false },
    )
  }
}

/**
 * Asks the user to confirm before [monumentName]'s guide is deleted, as the account deletion dialog
 * does. [onConfirm] deletes the guide; cancelling or dismissing the dialog calls [onDismiss] and
 * keeps it.
 */
@Composable
internal fun DeleteGuideDialog(
    monumentName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
  AlertDialog(
      onDismissRequest = onDismiss,
      modifier = Modifier.semantics { testTag = C.Tag.collection_delete_dialog },
      title = { Text(stringResource(R.string.collection_delete_confirmation_title)) },
      text = {
        Text(stringResource(R.string.collection_delete_confirmation_message, monumentName))
      },
      confirmButton = {
        TextButton(
            onClick = onConfirm,
            modifier = Modifier.semantics { testTag = C.Tag.collection_delete_confirm },
        ) {
          Text(stringResource(R.string.collection_delete), color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.semantics { testTag = C.Tag.collection_delete_cancel },
        ) {
          Text(stringResource(R.string.collection_delete_cancel))
        }
      },
  )
}

@Composable
private fun shareStatusText(settings: MonumentShareSettings): String =
    when (settings.audience) {
      ShareAudience.NONE -> stringResource(R.string.collection_share_private)
      ShareAudience.ALL_FRIENDS -> stringResource(R.string.collection_share_all_friends)
      ShareAudience.ALL_FOLLOWERS -> stringResource(R.string.collection_share_all_followers)
      ShareAudience.SELECTED_FRIENDS ->
          stringResource(R.string.collection_share_status, settings.sharedWithUids.size)
    }

@Composable
private fun ShareButton(isSharing: Boolean, onClick: () -> Unit, modifier: Modifier) {
  IconButton(
      onClick = onClick,
      enabled = !isSharing,
      modifier =
          modifier
              .size(36.dp)
              .background(MaterialTheme.photoButtonContainer, CircleShape)
              .semantics { testTag = C.Tag.collection_card_share },
  ) {
    if (isSharing) {
      CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
    } else {
      Icon(
          imageVector = Icons.Filled.Share,
          contentDescription = stringResource(R.string.collection_share_button),
          tint = MaterialTheme.accentIcon,
          modifier = Modifier.size(20.dp),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnavailableShareButton(modifier: Modifier = Modifier) {
  val tooltipState = rememberTooltipState()
  val scope = rememberCoroutineScope()
  Box(modifier = modifier) {
    TooltipBox(
        positionProvider =
            TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
          PlainTooltip { Text(stringResource(R.string.collection_share_unavailable_message)) }
        },
        state = tooltipState,
    ) {
      IconButton(
          onClick = { scope.launch { tooltipState.show() } },
          modifier =
              Modifier.size(36.dp)
                  .background(MaterialTheme.photoButtonContainer, CircleShape)
                  .semantics { testTag = C.Tag.collection_card_share },
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(20.dp)) {
          Icon(
              imageVector = Icons.Filled.Share,
              contentDescription = stringResource(R.string.collection_share_unavailable_button),
              tint = MaterialTheme.accentIcon.copy(alpha = 0.45f),
              modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

/** Trash button over the card photo. */
@Composable
private fun DeleteButton(onClick: () -> Unit, enabled: Boolean, modifier: Modifier) {
  IconButton(
      onClick = onClick,
      enabled = enabled,
      modifier =
          modifier
              .size(36.dp)
              .background(MaterialTheme.photoButtonContainer, CircleShape)
              .semantics { testTag = C.Tag.collection_card_delete },
  ) {
    Icon(
        imageVector = Icons.Filled.Delete,
        contentDescription = stringResource(R.string.collection_delete),
        tint = MaterialTheme.accentIcon,
        modifier = Modifier.size(20.dp),
    )
  }
}

/** Heart over the card photo: filled when [isFavorite], outlined otherwise. */
@Composable
private fun FavoriteButton(isFavorite: Boolean, onClick: () -> Unit, modifier: Modifier) {
  IconButton(
      onClick = onClick,
      modifier =
          modifier
              .size(36.dp)
              .background(MaterialTheme.photoButtonContainer, CircleShape)
              .semantics { testTag = C.Tag.collection_card_favorite },
  ) {
    Icon(
        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
        contentDescription =
            stringResource(
                if (isFavorite) R.string.collection_favorite_remove
                else R.string.collection_favorite_add
            ),
        tint = MaterialTheme.accentIcon,
        modifier = Modifier.size(20.dp),
    )
  }
}
