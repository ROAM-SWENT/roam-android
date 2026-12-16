// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.repository

import android.net.Uri
import com.github.roamswent.roam.model.ai.MonumentGuide

interface CaptureSender {
  /**
   * Gets the photo at [uri] ready ahead of [send], to shorten it. Optional: a failure is not
   * reported here, [send] meets it again and reports it. Does nothing by default.
   */
  suspend fun prepare(uri: Uri) = Unit

  /**
   * Requests a monument guide for the photo at [uri].
   *
   * @return The generated guide or the failure that prevented discovery.
   */
  suspend fun send(uri: Uri): Result<MonumentGuide>
}
