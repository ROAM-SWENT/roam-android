// Co-authored-by: Gemini 4 Neon <noreply@google.com>
package com.github.roamswent.roam.ui.monumentDetail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.tts.AndroidTextToSpeechEngine
import com.github.roamswent.roam.model.tts.GuideSpeechEngine
import com.github.roamswent.roam.model.tts.GuideSpeechLabels
import com.github.roamswent.roam.model.tts.TtsEngineState
import com.github.roamswent.roam.model.tts.TtsPlaybackState
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.achievementDivider
import com.github.roamswent.roam.ui.theme.destructiveContainer
import com.github.roamswent.roam.ui.theme.destructiveContent
import com.github.roamswent.roam.ui.theme.guideCalloutContainer
import com.github.roamswent.roam.ui.theme.guideHeading
import com.github.roamswent.roam.ui.theme.guidePanel
import com.github.roamswent.roam.ui.theme.profileTabActiveContainer
import com.github.roamswent.roam.ui.theme.profileTabActiveContent
import com.github.roamswent.roam.ui.theme.secondaryText
import java.util.Locale

private val factBulletPattern = Regex("""(?m)^[ \t]*[-*•][ \t]+""")

/**
 * State and callbacks binding a guide screen to its text-to-speech playback controller.
 *
 * @property state current playback state and error snapshot.
 * @property onPlayPauseClick toggles between idle/play, playing/pause, and paused/resume.
 * @property onStopClick stops playback and resets the reading position.
 * @property onErrorShown clears the current playback error after it is shown.
 * @property requiresLanguageChoice whether the guide has no saved language and needs user choice.
 * @property onSelectLanguageAndPlay starts playback using the chosen BCP-47 language tag.
 * @property onOpenTtsSettings opens Android's text-to-speech voice installer or settings screen.
 */
data class GuideTtsBinding(
    val state: TtsEngineState,
    val onPlayPauseClick: () -> Unit,
    val onStopClick: () -> Unit,
    val onErrorShown: () -> Unit,
    val requiresLanguageChoice: Boolean = false,
    val onSelectLanguageAndPlay: (String) -> Unit = {},
    val onOpenTtsSettings: () -> Unit = {},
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
  val uiLocale = LocalLocale.current.platformLocale
  val localizedLabels = buildLocalizedSpeechLabels(guide)
  val labels =
      if (shouldUseLocalizedSpeechLabels(guide.language, uiLocale)) {
        localizedLabels
      } else {
        GuideSpeechLabels()
      }

  DisposableEffect(guide) { onDispose { viewModel.onStopClick() } }
  DisposableEffect(Unit) { onDispose { viewModel.release() } }

  return GuideTtsBinding(
      state = state,
      onPlayPauseClick = { viewModel.onPlayPauseClick(guide, labels) },
      onStopClick = viewModel::onStopClick,
      onErrorShown = viewModel::onErrorShown,
      requiresLanguageChoice = guide.language.isBlank(),
      onSelectLanguageAndPlay = { tag ->
        val selectedLabels =
            if (shouldUseLocalizedSpeechLabels(tag, uiLocale)) {
              localizedLabels
            } else {
              GuideSpeechLabels()
            }
        viewModel.onPlayPauseClick(
            guide = guide.copy(language = tag),
            labels = selectedLabels,
            languageTagOverride = tag,
        )
      },
      onOpenTtsSettings = { openAndroidTtsSettings(appContext) },
  )
}

/**
 * Opens Android's text-to-speech voice data installer, falling back to general TTS settings if the
 * installer activity is unavailable. Silently ignores [ActivityNotFoundException] when no TTS
 * settings screen exists on the device.
 *
 * @param context context used to start the settings activity.
 */
internal fun openAndroidTtsSettings(context: Context) {
  val installIntent =
      Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  try {
    context.startActivity(installIntent)
  } catch (_: ActivityNotFoundException) {
    val settingsIntent =
        Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
      context.startActivity(settingsIntent)
    } catch (_: ActivityNotFoundException) {
      // No TTS settings activity installed on this device.
    }
  }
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
  return buildLocalizedSpeechLabels(guide)
}

