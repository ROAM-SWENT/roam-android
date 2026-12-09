// Co-authored-by: Gemini 4 Neon <noreply@google.com>
package com.github.roamswent.roam.ui.monumentDetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.tts.GuideSpeechEngine
import com.github.roamswent.roam.model.tts.GuideSpeechFormatter
import com.github.roamswent.roam.model.tts.GuideSpeechLabels
import com.github.roamswent.roam.model.tts.TtsEngineState
import com.github.roamswent.roam.model.tts.TtsPlaybackState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reusable fake [GuideSpeechEngine] recording calls and exposing a mutable state flow. */
internal class FakeGuideSpeechEngine(
    initialState: TtsEngineState = TtsEngineState(),
) : GuideSpeechEngine {
  val mutableState = MutableStateFlow(initialState)
  override val state: StateFlow<TtsEngineState> = mutableState

  data class PlayCall(val chunks: List<String>, val languageTag: String?)

  val playCalls = mutableListOf<PlayCall>()
  var pauseCalls = 0
  var resumeCalls = 0
  var stopCalls = 0
  var clearErrorCalls = 0
  var releaseCalls = 0

  override fun play(chunks: List<String>, languageTag: String?) {
    playCalls += PlayCall(chunks, languageTag)
  }

  override fun pause() {
    pauseCalls++
  }

  override fun resume() {
    resumeCalls++
  }

  override fun stop() {
    stopCalls++
  }

  override fun clearError() {
    clearErrorCalls++
  }

  override fun release() {
    releaseCalls++
  }
}

internal fun sampleTtsGuide(
    language: String = "en",
    facts: List<String> = listOf("330 meters tall"),
): MonumentGuide =
    MonumentGuide(
        monumentName = "Eiffel Tower",
        confidence = 0.92,
        history = "Built in 1889 for the World's Fair.",
        facts = facts,
        culture = "Icon of Paris.",
        language = language,
    )

class GuideTtsViewModelTest {

  @Test
  fun idlePlayFormatsGuideWithSavedOrBlankLanguage() {
    val engine = FakeGuideSpeechEngine()
    val viewModel = GuideTtsViewModel(engine)
    val frenchGuide = sampleTtsGuide(language = " fr ")
    val labels = GuideSpeechLabels(historyTitle = "Histoire")

    viewModel.onPlayPauseClick(frenchGuide, labels)

    assertEquals(1, engine.playCalls.size)
    assertEquals(GuideSpeechFormatter.format(frenchGuide, labels), engine.playCalls[0].chunks)
    assertEquals("fr", engine.playCalls[0].languageTag)

    val legacyGuide = sampleTtsGuide(language = "  ")
    viewModel.onPlayPauseClick(legacyGuide)

    assertEquals(2, engine.playCalls.size)
    assertEquals(null, engine.playCalls[1].languageTag)
  }

  @Test
  fun languageTagOverrideTakesPrecedenceUnlessBlank() {
    val engine = FakeGuideSpeechEngine()
    val viewModel = GuideTtsViewModel(engine)

    viewModel.onPlayPauseClick(sampleTtsGuide(language = ""), languageTagOverride = "en")
    viewModel.onPlayPauseClick(sampleTtsGuide(language = "fr"), languageTagOverride = " en ")
    viewModel.onPlayPauseClick(sampleTtsGuide(language = "fr"), languageTagOverride = "   ")

    assertEquals(listOf("en", "en", "fr"), engine.playCalls.map { it.languageTag })
  }

  @Test
  fun blankGuideIsASafeNoOp() {
    val engine = FakeGuideSpeechEngine()
    val viewModel = GuideTtsViewModel(engine)
    val blankGuide =
        MonumentGuide(
            monumentName = "   ",
            confidence = 0.0,
            history = "",
            facts = emptyList(),
            culture = "",
            language = "en",
        )

    viewModel.onPlayPauseClick(blankGuide)

    assertTrue(engine.playCalls.isEmpty())
  }

  @Test
  fun playPauseClickDispatchesPauseResumeAndIgnoresLoading() {
    val engine = FakeGuideSpeechEngine(TtsEngineState(TtsPlaybackState.PLAYING))
    val viewModel = GuideTtsViewModel(engine)
    val guide = sampleTtsGuide()

    viewModel.onPlayPauseClick(guide)
    assertEquals(1, engine.pauseCalls)

    engine.mutableState.value = TtsEngineState(TtsPlaybackState.PAUSED)
    viewModel.onPlayPauseClick(guide)
    assertEquals(1, engine.resumeCalls)

    engine.mutableState.value = TtsEngineState(TtsPlaybackState.LOADING)
    viewModel.onPlayPauseClick(guide)
    assertEquals(0, engine.playCalls.size)
    assertEquals(1, engine.pauseCalls)
    assertEquals(1, engine.resumeCalls)
  }

  @Test
  fun stopClearErrorReleaseAndOnClearedDelegateToEngine() {
    val engine = FakeGuideSpeechEngine()
    val store = ViewModelStore()
    val factory =
        object : ViewModelProvider.Factory {
          @Suppress("UNCHECKED_CAST")
          override fun <T : ViewModel> create(modelClass: Class<T>): T =
              GuideTtsViewModel(engine) as T
        }
    val viewModel = ViewModelProvider(store, factory)[GuideTtsViewModel::class.java]

    viewModel.onStopClick()
    viewModel.onErrorShown()
    viewModel.release()
    store.clear()

    assertEquals(1, engine.stopCalls)
    assertEquals(1, engine.clearErrorCalls)
    assertEquals(2, engine.releaseCalls)
  }
}
