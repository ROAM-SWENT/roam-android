// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
package com.github.roamswent.roam.ui.explore

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.NearbySearchPolicy
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.components.RoamLoadingIndicator
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.guideHeading
import com.github.roamswent.roam.ui.theme.nearbyBadgeContainer
import com.github.roamswent.roam.ui.theme.nearbyStatusText
import com.github.roamswent.roam.ui.theme.secondaryText

private const val COMPACT_ROWS = 3
private const val RADIUS_KM = NearbySearchPolicy.RADIUS_METERS / METRES_PER_KILOMETRE
private val HandleWidth = 32.dp
private val HandleHeight = 4.dp
private val DragThreshold = 16.dp
private val StateIconSize = 56.dp
private val ActionSize = 48.dp
private val CardInset = 16.dp
private val Gap = 8.dp

/** Keeps the same bottom anchor while growing to fit the ranked list up to the overlay limit. */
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
    artwork: Map<String?, MarkerAvatarArtwork>,
    modifier: Modifier = Modifier,
) {
  val ranked = remember(entries, location) { entries.rankedByDistance(location) }
  val feedback =
      nearbyFeedback(
          state,
          permissionGranted,
          locationLoading,
          location,
          isOnline,
          refreshing,
          entries.isEmpty(),
      )
  val canRefresh =
      isOnline &&
          permissionGranted &&
          !refreshing &&
          state !is NearbyLandmarksState.Loading &&
          (!locationLoading || location != null)
  ExplorePreviewSurface(modifier.testTag(C.Tag.explore_nearby_sheet), isExpanded = false) {
    val list = rememberLazyListState()
    var heightLimit by remember { mutableIntStateOf(Constraints.Infinity) }
    val dragging by remember { derivedStateOf { heightLimit != Constraints.Infinity } }
    LazyColumn(
        Modifier.fillMaxWidth()
            .animateContentSize(
                animationSpec = if (dragging) snap() else spring(),
                alignment = Alignment.TopCenter,
            )
            // Read each drag delta during measurement. Only drag start/end change the row count.
            .layout { measurable, constraints ->
              val maxHeight = heightLimit.coerceIn(constraints.minHeight, constraints.maxHeight)
              val content = measurable.measure(constraints.copy(maxHeight = maxHeight))
              layout(content.width, content.height) { content.placeRelative(0, 0) }
            },
        state = list,
        contentPadding = PaddingValues(start = CardInset, end = Gap, bottom = Gap),
    ) {
      item {
        NearbyHeader(
            if (entries.isEmpty() && feedback != NearbyFeedback.EMPTY) null else entries.size,
            expanded,
            onToggleExpanded,
            canRefresh,
            onRefresh,
            onHide,
            list,
            onDragHeight = { heightLimit = it },
        )
        if (feedback != null) {
          if (entries.isEmpty()) NearbyMessage(feedback, onRefresh)
          else
              Text(
                  stringResource(feedback.message),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.secondaryText,
                  modifier = Modifier.padding(vertical = Gap),
              )
        }
      }
      items(
          count = if (expanded || dragging) ranked.size else minOf(COMPACT_ROWS, ranked.size),
          key = { ranked[it].first.landmark.id },
      ) { index ->
        val (entry, distance) = ranked[index]
        NearbyRecommendation(entry, distance, artwork, Modifier.padding(end = Gap)) {
          onSelect(entry.landmark.id)
        }
      }
    }
  }
}

