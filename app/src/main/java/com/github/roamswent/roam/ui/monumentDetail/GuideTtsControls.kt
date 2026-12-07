// Co-authored-by: Gemini 4 Neon <noreply@google.com>
package com.github.roamswent.roam.ui.monumentDetail

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.tts.AndroidTextToSpeechEngine
import com.github.roamswent.roam.model.tts.GuideSpeechEngine
import com.github.roamswent.roam.model.tts.GuideSpeechLabels
import com.github.roamswent.roam.model.tts.TtsEngineState
import com.github.roamswent.roam.model.tts.TtsPlaybackState
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.accentContainer
import com.github.roamswent.roam.ui.theme.destructiveContainer
import com.github.roamswent.roam.ui.theme.destructiveContent
import com.github.roamswent.roam.ui.theme.guideCalloutContainer
import com.github.roamswent.roam.ui.theme.guideHeading
import com.github.roamswent.roam.ui.theme.guidePanel
import com.github.roamswent.roam.ui.theme.onAccentContainer
import java.util.Locale

private val factBulletPattern = Regex("""(?m)^[ \t]*[-*•][ \t]+""")

/**
 * State and callbacks binding a guide screen to its text-to-speech playback controller.
 *
 * @property state current playback state and error snapshot.
 * @property onPlayPauseClick toggles between idle/play, playing/pause, and paused/resume.
 * @property onStopClick stops playback and resets the reading position.
 * @property onErrorShown clears the current playback error after it is shown.
 */
data class GuideTtsBinding(
    val state: TtsEngineState,
    val onPlayPauseClick: () -> Unit,
    val onStopClick: () -> Unit,
    val onErrorShown: () -> Unit,
)

/**
 * Creates and remembers a [GuideTtsBinding] scoped to the current composition, stopping playback
 * when [guide] changes and releasing the engine when the screen leaves composition.
 *
 * @param guide the monument guide currently displayed on screen.
 * @param engineFactory creates the [GuideSpeechEngine] using the application context.
 * @return a [GuideTtsBinding] holding live state and action callbacks for [MonumentDetailScreen].
 */
@Composable
fun rememberGuideTtsBinding(
    guide: MonumentGuide,
    engineFactory: (Context) -> GuideSpeechEngine = ::AndroidTextToSpeechEngine,
): GuideTtsBinding {
  val context = LocalContext.current
  val appContext = context.applicationContext ?: context
  val viewModel = remember { GuideTtsViewModel(engineFactory(appContext)) }
  val state by viewModel.uiState.collectAsState()
  val labels = localizedGuideSpeechLabels(guide)

  DisposableEffect(guide) { onDispose { viewModel.onStopClick() } }
  DisposableEffect(Unit) { onDispose { viewModel.release() } }

  return GuideTtsBinding(
      state = state,
      onPlayPauseClick = { viewModel.onPlayPauseClick(guide, labels) },
      onStopClick = viewModel::onStopClick,
      onErrorShown = viewModel::onErrorShown,
  )
}

/**
 * Returns whether spoken section labels from the UI locale should be injected for a guide written
 * in [guideLanguage]. Returns true when the guide language is unspecified or shares the same
 * language code as [uiLocale], avoiding mixed-language announcements.
 *
 * @param guideLanguage BCP-47 language tag stored on the guide, or blank when unknown.
 * @param uiLocale current UI locale.
 * @return true when localized UI section labels match the guide language.
 */
internal fun shouldUseLocalizedSpeechLabels(guideLanguage: String, uiLocale: Locale): Boolean =
    guideLanguage.isBlank() ||
        Locale.forLanguageTag(guideLanguage.trim())
            .language
            .equals(
                uiLocale.language,
                ignoreCase = true,
            )

/**
 * Builds [GuideSpeechLabels] from localized string resources when [guide]'s language matches the
 * active UI locale, or returns default empty labels otherwise.
 *
 * @param guide the monument guide whose sections may be announced.
 * @return speech labels aligned with the guide's language.
 */
@Composable
internal fun localizedGuideSpeechLabels(guide: MonumentGuide): GuideSpeechLabels {
  val uiLocale = LocalLocale.current.platformLocale
  if (!shouldUseLocalizedSpeechLabels(guide.language, uiLocale)) {
    return GuideSpeechLabels()
  }
  val factsCount = guide.facts.count { it.replace(factBulletPattern, "").isNotBlank() }
  val resources = LocalResources.current
  return GuideSpeechLabels(
      historyTitle = stringResource(R.string.monument_detail_history_title),
      factsTitle =
          stringResource(
              if (factsCount == 1) R.string.monument_detail_facts_title
              else R.string.monument_detail_facts_plural_title
          ),
      cultureTitle = stringResource(R.string.monument_detail_culture_title),
      timelineTitle = stringResource(R.string.monument_detail_timeline_title),
      formatBceYear = { year -> resources.getString(R.string.monument_detail_year_bce, year) },
  )
}

