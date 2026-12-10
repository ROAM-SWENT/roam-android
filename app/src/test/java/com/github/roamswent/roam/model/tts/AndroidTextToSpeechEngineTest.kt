// Co-authored-by: Mistral Vibe <vibe@mistral.ai>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.tts

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Deterministic JVM tests for [AndroidTextToSpeechEngine].
 *
 * The underlying [TextToSpeech] is a relaxed mockk mock, injected through the engine's
 * [AndroidTextToSpeechEngine] `ttsFactory`, so the captured init and utterance-progress listeners
 * can be fired by hand and every state transition is observed synchronously.
 */
@RunWith(RobolectricTestRunner::class)
class AndroidTextToSpeechEngineTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val defaultLocale = Locale.US
  private val tts = mockk<TextToSpeech>(relaxed = true)
  private val initListener = slot<TextToSpeech.OnInitListener>()
  private val utteranceListener = slot<UtteranceProgressListener>()

  private var factoryCalls = 0

  init {
    every { tts.setOnUtteranceProgressListener(capture(utteranceListener)) } returns
        TextToSpeech.SUCCESS
  }

  /** A fresh engine wired to the mocked [TextToSpeech] and [defaultLocale]. */
  private fun newEngine(isOnlineProvider: () -> Boolean = { true }): AndroidTextToSpeechEngine =
      AndroidTextToSpeechEngine(
          context = context,
          ttsFactory = { _, listener ->
            factoryCalls++
            initListener.captured = listener
            tts
          },
          defaultLocaleProvider = { defaultLocale },
          isOnlineProvider = isOnlineProvider,
      )

  /** Fires the captured init callback, as Android would once the engine is ready. */
  private fun fireOnInit(status: Int = TextToSpeech.SUCCESS) {
    initListener.captured.onInit(status)
  }

  /** The progress listener the engine registered on the mocked engine. */
  private fun utterance(): UtteranceProgressListener = utteranceListener.captured

  private fun stateOf(engine: AndroidTextToSpeechEngine) = engine.state.value

  @Test
  fun coldPlayLoadsThenSpeaksEveryChunkAndReturnsToIdleWhenTheLastOneFinishes() {
    val engine = newEngine()

    engine.play(listOf(" First chunk. ", "Second chunk."), "fr")

    assertEquals(TtsPlaybackState.LOADING, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)
    assertEquals(1, factoryCalls)

    fireOnInit()

    verifyOrder {
      tts.setAudioAttributes(any())
      tts.setLanguage(Locale.forLanguageTag("fr"))
      tts.speak("First chunk.", TextToSpeech.QUEUE_FLUSH, null, "1_0")
      tts.speak("Second chunk.", TextToSpeech.QUEUE_ADD, null, "1_1")
    }
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)

    utterance().onStart("1_0")
    utterance().onDone("1_0")
    // The last chunk has not finished yet, so playback continues.
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)

    utterance().onStart("1_1")
    utterance().onDone("1_1")
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
  }

  @Test
  fun warmPlaySkipsInitializationAndSpeaksImmediately() {
    val engine = newEngine()
    engine.play(listOf("First."), "en")
    fireOnInit()

    engine.play(listOf("Second."), "en")

    assertEquals(1, factoryCalls)
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    verify { tts.speak("Second.", TextToSpeech.QUEUE_FLUSH, null, "2_0") }
  }

  @Test
  fun synchronousOnInitCallbackTransitionsCleanlyToPlaying() {
    val engine =
        AndroidTextToSpeechEngine(
            context = context,
            ttsFactory = { _, listener ->
              factoryCalls++
              listener.onInit(TextToSpeech.SUCCESS)
              tts
            },
            defaultLocaleProvider = { defaultLocale },
        )

    engine.play(listOf("Hello."), "en")

    // The parked synchronous init is handled once the created engine is stored, so playback
    // starts immediately instead of ending in IDLE with an INIT_FAILED error.
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)
    verify { tts.speak("Hello.", TextToSpeech.QUEUE_FLUSH, null, "1_0") }
  }

  @Test
  fun synchronousOnInitFailureShutsDownTheCreatedEngineAndRetriesOnTheNextPlay() {
    var attempt = 0
    val engine =
        AndroidTextToSpeechEngine(
            context = context,
            ttsFactory = { _, listener ->
              factoryCalls++
              initListener.captured = listener
              // The first creation fails synchronously, the retry succeeds.
              listener.onInit(if (attempt++ == 0) TextToSpeech.ERROR else TextToSpeech.SUCCESS)
              tts
            },
            defaultLocaleProvider = { defaultLocale },
        )

    engine.play(listOf("Hello."), "en")

    // The parked synchronous failure is applied to the created instance once it is stored.
    verify { tts.shutdown() }
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.INIT_FAILED, stateOf(engine).error)

    engine.play(listOf("Hello."), "en")
    assertEquals(2, factoryCalls)
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)
    verify { tts.speak("Hello.", TextToSpeech.QUEUE_FLUSH, null, "2_0") }
  }

  @Test
  fun asyncOnInitAfterReleaseIsIgnored() {
    val engine = newEngine()
    engine.play(listOf("Hello."), "en")
    assertEquals(TtsPlaybackState.LOADING, stateOf(engine).playbackState)

    // The session is released before the captured init callback ever fires.
    engine.release()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)

    fireOnInit()

    // The late init result for the released engine is ignored: nothing is spoken.
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)
    verify(exactly = 0) { tts.speak(any(), any(), any(), any()) }
  }

  @Test
  fun stopWhileIdleOnAnInitializedEngineIsASafeNoOp() {
    val engine = newEngine()
    engine.play(listOf("Hello."), "en")
    fireOnInit()
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)

    // Natural completion returns the engine to idle, initialized and ready for a next play.
    utterance().onDone("1_0")
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)

    engine.stop()

    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    verify(exactly = 0) { tts.stop() }
  }

  @Test
  fun playWhileLoadingReplacesThePendingChunksWithoutCreatingASecondEngine() {
    val engine = newEngine()
    engine.play(listOf("Stale chunk."), "en")

    engine.play(listOf("Fresh chunk.", "Also fresh."), "en")

    assertEquals(1, factoryCalls)
    assertEquals(TtsPlaybackState.LOADING, stateOf(engine).playbackState)

    fireOnInit()

    verify(exactly = 0) { tts.speak("Stale chunk.", any(), any(), any()) }
    verifyOrder {
      tts.speak("Fresh chunk.", TextToSpeech.QUEUE_FLUSH, null, "2_0")
      tts.speak("Also fresh.", TextToSpeech.QUEUE_ADD, null, "2_1")
    }
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
  }

  @Test
  fun blankOrEmptyChunksLeaveTheEngineIdleWithoutCreatingIt() {
    val engine = newEngine()

    engine.play(emptyList(), "en")
    engine.play(listOf(" ", "\n", "\t"), "en")

    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)
    assertEquals(0, factoryCalls)
    verify(exactly = 0) { tts.speak(any(), any(), any(), any()) }
  }

  @Test
  fun pauseStopsSpeechAndResumeContinuesFromTheChunkThatStarted() {
    val engine = newEngine()
    engine.play(listOf("One", "Two", "Three"), "en")
    fireOnInit()

    utterance().onStart("1_1")
    engine.pause()

    assertEquals(TtsPlaybackState.PAUSED, stateOf(engine).playbackState)
    verify { tts.stop() }

    engine.resume()

    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    verifyOrder {
      tts.speak("Two", TextToSpeech.QUEUE_FLUSH, null, "3_1")
      tts.speak("Three", TextToSpeech.QUEUE_ADD, null, "3_2")
    }
    // Chunk zero was spoken only by the initial enqueue, never again on resume.
    verify(exactly = 1) { tts.speak("One", any(), any(), any()) }
  }

  @Test
  fun pauseBeforeTheFirstChunkStartsResumesFromTheBeginning() {
    val engine = newEngine()
    engine.play(listOf("One", "Two"), "en")
    fireOnInit()

    engine.pause()
    assertEquals(TtsPlaybackState.PAUSED, stateOf(engine).playbackState)

    engine.resume()

    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    verifyOrder {
      tts.speak("One", TextToSpeech.QUEUE_FLUSH, null, "3_0")
      tts.speak("Two", TextToSpeech.QUEUE_ADD, null, "3_1")
    }
  }

  @Test
  fun pauseAfterNonFinalChunkDoneResumesFromNextChunk() {
    val engine = newEngine()
    engine.play(listOf("One", "Two"), "en")
    fireOnInit()

    utterance().onStart("1_0")
    utterance().onDone("1_0")
    engine.pause()
    engine.resume()

    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    verify { tts.speak("Two", TextToSpeech.QUEUE_FLUSH, null, "3_1") }
    verify(exactly = 1) { tts.speak("One", any(), any(), any()) }
  }

  @Test
  fun lateNonFinalOnDoneNeverMovesResumePositionBackward() {
    val engine = newEngine()
    engine.play(listOf("One", "Two", "Three"), "en")
    fireOnInit()

    utterance().onStart("1_2")
    utterance().onDone("1_0")
    engine.pause()
    engine.resume()

    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    verify { tts.speak("Three", TextToSpeech.QUEUE_FLUSH, null, "3_2") }
    verify(exactly = 1) { tts.speak("Two", any(), any(), any()) }
  }

  @Test
  fun pauseAndResumeOutsideTheirStatesAreSafeNoOps() {
    val engine = newEngine()

    engine.pause()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    engine.resume()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(0, factoryCalls)
    verify(exactly = 0) { tts.stop() }

    engine.play(listOf("One"), "en")
    engine.pause() // still LOADING, not PLAYING
    assertEquals(TtsPlaybackState.LOADING, stateOf(engine).playbackState)
    engine.resume() // still LOADING, not PAUSED
    assertEquals(TtsPlaybackState.LOADING, stateOf(engine).playbackState)
    verify(exactly = 0) { tts.stop() }

    fireOnInit()
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    engine.resume() // PLAYING, not PAUSED
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    // Only the single enqueue of the cold play ever spoke.
    verify(exactly = 1) { tts.speak(any(), any(), any(), any()) }
  }

  @Test
  fun staleOrMalformedCallbacksNeverCorruptTheCurrentState() {
    val engine = newEngine()
    engine.play(listOf("One", "Two"), "en")
    fireOnInit()
    engine.pause() // bumps the session, so session 1 callbacks are stale

    utterance().onStart("1_1")
    utterance().onDone("1_1") // would finish the session
    utterance().onError("1_0") // would report a synthesis error
    assertEquals(TtsPlaybackState.PAUSED, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)

    // Malformed utterance IDs are ignored as well.
    utterance().onStart("garbage")
    utterance().onStart("1_x")
    utterance().onStart(null)
    utterance().onDone("1_2_3")
    utterance().onDone(null)
    utterance().onError("x_1", TextToSpeech.ERROR)
    assertEquals(TtsPlaybackState.PAUSED, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)
  }

  @Test
  fun staleCallbacksAfterStopOrANewPlayAreIgnored() {
    val engine = newEngine()
    engine.play(listOf("One"), "en")
    fireOnInit()

    engine.stop()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    utterance().onStart("1_0")
    utterance().onDone("1_0")
    utterance().onError("1_0")
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)

    engine.play(listOf("Two"), "en") // session 3
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)

    utterance().onDone("1_0") // stale session
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    utterance().onDone("2_0") // stale stop-session
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    utterance().onDone("3_0") // current session: playback finishes
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
  }

  @Test
  fun stopWhileLoadingPreventsThePendingSpeechFromStarting() {
    val engine = newEngine()
    engine.play(listOf("One"), "en")
    assertEquals(TtsPlaybackState.LOADING, stateOf(engine).playbackState)

    engine.stop()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)

    // The engine initializes afterwards, but the stopped session must not start speaking.
    fireOnInit()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    verify(exactly = 0) { tts.speak(any(), any(), any(), any()) }
  }

  @Test
  fun stopWhileLoadingFollowedByInitErrorShutsDownWithoutReportingError() {
    val engine = newEngine()
    engine.play(listOf("One"), "en")
    engine.stop()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)

    fireOnInit(TextToSpeech.ERROR)

    verify { tts.shutdown() }
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)
  }

  @Test
  fun lateInitErrorFromReleasedEngineDoesNotAffectReplacementEngine() {
    val ttsA = mockk<TextToSpeech>(relaxed = true)
    val ttsB = mockk<TextToSpeech>(relaxed = true)
    val engines = ArrayDeque(listOf(ttsA, ttsB))
    val listeners = mutableListOf<TextToSpeech.OnInitListener>()
    val engine =
        AndroidTextToSpeechEngine(
            context = context,
            ttsFactory = { _, listener ->
              listeners += listener
              engines.removeFirst()
            },
            defaultLocaleProvider = { defaultLocale },
        )

    engine.play(listOf("First."), "en")
    engine.release()
    engine.play(listOf("Second."), "en")
    assertEquals(TtsPlaybackState.LOADING, stateOf(engine).playbackState)

    // Stale init failure from released engine A must not touch replacement engine B.
    listeners[0].onInit(TextToSpeech.ERROR)
    verify(exactly = 0) { ttsB.shutdown() }
    assertEquals(TtsPlaybackState.LOADING, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)

    listeners[1].onInit(TextToSpeech.SUCCESS)
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)
    verify { ttsB.speak("Second.", TextToSpeech.QUEUE_FLUSH, null, "3_0") }
  }

  @Test
  fun stopWhilePlayingOrPausedResetsToIdleAndDiscardsThePosition() {
    val engine = newEngine()
    engine.play(listOf("One", "Two"), "en")
    fireOnInit()
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)

    engine.stop()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    verify { tts.stop() }

    engine.play(listOf("One", "Two"), "en") // session 3
    utterance().onStart("3_0")
    engine.pause()
    assertEquals(TtsPlaybackState.PAUSED, stateOf(engine).playbackState)

    engine.stop()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)

    // Resuming after a stop is a no-op: the position was discarded.
    engine.resume()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
  }

  @Test
  fun initFailureShutsDownReportsInitFailedAndRetriesOnTheNextPlay() {
    val engine = newEngine()
    engine.play(listOf("One"), "en")

    fireOnInit(TextToSpeech.ERROR)

    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.INIT_FAILED, stateOf(engine).error)
    verify { tts.shutdown() }

    // Releasing after the failure keeps the reported error visible.
    engine.release()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.INIT_FAILED, stateOf(engine).error)

    engine.play(listOf("One"), "en")
    assertEquals(2, factoryCalls)
    assertEquals(TtsPlaybackState.LOADING, stateOf(engine).playbackState)
    // The new play cleared the previous error.
    assertNull(stateOf(engine).error)

    fireOnInit()
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)
  }

  @Test
  fun nullOrBlankLanguageTagsSpeakWithTheDefaultLocale() {
    val engine = newEngine()

    engine.play(listOf("Hello."), null)
    fireOnInit()
    verify(exactly = 1) { tts.setLanguage(defaultLocale) }
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)

    engine.play(listOf("Hello."), "  ")
    verify(exactly = 2) { tts.setLanguage(defaultLocale) }
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)
  }

  @Test
  fun missingLanguageDataFallsBackToTheDefaultLocaleAndStillSpeaks() {
    every { tts.setLanguage(Locale.forLanguageTag("fr")) } returns TextToSpeech.LANG_MISSING_DATA
    val engine = newEngine()

    engine.play(listOf("Bonjour."), "fr")
    fireOnInit()

    verifyOrder {
      tts.setLanguage(Locale.forLanguageTag("fr"))
      tts.setLanguage(defaultLocale)
    }
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)
  }

  @Test
  fun unsupportedLanguageFallsBackToTheDefaultLocaleAndStillSpeaks() {
    every { tts.setLanguage(Locale.forLanguageTag("fr")) } returns TextToSpeech.LANG_NOT_SUPPORTED
    val engine = newEngine()

    engine.play(listOf("Bonjour."), "fr")
    fireOnInit()

    verifyOrder {
      tts.setLanguage(Locale.forLanguageTag("fr"))
      tts.setLanguage(defaultLocale)
    }
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)
  }

  @Test
  fun unsupportedSystemLocaleFallsBackToDefaultVoiceWithoutDuplicatingSetLanguage() {
    val mockVoice = mockk<Voice>()
    every { tts.setLanguage(defaultLocale) } returns TextToSpeech.LANG_NOT_SUPPORTED
    every { tts.defaultVoice } returns mockVoice
    every { tts.setVoice(mockVoice) } returns TextToSpeech.SUCCESS
    val engine = newEngine()

    engine.play(listOf("Hello."), null)
    fireOnInit()

    verify(exactly = 1) { tts.setLanguage(defaultLocale) }
    verify(exactly = 1) { tts.setVoice(mockVoice) }
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)
  }

  @Test
  fun unsupportedTargetAndSystemLocaleFallBackToDefaultVoice() {
    val mockVoice = mockk<Voice>()
    every { tts.setLanguage(Locale.forLanguageTag("fr")) } returns TextToSpeech.LANG_NOT_SUPPORTED
    every { tts.setLanguage(defaultLocale) } returns TextToSpeech.LANG_NOT_SUPPORTED
    every { tts.defaultVoice } returns mockVoice
    every { tts.setVoice(mockVoice) } returns TextToSpeech.SUCCESS
    val engine = newEngine()

    engine.play(listOf("Bonjour."), "fr")
    fireOnInit()

    verifyOrder {
      tts.setLanguage(Locale.forLanguageTag("fr"))
      tts.setLanguage(defaultLocale)
      tts.setVoice(mockVoice)
    }
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)
  }

  @Test
  fun noUsableVoiceAbortsToIdleWithLanguageUnsupportedWithoutSpeaking() {
    val mockVoice = mockk<Voice>()
    every { tts.setLanguage(any()) } returns TextToSpeech.LANG_NOT_SUPPORTED
    every { tts.defaultVoice } returns null
    val engine = newEngine()

    engine.play(listOf("Bonjour."), "fr")
    fireOnInit()

    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)

    // Also aborts when a default voice is present but setVoice rejects it.
    every { tts.defaultVoice } returns mockVoice
    every { tts.setVoice(mockVoice) } returns TextToSpeech.ERROR
    engine.play(listOf("Bonjour."), "fr")

    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)
    verify(exactly = 0) { tts.speak(any(), any(), any(), any()) }
  }

  @Test
  fun languageErrorSurvivesPauseResumeStopAndIsClearedByClearErrorOrANewPlay() {
    every { tts.setLanguage(Locale.forLanguageTag("fr")) } returns TextToSpeech.LANG_NOT_SUPPORTED
    val engine = newEngine()
    engine.play(listOf("Bonjour."), "fr")
    fireOnInit()
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)

    engine.pause()
    assertEquals(TtsPlaybackState.PAUSED, stateOf(engine).playbackState)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)

    engine.resume()
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)

    engine.stop()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)

    engine.clearError()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)

    // A new play clears the stale error even though the language is still unsupported.
    engine.play(listOf("Bonjour."), "fr")
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)

    engine.stop()
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)
    engine.play(listOf("Hello."), "en") // supported language, no stale error
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)
  }

  @Test
  fun speakRejectingAChunkStopsAndReportsASynthesisError() {
    every { tts.speak(any(), any(), any(), any()) } returns TextToSpeech.ERROR
    val engine = newEngine()

    engine.play(listOf("One", "Two"), "en")
    fireOnInit()

    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.SYNTHESIS_ERROR, stateOf(engine).error)
    verify { tts.stop() }
  }

  @Test
  fun utteranceListenerErrorsReportASynthesisError() {
    val engine = newEngine()
    engine.play(listOf("One", "Two"), "en")
    fireOnInit()
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)

    // Deprecated single-argument variant stops the queue and invalidates the failed session.
    utterance().onError("1_0")
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.SYNTHESIS_ERROR, stateOf(engine).error)
    verify(exactly = 1) { tts.stop() }

    // Subsequent callbacks from the failed session are ignored.
    utterance().onStart("1_1")
    utterance().onDone("1_1")
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.SYNTHESIS_ERROR, stateOf(engine).error)

    engine.play(listOf("One"), "en") // session 3, clears the error
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)

    // ErrorCode variant.
    utterance().onError("3_0", TextToSpeech.ERROR)
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.SYNTHESIS_ERROR, stateOf(engine).error)
    verify(exactly = 2) { tts.stop() }
  }

  @Test
  fun utteranceErrorNotInstalledYetReportsLanguageUnsupported() {
    val engine = newEngine()
    engine.play(listOf("Bonjour."), "fr")
    fireOnInit()

    utterance().onError("1_0", TextToSpeech.ERROR_NOT_INSTALLED_YET)

    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)
    verify(exactly = 1) { tts.stop() }
  }

  @Test
  fun utteranceNetworkErrorsOnNetworkVoiceOfflineReportLanguageUnsupported() {
    val networkVoice = mockk<Voice> { every { isNetworkConnectionRequired } returns true }
    every { tts.voice } returns networkVoice
    val engine = newEngine(isOnlineProvider = { false })

    engine.play(listOf("Bonjour."), "fr")
    fireOnInit()
    utterance().onError("1_0", TextToSpeech.ERROR_NETWORK)
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)

    engine.play(listOf("Bonjour."), "fr") // session 3
    utterance().onError("3_0", TextToSpeech.ERROR_NETWORK_TIMEOUT)
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)
  }

  @Test
  fun utteranceNetworkErrorsOnNetworkVoiceOnlineReportSynthesisError() {
    val networkVoice = mockk<Voice> { every { isNetworkConnectionRequired } returns true }
    every { tts.voice } returns networkVoice
    val engine = newEngine(isOnlineProvider = { true })

    engine.play(listOf("Bonjour."), "fr")
    fireOnInit()
    utterance().onError("1_0", TextToSpeech.ERROR_NETWORK)
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.SYNTHESIS_ERROR, stateOf(engine).error)

    engine.play(listOf("Bonjour."), "fr") // session 3
    utterance().onError("3_0", TextToSpeech.ERROR_NETWORK_TIMEOUT)
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.SYNTHESIS_ERROR, stateOf(engine).error)
  }

  @Test
  fun defaultOnlineProviderUsesConnectivityCapabilitiesAndDefaultsToOnline() {
    val networkVoice = mockk<Voice> { every { isNetworkConnectionRequired } returns true }
    every { tts.voice } returns networkVoice
    val manager = mockk<ConnectivityManager>()
    val network = mockk<Network>()
    val onlineCaps =
        mockk<NetworkCapabilities> {
          every { hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } returns true
          every { hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) } returns true
        }
    val rawContext = mockk<Context>()
    every { rawContext.applicationContext } returns null
    every { rawContext.getSystemService(Context.CONNECTIVITY_SERVICE) } returns manager
    every { manager.activeNetwork } returns network
    every { manager.getNetworkCapabilities(network) } returns onlineCaps

    val engine =
        AndroidTextToSpeechEngine(
            context = rawContext,
            ttsFactory = { _, listener ->
              initListener.captured = listener
              tts
            },
            defaultLocaleProvider = { defaultLocale },
        )
    engine.play(listOf("Bonjour."), "fr")
    fireOnInit()
    utterance().onError("1_0", TextToSpeech.ERROR_NETWORK_TIMEOUT)
    assertEquals(TtsError.SYNTHESIS_ERROR, stateOf(engine).error)

    every { manager.getNetworkCapabilities(network) } returns null
    engine.play(listOf("Bonjour."), "fr") // session 3
    utterance().onError("3_0", TextToSpeech.ERROR_NETWORK)
    assertEquals(TtsError.LANGUAGE_UNSUPPORTED, stateOf(engine).error)

    every { rawContext.getSystemService(Context.CONNECTIVITY_SERVICE) } returns null
    engine.play(listOf("Bonjour."), "fr") // session 5
    utterance().onError("5_0", TextToSpeech.ERROR_NETWORK)
    assertEquals(TtsError.SYNTHESIS_ERROR, stateOf(engine).error)
  }

  @Test
  fun utteranceNetworkErrorOnOfflineOrNullVoiceReportsSynthesisError() {
    val offlineVoice = mockk<Voice> { every { isNetworkConnectionRequired } returns false }
    every { tts.voice } returns offlineVoice
    val engine = newEngine()

    engine.play(listOf("Hello."), "en")
    fireOnInit()
    utterance().onError("1_0", TextToSpeech.ERROR_NETWORK)
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.SYNTHESIS_ERROR, stateOf(engine).error)

    every { tts.voice } returns null
    engine.play(listOf("Hello."), "en") // session 3
    utterance().onError("3_0", TextToSpeech.ERROR_NETWORK)
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(TtsError.SYNTHESIS_ERROR, stateOf(engine).error)
  }

  @Test
  fun releaseStopsAndShutsDownAndALaterPlayReinitializes() {
    val engine = newEngine()
    engine.play(listOf("One"), "en")
    fireOnInit()
    utterance().onStart("1_0")

    engine.release()

    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)
    verify(exactly = 1) { tts.stop() }
    verify(exactly = 1) { tts.shutdown() }

    // Idempotent: a second release does not shut the engine down twice.
    engine.release()
    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    verify(exactly = 1) { tts.shutdown() }

    engine.play(listOf("Hello."), "en")
    assertEquals(2, factoryCalls)
    assertEquals(TtsPlaybackState.LOADING, stateOf(engine).playbackState)

    fireOnInit()

    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
    verify { tts.speak("Hello.", TextToSpeech.QUEUE_FLUSH, null, "4_0") }
  }

  @Test
  fun stopWhileIdleIsASafeNoOp() {
    val engine = newEngine()

    engine.stop()

    assertEquals(TtsPlaybackState.IDLE, stateOf(engine).playbackState)
    assertEquals(0, factoryCalls)
    verify(exactly = 0) { tts.stop() }

    // A later play still initializes normally.
    engine.play(listOf("Hello."), "en")
    fireOnInit()
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
  }

  @Test
  fun keepsTheContextItselfWhenThereIsNoApplicationContext() {
    val rawContext = mockk<Context>()
    every { rawContext.applicationContext } returns null
    val factoryContexts = mutableListOf<Context>()

    val engine =
        AndroidTextToSpeechEngine(
            context = rawContext,
            ttsFactory = { ctx, listener ->
              factoryContexts += ctx
              initListener.captured = listener
              tts
            },
            defaultLocaleProvider = { defaultLocale },
        )

    engine.play(listOf("Hello."), "en")

    assertEquals(listOf<Context>(rawContext), factoryContexts)
  }

  @Test
  fun defaultLocaleProviderSpeaksWithTheDeviceDefaultLocale() {
    val engine =
        AndroidTextToSpeechEngine(
            context = context,
            ttsFactory = { _, listener ->
              initListener.captured = listener
              tts
            },
        )

    engine.play(listOf("Hello."), null)
    fireOnInit()

    verify { tts.setLanguage(Locale.getDefault()) }
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
  }

  @Test
  fun defaultLocaleProviderFallsBackToLocaleDefaultWhenSystemLocalesFail() {
    val rawContext = mockk<Context>()
    every { rawContext.applicationContext } returns null
    val engine =
        AndroidTextToSpeechEngine(
            context = rawContext,
            ttsFactory = { _, listener ->
              initListener.captured = listener
              tts
            },
        )

    engine.play(listOf("Hello."), null)
    fireOnInit()

    verify { tts.setLanguage(Locale.getDefault()) }
    assertEquals(TtsPlaybackState.PLAYING, stateOf(engine).playbackState)
  }

  @Test
  fun defaultFactoryCreatesTheUnderlyingEngine() {
    val engine = AndroidTextToSpeechEngine(context)

    engine.play(listOf("Hello."), "en")

    // The default factory built a real engine and playback is pending its initialization.
    assertEquals(TtsPlaybackState.LOADING, stateOf(engine).playbackState)
    assertNull(stateOf(engine).error)
  }
}
