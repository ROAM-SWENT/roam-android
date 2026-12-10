// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.ui.loading

import android.content.ContentResolver
import android.net.Uri
import com.github.roamswent.roam.model.ai.ImagePayload
import com.github.roamswent.roam.model.ai.ImageValidator
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class ContentResolverImageReader(
    private val contentResolver: ContentResolver,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  /**
   * Reads the entire image at [uri] on the injected dispatcher and closes its stream. Uses the
   * provider MIME type when present and falls back to detecting the format from the bytes.
   *
   * @throws IOException If no stream or format is available, or the stream cannot be read.
   * @throws SecurityException If the provider denies access to the URI.
   */
  suspend fun read(uri: Uri): ImagePayload =
      withContext(dispatcher) {
        val stream =
            contentResolver.openInputStream(uri)
                ?: throw IOException("Could not load the photo. Please try again.")
        val bytes = stream.use { it.readBytes() }
        val mimeType =
            contentResolver.getType(uri)
                ?: ImageValidator.detectFormat(bytes)?.mimeType
                ?: throw IOException("Unsupported image format")
        ImagePayload(bytes, mimeType)
      }
}
