// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.offlineNoticeContainer
import com.github.roamswent.roam.ui.theme.offlineNoticeContent
import com.github.roamswent.roam.ui.theme.secondaryText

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

@Composable
fun ProfileOverviewShowcaseSection(
    uiState: ProfileOverviewUiState,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  if (uiState.hasLoaded) {
    ProfileOverviewShowcaseCard(
        monuments = uiState.showcase,
        onEditClick = onEditClick,
        modifier = modifier,
    )
  }
}

@Composable
private fun ProfileOverviewShowcaseCard(
    monuments: List<ShowcaseMonument>,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Card(
      modifier = modifier.fillMaxWidth().testTag(C.Tag.profile_showcase_card),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
      Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
              text = stringResource(R.string.profile_showcase_title),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
          )
          Text(
              text = stringResource(R.string.profile_showcase_subtitle),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.secondaryText,
          )
        }
        IconButton(
            onClick = onEditClick,
            modifier = Modifier.testTag(C.Tag.profile_showcase_edit),
        ) {
          Icon(
              imageVector = Icons.Default.Edit,
              contentDescription = stringResource(R.string.profile_showcase_edit),
          )
        }
      }
      if (monuments.isEmpty()) {
        Text(
            text = stringResource(R.string.profile_showcase_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.secondaryText,
            modifier =
                Modifier.fillMaxWidth().padding(top = 20.dp).testTag(C.Tag.profile_showcase_empty),
        )
      } else {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        ) {
          monuments.forEach { monument ->
            Column(
                modifier =
                    Modifier.width(96.dp).testTag("${C.Tag.profile_showcase_item}${monument.id}"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              ShowcaseMonumentImage(monument)
              Text(
                  text = monument.name,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ShowcaseMonumentImage(monument: ShowcaseMonument) {
  if (monument.photoBytes?.isNotEmpty() == true) {
    SubcomposeAsyncImage(
        model = monument.photoBytes,
        contentDescription = monument.name,
        contentScale = ContentScale.Crop,
        modifier =
            Modifier.size(96.dp)
                .clip(RoundedCornerShape(12.dp))
                .testTag("${C.Tag.profile_showcase_image}${monument.id}"),
    )
  } else if (!monument.photoReference.isNullOrBlank()) {
    SubcomposeAsyncImage(
        model = monument.photoReference,
        contentDescription = monument.name,
        contentScale = ContentScale.Crop,
        modifier =
            Modifier.size(96.dp)
                .clip(RoundedCornerShape(12.dp))
                .testTag("${C.Tag.profile_showcase_image}${monument.id}"),
    )
  } else {
    Surface(
        modifier = Modifier.size(96.dp).testTag("${C.Tag.profile_showcase_image}${monument.id}"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {}
  }
}
