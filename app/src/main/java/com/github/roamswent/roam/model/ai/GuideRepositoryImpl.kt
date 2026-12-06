// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
package com.github.roamswent.roam.model.ai

import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Runs the whole discovery pipeline: prepare the photo, pre-screen it, request the guide, and parse
 * the reply. Every failure is thrown as a [DiscoveryException].
 *
 * Transient errors are retried with a growing pause, up to [MAX_TRANSIENT_ATTEMPTS] attempts.
 * Malformed replies are retried once. Blocked, network, and configuration errors are not retried.
 *
 * The request location is used when set. When it is null, [LocationProvider] is asked, and the
 * location is omitted from the prompt if it is still unavailable. A request that disables
 * [DiscoveryRequest.useDeviceLocation], such as a gallery photo, never asks [LocationProvider]: its
 * location is the one it carries, or none.
 *
 * A QID from the AI is kept only when [wikidataIdVerifier] confirms it against the observed
 * location. The AI's own monument position is never used for this, since a wrong QID could come
 * with matching wrong coordinates. Without an observed location, or when the check fails or is
 * inconclusive, the guide is returned without a QID; this check never fails the guide. The default
 * verifier confirms nothing.
 */
class GuideRepositoryImpl(
    private val imagePreparer: ImagePreparer,
    private val imageScreen: ImageScreen,
    private val geminiClient: GeminiClient,
    private val locationProvider: LocationProvider,
    private val wikidataIdVerifier: WikidataIdVerifier = WikidataIdVerifier { _, _ -> null },
    private val pause: suspend (Long) -> Unit = { delay(it) },
) : MonumentGuideRepository {

  companion object {
    const val MAX_TRANSIENT_ATTEMPTS = 3
    const val MAX_PARSE_ATTEMPTS = 2
    const val BACKOFF_MS = 500L
  }

  override suspend fun guideFor(request: DiscoveryRequest): MonumentGuide {
    // Decoding and scaling are CPU-bound, so they run off the caller's dispatcher.
    val photo =
        withContext(Dispatchers.Default) {
          imagePreparer.prepare(request.image.bytes, request.image.mimeType)
        }

    val verdict = withRetries { imageScreen.screen(photo) }
    if (verdict.injectionSuspected) {
      throw RejectedImageException(RejectionReason.InjectionSuspected)
    }
    if (!verdict.isMonument) throw MonumentNotIdentifiedException()

    val location =
        request.location
            ?: if (request.useDeviceLocation) locationProvider.currentCoordinates() else null
    val prompt = PromptBuilder.guidePrompt(request.preferences, location)
    val interests = PromptBuilder.sanitizeInterests(request.preferences.interests)
    val requestedLanguage = PromptBuilder.sanitizeLanguage(request.preferences.language)
    val guide = withRetries {
      ResponseParser.parseGuide(
          geminiClient.generate(prompt, photo),
          interests,
          fallbackLanguage = requestedLanguage,
      )
    }
    // Reuse the position and photo prepared here so callers can store them without redoing it.
    return guide.copy(
        interestCount = interests.size,
        location = location,
        photo = photo,
        // Only the observed location is independent of the AI, so it is the only one checked.
        wikidataId = guide.wikidataId?.let { verifiedWikidataId(it, location) },
    )
  }

  /**
   * Returns [wikidataId] when [wikidataIdVerifier] confirms it near [position], or null. Only
   * cancellation is thrown, so a failed check never fails the guide.
   */
  private suspend fun verifiedWikidataId(wikidataId: String, position: Coordinates?): String? {
    if (position == null) return null
    return try {
      wikidataIdVerifier.verify(wikidataId, position)?.takeIf { it == wikidataId }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      null
    }
  }

  /**
   * Runs [block], retrying transient failures and malformed replies. Attempts are counted across
   * both kinds of failure.
   */
  private suspend fun <T> withRetries(block: suspend () -> T): T {
    var attempt = 1
    while (true) {
      try {
        return block()
      } catch (e: TransientException) {
        if (attempt >= MAX_TRANSIENT_ATTEMPTS) throw e
      } catch (e: ParseException) {
        if (attempt >= MAX_PARSE_ATTEMPTS) throw e
      }
      pause(BACKOFF_MS * attempt)
      attempt++
    }
  }
}
