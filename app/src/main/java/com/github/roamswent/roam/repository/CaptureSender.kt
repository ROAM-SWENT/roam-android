// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.repository

import android.net.Uri
import com.github.roamswent.roam.model.ai.MonumentGuide

interface CaptureSender {
  /**
   * Requests a monument guide for the photo at [uri].
   *
   * @return The generated guide or the failure that prevented discovery.
   */
  suspend fun send(uri: Uri): Result<MonumentGuide>
}
