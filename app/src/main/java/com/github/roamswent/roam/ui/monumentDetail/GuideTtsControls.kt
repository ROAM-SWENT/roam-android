// Co-authored-by: Gemini 4 Neon <noreply@google.com>
package com.github.roamswent.roam.ui.monumentDetail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.speech.tts.TextToSpeech
import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.RowScope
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
    val onPlayPauseClick: () -> Unit = {},
    val onStopClick: () -> Unit = {},
    val onErrorShown: () -> Unit = {},
    val requiresLanguageChoice: Boolean = false,
    val onSelectLanguageAndPlay: (String) -> Unit = {},
    val onOpenTtsSettings: () -> Unit = {},
)

/**
 * Creates and remembers a [GuideTtsBinding] scoped to the current composition, stopping playback
 * when [guide] changes and releasing the engine when the lifecycle stops (`ON_STOP`) or the screen
 * leaves composition.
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
  val lifecycleOwner = LocalLifecycleOwner.current

  DisposableEffect(guide) { onDispose { viewModel.onStopClick() } }
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_STOP) {
        viewModel.release()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      viewModel.release()
    }
  }

  return GuideTtsBinding(
      state = state,
      onPlayPauseClick = {
        viewModel.onPlayPauseClick(guide, speechLabelsForLanguage(context, guide, guide.language))
      },
      onStopClick = viewModel::onStopClick,
      onErrorShown = viewModel::onErrorShown,
      requiresLanguageChoice = guide.language.isBlank(),
      onSelectLanguageAndPlay = { tag ->
        viewModel.onPlayPauseClick(
            guide = guide.copy(language = tag),
            labels = speechLabelsForLanguage(context, guide, tag),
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
 * Builds [GuideSpeechLabels] from string resources matching [languageTag] when Roam ships
 * translations for that language (`"en"` or `"fr"`), uses [context]'s current resources when
 * [languageTag] is blank, and omits localized headings and BCE suffixes for other languages so
 * wrong-language labels are not injected.
 *
 * @param context context used to resolve localized string resources.
 * @param guide the monument guide whose facts count selects singular vs plural facts title.
 * @param languageTag BCP-47 language tag for the speech voice, or blank when unspecified.
 * @return speech labels aligned with [languageTag].
 */
internal fun speechLabelsForLanguage(
    context: Context,
    guide: MonumentGuide,
    languageTag: String,
): GuideSpeechLabels {
  val primaryLang =
      languageTag
          .trim()
          .takeIf { it.isNotEmpty() }
          ?.let { Locale.forLanguageTag(it).language.lowercase(Locale.ROOT) }
  val res: Resources =
      when (primaryLang) {
        null -> context.resources
        "en",
        "fr" -> {
          val config =
              Configuration(context.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(primaryLang))
              }
          context.createConfigurationContext(config).resources
        }
        else -> return GuideSpeechLabels(formatBceYear = { year -> year.toString() })
      }
  val factsCount = guide.facts.count { it.replace(factBulletPattern, "").isNotBlank() }
  return GuideSpeechLabels(
      historyTitle = res.getString(R.string.monument_detail_history_title),
      factsTitle =
          res.getString(
              if (factsCount == 1) R.string.monument_detail_facts_title
              else R.string.monument_detail_facts_plural_title
          ),
      cultureTitle = res.getString(R.string.monument_detail_culture_title),
      timelineTitle = res.getString(R.string.monument_detail_timeline_title),
      formatBceYear = { year -> res.getString(R.string.monument_detail_year_bce, year) },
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

  val currentlyExpanded =
      state.playbackState == TtsPlaybackState.PLAYING ||
          state.playbackState == TtsPlaybackState.PAUSED

  Box(modifier = modifier) {
    AnimatedContent(
        targetState = currentlyExpanded,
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
      val isInteractive = isExpanded == currentlyExpanded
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
                if (state.playbackState == TtsPlaybackState.IDLE) {
                  if (requiresLanguageChoice) {
                    showLanguageMenu = true
                  } else {
                    onPlayPauseClick()
                  }
                }
              },
              enabled = isInteractive,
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
              onClick = {
                if (
                    state.playbackState == TtsPlaybackState.PLAYING ||
                        state.playbackState == TtsPlaybackState.PAUSED
                ) {
                  onPlayPauseClick()
                }
              },
              enabled = isInteractive,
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
              onClick = {
                if (currentlyExpanded) {
                  onStopClick()
                }
              },
              enabled = isInteractive,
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
            LanguagePillButton(
                labelRes = R.string.settings_language_english,
                tag = C.Tag.monument_detail_tts_language_option_en,
                onClick = { onSelectLanguage("en") },
            )
            LanguagePillButton(
                labelRes = R.string.settings_language_french,
                tag = C.Tag.monument_detail_tts_language_option_fr,
                onClick = { onSelectLanguage("fr") },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun RowScope.LanguagePillButton(
    @StringRes labelRes: Int,
    tag: String,
    onClick: () -> Unit,
) {
  FilledTonalButton(
      onClick = onClick,
      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(tag),
      shape = CircleShape,
      colors =
          ButtonDefaults.filledTonalButtonColors(
              containerColor = MaterialTheme.guideCalloutContainer,
              contentColor = MaterialTheme.guideHeading,
          ),
  ) {
    Text(
        text = stringResource(labelRes),
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
internal fun GuideTtsControlsPreview(darkTheme: Boolean) {
  SampleAppTheme(darkTheme = darkTheme, dynamicColor = false) {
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

@Preview(showBackground = true, name = "GuideTtsControls Light")
@Composable
internal fun PreviewGuideTtsControlsLight() {
  GuideTtsControlsPreview(darkTheme = false)
}

@Preview(showBackground = true, name = "GuideTtsControls Dark")
@Composable
internal fun PreviewGuideTtsControlsDark() {
  GuideTtsControlsPreview(darkTheme = true)
}
