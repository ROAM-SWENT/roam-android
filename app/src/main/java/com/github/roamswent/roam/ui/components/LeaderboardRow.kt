// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.leaderboard.LeaderboardEntry
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.accentContainer
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.onAccentContainer
import com.github.roamswent.roam.ui.theme.secondaryText

/**
 * A ranked user on a friends leaderboard: rank, avatar, username, level and verified monument
 * count. The [isCurrentUser] row is outlined and marked "You". Shared by the Friends leaderboard
 * and the scan reward.
 */
@Composable
internal fun LeaderboardRow(
    entry: LeaderboardEntry,
    isCurrentUser: Boolean,
    modifier: Modifier = Modifier,
) {
  val rankDescription = stringResource(R.string.friends_leaderboard_rank_description, entry.rank)
  Surface(
      modifier =
          modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            testTag =
                if (isCurrentUser) C.Tag.friends_leaderboard_current_user_row
                else C.Tag.friends_leaderboard_row
          },
      shape = RoundedCornerShape(16.dp),
      color = cardBackgroundColor(),
      border = if (isCurrentUser) BorderStroke(2.dp, MaterialTheme.accentIcon) else null,
  ) {
    // LeaderboardEntry carries no avatar yet, so the row shows the username's initial.
    UserCardRow(
        username = entry.username,
        avatarBytes = null,
        leading = {
          Text(
              text = stringResource(R.string.friends_leaderboard_rank, entry.rank),
              modifier =
                  Modifier.widthIn(min = 36.dp).semantics { contentDescription = rankDescription },
              color = MaterialTheme.accentIcon,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
          )
        },
        subtitle = {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.friends_leaderboard_level, entry.level),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { testTag = C.Tag.friends_leaderboard_level },
                color = MaterialTheme.accentIcon,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text =
                    pluralStringResource(
                        R.plurals.friends_leaderboard_monument_count,
                        entry.verifiedMonumentCount,
                        entry.verifiedMonumentCount,
                    ),
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.secondaryText,
                style = MaterialTheme.typography.bodyMedium,
            )
          }
        },
    ) {
      if (isCurrentUser) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.accentContainer,
            contentColor = MaterialTheme.onAccentContainer,
        ) {
          Text(
              text = stringResource(R.string.friends_leaderboard_you),
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}
