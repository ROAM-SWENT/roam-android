// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
package com.github.roamswent.roam.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.NearbyLandmark
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.screenBackground

private const val METRES_PER_DEGREE = 111_195.0
private val center = Coordinates(46.52, 6.63)

private fun previewEntries(): List<ExploreNearbyEntry> {
  val friends =
      listOf("Victor", "Léa", "Alex").map {
        ExploreFriendMonuments(it, PublicProfile(it, it), emptyList())
      }
  fun landmark(id: Int, name: String, metres: Int) =
      NearbyLandmark(
          "Q$id",
          name,
          Coordinates(center.latitude + metres / METRES_PER_DEGREE, center.longitude),
      )
  return listOf(
      ExploreNearbyEntry(
          landmark(1, "EPFL Physics Museum", 323),
          false,
          wishlisted = true,
          scanners = friends,
      ),
      ExploreNearbyEntry(landmark(2, "Rolex Learning Center", 410), true, liked = true),
      ExploreNearbyEntry(
          landmark(3, "EPFL Pavilions", 553),
          false,
          wishlisted = true,
          sender = friends[1],
      ),
      ExploreNearbyEntry(landmark(4, "Major Davel statue", 870), false, wishlisted = true),
      ExploreNearbyEntry(landmark(5, "Église de Saint-Sulpice", 1400), true),
      ExploreNearbyEntry(landmark(6, "Château d’Écublens", 1800), false),
  )
}

@Preview @Composable private fun NearbyLight() = NearbyPreview(false)

@Preview(locale = "fr") @Composable private fun NearbyDark() = NearbyPreview(true)

@Composable
private fun NearbyPreview(dark: Boolean, feedback: NearbyFeedback? = null) {
  var expanded by remember { mutableStateOf(false) }
  var hidden by remember { mutableStateOf(false) }
  val entries = remember { previewEntries() }
  val state =
      when (feedback) {
        NearbyFeedback.EMPTY -> NearbyLandmarksState.Loaded(emptyList())
        NearbyFeedback.SERVICE -> NearbyLandmarksState.Failed(NearbyLandmarksFailure.SERVICE)
        NearbyFeedback.LOADING -> NearbyLandmarksState.Loading
        NearbyFeedback.OFFLINE -> NearbyLandmarksState.Idle
        else -> NearbyLandmarksState.Loaded(entries.map { it.landmark })
      }
  SampleAppTheme(darkTheme = dark, dynamicColor = false) {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.screenBackground).systemBarsPadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
      if (!hidden)
          ExploreNearbySheet(
              entries = if (feedback == null) entries else emptyList(),
              state = state,
              permissionGranted = true,
              locationLoading = false,
              location = center,
              isOnline = feedback != NearbyFeedback.OFFLINE,
              refreshing = false,
              onRefresh = {},
              expanded = expanded,
              onToggleExpanded = { expanded = !expanded },
              onHide = { hidden = true },
              onSelect = {},
              artwork = emptyMap(),
          )
    }
  }
}

@Preview @Composable private fun NearbyLightEmpty() = NearbyPreview(false, NearbyFeedback.EMPTY)

@Preview @Composable private fun NearbyLightError() = NearbyPreview(false, NearbyFeedback.SERVICE)

@Preview @Composable private fun NearbyLightLoading() = NearbyPreview(false, NearbyFeedback.LOADING)

@Preview @Composable private fun NearbyLightOffline() = NearbyPreview(false, NearbyFeedback.OFFLINE)

@Preview @Composable private fun NearbyDarkEmpty() = NearbyPreview(true, NearbyFeedback.EMPTY)

@Preview @Composable private fun NearbyDarkError() = NearbyPreview(true, NearbyFeedback.SERVICE)

@Preview @Composable private fun NearbyDarkLoading() = NearbyPreview(true, NearbyFeedback.LOADING)

@Preview @Composable private fun NearbyDarkOffline() = NearbyPreview(true, NearbyFeedback.OFFLINE)