@Composable
private fun buildLocalizedSpeechLabels(guide: MonumentGuide): GuideSpeechLabels {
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
 * Audio-guide controls displayed at the top-end corner of the guide header. Shows a single play
 * button when idle, a spinner while loading, and an expanded pause/resume + stop capsule while
 * playing or paused. When [requiresLanguageChoice] is true, tapping play opens an anchored menu so
 * the user can choose the speech language for older guides without saved language metadata.
 *
 * @param state current [TtsEngineState] driving which controls are shown.
 * @param onPlayPauseClick invoked when the user taps play, pause, or resume.
 * @param onStopClick invoked when the user taps stop.
 * @param modifier optional modifier applied to the outer control container.
 * @param requiresLanguageChoice whether tapping play from idle opens the language picker menu.
 * @param onSelectLanguage invoked with the selected BCP-47 language tag (`"en"` or `"fr"`).
 */
@Composable
fun GuideTtsControls(
    state: TtsEngineState,
    onPlayPauseClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier,
    requiresLanguageChoice: Boolean = false,
    onSelectLanguage: (String) -> Unit = {},
) {
  var showLanguageMenu by remember { mutableStateOf(false) }
  LaunchedEffect(state.playbackState) {
    if (state.playbackState != TtsPlaybackState.IDLE) {
      showLanguageMenu = false
    }
  }

  Box(modifier = modifier) {
    AnimatedContent(
        targetState =
            state.playbackState == TtsPlaybackState.PLAYING ||
                state.playbackState == TtsPlaybackState.PAUSED,
        transitionSpec = {
          (fadeIn(tween(200)) + expandHorizontally(tween(200), expandFrom = Alignment.End))
              .togetherWith(
                  fadeOut(tween(150)) +
                      shrinkHorizontally(tween(150), shrinkTowards = Alignment.End)
              )
        },
        contentAlignment = Alignment.CenterEnd,
        label = "GuideTtsControls",
    ) { isExpanded ->
      if (!isExpanded) {
        if (state.playbackState == TtsPlaybackState.LOADING) {
          val loadingDesc = stringResource(R.string.monument_detail_tts_loading_description)
          Box(
              modifier =
                  Modifier.size(48.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.profileTabActiveContainer)
                      .semantics {
                        contentDescription = loadingDesc
                        testTag = C.Tag.monument_detail_tts_loading
                      },
              contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.profileTabActiveContent,
            )
          }
        } else {
          IconButton(
              onClick = {
                if (requiresLanguageChoice) {
                  showLanguageMenu = true
                } else {
                  onPlayPauseClick()
                }
              },
              modifier = Modifier.size(48.dp).testTag(C.Tag.monument_detail_tts_play_button),
              colors =
                  IconButtonDefaults.iconButtonColors(
                      containerColor = MaterialTheme.profileTabActiveContainer,
                      contentColor = MaterialTheme.profileTabActiveContent,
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

    if (showLanguageMenu) {
      LegacyLanguagePickerBubble(
          onDismiss = { showLanguageMenu = false },
          onSelectLanguage = { tag ->
            showLanguageMenu = false
            onSelectLanguage(tag)
          },
      )
    }
  }
}

@Composable
private fun LegacyLanguagePickerBubble(
    onDismiss: () -> Unit,
    onSelectLanguage: (String) -> Unit,
) {
  val fillColor = MaterialTheme.guidePanel
  val borderColor = MaterialTheme.achievementDivider
  val verticalOffsetPx = with(LocalDensity.current) { 52.dp.roundToPx() }

  Popup(
      alignment = Alignment.TopEnd,
      offset = IntOffset(0, verticalOffsetPx),
      onDismissRequest = onDismiss,
      properties = PopupProperties(focusable = true),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.End,
    ) {
      Canvas(
          modifier = Modifier.padding(end = 16.dp).size(width = 16.dp, height = 8.dp).zIndex(1f)
      ) {
        val fillPath =
            Path().apply {
              moveTo(0f, size.height)
              lineTo(size.width / 2f, 0f)
              lineTo(size.width, size.height)
              close()
            }
        drawPath(path = fillPath, color = fillColor)

        val borderPath =
            Path().apply {
              moveTo(0f, size.height)
              lineTo(size.width / 2f, 0f)
              lineTo(size.width, size.height)
            }
        drawPath(
            path = borderPath,
            color = borderColor,
            style = Stroke(width = 1.dp.toPx()),
        )
      }

      Surface(
          modifier =
              Modifier.offset(y = (-1).dp)
                  .fillMaxWidth()
                  .widthIn(max = 592.dp)
                  .testTag(C.Tag.monument_detail_tts_language_picker),
          shape = RoundedCornerShape(16.dp),
          color = fillColor,
          border = BorderStroke(1.dp, borderColor),
          shadowElevation = 6.dp,
      ) {
        Column {
          Text(
              text = stringResource(R.string.monument_detail_tts_legacy_language_prompt),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.secondaryText,
              modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 10.dp),
          )
          Row(
              modifier =
                  Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            FilledTonalButton(
                onClick = { onSelectLanguage("en") },
                modifier =
                    Modifier.weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(C.Tag.monument_detail_tts_language_option_en),
                shape = CircleShape,
                colors =
                    ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.guideCalloutContainer,
                        contentColor = MaterialTheme.guideHeading,
                    ),
            ) {
              Text(
                  text = stringResource(R.string.settings_language_english),
                  style = MaterialTheme.typography.labelLarge,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
              )
            }
            FilledTonalButton(
                onClick = { onSelectLanguage("fr") },
                modifier =
                    Modifier.weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(C.Tag.monument_detail_tts_language_option_fr),
                shape = CircleShape,
                colors =
                    ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.guideCalloutContainer,
                        contentColor = MaterialTheme.guideHeading,
                    ),
            ) {
              Text(
                  text = stringResource(R.string.settings_language_french),
                  style = MaterialTheme.typography.labelLarge,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
              )
            }
          }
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