/**
 * Floating audio-guide controls displayed at the top-end corner of the guide sheet. Shows a single
 * play button when idle, a spinner while loading, and an expanded pause/resume + stop capsule while
 * playing or paused.
 *
 * @param state current [TtsEngineState] driving which controls are shown.
 * @param onPlayPauseClick invoked when the user taps play, pause, or resume.
 * @param onStopClick invoked when the user taps stop.
 * @param modifier optional modifier applied to the animated control container.
 */
@Composable
fun GuideTtsControls(
    state: TtsEngineState,
    onPlayPauseClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  AnimatedContent(
      targetState =
          state.playbackState == TtsPlaybackState.PLAYING ||
              state.playbackState == TtsPlaybackState.PAUSED,
      transitionSpec = {
        (fadeIn(tween(200)) + expandHorizontally(tween(200), expandFrom = Alignment.End))
            .togetherWith(
                fadeOut(tween(150)) + shrinkHorizontally(tween(150), shrinkTowards = Alignment.End)
            )
      },
      contentAlignment = Alignment.CenterEnd,
      label = "GuideTtsControls",
      modifier = modifier,
  ) { isExpanded ->
    if (!isExpanded) {
      if (state.playbackState == TtsPlaybackState.LOADING) {
        val loadingDesc = stringResource(R.string.monument_detail_tts_loading_description)
        Box(
            modifier =
                Modifier.size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.accentContainer)
                    .semantics {
                      contentDescription = loadingDesc
                      testTag = C.Tag.monument_detail_tts_loading
                    },
            contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.onAccentContainer,
          )
        }
      } else {
        IconButton(
            onClick = onPlayPauseClick,
            modifier = Modifier.size(48.dp).testTag(C.Tag.monument_detail_tts_play_button),
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.accentContainer,
                    contentColor = MaterialTheme.onAccentContainer,
                ),
        ) {
          Icon(
              imageVector = Icons.Filled.PlayArrow,
              contentDescription = stringResource(R.string.monument_detail_tts_play_description),
              modifier = Modifier.size(24.dp),
          )
        }
      }
    } else {
      val isPaused = state.playbackState == TtsPlaybackState.PAUSED
      Row(
          modifier =
              Modifier.clip(CircleShape)
                  .background(MaterialTheme.guideCalloutContainer)
                  .padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
            onClick = onPlayPauseClick,
            modifier =
                Modifier.size(48.dp)
                    .testTag(
                        if (isPaused) C.Tag.monument_detail_tts_play_button
                        else C.Tag.monument_detail_tts_pause_button
                    ),
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.guidePanel,
                    contentColor = MaterialTheme.guideHeading,
                ),
        ) {
          Icon(
              imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
              contentDescription =
                  stringResource(
                      if (isPaused) R.string.monument_detail_tts_resume_description
                      else R.string.monument_detail_tts_pause_description
                  ),
              modifier = Modifier.size(24.dp),
          )
        }
        IconButton(
            onClick = onStopClick,
            modifier = Modifier.size(48.dp).testTag(C.Tag.monument_detail_tts_stop_button),
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.destructiveContainer,
                    contentColor = MaterialTheme.destructiveContent,
                ),
        ) {
          Icon(
              imageVector = Icons.Filled.Stop,
              contentDescription = stringResource(R.string.monument_detail_tts_stop_description),
              modifier = Modifier.size(24.dp),
          )
        }
      }
    }
  }
}

@Preview(showBackground = true, name = "GuideTtsControls Light")
@Composable
private fun PreviewGuideTtsControlsLight() {
  SampleAppTheme(darkTheme = false, dynamicColor = false) {
    Column(
        modifier = Modifier.background(MaterialTheme.guidePanel).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.End,
    ) {
      GuideTtsControls(
          state = TtsEngineState(TtsPlaybackState.IDLE),
          onPlayPauseClick = {},
          onStopClick = {},
      )
      GuideTtsControls(
          state = TtsEngineState(TtsPlaybackState.PLAYING),
          onPlayPauseClick = {},
          onStopClick = {},
      )
      GuideTtsControls(
          state = TtsEngineState(TtsPlaybackState.PAUSED),
          onPlayPauseClick = {},
          onStopClick = {},
      )
    }
  }
}

@Preview(showBackground = true, name = "GuideTtsControls Dark")
@Composable
private fun PreviewGuideTtsControlsDark() {
  SampleAppTheme(darkTheme = true, dynamicColor = false) {
    Column(
        modifier = Modifier.background(MaterialTheme.guidePanel).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.End,
    ) {
      GuideTtsControls(
          state = TtsEngineState(TtsPlaybackState.IDLE),
          onPlayPauseClick = {},
          onStopClick = {},
      )
      GuideTtsControls(
          state = TtsEngineState(TtsPlaybackState.PLAYING),
          onPlayPauseClick = {},
          onStopClick = {},
      )
      GuideTtsControls(
          state = TtsEngineState(TtsPlaybackState.PAUSED),
          onPlayPauseClick = {},
          onStopClick = {},
      )
    }
  }
}
