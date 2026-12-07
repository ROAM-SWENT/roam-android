// Co-authored-by: Gemini 4 Neon <noreply@google.com>
package com.github.roamswent.roam.ui.monumentDetail

import androidx.lifecycle.ViewModel
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.tts.GuideSpeechEngine
import com.github.roamswent.roam.model.tts.GuideSpeechFormatter
import com.github.roamswent.roam.model.tts.GuideSpeechLabels
import com.github.roamswent.roam.model.tts.TtsEngineState
import com.github.roamswent.roam.model.tts.TtsPlaybackState
import kotlinx.coroutines.flow.StateFlow

/**
 * ViewModel that coordinates text-to-speech playback for a [MonumentGuide] through a
 * [GuideSpeechEngine].
 *
 * @param engine speech engine abstraction handling audio synthesis and playback state.
 */
class GuideTtsViewModel(private val engine: GuideSpeechEngine) : ViewModel() {

  /** Current playback state and latest error reported by the speech engine. */
  val uiState: StateFlow<TtsEngineState> = engine.state

  /**
   * Handles a tap on the play/pause control according to the current playback state: starts
   * speaking [guide] when idle, pauses when playing, resumes when paused, and ignores taps while
   * loading.
   *
   * @param guide the monument guide to read aloud when starting from idle.
   * @param labels localized section headings and year formatter passed to [GuideSpeechFormatter].
   * @param languageTagOverride optional BCP-47 language tag overriding [MonumentGuide.language],
   *   used for legacy guides without a saved language.
   */
  fun onPlayPauseClick(
      guide: MonumentGuide,
      labels: GuideSpeechLabels = GuideSpeechLabels(),
      languageTagOverride: String? = null,
  ) {
    when (uiState.value.playbackState) {
      TtsPlaybackState.IDLE -> {
        val chunks = GuideSpeechFormatter.format(guide, labels)
        if (chunks.isNotEmpty()) {
          val effectiveLanguage =
              languageTagOverride?.trim()?.takeIf { it.isNotEmpty() }
                  ?: guide.language.trim().takeIf { it.isNotEmpty() }
          engine.play(chunks, effectiveLanguage)
        }
      }
      TtsPlaybackState.PLAYING -> engine.pause()
      TtsPlaybackState.PAUSED -> engine.resume()
      TtsPlaybackState.LOADING -> Unit
    }
  }

  /** Stops playback and resets the reading position. */
  fun onStopClick() {
    engine.stop()
  }

  /** Clears the latest error after it has been displayed to the user. */
  fun onErrorShown() {
    engine.clearError()
  }

  /** Stops playback and releases the underlying speech engine resources. */
  fun release() {
    engine.release()
  }

  /** Releases the underlying speech engine when the ViewModel is cleared. */
  override fun onCleared() {
    engine.release()
  }
}
