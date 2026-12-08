// Co-authored-by: Gemini 4 Neon <noreply@google.com>
package com.github.roamswent.roam.ui.monumentDetail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import com.github.roamswent.roam.model.tts.TtsEngineState
import com.github.roamswent.roam.model.tts.TtsPlaybackState
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class GuideTtsControlsTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun idleLoadingPlayingAndPausedStatesRenderExpectedButtonsAndCallbacks() {
    var playbackState by mutableStateOf(TtsPlaybackState.IDLE)
    var playPauseClicks = 0
    var stopClicks = 0

    composeTestRule.setContent {
      SampleAppTheme {
        GuideTtsControls(
            state = TtsEngineState(playbackState),
            onPlayPauseClick = { playPauseClicks++ },
            onStopClick = { stopClicks++ },
        )
      }
    }

    // IDLE: only Play is visible.
    composeTestRule
        .onNodeWithTag(C.Tag.monument_detail_tts_play_button)
        .assertIsDisplayed()
        .performClick()
    assertEquals(1, playPauseClicks)
    composeTestRule.onAllNodesWithTag(C.Tag.monument_detail_tts_pause_button).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.monument_detail_tts_stop_button).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.monument_detail_tts_loading).assertCountEquals(0)

    // LOADING: only Loading spinner is visible.
    composeTestRule.runOnIdle { playbackState = TtsPlaybackState.LOADING }
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_loading).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.monument_detail_tts_play_button).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.monument_detail_tts_pause_button).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.monument_detail_tts_stop_button).assertCountEquals(0)

    // PLAYING: Pause and Stop are visible.
    composeTestRule.runOnIdle { playbackState = TtsPlaybackState.PLAYING }
    composeTestRule
        .onNodeWithTag(C.Tag.monument_detail_tts_pause_button)
        .assertIsDisplayed()
        .performClick()
    composeTestRule
        .onNodeWithTag(C.Tag.monument_detail_tts_stop_button)
        .assertIsDisplayed()
        .performClick()
    assertEquals(2, playPauseClicks)
    assertEquals(1, stopClicks)

    // PAUSED: Resume (play tag) and Stop are visible.
    composeTestRule.runOnIdle { playbackState = TtsPlaybackState.PAUSED }
    composeTestRule
        .onNodeWithTag(C.Tag.monument_detail_tts_play_button)
        .assertIsDisplayed()
        .performClick()
    composeTestRule
        .onNodeWithTag(C.Tag.monument_detail_tts_stop_button)
        .assertIsDisplayed()
        .performClick()
    assertEquals(3, playPauseClicks)
    assertEquals(2, stopClicks)
  }

  @Test
  fun legacyLanguagePickerOpensOnPlayDispatchesSelectionAndClosesOnStateChange() {
    var playbackState by mutableStateOf(TtsPlaybackState.IDLE)
    var playPauseClicks = 0
    val selectedLanguages = mutableListOf<String>()

    composeTestRule.setContent {
      SampleAppTheme {
        GuideTtsControls(
            state = TtsEngineState(playbackState),
            onPlayPauseClick = { playPauseClicks++ },
            onStopClick = {},
            requiresLanguageChoice = true,
            onSelectLanguage = { selectedLanguages += it },
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_play_button).performClick()
    assertEquals(0, playPauseClicks)
    composeTestRule
        .onNodeWithTag(C.Tag.monument_detail_tts_language_picker)
        .assertIsDisplayed()
        .onParent()
        .captureToImage()

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_language_option_en).performClick()
    assertEquals(listOf("en"), selectedLanguages)
    composeTestRule
        .onAllNodesWithTag(C.Tag.monument_detail_tts_language_picker)
        .assertCountEquals(0)

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_play_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_language_option_fr).performClick()
    assertEquals(listOf("en", "fr"), selectedLanguages)
    composeTestRule
        .onAllNodesWithTag(C.Tag.monument_detail_tts_language_picker)
        .assertCountEquals(0)

    // Back press and leaving IDLE both dismiss an open picker.
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_play_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_language_picker).assertIsDisplayed()
    Espresso.pressBack()
    composeTestRule.waitForIdle()
    composeTestRule
        .onAllNodesWithTag(C.Tag.monument_detail_tts_language_picker)
        .assertCountEquals(0)

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_play_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_language_picker).assertIsDisplayed()
    composeTestRule.runOnIdle { playbackState = TtsPlaybackState.LOADING }
    composeTestRule
        .onAllNodesWithTag(C.Tag.monument_detail_tts_language_picker)
        .assertCountEquals(0)
  }

  @Test
  fun rememberGuideTtsBindingHandlesLifecycleGuideSwitchAndLanguageOverride() {
    val engine = FakeGuideSpeechEngine()
    var show by mutableStateOf(true)
    var guide by mutableStateOf(sampleTtsGuide(language = ""))
    var latestBinding: GuideTtsBinding? = null

    composeTestRule.setContent {
      SampleAppTheme {
        if (show) {
          latestBinding = rememberGuideTtsBinding(guide = guide, engineFactory = { engine })
        }
      }
    }

    val initialBinding = requireNotNull(latestBinding)
    assertTrue(initialBinding.requiresLanguageChoice)

    // Selecting French on a legacy guide starts playback with "fr" (non-matching English UI).
    initialBinding.onSelectLanguageAndPlay("fr")
    assertEquals(1, engine.playCalls.size)
    assertEquals("fr", engine.playCalls[0].languageTag)

    // Selecting English on a legacy guide starts playback with "en" (matching English UI).
    initialBinding.onSelectLanguageAndPlay("en")
    assertEquals(2, engine.playCalls.size)
    assertEquals("en", engine.playCalls[1].languageTag)

    // Switching guide stops playback and updates binding for a non-English guide.
    composeTestRule.runOnIdle { guide = sampleTtsGuide(language = "fr") }
    composeTestRule.waitForIdle()
    assertEquals(1, engine.stopCalls)
    val frenchBinding = requireNotNull(latestBinding)
    assertFalse(frenchBinding.requiresLanguageChoice)
    frenchBinding.onPlayPauseClick()
    assertEquals(3, engine.playCalls.size)
    assertEquals("fr", engine.playCalls[2].languageTag)

    // Leaving composition releases the engine.
    composeTestRule.runOnIdle { show = false }
    composeTestRule.waitForIdle()
    assertEquals(1, engine.releaseCalls)

    // Default GuideTtsBinding callbacks wire cleanly.
    val defaultBinding = GuideTtsBinding(TtsEngineState())
    assertFalse(defaultBinding.requiresLanguageChoice)
    defaultBinding.onPlayPauseClick()
    defaultBinding.onStopClick()
    defaultBinding.onErrorShown()
    defaultBinding.onSelectLanguageAndPlay("en")
    defaultBinding.onOpenTtsSettings()
  }

  @Test
  fun rememberGuideTtsBindingWorksWithDefaultFactoryAndNullApplicationContext() {
    val rawContext = mockk<Context>(relaxed = true)
    every { rawContext.applicationContext } returns null
    var binding: GuideTtsBinding? = null

    composeTestRule.setContent {
      SampleAppTheme {
        CompositionLocalProvider(LocalContext provides rawContext) {
          binding = rememberGuideTtsBinding(guide = sampleTtsGuide(language = "en"))
        }
      }
    }

    requireNotNull(binding).onOpenTtsSettings()
    verify(exactly = 1) { rawContext.startActivity(any()) }
  }

  @Test
  fun rememberGuideTtsBindingReleasesEngineOnLifecycleStop() {
    val engine = FakeGuideSpeechEngine()
    val owner =
        object : LifecycleOwner {
          val registry = LifecycleRegistry(this)
          override val lifecycle: Lifecycle = registry
        }
    owner.registry.currentState = Lifecycle.State.RESUMED

    composeTestRule.setContent {
      SampleAppTheme {
        CompositionLocalProvider(LocalLifecycleOwner provides owner) {
          rememberGuideTtsBinding(
              guide = sampleTtsGuide(language = "en"),
              engineFactory = { engine },
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    assertEquals(0, engine.releaseCalls)

    composeTestRule.runOnIdle { owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE) }
    assertEquals(0, engine.releaseCalls)

    composeTestRule.runOnIdle { owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP) }
    assertEquals(1, engine.releaseCalls)
  }

  @Test
  fun outgoingButtonsAreDisabledDuringAnimatedTransition() {
    var playbackState by mutableStateOf(TtsPlaybackState.PLAYING)
    var playPauseClicks = 0
    var stopClicks = 0

    composeTestRule.setContent {
      SampleAppTheme {
        GuideTtsControls(
            state = TtsEngineState(playbackState),
            onPlayPauseClick = { playPauseClicks++ },
            onStopClick = { stopClicks++ },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.mainClock.autoAdvance = false
    try {
      // Transition PLAYING -> IDLE: outgoing Pause/Stop buttons are disabled mid-animation.
      composeTestRule.runOnIdle { playbackState = TtsPlaybackState.IDLE }
      composeTestRule.waitForIdle()
      composeTestRule.mainClock.advanceTimeByFrame()
      composeTestRule.mainClock.advanceTimeBy(50)

      composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_play_button).assertIsEnabled()
      composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_pause_button).assertIsNotEnabled()
      composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_stop_button).assertIsNotEnabled()

      // Finish transition to IDLE, then transition IDLE -> PLAYING: outgoing Play is disabled.
      composeTestRule.mainClock.advanceTimeBy(500)
      composeTestRule.waitForIdle()
      composeTestRule.runOnIdle { playbackState = TtsPlaybackState.PLAYING }
      composeTestRule.waitForIdle()
      composeTestRule.mainClock.advanceTimeByFrame()
      composeTestRule.mainClock.advanceTimeBy(50)

      composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_play_button).assertIsNotEnabled()
      composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_pause_button).assertIsEnabled()
      composeTestRule.onNodeWithTag(C.Tag.monument_detail_tts_stop_button).assertIsEnabled()
      assertEquals(0, playPauseClicks)
      assertEquals(0, stopClicks)
    } finally {
      composeTestRule.mainClock.autoAdvance = true
    }
  }

  @Test
  fun speechLabelsForLanguageResolvesEnFrBlankAndUnsupported() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    val french = speechLabelsForLanguage(context, sampleTtsGuide(language = "fr"), "fr")
    assertEquals("Histoire", french.historyTitle)
    assertEquals("Culture locale", french.cultureTitle)
    assertEquals("Le saviez-vous ?", french.factsTitle)
    assertEquals("Chronologie", french.timelineTitle)
    assertEquals("44 av. J.-C.", french.formatBceYear(44))

    val english =
        speechLabelsForLanguage(
            context,
            sampleTtsGuide(language = "en-US", facts = listOf("Only one fact")),
            "en",
        )
    assertEquals("History", english.historyTitle)
    assertEquals("Fun Fact", english.factsTitle)
    assertEquals("44 BCE", english.formatBceYear(44))

    val blank =
        speechLabelsForLanguage(
            context,
            sampleTtsGuide(language = "", facts = listOf("Fact one", "-  ", "- Fact two")),
            "",
        )
    assertEquals("History", blank.historyTitle)
    assertEquals("Fun Facts", blank.factsTitle)
    assertEquals("200 BCE", blank.formatBceYear(200))

    val unsupported = speechLabelsForLanguage(context, sampleTtsGuide(language = "de"), "de")
    assertNull(unsupported.historyTitle)
    assertNull(unsupported.factsTitle)
    assertNull(unsupported.cultureTitle)
    assertNull(unsupported.timelineTitle)
    assertEquals("44", unsupported.formatBceYear(44))
  }

  @Test
  fun openAndroidTtsSettingsLaunchesInstallerFallsBackAndIgnoresMissingActivities() {
    val startedActions = mutableListOf<String?>()
    val okContext = mockk<Context>()
    every { okContext.startActivity(any()) } answers { startedActions += firstArg<Intent>().action }

    openAndroidTtsSettings(okContext)
    assertEquals(listOf(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA), startedActions)

    // Fallback to com.android.settings.TTS_SETTINGS when installer is unavailable.
    startedActions.clear()
    val fallbackContext = mockk<Context>()
    every { fallbackContext.startActivity(any()) } answers
        {
          val action = firstArg<Intent>().action
          startedActions += action
          if (action == TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA) {
            throw ActivityNotFoundException("missing installer")
          }
        }

    openAndroidTtsSettings(fallbackContext)
    assertEquals(
        listOf(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA, "com.android.settings.TTS_SETTINGS"),
        startedActions,
    )

    // Silently ignores when both activities are missing.
    val missingContext = mockk<Context>()
    every { missingContext.startActivity(any()) } throws ActivityNotFoundException("none")
    openAndroidTtsSettings(missingContext)
    verify(exactly = 2) { missingContext.startActivity(any()) }
  }

  @Test
  fun previewsRenderPlayPauseAndStopInLightAndDarkThemes() {
    var darkTheme by mutableStateOf(false)
    composeTestRule.setContent {
      if (darkTheme) PreviewGuideTtsControlsDark() else PreviewGuideTtsControlsLight()
    }

    for (dark in listOf(false, true)) {
      composeTestRule.runOnIdle { darkTheme = dark }
      composeTestRule.waitForIdle()
      composeTestRule.onAllNodesWithTag(C.Tag.monument_detail_tts_play_button).assertCountEquals(2)
      composeTestRule.onAllNodesWithTag(C.Tag.monument_detail_tts_pause_button).assertCountEquals(1)
      composeTestRule.onAllNodesWithTag(C.Tag.monument_detail_tts_stop_button).assertCountEquals(2)
    }
  }
}
