// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Google Antigravity <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.collection

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.wishlist.WishlistUnavailableReason
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.components.ProfilePicture
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.secondaryText

@Composable
internal fun WishlistContent(
    wishlistState: WishlistUiState,
    query: String,
    onSetWishlisted: (String, Boolean) -> Unit,
    onRetry: () -> Unit,
    onGuideClick: (String, String) -> Unit,
    onRetryFriends: () -> Unit,
    onRetryGuides: () -> Unit,
) {
  val monuments = wishlistState.monuments
  val matches = monuments.filter { monument ->
    matchesText(listOf(monument.name, monument.locationLabel()).joinToString(" "), query)
  }
  Column {
    CollectionInfoBanner(
        text = stringResource(R.string.collection_wishlist_info),
        tag = C.Tag.collection_wishlist_info,
    )
    if (monuments.isNotEmpty() && wishlistState.error != null) WishlistRetryError(onRetry)
    if (
        monuments.isNotEmpty() &&
            (wishlistState.scannedByError != null || wishlistState.wishlistedByError != null)
    ) {
      Row(
          modifier =
              Modifier.fillMaxWidth().padding(horizontal = 20.dp).semantics {
                testTag = C.Tag.collection_wishlist_friends_error
              },
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
            text = stringResource(R.string.collection_wishlist_friends_error),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.secondaryText,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onRetryFriends,
            modifier = Modifier.semantics { testTag = C.Tag.collection_wishlist_friends_retry },
        ) {
          Text(stringResource(R.string.saved_monument_detail_retry))
        }
      }
    }
    if (monuments.isEmpty() && wishlistState.isLoading) {
      CollectionLoading()
    } else if (monuments.isEmpty() && wishlistState.error != null) {
      CollectionMessage(C.Tag.collection_error) { WishlistRetryError(onRetry) }
    } else if (matches.isEmpty()) {
      CollectionMessage(
          if (query.isNotBlank()) C.Tag.collection_search_no_matches
          else C.Tag.collection_wishlist_empty
      ) {
        if (query.isNotBlank()) CollectionSearchNoMatches() else WishlistEmpty()
      }
    } else {
      LazyColumn(
          modifier = Modifier.fillMaxWidth(),
          contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(matches, key = { it.id }) { monument ->
          val ownerUid = monument.sourceOwnerUid
          val guideId = monument.sourceGuideId
          WishlistCard(
              monument = monument,
              isWishlisted = monument.isWishlisted,
              enabled = !wishlistState.isLoading && wishlistState.error == null,
              onGuideClick =
                  if (!monument.unavailable && ownerUid != null && guideId != null) {
                    { onGuideClick(ownerUid, guideId) }
                  } else null,
              onRetryGuide = onRetryGuides,
              isRetrying = wishlistState.isRefreshingAvailability,
          ) {
            onSetWishlisted(monument.id, !monument.isWishlisted)
          }
        }
      }
    }
  }
}

