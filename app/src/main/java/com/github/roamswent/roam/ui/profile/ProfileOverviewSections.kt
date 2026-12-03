// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.offlineNoticeContainer
import com.github.roamswent.roam.ui.theme.offlineNoticeContent

/**
 * Renders the stats slot on the Profile Overview tab, including offline, loading, error/retry, and
 * loaded [ProfileStatsCard] states.
 *
 * @param uiState Current [ProfileOverviewUiState].
 * @param onRetry Callback invoked when the user taps Retry after a load error.
 * @param modifier Modifier applied to the section container.
 */
@Composable
fun ProfileOverviewStatsSection(
    uiState: ProfileOverviewUiState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Column(
      modifier = modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (uiState.isOffline) {
      Surface(
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.profile_overview_offline_notice),
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.offlineNoticeContainer,
      ) {
        Text(
            text = stringResource(R.string.profile_overview_offline_notice),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.offlineNoticeContent,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
      }
    }
    if (uiState.hasError) {
      Card(
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.profile_overview_error),
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
      ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
              text = stringResource(R.string.profile_overview_error_message),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error,
          )
          OutlinedButton(
              onClick = onRetry,
              modifier = Modifier.testTag(C.Tag.profile_overview_retry),
          ) {
            Text(text = stringResource(R.string.profile_overview_retry))
          }
        }
      }
    }
    when {
      uiState.isLoading && !uiState.hasLoaded -> {
        Card(
            modifier = Modifier.fillMaxWidth().testTag(C.Tag.profile_overview_loading),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
        ) {
          Box(
              modifier = Modifier.fillMaxWidth().padding(24.dp),
              contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator()
          }
        }
      }
      uiState.hasLoaded -> {
        ProfileStatsCard(stats = uiState.stats)
      }
    }
  }
}

/**
 * Renders the achievements preview slot on the Profile Overview tab once overview data has loaded.
 *
 * @param uiState Current [ProfileOverviewUiState].
 * @param onSeeAllClick Callback invoked when the user taps the achievements preview card.
 * @param modifier Modifier applied to the [AchievementsPreviewCard].
 */
@Composable
fun ProfileOverviewAchievementsSection(
    uiState: ProfileOverviewUiState,
    onSeeAllClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  if (uiState.hasLoaded) {
    AchievementsPreviewCard(
        unlockedCount = uiState.unlockedCount,
        totalCount = uiState.totalCount,
        recentUnlocked = uiState.recentUnlockedAchievements,
        onSeeAllClick = onSeeAllClick,
        modifier = modifier,
    )
  }
}
