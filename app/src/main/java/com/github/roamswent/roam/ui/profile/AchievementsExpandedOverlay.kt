// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.achievement.AchievementProgress
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.achievementDivider
import com.github.roamswent.roam.ui.theme.achievementLockedBadgeContainer
import com.github.roamswent.roam.ui.theme.achievementLockedBadgeIcon
import com.github.roamswent.roam.ui.theme.achievementProgressIndicator
import com.github.roamswent.roam.ui.theme.achievementProgressTrack
import com.github.roamswent.roam.ui.theme.achievementUnlockedBadgeContainer
import com.github.roamswent.roam.ui.theme.achievementUnlockedBadgeIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.screenBackground
import com.github.roamswent.roam.ui.theme.secondaryText
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private const val SCRIM_ALPHA = 0.32f

/**
 * Full-screen modal overlay displaying all user achievements partitioned into obtained and
 * in-progress sections over a dimmed scrim.
 *
 * Pressing the system Back button, tapping the scrim, or tapping the close icon invokes
 * [onDismiss].
 *
 * @param achievements Complete list of [AchievementProgress] entries to partition and display.
 * @param onDismiss Callback invoked when the user dismisses the overlay.
 * @param modifier Modifier applied to the floating modal card container.
 */
@Composable
fun AchievementsExpandedOverlay(
    achievements: List<AchievementProgress>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onDismiss)

  val partitioned = remember(achievements) { partitionAndSortAchievements(achievements) }
  val unlockedCount = partitioned.obtained.size
  val totalCount = achievements.size
  val locale = LocalLocale.current.platformLocale

  Box(modifier = Modifier.fillMaxSize()) {
    Box(
        modifier =
            Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .testTag(C.Tag.profile_achievements_overlay_scrim)
    )
    Surface(
        modifier =
            modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .testTag(C.Tag.profile_achievements_overlay_card),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.cardContainer,
        shadowElevation = 8.dp,
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
              text =
                  stringResource(
                      R.string.profile_achievements_expanded_title_format,
                      unlockedCount,
                      totalCount,
                  ),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f).testTag(C.Tag.profile_achievements_overlay_title),
          )
          Surface(
              shape = CircleShape,
              color = MaterialTheme.screenBackground,
              modifier = Modifier.size(36.dp),
          ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag(C.Tag.profile_achievements_overlay_close),
            ) {
              Icon(
                  imageVector = Icons.Default.Close,
                  contentDescription = stringResource(R.string.profile_achievements_close),
                  tint = MaterialTheme.secondaryText,
                  modifier = Modifier.size(18.dp),
              )
            }
          }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 20.dp),
            color = MaterialTheme.achievementDivider,
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag(C.Tag.profile_achievements_overlay_list),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          item {
            Text(
                text =
                    stringResource(
                        R.string.profile_achievements_obtained_header,
                        partitioned.obtained.size,
                    ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag(C.Tag.profile_achievements_obtained_header),
            )
          }
          if (partitioned.obtained.isEmpty()) {
            item {
              Text(
                  text = stringResource(R.string.profile_achievements_obtained_empty),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.secondaryText,
                  modifier = Modifier.testTag(C.Tag.profile_achievements_obtained_empty),
              )
            }
          } else {
            itemsIndexed(
                items = partitioned.obtained,
                key = { _, item -> item.definition.id },
            ) { index, item ->
              Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ObtainedAchievementRow(item = item, locale = locale)
                if (index < partitioned.obtained.lastIndex) {
                  HorizontalDivider(color = MaterialTheme.achievementDivider)
                }
              }
            }
          }
          item {
            Text(
                text =
                    stringResource(
                        R.string.profile_achievements_in_progress_header,
                        partitioned.inProgress.size,
                    ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier =
                    Modifier.padding(top = 8.dp)
                        .testTag(C.Tag.profile_achievements_in_progress_header),
            )
          }
          if (partitioned.inProgress.isEmpty()) {
            item {
              Text(
                  text = stringResource(R.string.profile_achievements_all_unlocked),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.secondaryText,
                  modifier = Modifier.testTag(C.Tag.profile_achievements_all_unlocked),
              )
            }
          } else {
            itemsIndexed(
                items = partitioned.inProgress,
                key = { _, item -> item.definition.id },
            ) { index, item ->
              Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                InProgressAchievementRow(item = item)
                if (index < partitioned.inProgress.lastIndex) {
                  HorizontalDivider(color = MaterialTheme.achievementDivider)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ObtainedAchievementRow(item: AchievementProgress, locale: Locale) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .testTag(C.Tag.profile_achievement_obtained_item_prefix + item.definition.id),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.achievementUnlockedBadgeContainer,
        modifier = Modifier.size(44.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
            imageVector = achievementIconFor(item.definition.id),
            contentDescription = null,
            tint = MaterialTheme.achievementUnlockedBadgeIcon,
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
        val formattedDate =
            DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(millis))
        Text(
            text = stringResource(R.string.profile_achievements_unlocked_on, formattedDate),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.secondaryText,
        )
      }
    }
  }
}

@Composable
private fun InProgressAchievementRow(item: AchievementProgress) {
  Column(
      modifier =
          Modifier.fillMaxWidth()
              .testTag(C.Tag.profile_achievement_in_progress_item_prefix + item.definition.id),
      verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
          shape = CircleShape,
          color = MaterialTheme.achievementLockedBadgeContainer,
          modifier = Modifier.size(44.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
              imageVector = achievementIconFor(item.definition.id),
              contentDescription = null,
              tint = MaterialTheme.achievementLockedBadgeIcon,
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
      }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      LinearProgressIndicator(
          progress = { item.clampedCount.toFloat() / item.targetCount.toFloat() },
          modifier = Modifier.weight(1f).height(6.dp).clip(CircleShape),
          color = MaterialTheme.achievementProgressIndicator,
          trackColor = MaterialTheme.achievementProgressTrack,
          drawStopIndicator = {},
      )
      Text(
          text =
              stringResource(
                  R.string.profile_achievements_count_format,
                  item.clampedCount,
                  item.targetCount,
              ),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}
