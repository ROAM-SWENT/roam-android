// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.secondaryText
import com.github.roamswent.roam.ui.theme.xpChipContainer
import com.github.roamswent.roam.ui.theme.xpChipContent
import com.github.roamswent.roam.ui.theme.xpProgressBefore
import com.github.roamswent.roam.ui.theme.xpProgressGained
import com.github.roamswent.roam.ui.theme.xpProgressTrack

/**
 * The user's level and XP on a card: "Level N", "x / y XP · z XP to Level N+1" and a bar.
 *
 * The bar shows [progressBefore] in the brand color and, beyond it up to [progressShown], the XP
 * just earned in a lighter green, so an animation can grow [progressShown]. Both are fractions of
 * the current level, from 0 to 1. A [chip] is shown next to the level title.
 */
@Composable
fun XpLevelCard(
    level: Int,
    totalXp: Long,
    nextLevelXp: Long,
    xpToNextLevel: Long,
    progressBefore: Float,
    progressShown: Float,
    modifier: Modifier = Modifier,
    chip: (@Composable () -> Unit)? = null,
) {
  Surface(
      modifier = modifier.fillMaxWidth(),
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.cardContainer,
  ) {
    Column(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
            text = stringResource(R.string.xp_level, level),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f, fill = false),
        )
        chip?.invoke()
      }
      Text(
          text =
              stringResource(R.string.xp_progress, totalXp, nextLevelXp, xpToNextLevel, level + 1),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.secondaryText,
      )
      XpProgressBar(progressBefore = progressBefore, progressShown = progressShown)
    }
  }
}

/** A rounded pill on an [XpLevelCard], such as "+120 XP" or "Level up!". */
@Composable
fun XpChip(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.xpChipContainer,
    contentColor: Color = MaterialTheme.xpChipContent,
) {
  Surface(
      modifier = modifier,
      shape = CircleShape,
      color = containerColor,
      contentColor = contentColor,
  ) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
    )
  }
}

@Composable
private fun XpProgressBar(progressBefore: Float, progressShown: Float) {
  val shown = progressShown.coerceIn(0f, 1f)
  val before = progressBefore.coerceIn(0f, shown)
  Box(
      modifier =
          Modifier.fillMaxWidth()
              .height(8.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(MaterialTheme.xpProgressTrack)
              .semantics {
                testTag = C.Tag.xp_level_card_progress
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
              }
  ) {
    if (shown > 0f) {
      Box(
          Modifier.fillMaxWidth(shown)
              .height(8.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(MaterialTheme.xpProgressGained)
      )
    }
    if (before > 0f) {
      Box(
          Modifier.fillMaxWidth(before)
              .height(8.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(MaterialTheme.xpProgressBefore)
      )
    }
  }
}

@Preview(name = "XP level card · light")
@Composable
private fun XpLevelCardLightPreview() {
  SampleAppTheme(darkTheme = false, dynamicColor = false) { XpLevelCardSample() }
}

@Preview(name = "XP level card · dark")
@Composable
private fun XpLevelCardDarkPreview() {
  SampleAppTheme(darkTheme = true, dynamicColor = false) { XpLevelCardSample() }
}

@Composable
private fun XpLevelCardSample() {
  XpLevelCard(
      level = 3,
      totalXp = 450,
      nextLevelXp = 600,
      xpToNextLevel = 150,
      progressBefore = 0.1f,
      progressShown = 0.5f,
      chip = { XpChip(text = stringResource(R.string.xp_gained, 120)) },
  )
}
