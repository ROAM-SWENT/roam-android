// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.ui.theme.profileTabActiveContainer
import com.github.roamswent.roam.ui.theme.profileTabActiveContent
import com.github.roamswent.roam.ui.theme.profileTabInactiveContent
import com.github.roamswent.roam.ui.theme.profileTabTrackContainer

/** One option of a [PillTabSelector]. */
data class PillTab<T>(val value: T, val label: String, val testTag: String)

/**
 * The app's tab toggle: a rounded track with the selected tab as a filled brand pill, as used by
 * Profile (Overview / Settings) and Friends (Friends / Shared with you / Leaderboard).
 */
@Composable
fun <T> PillTabSelector(
    tabs: List<PillTab<T>>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
  Surface(
      modifier = modifier.fillMaxWidth(),
      shape = CircleShape,
      color = MaterialTheme.profileTabTrackContainer,
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup().padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      tabs.forEach { tab ->
        val isSelected = selected == tab.value
        Surface(
            modifier =
                Modifier.weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(CircleShape)
                    .selectable(
                        selected = isSelected,
                        role = Role.Tab,
                        onClick = { onSelected(tab.value) },
                    )
                    .testTag(tab.testTag),
            shape = CircleShape,
            color = if (isSelected) MaterialTheme.profileTabActiveContainer else Color.Transparent,
        ) {
          Box(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
              contentAlignment = Alignment.Center,
          ) {
            Text(
                text = tab.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color =
                    if (isSelected) MaterialTheme.profileTabActiveContent
                    else MaterialTheme.profileTabInactiveContent,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}
