// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.screenBackground
import com.github.roamswent.roam.ui.theme.secondaryText

/**
 * Card displaying the user's activity statistics in a 2-column tile grid on the Profile Overview
 * tab.
 *
 * Shows monuments scanned, cities visited, wishlist progress, and friends count, plus an optional
 * followers/following row when [ProfileOverviewStats.isPublicAccount] is `true`.
 *
 * @param stats Aggregated [ProfileOverviewStats] values to render.
 * @param modifier Modifier applied to the outer card container.
 */
@Composable
fun ProfileStatsCard(
    stats: ProfileOverviewStats,
    modifier: Modifier = Modifier,
) {
  Card(
      modifier = modifier.fillMaxWidth().testTag(C.Tag.profile_stats_card),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
          text = stringResource(R.string.profile_stats_title),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
      )
      Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          StatTile(
              icon = Icons.Outlined.AccountBalance,
              value = stats.monumentsScanned,
              label = stringResource(R.string.profile_stats_monuments_scanned),
              tag = C.Tag.profile_stat_monuments,
              modifier = Modifier.weight(1f),
          )
          StatTile(
              icon = Icons.Outlined.LocationOn,
              value = stats.citiesVisited,
              label = stringResource(R.string.profile_stats_cities_visited),
              tag = C.Tag.profile_stat_cities,
              modifier = Modifier.weight(1f),
          )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          StatTile(
              icon = Icons.Outlined.FavoriteBorder,
              value = stats.wishlistCount,
              label =
                  stringResource(
                      R.string.profile_stats_wishlist_format,
                      stats.wishlistVisitedCount,
                  ),
              tag = C.Tag.profile_stat_wishlist,
              modifier = Modifier.weight(1f),
          )
          StatTile(
              icon = Icons.Outlined.Group,
              value = stats.friendsCount,
              label = stringResource(R.string.profile_stats_friends),
              tag = C.Tag.profile_stat_friends,
              modifier = Modifier.weight(1f),
          )
        }
        if (stats.isPublicAccount) {
          Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            StatTile(
                icon = Icons.Outlined.PersonOutline,
                value = stats.followersCount,
                label = stringResource(R.string.profile_stats_followers),
                tag = C.Tag.profile_stat_followers,
                modifier = Modifier.weight(1f),
            )
            StatTile(
                icon = Icons.Outlined.PersonOutline,
                value = stats.followingCount,
                label = stringResource(R.string.profile_stats_following),
                tag = C.Tag.profile_stat_following,
                modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StatTile(
    icon: ImageVector,
    value: Int,
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
) {
  Surface(
      modifier = modifier.heightIn(min = 96.dp).testTag(tag),
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.screenBackground,
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.accentIcon,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Text(
          text = label,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.secondaryText,
      )
    }
  }
}
