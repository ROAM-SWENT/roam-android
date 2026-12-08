// Co-authored-by: Mistral Vibe <vibe@mistral.ai>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
package com.github.roamswent.roam.model.tts

import android.content.Context
import android.media.AudioAttributes
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.LocaleManagerCompat
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * [GuideSpeechEngine] on top of Android's [TextToSpeech].
 *
 * Chunks are queued one utterance each and tracked by `"<sessionId>_<chunkIndex>"` utterance IDs,
 * so stale callbacks from an interrupted session are ignored. The [ttsFactory] and
 * [defaultLocaleProvider] parameters exist for deterministic JVM tests; production callers use the
 * defaults. An init callback that [ttsFactory] fires synchronously is parked while the engine is
 * being created and handled once the instance is stored.
 *
 * @param context any context; only its application context is kept, so no Activity leaks.
 * @param ttsFactory creates the underlying [TextToSpeech] engine.
 * @param defaultLocaleProvider supplies the fallback locale for speech.
 * @param isOnlineProvider reports whether the device currently has internet connectivity.
 */
class AndroidTextToSpeechEngine(
    context: Context,
    private val ttsFactory: (Context, TextToSpeech.OnInitListener) -> TextToSpeech =
        { ctx, listener ->
          TextToSpeech(ctx, listener)
        },
    private val defaultLocaleProvider: () -> Locale = {
      runCatching { LocaleManagerCompat.getSystemLocales(context.applicationContext ?: context)[0] }
          .getOrNull() ?: Locale.getDefault()
    },
    private val isOnlineProvider: () -> Boolean = {
      isDeviceOnline(context.applicationContext ?: context)
    },
) : GuideSpeechEngine {

  private val appContext: Context = context.applicationContext ?: context
  private val lock = Any()
  private val mutableState = MutableStateFlow(TtsEngineState())

  override val state: StateFlow<TtsEngineState> = mutableState.asStateFlow()

  private var tts: TextToSpeech? = null
  private var isInitialized = false
  private var isCreatingTts = false
  private var pendingSyncInitStatus: Int? = null
  private var engineGeneration = 0
  private var sessionId = 0
  private var chunks: List<String> = emptyList()
  private var currentChunkIndex = 0
  private var pendingLanguageTag: String? = null

  private val utteranceListener =
      object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) =
            synchronized(lock) { onUtteranceStart(utteranceId) }

        override fun onDone(utteranceId: String?) =
            synchronized(lock) { onUtteranceDone(utteranceId) }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) =
            synchronized(lock) { onUtteranceError(utteranceId) }

        override fun onError(utteranceId: String?, errorCode: Int) =
            synchronized(lock) { onUtteranceError(utteranceId, errorCode) }
      }

  override fun play(chunks: List<String>, languageTag: String?) {
    val speechChunks = chunks.map { chunk -> chunk.trim() }.filter { chunk -> chunk.isNotEmpty() }
    synchronized(lock) {
      if (speechChunks.isEmpty()) return
      this.chunks = speechChunks
      currentChunkIndex = 0
      pendingLanguageTag = languageTag
      sessionId++
      mutableState.value = TtsEngineState(TtsPlaybackState.LOADING)
      val engine = tts
      if (engine == null) {
        createEngine()
      } else if (isInitialized) {
        enqueueFrom(engine, 0)
      }
      // An engine that exists but is not initialized yet is still loading: keep the pending
      // chunks and language for its init callback.
    }
  }

  /**
   * Creates the underlying engine, handling an init callback that fires synchronously inside
   * [ttsFactory]: it is parked until the created instance is stored in [tts], because [onInit] must
   * never observe a null engine.
   */
  private fun createEngine() {
    isCreatingTts = true
    pendingSyncInitStatus = null
    val generation = ++engineGeneration
    val created =
        ttsFactory(appContext, TextToSpeech.OnInitListener { status -> onInit(generation, status) })
    tts = created
    isCreatingTts = false
    val syncStatus = pendingSyncInitStatus
    pendingSyncInitStatus = null
    if (syncStatus != null) {
      handleInit(syncStatus, created)
    }
  }

  /**
   * Routes the engine's init result: callbacks from a superseded [generation] are ignored, a result
   * arriving while [createEngine] still runs is parked for it to handle, and anything else goes to
   * [handleInit], unless the engine was released since the callback was queued.
   */
  private fun onInit(generation: Int, status: Int) {
    synchronized(lock) {
      if (generation != engineGeneration) return
      if (isCreatingTts) {
        pendingSyncInitStatus = status
        return
      }
      val engine = tts ?: return
      handleInit(status, engine)
    }
  }

  /**
   * Applies an init result to [engine]: a failure shuts the engine down and reports
   * [TtsError.INIT_FAILED] when playback is still [TtsPlaybackState.LOADING], while a success
   * configures it and starts the pending session, if any.
   */
  private fun handleInit(status: Int, engine: TextToSpeech) {
    if (status != TextToSpeech.SUCCESS) {
      engine.shutdown()
      tts = null
      isInitialized = false
      chunks = emptyList()
      currentChunkIndex = 0
      if (mutableState.value.playbackState == TtsPlaybackState.LOADING) {
        transitionTo(TtsPlaybackState.IDLE, TtsError.INIT_FAILED)
      }
      return
    }
    engine.setAudioAttributes(
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    )
    engine.setOnUtteranceProgressListener(utteranceListener)
    isInitialized = true
    if (mutableState.value.playbackState == TtsPlaybackState.LOADING) {
      enqueueFrom(engine, currentChunkIndex)
    }
  }

  override fun pause() {
    synchronized(lock) {
      val engine = tts ?: return
      if (mutableState.value.playbackState != TtsPlaybackState.PLAYING) return
      sessionId++
      engine.stop()
      transitionTo(TtsPlaybackState.PAUSED)
    }
  }

  override fun resume() {
    synchronized(lock) {
      val engine = tts ?: return
      if (mutableState.value.playbackState != TtsPlaybackState.PAUSED) return
      sessionId++
      enqueueFrom(engine, currentChunkIndex)
    }
  }

  override fun stop() {
    synchronized(lock) {
      val engine = tts ?: return
      if (mutableState.value.playbackState == TtsPlaybackState.IDLE) return
      sessionId++
      engine.stop()
      chunks = emptyList()
      currentChunkIndex = 0
      transitionTo(TtsPlaybackState.IDLE)
    }
  }

  override fun clearError() {
    synchronized(lock) { mutableState.update { current -> current.copy(error = null) } }
  }

  override fun release() {
    synchronized(lock) {
      engineGeneration++
      sessionId++
      tts?.stop()
      tts?.shutdown()
      tts = null
      isInitialized = false
      chunks = emptyList()
      currentChunkIndex = 0
      transitionTo(TtsPlaybackState.IDLE)
    }
  }

  private data class LanguageSelection(val canSpeak: Boolean, val error: TtsError?)

  private fun isLanguageAvailable(result: Int): Boolean =
      result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED

  /**
   * Queues [engine]'s session chunks from [startIndex], applying the session language first and
   * transitioning to [TtsPlaybackState.PLAYING], or to idle with an error when no usable voice is
   * available or the engine rejects a chunk.
   */
  private fun enqueueFrom(engine: TextToSpeech, startIndex: Int) {
    val selection = applyLanguage(engine, pendingLanguageTag)
    if (!selection.canSpeak) {
      sessionId++
      chunks = emptyList()
      currentChunkIndex = 0
      transitionTo(TtsPlaybackState.IDLE, selection.error)
      return
    }
    val activeSession = sessionId
    for (index in startIndex..chunks.lastIndex) {
      val queueMode = if (index == startIndex) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
      val result = engine.speak(chunks[index], queueMode, null, "${activeSession}_$index")
      if (result == TextToSpeech.ERROR) {
        sessionId++
        engine.stop()
        chunks = emptyList()
        currentChunkIndex = 0
        transitionTo(TtsPlaybackState.IDLE, TtsError.SYNTHESIS_ERROR)
        return
      }
    }
    currentChunkIndex = startIndex
    transitionTo(TtsPlaybackState.PLAYING, selection.error)
  }

  /**
   * Sets [engine]'s speech locale for [languageTag], falling back to the system locale and then the
   * engine's default voice when the requested language is unavailable.
   */
  private fun applyLanguage(engine: TextToSpeech, languageTag: String?): LanguageSelection {
    val systemLocale = defaultLocaleProvider()
    val target =
        if (languageTag.isNullOrBlank()) systemLocale else Locale.forLanguageTag(languageTag.trim())
    if (isLanguageAvailable(engine.setLanguage(target))) {
      return LanguageSelection(canSpeak = true, error = null)
    }
    if (target != systemLocale && isLanguageAvailable(engine.setLanguage(systemLocale))) {
      return LanguageSelection(canSpeak = true, error = TtsError.LANGUAGE_UNSUPPORTED)
    }
    val defaultVoice = engine.defaultVoice
    if (defaultVoice != null && engine.setVoice(defaultVoice) == TextToSpeech.SUCCESS) {
      return LanguageSelection(canSpeak = true, error = TtsError.LANGUAGE_UNSUPPORTED)
    }
    return LanguageSelection(canSpeak = false, error = TtsError.LANGUAGE_UNSUPPORTED)
  }

  private fun onUtteranceStart(utteranceId: String?) {
    val (session, chunkIndex) = parseUtteranceId(utteranceId) ?: return
    if (session != sessionId) return
    currentChunkIndex = chunkIndex
  }

  private fun onUtteranceDone(utteranceId: String?) {
    val (session, chunkIndex) = parseUtteranceId(utteranceId) ?: return
    if (session != sessionId) return
    if (chunkIndex >= chunks.lastIndex) {
      currentChunkIndex = 0
      transitionTo(TtsPlaybackState.IDLE)
    } else {
      currentChunkIndex = maxOf(currentChunkIndex, chunkIndex + 1)
    }
  }

  private fun onUtteranceError(utteranceId: String?, errorCode: Int = TextToSpeech.ERROR) {
    val (session, _) = parseUtteranceId(utteranceId) ?: return
    if (session != sessionId) return
    val isMissingOfflineVoice =
        errorCode == TextToSpeech.ERROR_NOT_INSTALLED_YET ||
            ((errorCode == TextToSpeech.ERROR_NETWORK ||
                errorCode == TextToSpeech.ERROR_NETWORK_TIMEOUT) &&
                tts?.voice?.isNetworkConnectionRequired == true &&
                !isOnlineProvider())
    val error =
        if (isMissingOfflineVoice) TtsError.LANGUAGE_UNSUPPORTED else TtsError.SYNTHESIS_ERROR
    sessionId++
    tts?.stop()
    chunks = emptyList()
    currentChunkIndex = 0
    transitionTo(TtsPlaybackState.IDLE, error)
  }

  /** Parses the `"<sessionId>_<chunkIndex>"` utterance ID, or null when malformed. */
  private fun parseUtteranceId(utteranceId: String?): Pair<Int, Int>? {
    val parts = utteranceId?.split("_") ?: return null
    if (parts.size != 2) return null
    val session = parts[0].toIntOrNull() ?: return null
    val chunkIndex = parts[1].toIntOrNull() ?: return null
    return session to chunkIndex
  }

  /**
   * Moves to [playbackState], reporting [error] when given and otherwise keeping the reported
   * error.
   */
  private fun transitionTo(playbackState: TtsPlaybackState, error: TtsError? = null) {
    mutableState.update { current -> TtsEngineState(playbackState, error ?: current.error) }
  }
}

private fun isDeviceOnline(context: Context): Boolean = runCatching {
  val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
  if (manager == null) {
    true
  } else {
    manager
        .getNetworkCapabilities(manager.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
  }
}
    .getOrDefault(true)
