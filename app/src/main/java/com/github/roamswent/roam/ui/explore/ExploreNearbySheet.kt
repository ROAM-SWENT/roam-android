// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.NearbySearchPolicy
import com.github.roamswent.roam.ui.components.RoamLoadingIndicator
import com.github.roamswent.roam.ui.theme.accentIcon

/** Shows distance-ranked recommendations in a compact card or a full-height preview. */
@Composable
internal fun ExploreNearbySheet(
    entries: List<ExploreNearbyEntry>,
    state: NearbyLandmarksState,
    permissionGranted: Boolean,
    locationLoading: Boolean,
    location: Coordinates?,
    isOnline: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onHide: () -> Unit,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
  val rankedEntries =
      remember(entries, location) {
        entries
            .map { it to location?.distanceTo(it.landmark.coordinates) }
            .sortedBy { (_, distance) -> distance }
      }
  val message =
      when {
        !permissionGranted -> R.string.explore_permission_required
        !isOnline -> R.string.explore_nearby_offline
        locationLoading && location == null -> R.string.explore_loading_location
        refreshing || state is NearbyLandmarksState.Loading -> R.string.explore_nearby_loading
        state is NearbyLandmarksState.Failed ->
            if (state.reason == NearbyLandmarksFailure.NETWORK)
                R.string.explore_nearby_network_error
            else R.string.explore_nearby_service_error
        location == null -> R.string.explore_location_unavailable
        entries.isEmpty() -> R.string.explore_nearby_empty
        else -> null
      }
  ExplorePreviewSurface(modifier.testTag("explore_nearby_sheet"), isExpanded = expanded) {
    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
      item {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.explore_nearby_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                pluralStringResource(
                    R.plurals.explore_nearby_radius,
                    entries.size,
                    entries.size,
                    NearbySearchPolicy.RADIUS_METERS / METRES_PER_KILOMETRE,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
          }
          IconButton(
              onClick = onRefresh,
              enabled =
                  isOnline &&
                      permissionGranted &&
                      !refreshing &&
                      state !is NearbyLandmarksState.Loading &&
                      (!locationLoading || location != null),
              modifier = Modifier.testTag("explore_nearby_refresh"),
          ) {
            Icon(Icons.Default.Refresh, stringResource(R.string.explore_nearby_refresh))
          }
          IconButton(onClick = onToggleExpanded) {
            Icon(
                if (expanded) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                stringResource(
                    if (expanded) R.string.explore_compact_nearby_card
                    else R.string.explore_expand_nearby_card
                ),
                tint = MaterialTheme.accentIcon,
            )
          }
          ExploreHideCardButton(R.string.explore_hide_nearby_card, onHide)
        }
        // The large loader only fills an empty sheet: refreshing a list already on screen keeps the
        // one-line message, so the entries do not drop down and jump back.
        val isLoadingMessage =
            message == R.string.explore_loading_location ||
                message == R.string.explore_nearby_loading
        if (isLoadingMessage && rankedEntries.isEmpty()) {
          RoamLoadingIndicator(
              modifier = Modifier.fillMaxWidth(),
              message = stringResource(message),
              testTag = "explore_nearby_loading",
          )
        } else
            message?.let {
              Text(
                  stringResource(it),
                  style = MaterialTheme.typography.bodySmall,
                  modifier = Modifier.padding(bottom = 8.dp),
              )
            }
      }
      items(rankedEntries, key = { (entry, _) -> entry.landmark.id }) { (entry, distance) ->
        HorizontalDivider()
        NearbyRecommendation(entry, distance) { onSelect(entry.landmark.id) }
      }
    }
  }
}

/** Places the landmark and its distance beside a trailing scan status. */
@Composable
private fun NearbyRecommendation(
    entry: ExploreNearbyEntry,
    distance: Double?,
    onClick: () -> Unit,
) {
  Row(
      Modifier.fillMaxWidth()
          .clickable(role = Role.Button, onClick = onClick)
          .padding(vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.Top,
  ) {
    Icon(Icons.Default.AccountBalance, contentDescription = null, tint = MaterialTheme.accentIcon)
    Column(Modifier.weight(1f)) {
      Text(entry.landmark.name, style = MaterialTheme.typography.titleSmall)
      distance?.let {
        Text(
            nearbyDistanceLabel(it),
            style = MaterialTheme.typography.bodySmall,
        )
      }
    }
    Row(
        Modifier.weight(0.8f),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      if (entry.scanned) {
        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.accentIcon)
      }
      Text(
          stringResource(
              if (entry.scanned) R.string.explore_nearby_collected
              else R.string.explore_nearby_not_scanned
          ),
          modifier = Modifier.weight(1f, fill = false),
          style = MaterialTheme.typography.bodySmall,
          textAlign = TextAlign.End,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
