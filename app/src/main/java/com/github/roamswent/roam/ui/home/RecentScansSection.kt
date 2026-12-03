/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.collection.GuidePhoto
import com.github.roamswent.roam.ui.collection.formatDiscoveryDate
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.secondaryText

private val RecentScanCardWidth = 163.dp

/**
 * Home row of the most recently scanned monuments. Shows nothing extra while loading, a hint when
 * the collection is empty, and calls [onGuideClick] with the guide id when a card is tapped.
 */
@Composable
fun RecentScansSection(
    state: RecentScansUiState,
    onGuideClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth().testTag(C.Tag.home_recent_scans)) {
    Text(
        text = stringResource(R.string.home_recent_scans_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
    )
    when {
      state.guides.isNotEmpty() ->
          LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(state.guides, key = { it.id }) { guide ->
              RecentScanCard(guide = guide, onClick = { onGuideClick(guide.id) })
            }
          }
      state.isLoading -> Unit
      state.hasError ->
          RecentScansMessage(R.string.home_recent_scans_error, C.Tag.home_recent_scans_error)
      else -> RecentScansMessage(R.string.home_recent_scans_empty, C.Tag.home_recent_scans_empty)
    }
  }
}

@Composable
private fun RecentScanCard(guide: Guide, onClick: () -> Unit) {
  Card(
      onClick = onClick,
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
      modifier = Modifier.width(RecentScanCardWidth).testTag(C.Tag.home_recent_scan_card),
  ) {
    GuidePhoto(guide)
    Column(modifier = Modifier.padding(12.dp)) {
      Text(
          text = guide.monumentName,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
      )
      guide.discoveryDate?.let { date ->
        Text(
            text = formatDiscoveryDate(date),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.secondaryText,
            modifier = Modifier.padding(top = 4.dp),
        )
      }
    }
  }
}

@Composable
private fun RecentScansMessage(message: Int, tag: String) {
  Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
      modifier = Modifier.fillMaxWidth().testTag(tag),
  ) {
    Text(
        text = stringResource(message),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.secondaryText,
        modifier = Modifier.padding(16.dp),
    )
  }
}
