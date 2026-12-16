/*
 * Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.collection.GuideCardShape
import com.github.roamswent.roam.ui.collection.GuidePhoto
import com.github.roamswent.roam.ui.collection.formatDiscoveryDate
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.screenBackground
import com.github.roamswent.roam.ui.theme.secondaryText

/** Number of cards side by side in the Recently scanned grid. */
internal const val RECENT_SCANS_COLUMNS = 2

private val RecentScansGridSpacing = 12.dp

/**
 * Home grid of the most recently scanned monuments, two cards per row. Shows nothing extra while
 * loading, a hint when the collection is empty, and calls [onGuideClick] with the guide id when a
 * card is tapped.
 *
 * The grid is not lazy: Home already scrolls vertically, and a lazy grid cannot be nested in it. At
 * most [RECENT_SCANS_LIMIT] guides are shown, so drawing them all is cheap.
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
      state.guides.isNotEmpty() -> RecentScansGrid(guides = state.guides, onGuideClick)
      state.isLoading -> Unit
      state.hasError ->
          RecentScansMessage(R.string.home_recent_scans_error, C.Tag.home_recent_scans_error)
      else -> RecentScansMessage(R.string.home_recent_scans_empty, C.Tag.home_recent_scans_empty)
    }
  }
}

/**
 * Rows of [RECENT_SCANS_COLUMNS] equal-width cards. A lone last card keeps its column width, so it
 * lines up under the first column instead of stretching.
 */
@Composable
private fun RecentScansGrid(guides: List<Guide>, onGuideClick: (String) -> Unit) {
  Column(
      verticalArrangement = Arrangement.spacedBy(RecentScansGridSpacing),
      modifier = Modifier.fillMaxWidth().testTag(C.Tag.home_recent_scans_grid),
  ) {
    guides.chunked(RECENT_SCANS_COLUMNS).forEach { rowGuides ->
      key(rowGuides.first().id) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(RecentScansGridSpacing),
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        ) {
          rowGuides.forEach { guide ->
            key(guide.id) {
              RecentScanCard(
                  guide = guide,
                  onClick = { onGuideClick(guide.id) },
                  modifier = Modifier.weight(1f).fillMaxHeight(),
              )
            }
          }
          repeat(RECENT_SCANS_COLUMNS - rowGuides.size) { Spacer(Modifier.weight(1f)) }
        }
      }
    }
  }
}

/**
 * One recent scan. The name always takes two lines and the date line is always there, even empty,
 * so every card in the grid has the same height.
 */
@Composable
private fun RecentScanCard(guide: Guide, onClick: () -> Unit, modifier: Modifier) {
  Card(
      onClick = onClick,
      shape = GuideCardShape,
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
      modifier = modifier.testTag(C.Tag.home_recent_scan_card),
  ) {
    GuidePhoto(guide)
    Column(modifier = Modifier.padding(12.dp)) {
      Text(
          text = guide.monumentName,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          minLines = 2,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
      )
      Text(
          text = guide.discoveryDate?.let { formatDiscoveryDate(it) }.orEmpty(),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.secondaryText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(top = 4.dp),
      )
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

internal val previewRecentScans =
    listOf(
        previewGuide("pantheon", "Panthéon", 1_794_441_600_000L),
        previewGuide("lausanne", "Cathédrale Notre-Dame de Lausanne", 1_794_182_400_000L),
        previewGuide("geneva", "Jet d’eau de Genève", null),
    )

private fun previewGuide(id: String, name: String, date: Long?) =
    Guide(
        id = id,
        photoBytes = ByteArray(0),
        monumentName = name,
        confidence = 1.0,
        history = "",
        facts = emptyList(),
        culture = "",
        discoveryDate = date,
    )

@Composable
private fun RecentScansPreview(darkTheme: Boolean, state: RecentScansUiState) {
  SampleAppTheme(darkTheme = darkTheme, dynamicColor = false) {
    Box(Modifier.background(MaterialTheme.screenBackground).padding(20.dp)) {
      RecentScansSection(state = state, onGuideClick = {})
    }
  }
}

@Preview(name = "Recently scanned grid · light", widthDp = 390)
@Composable
internal fun RecentScansGridLightPreview() {
  RecentScansPreview(
      darkTheme = false,
      RecentScansUiState(isLoading = false, guides = previewRecentScans),
  )
}

@Preview(name = "Recently scanned grid · dark", widthDp = 390)
@Composable
internal fun RecentScansGridDarkPreview() {
  RecentScansPreview(
      darkTheme = true,
      RecentScansUiState(isLoading = false, guides = previewRecentScans),
  )
}

@Preview(name = "Recently scanned empty · light", widthDp = 390)
@Composable
internal fun RecentScansEmptyLightPreview() {
  RecentScansPreview(darkTheme = false, RecentScansUiState(isLoading = false))
}

@Preview(name = "Recently scanned empty · dark", widthDp = 390)
@Composable
internal fun RecentScansEmptyDarkPreview() {
  RecentScansPreview(darkTheme = true, RecentScansUiState(isLoading = false))
}
