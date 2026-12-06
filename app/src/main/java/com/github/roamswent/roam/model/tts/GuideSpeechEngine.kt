// Co-authored-by: Mistral Vibe <vibe@mistral.ai>
package com.github.roamswent.roam.model.tts

import kotlinx.coroutines.flow.StateFlow

/** Lifecycle of a guide speech session. */
enum class TtsPlaybackState {
  /** No session: nothing is loading, playing or paused. */
  IDLE,

  /** The engine is initializing and playback starts as soon as it is ready. */
  LOADING,

  /** Chunks are queued on the engine and speech is in progress. */
  PLAYING,

  /** Playback was interrupted and can be continued from where it paused. */
  PAUSED,
}

/** Non-fatal and fatal problems a speech session can report through [TtsEngineState.error]. */
enum class TtsError {
  /** The text-to-speech engine failed to initialize. */
  INIT_FAILED,

  /** The requested guide language is unavailable, so the device default is spoken instead. */
  LANGUAGE_UNSUPPORTED,

  /** The engine rejected or failed a speech request. */
  SYNTHESIS_ERROR,
}

/**
 * Snapshot of a speech engine: the current [TtsPlaybackState] and the latest [TtsError], if any.
 */
data class TtsEngineState(
    /** What the engine is currently doing. */
    val playbackState: TtsPlaybackState = TtsPlaybackState.IDLE,
    /** The latest error, null while everything is fine. */
    val error: TtsError? = null,
)

/**
 * Domain contract for speaking a guide in chunks. Implementations queue the chunks, expose their
 * progress through [state] and must be safe to call from the main thread.
 */
interface GuideSpeechEngine {
  /** The engine's playback state and latest error, updated as playback progresses. */
  val state: StateFlow<TtsEngineState>

  /**
   * Starts speaking [chunks] in [languageTag] (a BCP-47 tag, null for the device default),
   * replacing any session in progress. Does nothing when [chunks] holds no non-blank text.
   */
  fun play(chunks: List<String>, languageTag: String?)

  /** Pauses the running session, keeping the position [resume] continues from. */
  fun pause()

  /** Continues a paused session from where it stopped. */
  fun resume()

  /** Stops the session and discards its position; does nothing when already idle. */
  fun stop()

  /** Clears the reported error without changing playback. */
  fun clearError()

  /** Releases the engine's resources; safe to call repeatedly. */
  fun release()
}
