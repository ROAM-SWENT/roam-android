// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.nearby.NearbyLandmark
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.nearbyMarkerAccent
import com.github.roamswent.roam.ui.theme.nearbyMarkerContainer
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import kotlin.math.roundToInt

/** A single density-scaled bitmap shared by all Nearby markers on the map. */
@Composable
internal fun rememberNearbyMarkerIcon(): BitmapDescriptor {
  val density = LocalDensity.current
  val pin = rememberVectorPainter(Icons.Outlined.LocationOn)
  val fill = MaterialTheme.nearbyMarkerContainer.toArgb()
  val accent = MaterialTheme.nearbyMarkerAccent.toArgb()
  val shadow = MaterialTheme.colorScheme.scrim.copy(alpha = NEARBY_MARKER_SHADOW_ALPHA).toArgb()
  return remember(density, pin, fill, accent, shadow) {
    val scale = density.density
    val bitmapSize = (NEARBY_MARKER_BITMAP_DP * scale).roundToInt()
    val bitmap = createBitmap(bitmapSize, bitmapSize)
    val canvas = Canvas(bitmap)
    val center = bitmapSize / 2f
    val radius = NEARBY_MARKER_RADIUS_DP * scale
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill }
    paint.setShadowLayer(NEARBY_MARKER_SHADOW_RADIUS_DP * scale, 0f, scale, shadow)
    canvas.drawCircle(center, center, radius, paint)
    paint.clearShadowLayer()
    paint.apply {
      color = accent
      style = Paint.Style.STROKE
      strokeWidth = scale
      pathEffect =
          DashPathEffect(
              floatArrayOf(NEARBY_MARKER_DASH_DP * scale, NEARBY_MARKER_DASH_GAP_DP * scale),
              0f,
          )
    }
    canvas.drawCircle(center, center, radius - paint.strokeWidth / 2, paint)
    drawPainter(
        canvas,
        pin,
        density,
        Offset(center, center),
        NEARBY_MARKER_GLYPH_DP * scale,
        accent,
    )
    BitmapDescriptorFactory.fromBitmap(bitmap)
  }
}

/** Shows the selected landmark's name, optional description, and distance from the latest fix. */
@Composable
internal fun ExploreNearbyPreview(
    landmark: NearbyLandmark,
    distanceMetres: Double?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
  ExplorePreviewSurface(modifier.testTag(C.Tag.explore_nearby_preview), isExpanded = false) {
    Row(Modifier.padding(EXPLORE_PREVIEW_PADDING)) {
      Column(Modifier.weight(1f)) {
        Text(
            landmark.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        landmark.description
            ?.takeIf { it.isNotBlank() }
            ?.let {
              Text(
                  it,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
        if (distanceMetres != null) {
          Text(
              nearbyDistanceLabel(distanceMetres),
              modifier = Modifier.padding(top = 4.dp),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      ExplorePreviewDismissButton(
          isExpanded = false,
          onClick = onDismiss,
          modifier = Modifier.testTag(C.Tag.explore_nearby_close),
      )
    }
  }
}

/** Formats a distance consistently in the marker preview and Nearby recommendations. */
@Composable
internal fun nearbyDistanceLabel(distance: Double, compact: Boolean = false): String =
    if (distance < METRES_PER_KILOMETRE) {
      stringResource(
          if (compact) R.string.explore_nearby_metres else R.string.explore_nearby_distance_metres,
          distance.roundToInt(),
      )
    } else {
      stringResource(
          if (compact) R.string.explore_nearby_kilometres
          else R.string.explore_nearby_distance_kilometres,
          distance / METRES_PER_KILOMETRE,
      )
    }

/** Displays Nearby search feedback and offers a retry for failed searches while online. */
@Composable
internal fun ExploreNearbyStatus(
    state: NearbyLandmarksState,
    isOnline: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val message =
      when (state) {
        NearbyLandmarksState.Idle -> return
        NearbyLandmarksState.Loading ->
            if (isOnline) R.string.explore_nearby_loading else R.string.explore_nearby_offline
        is NearbyLandmarksState.Loaded ->
            if (state.landmarks.isEmpty()) R.string.explore_nearby_empty else return
        is NearbyLandmarksState.Failed ->
            if (isOnline) state.feedback.message else R.string.explore_nearby_offline
      }
  Surface(
      modifier = modifier.padding(horizontal = EXPLORE_PREVIEW_PADDING, vertical = 8.dp),
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.cardContainer,
      shadowElevation = 2.dp,
  ) {
    Row(
        modifier = Modifier.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
          stringResource(message),
          modifier = Modifier.weight(1f, fill = false).padding(vertical = 8.dp),
          style = MaterialTheme.typography.bodySmall,
      )
      if (isOnline && state is NearbyLandmarksState.Failed) {
        TextButton(onClick = onRetry, modifier = Modifier.testTag(C.Tag.explore_nearby_retry)) {
          Text(stringResource(R.string.explore_retry))
        }
      }
    }
  }
}

internal const val METRES_PER_KILOMETRE = 1_000
private const val NEARBY_MARKER_BITMAP_DP = 40
private const val NEARBY_MARKER_RADIUS_DP = 15
private const val NEARBY_MARKER_GLYPH_DP = 20
private const val NEARBY_MARKER_SHADOW_RADIUS_DP = 2
private const val NEARBY_MARKER_SHADOW_ALPHA = 0.28f
private const val NEARBY_MARKER_DASH_DP = 2.5f
private const val NEARBY_MARKER_DASH_GAP_DP = 2.2f
