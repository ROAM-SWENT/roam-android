// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.profile.EditShowcaseViewModel.Companion.MAX_SHOWCASE_SIZE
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
        OverviewLoadingCard(Modifier.testTag(C.Tag.profile_overview_loading))
      }
      uiState.hasLoaded -> {
        ProfileStatsCard(stats = uiState.stats)
      }
    }
  }
}

/** Card with a spinner, shown in place of an overview section that is still loading. */
@Composable
private fun OverviewLoadingCard(modifier: Modifier = Modifier) {
  Card(
      modifier = modifier.fillMaxWidth(),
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

/**
 * Renders the achievements preview slot on the Profile Overview tab once overview data has loaded.
 * The achievements arrive after the stats: until then a loading card is shown, and if they could
 * not be loaded the slot stays hidden, as the stats slot already shows the error and Retry.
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
  val hasNoAchievements = uiState.achievements.isEmpty()
  when {
    !uiState.hasLoaded || (hasNoAchievements && uiState.hasError) -> Unit
    hasNoAchievements && uiState.isLoading ->
        OverviewLoadingCard(modifier.testTag(C.Tag.profile_achievements_loading))
    else ->
        AchievementsPreviewCard(
            unlockedCount = uiState.unlockedCount,
            totalCount = uiState.totalCount,
            recentUnlocked = uiState.recentUnlockedAchievements,
            onSeeAllClick = onSeeAllClick,
            modifier = modifier,
        )
  }
}

/**
 * Renders the monument showcase card on the Profile Overview tab once overview data has loaded.
 *
 * @param uiState Current [ProfileOverviewUiState].
 * @param onEditClick Callback invoked when the user taps the edit button of the showcase card.
 * @param modifier Modifier applied to the showcase card.
 */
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
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
          // Tiles keep their 96 dp on wide screens and shrink so three fit on narrow phones.
          val tileSize = showcaseTileSize(maxWidth)
          Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement =
                  Arrangement.spacedBy(ShowcaseTileSpacing, Alignment.CenterHorizontally),
          ) {
            monuments.forEach { monument ->
              Column(
                  modifier =
                      Modifier.width(tileSize)
                          .testTag("${C.Tag.profile_showcase_item}${monument.id}"),
                  horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                ShowcaseMonumentImage(monument, tileSize)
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
}

private val ShowcaseTileMaxSize = 96.dp

private val ShowcaseTileSpacing = 10.dp

/**
 * Size of one showcase tile in a row [availableWidth] wide: 96 dp when three tiles and their gaps
 * fit, smaller otherwise, so the last tile is never squeezed or clipped.
 */
internal fun showcaseTileSize(availableWidth: Dp): Dp =
    minOf(
        ShowcaseTileMaxSize,
        (availableWidth - ShowcaseTileSpacing * (MAX_SHOWCASE_SIZE - 1)) / MAX_SHOWCASE_SIZE,
    )

@Composable
private fun ShowcaseMonumentImage(monument: ShowcaseMonument, size: Dp) {
  if (monument.photoBytes?.isNotEmpty() == true) {
    SubcomposeAsyncImage(
        model = monument.photoBytes,
        contentDescription = monument.name,
        contentScale = ContentScale.Crop,
        modifier =
            Modifier.size(size)
                .clip(RoundedCornerShape(12.dp))
                .testTag("${C.Tag.profile_showcase_image}${monument.id}"),
    )
  } else if (!monument.photoReference.isNullOrBlank()) {
    SubcomposeAsyncImage(
        model = monument.photoReference,
        contentDescription = monument.name,
        contentScale = ContentScale.Crop,
        modifier =
            Modifier.size(size)
                .clip(RoundedCornerShape(12.dp))
                .testTag("${C.Tag.profile_showcase_image}${monument.id}"),
    )
  } else {
    Surface(
        modifier = Modifier.size(size).testTag("${C.Tag.profile_showcase_image}${monument.id}"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {}
  }
}
