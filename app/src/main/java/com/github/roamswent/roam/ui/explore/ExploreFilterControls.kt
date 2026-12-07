// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.ui.theme.accentContainer
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.onAccentContainer

/** Shows category controls and, in Friends mode, a second row of available contributors. */
@Composable
internal fun ExploreFilterControls(
    map: ExploreFilteredMap,
    artwork: Map<String?, MarkerAvatarArtwork>,
    onCategory: (ExploreFilter) -> Unit,
    onFriend: (String?) -> Unit,
) {
  Column {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
      val spacing = 8.dp
      val categories = ExploreFilter.entries
      val chipWidth =
          ((maxWidth - spacing * (categories.size - 1)) / categories.size).coerceAtLeast(48.dp)
      Row(
          Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(spacing),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        for (category in categories) {
          val label =
              when (category) {
                ExploreFilter.ALL -> R.string.explore_filter_all
                ExploreFilter.MINE -> R.string.explore_filter_mine
                ExploreFilter.FRIENDS -> R.string.explore_filter_friends
                ExploreFilter.NEARBY -> R.string.explore_filter_nearby
              }
          val icon =
              when (category) {
                ExploreFilter.ALL -> Icons.Outlined.Public
                ExploreFilter.MINE -> Icons.Outlined.Person
                ExploreFilter.FRIENDS -> Icons.Outlined.Groups
                ExploreFilter.NEARBY -> Icons.Outlined.NearMe
              }
          ExploreMapChip(
              stringResource(label),
              map.selection.category == category,
              { onCategory(category) },
              Modifier.widthIn(min = chipWidth)
                  .testTag("explore_filter_${category.name.lowercase(java.util.Locale.ROOT)}"),
          ) {
            Icon(
                icon,
                contentDescription = null,
                modifier =
                    Modifier.size(FilterChipDefaults.IconSize)
                        .testTag(
                            "explore_filter_icon_${category.name.lowercase(java.util.Locale.ROOT)}"
                        ),
            )
          }
        }
      }
    }
    if (map.selection.category == ExploreFilter.FRIENDS) {
      Row(
          Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(start = 12.dp, end = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ExploreMapChip(
            stringResource(R.string.explore_filter_everyone),
            map.selection.friendUid == null,
            { onFriend(null) },
            Modifier.testTag("explore_friend_everyone"),
        ) {
          Icon(Icons.Outlined.Groups, contentDescription = null)
        }
        map.friendOptions.forEachIndexed { index, friend ->
          key(friend.ownerUid) {
            val name = previewFriendName(friend.profile, index + 1)
            ExploreMapChip(
                name,
                map.selection.friendUid == friend.ownerUid,
                { onFriend(friend.ownerUid) },
                Modifier.testTag("explore_filter_friend_${friend.ownerUid}"),
            ) {
              artwork[friend.ownerUid]?.let { PreviewAvatarStack(listOf(it), extra = 0) }
            }
          }
        }
      }
    }
  }
}

/** Applies consistent colors, selected semantics, and touch targets to map filter chips. */
@Composable
private fun ExploreMapChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    icon: (@Composable () -> Unit)? = null,
) {
  FilterChip(
      selected = selected,
      onClick = onClick,
      label = { Text(label) },
      modifier = modifier.heightIn(min = 36.dp),
      leadingIcon = icon,
      shape = CircleShape,
      colors =
          FilterChipDefaults.filterChipColors(
              containerColor = MaterialTheme.cardContainer,
              selectedContainerColor = MaterialTheme.accentContainer,
              selectedLabelColor = MaterialTheme.onAccentContainer,
              selectedLeadingIconColor = MaterialTheme.onAccentContainer,
          ),
  )
}

/** Displays the distinct shared-monument total and the matching contributors in pin order. */
@Composable
internal fun ExploreFriendSummary(
    monumentCount: Int,
    owners: List<String>,
    artwork: Map<String?, MarkerAvatarArtwork>,
    modifier: Modifier = Modifier,
) {
  ExplorePreviewSurface(modifier.testTag("explore_friend_summary"), isExpanded = false) {
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      val visible = owners.take(MAX_STACKED_AVATARS)
      if (visible.isNotEmpty()) {
        PreviewAvatarStack(visible.map(artwork::getValue), owners.size - visible.size)
      }
      Column(Modifier.weight(1f)) {
        Text(
            pluralStringResource(R.plurals.explore_summary_monuments, monumentCount, monumentCount),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            pluralStringResource(R.plurals.explore_summary_friends, owners.size, owners.size),
            style = MaterialTheme.typography.bodySmall,
        )
      }
    }
  }
}
