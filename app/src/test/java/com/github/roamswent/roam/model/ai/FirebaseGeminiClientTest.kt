// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.ai

import android.content.Context
import com.github.roamswent.roam.model.network.NetworkStatus
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseGeminiClientTest {

  @Test
  fun mapsNetworkFailuresToTransient() {
    val mapped = discoveryErrorFor(IOException("unexpected end of stream"))
    assertTrue(mapped is TransientException)
  }

  @Test
  fun rethrowsUnknownErrorsSoBugsStayVisible() {
    val bug = IllegalStateException("bug in our code")
    val thrown = assertThrows(IllegalStateException::class.java) { throw discoveryErrorFor(bug) }
    assertEquals(bug, thrown)
  }

  @Test
  fun offlineGenerationFailsBeforeAnythingIsUploaded() = runTest {
    // The model is created lazily, so reaching it here would fail on the uninitialized Firebase.
    val client =
        FirebaseGeminiClient(
            context = mockk<Context>(relaxed = true),
            networkStatus = NetworkStatus { false },
        )

    val error = runCatching {
      client.generate("prompt", ImagePayload(byteArrayOf(1), "image/jpeg"))
    }

    assertTrue(error.exceptionOrNull() is NetworkUnavailableException)
  }
}
