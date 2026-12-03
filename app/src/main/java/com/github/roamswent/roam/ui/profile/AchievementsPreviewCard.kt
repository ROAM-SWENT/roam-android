// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.achievement.AchievementProgress
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.guideCalloutContainer
import com.github.roamswent.roam.ui.theme.secondaryText
import java.text.DateFormat
import java.util.Date

private const val MAX_PREVIEW_ITEMS = 3

/**
 * Preview card on the Profile Overview tab showing unlocked achievement progress and up to three
 * recently unlocked achievements.
 *
 * @param unlockedCount Number of achievements currently unlocked.
 * @param totalCount Total number of catalog achievements.
 * @param recentUnlocked Up to three recently unlocked [AchievementProgress] entries to display.
 * @param onSeeAllClick Callback invoked when the card is tapped to view all achievements.
 * @param modifier Modifier applied to the outer card container.
 */
@Composable
fun AchievementsPreviewCard(
    unlockedCount: Int,
    totalCount: Int,
    recentUnlocked: List<AchievementProgress>,
    onSeeAllClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val visibleItems = recentUnlocked.take(MAX_PREVIEW_ITEMS)
  Card(
      onClick = onSeeAllClick,
      modifier = modifier.fillMaxWidth().testTag(C.Tag.profile_achievements_card),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
              text = stringResource(R.string.profile_achievements_title),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
          )
          Spacer(Modifier.width(10.dp))
          Surface(
              shape = CircleShape,
              color = MaterialTheme.guideCalloutContainer,
              modifier = Modifier.testTag(C.Tag.profile_achievements_count_badge),
          ) {
            Text(
                text =
                    stringResource(
                        R.string.profile_achievements_count_format,
                        unlockedCount,
                        totalCount,
                    ),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.accentIcon,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
        Text(
            text = stringResource(R.string.profile_achievements_see_all),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.accentIcon,
            maxLines = 1,
            modifier = Modifier.testTag(C.Tag.profile_achievements_see_all),
        )
      }
      if (visibleItems.isEmpty()) {
        Text(
            text = stringResource(R.string.profile_achievements_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.secondaryText,
            modifier = Modifier.testTag(C.Tag.profile_achievements_empty),
        )
      } else {
        visibleItems.forEachIndexed { index, item ->
          AchievementPreviewRow(item = item)
          if (index < visibleItems.lastIndex) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          }
        }
      }
    }
  }
}

@Composable
private fun AchievementPreviewRow(item: AchievementProgress) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .testTag(C.Tag.profile_achievement_preview_item_prefix + item.definition.id),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.guideCalloutContainer,
        modifier = Modifier.size(44.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
            imageVector = achievementIconFor(item.definition.id),
            contentDescription = null,
            tint = MaterialTheme.accentIcon,
            modifier = Modifier.size(22.dp),
        )
      }
    }
    Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
          text = stringResource(item.definition.titleRes),
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
          text = stringResource(item.definition.descriptionRes),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.secondaryText,
      )
      item.unlockedAtMillis?.let { millis ->
        val locale = LocalLocale.current.platformLocale
        val formattedDate =
            DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(millis))
        Text(
            text = formattedDate,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.secondaryText,
        )
      }
    }
  }
}
