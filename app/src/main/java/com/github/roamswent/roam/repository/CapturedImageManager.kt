// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.repository

import android.net.Uri

interface CapturedImageManager {
  /** Allocates a writable URI for the next camera capture before any image data is written. */
  suspend fun newCaptureUri(): Uri

  /**
   * Attempts to delete the image at [uri], which must belong to the capture manager.
   *
   * @return Whether the image was deleted.
   */
  suspend fun deleteCapture(uri: Uri): Boolean
}
