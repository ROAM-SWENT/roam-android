// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
package com.github.roamswent.roam.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.guideHeading
import com.github.roamswent.roam.ui.theme.nearbyBadgeContainer
import com.github.roamswent.roam.ui.theme.nearbyStatusText
import com.github.roamswent.roam.ui.theme.secondaryText

private val BadgeSize = 40.dp
private val GlyphSize = 20.dp
private val SecondarySize = 14.dp
private val RowSpacing = 8.dp
private val IndicatorInset = 3.dp
private val IndicatorSpacing = 4.dp
private val Dash = 3.dp
private val StrokeWidth = 1.dp

/** Shows a primary relationship and any additional favourite or wishlist membership. */
@Composable
internal fun NearbyRecommendation(
    entry: ExploreNearbyEntry,
    distance: Double?,
    artwork: Map<String?, MarkerAvatarArtwork>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
  val owned = entry.status == NearbyStatus.LIKED || entry.status == NearbyStatus.COLLECTED
  Row(
      modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .clickable(role = Role.Button, onClick = onClick)
          .padding(vertical = RowSpacing),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(RowSpacing),
  ) {
    NearbyBadge(entry, artwork)
    Column(Modifier.weight(1f)) {
      Text(
          entry.landmark.name,
          color = MaterialTheme.guideHeading,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
      Text(
          entry.description(),
          style = MaterialTheme.typography.bodySmall,
          color = if (owned) MaterialTheme.nearbyStatusText else MaterialTheme.secondaryText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
    }
    Column(horizontalAlignment = Alignment.End) {
      if (distance != null)
          Text(
              nearbyDistanceLabel(distance, compact = true),
              style = MaterialTheme.typography.labelMedium,
          )
      Row(horizontalArrangement = Arrangement.spacedBy(IndicatorSpacing)) {
        if (entry.liked && entry.status != NearbyStatus.LIKED)
            Icon(
                Icons.Default.Favorite,
                stringResource(R.string.explore_nearby_liked),
                Modifier.size(SecondarySize),
                tint = MaterialTheme.accentIcon,
            )
        if (entry.wishlisted && entry.status != NearbyStatus.WISHLIST)
            Icon(
                Icons.Default.Bookmark,
                stringResource(R.string.explore_friend_wishlist_saved),
                Modifier.size(SecondarySize),
                tint = MaterialTheme.accentIcon,
            )
      }
    }
  }
}

@Composable
private fun ExploreFriendMonuments.displayName() =
    profile?.username?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.friends_shared_monument_unknown_friend)

@Composable
private fun ExploreNearbyEntry.description(): String =
    when (status) {
      NearbyStatus.FRIENDS -> {
        val first = scanners.first().displayName()
        val others = scanners.size - 1
        if (others == 0) stringResource(R.string.explore_nearby_scanned, first)
        else pluralStringResource(R.plurals.explore_nearby_friends, others, first, others)
      }
      NearbyStatus.SHARED ->
          stringResource(R.string.explore_nearby_shared, avatars.first().displayName())
      NearbyStatus.WISHLIST -> stringResource(R.string.explore_friend_wishlist_saved)
      NearbyStatus.LIKED -> stringResource(R.string.explore_nearby_liked)
      NearbyStatus.COLLECTED -> stringResource(R.string.explore_nearby_collected)
      NearbyStatus.NEW -> stringResource(R.string.explore_nearby_discover)
    }

@Composable
private fun NearbyBadge(entry: ExploreNearbyEntry, artwork: Map<String?, MarkerAvatarArtwork>) {
  val accent = MaterialTheme.accentIcon
  if (entry.avatars.isNotEmpty()) {
    val images =
        entry.avatars.map {
          artwork[it.ownerUid]
              ?: rememberMarkerAvatarArtwork(it.displayName(), it.profile?.avatarBytes)
        }
    Box(Modifier.size(BadgeSize), contentAlignment = Alignment.Center) {
      PreviewAvatarStack(images, (entry.scanners.size - images.size).coerceAtLeast(0))
      if (entry.status == NearbyStatus.SHARED)
          Icon(
              Icons.AutoMirrored.Filled.Send,
              null,
              Modifier.align(Alignment.BottomEnd)
                  .size(GlyphSize)
                  .background(accent, CircleShape)
                  .padding(IndicatorInset),
              tint = MaterialTheme.cardContainer,
          )
    }
    return
  }
  val outline = MaterialTheme.secondaryText
  val background =
      if (entry.status == NearbyStatus.NEW)
          Modifier.drawBehind {
            val dash = Dash.toPx()
            val width = StrokeWidth.toPx()
            drawCircle(
                outline,
                radius = (size.minDimension - width) / 2,
                style =
                    Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
            )
          }
      else Modifier.background(MaterialTheme.nearbyBadgeContainer, CircleShape)
  Box(Modifier.size(BadgeSize).then(background), contentAlignment = Alignment.Center) {
    Icon(
        when (entry.status) {
          NearbyStatus.WISHLIST -> Icons.Default.Bookmark
          NearbyStatus.LIKED -> Icons.Default.Favorite
          NearbyStatus.COLLECTED -> Icons.Default.Check
          else -> Icons.Default.AutoAwesome
        },
        null,
        Modifier.size(GlyphSize),
        tint = accent,
    )
  }
}
