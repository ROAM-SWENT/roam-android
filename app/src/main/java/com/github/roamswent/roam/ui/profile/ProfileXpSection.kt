// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.xp.LevelCalculator
import com.github.roamswent.roam.model.xp.UserXp
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.components.XpLevelCard
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.cardContainer

/**
 * XP slot of the Profile Overview tab: the user's level card, or its loading or error state.
 *
 * A known XP balance stays on screen while a refresh runs or fails, so the card never flickers.
 *
 * @param uiState Current [XpUiState].
 * @param onRetry Called when the user taps Retry after a load error.
 * @param modifier Modifier applied to the section.
 */
@Composable
fun ProfileOverviewXpSection(
    uiState: XpUiState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val xp = uiState.xp
  when {
    xp != null -> {
      val total = xp.totalXp
      val toNext = LevelCalculator.getXpForNextLevel(total)
      val progress = LevelCalculator.getProgress(total)
      XpLevelCard(
          level = LevelCalculator.getLevel(total),
          totalXp = total,
          nextLevelXp = total + toNext,
          xpToNextLevel = toNext,
          progressBefore = progress,
          progressShown = progress,
          modifier = modifier.testTag(C.Tag.xp_level_card),
      )
    }
    uiState.error != null ->
        Card(
            modifier = modifier.fillMaxWidth().testTag(C.Tag.xp_level_card_error),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
        ) {
          Column(
              modifier = Modifier.fillMaxWidth().padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
                text = stringResource(R.string.xp_level_card_error),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            OutlinedButton(
                onClick = onRetry,
                modifier = Modifier.heightIn(min = 48.dp).testTag(C.Tag.xp_level_card_retry),
            ) {
              Text(text = stringResource(R.string.xp_level_card_retry))
            }
          }
        }
    else ->
        Card(
            modifier = modifier.fillMaxWidth().testTag(C.Tag.xp_level_card_loading),
            shape = RoundedCornerShape(16.dp),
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
}

@Preview(name = "Profile XP · light")
@Composable
private fun ProfileOverviewXpSectionLightPreview() {
  SampleAppTheme(darkTheme = false, dynamicColor = false) {
    ProfileOverviewXpSection(uiState = XpUiState(xp = UserXp(450)), onRetry = {})
  }
}

@Preview(name = "Profile XP · dark")
@Composable
private fun ProfileOverviewXpSectionDarkPreview() {
  SampleAppTheme(darkTheme = true, dynamicColor = false) {
    ProfileOverviewXpSection(uiState = XpUiState(xp = UserXp(450)), onRetry = {})
  }
}

@Preview(name = "Profile XP error · dark")
@Composable
private fun ProfileOverviewXpSectionErrorPreview() {
  SampleAppTheme(darkTheme = true, dynamicColor = false) {
    ProfileOverviewXpSection(uiState = XpUiState(error = IllegalStateException()), onRetry = {})
  }
}