@Composable
private fun WishlistCard(
    monument: WishlistMonument,
    isWishlisted: Boolean,
    enabled: Boolean,
    onGuideClick: (() -> Unit)?,
    onRetryGuide: () -> Unit,
    isRetrying: Boolean,
    onToggleWishlist: () -> Unit,
) {
  Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
      modifier =
          Modifier.fillMaxWidth()
              .then(
                  if (onGuideClick != null) Modifier.clickable(onClick = onGuideClick) else Modifier
              )
              .semantics { testTag = C.Tag.collection_wishlist_card },
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
      WishlistPhoto(monument)
      Column(modifier = Modifier.weight(1f)) {
        Text(
            text = monument.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val location =
            monument.locationLabel().ifBlank {
              monument.location
                  ?.let {
                    stringResource(
                        R.string.collection_wishlist_coordinates,
                        it.latitude,
                        it.longitude,
                    )
                  }
                  .orEmpty()
            }
        if (location.isNotEmpty()) {
          Row(verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = Icons.Outlined.LocationOn,
                contentDescription = null,
                tint = MaterialTheme.secondaryText,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = location,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
          }
        }
        if (monument.unavailable) {
          // Only a temporary failure can be retried: a deleted or unshared guide is gone.
          if (monument.unavailableReason == WishlistUnavailableReason.UNKNOWN) {
            Text(
                text = stringResource(R.string.collection_wishlist_guide_load_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.secondaryText,
            )
            TextButton(
                onClick = onRetryGuide,
                enabled = !isRetrying,
                modifier = Modifier.semantics { testTag = C.Tag.collection_wishlist_guide_retry },
            ) {
              if (isRetrying) {
                CircularProgressIndicator(
                    modifier =
                        Modifier.size(16.dp).semantics {
                          testTag = C.Tag.collection_wishlist_guide_retry_progress
                        },
                    strokeWidth = 2.dp,
                )
              } else {
                Text(stringResource(R.string.saved_monument_detail_retry))
              }
            }
          } else {
            Text(
                text = stringResource(R.string.collection_wishlist_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.secondaryText,
            )
          }
        }
        WishlistFriendsRow(monument.scannedBy, wishlisted = false)
        WishlistFriendsRow(monument.wishlistedBy, wishlisted = true)
      }
      WishlistButton(isWishlisted, onToggleWishlist, Modifier, enabled = enabled)
    }
  }
}

@Composable
private fun WishlistFriendsRow(friends: List<WishlistFriend>, wishlisted: Boolean) {
  if (friends.isEmpty()) return
  val text =
      if (friends.size == 1) {
        stringResource(
            if (wishlisted) R.string.collection_wishlist_wishlisted_by
            else R.string.collection_wishlist_scanned_by,
            friends.first().name.ifBlank {
              stringResource(R.string.collection_wishlist_unknown_friend)
            },
        )
      } else {
        pluralStringResource(
            if (wishlisted) R.plurals.collection_wishlist_wishlisted_by_friends
            else R.plurals.collection_wishlist_scanned_by_friends,
            friends.size,
            friends.size,
        )
      }
  Row(
      modifier = Modifier.padding(top = 8.dp).semantics(mergeDescendants = true) {},
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
      friends.take(3).forEach { friend -> WishlistFriendAvatar(friend) }
    }
    if (friends.size > 3) {
      Text(
          text = stringResource(R.string.collection_wishlist_more_friends, friends.size - 3),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.accentIcon,
          modifier = Modifier.semantics { testTag = C.Tag.collection_wishlist_more_friends },
      )
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.secondaryText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun WishlistFriendAvatar(friend: WishlistFriend) {
  Box(modifier = Modifier.size(24.dp).semantics { testTag = C.Tag.collection_wishlist_avatar }) {
    ProfilePicture(
        name = friend.name.ifBlank { stringResource(R.string.collection_wishlist_unknown_friend) },
        avatarBytes = friend.avatarBytes,
        modifier = Modifier.fillMaxSize(),
        textStyle = MaterialTheme.typography.labelSmall,
    )
    if (friend.avatarBytes == null && !friend.avatarUrl.isNullOrBlank()) {
      AsyncImage(
          model = friend.avatarUrl,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.matchParentSize().clip(CircleShape),
      )
    }
  }
}

private fun WishlistMonument.locationLabel(): String =
    listOf(city, country).filter { it.isNotBlank() }.joinToString(", ")

@Composable
internal fun WishlistButton(
    isWishlisted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = C.Tag.collection_wishlist_button,
    enabled: Boolean = true,
) {
  IconButton(
      onClick = onClick,
      enabled = enabled,
      modifier = modifier.size(36.dp).semantics { testTag = tag },
  ) {
    Icon(
        imageVector = if (isWishlisted) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
        contentDescription =
            stringResource(
                if (isWishlisted) R.string.collection_wishlist_remove
                else R.string.collection_wishlist_add
            ),
        tint = MaterialTheme.accentIcon,
        modifier = Modifier.size(20.dp),
    )
  }
}