@Composable
private fun NearbyHeader(
    count: Int?,
    expanded: Boolean,
    toggle: () -> Unit,
    canRefresh: Boolean,
    refresh: () -> Unit,
    hide: () -> Unit,
    list: LazyListState,
    onDragHeight: (Int) -> Unit,
) {
  val currentToggle by rememberUpdatedState(toggle)
  val label =
      stringResource(
          if (expanded) R.string.explore_compact_nearby_card
          else R.string.explore_expand_nearby_card
      )
  Box(
      Modifier.fillMaxWidth()
          .pointerInput(expanded, list) {
            var travel = 0f
            var startHeight = 0f
            var compactHeight = 0f
            detectVerticalDragGestures(
                onDragStart = {
                  travel = 0f
                  val layout = list.layoutInfo
                  startHeight = layout.viewportSize.height.toFloat()
                  // The header is item zero. Measure the third row's bottom so the limit
                  // follows font scaling, feedback messages and available screen space.
                  val last = layout.visibleItemsInfo.firstOrNull { it.index == COMPACT_ROWS }
                  compactHeight =
                      if (last == null) startHeight
                      else
                          (last.offset + last.size + layout.afterContentPadding)
                              .toFloat()
                              .coerceAtMost(startHeight)
                },
                onDragCancel = { onDragHeight(Constraints.Infinity) },
                onDragEnd = {
                  onDragHeight(Constraints.Infinity)
                  if ((if (expanded) travel else -travel) >= DragThreshold.toPx()) currentToggle()
                },
            ) { change, delta ->
              change.consume()
              travel += delta
              onDragHeight((startHeight - travel).coerceAtLeast(compactHeight).toInt())
            }
          }
          .clickable(role = Role.Button, onClick = toggle)
          .semantics { contentDescription = label }
  ) {
    Box(
        Modifier.align(Alignment.TopCenter)
            .padding(top = Gap, end = Gap)
            .size(HandleWidth, HandleHeight)
            .background(MaterialTheme.colorScheme.outline, CircleShape)
    )
    Row(Modifier.padding(top = CardInset), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text(
            stringResource(R.string.explore_nearby_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.guideHeading,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            if (count == null) stringResource(R.string.explore_nearby_range, RADIUS_KM)
            else pluralStringResource(R.plurals.explore_nearby_radius, count, count, RADIUS_KM),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.secondaryText,
        )
      }
      IconButton(
          onClick = refresh,
          enabled = canRefresh,
          modifier = Modifier.size(ActionSize).testTag(C.Tag.explore_nearby_refresh),
          colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.accentIcon),
      ) {
        Icon(Icons.Default.Refresh, stringResource(R.string.explore_nearby_refresh))
      }
      ExploreHideCardButton(R.string.explore_hide_nearby_card, hide)
    }
  }
}

@Composable
private fun NearbyMessage(feedback: NearbyFeedback, refresh: () -> Unit) {
  val message = stringResource(feedback.message)
  val modifier = Modifier.fillMaxWidth().padding(end = Gap)
  if (feedback.loading) {
    RoamLoadingIndicator(
        modifier = modifier,
        message = message,
        testTag = C.Tag.explore_nearby_loading,
    )
    return
  }
  val empty = feedback == NearbyFeedback.EMPTY
  Column(
      modifier.padding(vertical = Gap),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(Gap),
  ) {
    Icon(
        if (empty) Icons.Outlined.LocationOn else Icons.Outlined.CloudOff,
        null,
        modifier = Modifier.size(StateIconSize),
        tint = MaterialTheme.secondaryText,
    )
    Text(
        if (empty || feedback.retry) message
        else stringResource(R.string.explore_nearby_unavailable),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
    Text(
        when {
          empty -> stringResource(R.string.explore_nearby_empty_hint)
          feedback.retry -> stringResource(R.string.explore_nearby_retry_hint)
          else -> message
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.secondaryText,
        textAlign = TextAlign.Center,
    )
    if (feedback.retry) {
      FilledTonalButton(
          onClick = refresh,
          modifier = Modifier.heightIn(min = ActionSize).testTag(C.Tag.explore_nearby_retry),
          colors =
              ButtonDefaults.filledTonalButtonColors(
                  containerColor = MaterialTheme.nearbyBadgeContainer,
                  contentColor = MaterialTheme.nearbyStatusText,
              ),
      ) {
        Icon(Icons.Default.Refresh, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(Gap))
        Text(stringResource(R.string.explore_nearby_retry))
      }
    }
  }
}
