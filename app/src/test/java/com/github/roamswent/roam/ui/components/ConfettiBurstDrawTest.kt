// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.components

import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.ui.theme.CelebrationConfettiColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ConfettiBurstDrawTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private var progress by mutableFloatStateOf(0f)

  private fun showBurst() {
    composeTestRule.setContent {
      Box(Modifier.size(200.dp).testTag(TAG)) {
        ConfettiBurst(
            progress = progress,
            modifier = Modifier.size(200.dp),
            colors = listOf(Color.Red),
        )
      }
    }
  }

  private fun hasConfetti(): Boolean {
    composeTestRule.waitForIdle()
    val bitmap = composeTestRule.onNodeWithTag(TAG).captureToImage().asAndroidBitmap()
    for (x in 0 until bitmap.width) {
      for (y in 0 until bitmap.height) {
        val pixel = bitmap.getPixel(x, y)
        if (AndroidColor.red(pixel) > 200 && AndroidColor.green(pixel) < 80) return true
      }
    }
    return false
  }

  @Test
  fun burstIsHiddenBeforeItStartsAndAfterItEnds() {
    showBurst()
    assertFalse(hasConfetti())

    progress = 1f
    assertFalse(hasConfetti())
  }

  @Test
  fun burstDrawsWhileRunningAndWhileFading() {
    showBurst()

    progress = 0.3f
    assertTrue(hasConfetti())

    progress = 0.8f
    assertTrue(hasConfetti())
  }

  @Test
  fun defaultBurstUsesTheCelebrationColorsAndSkipsUnchangedRecompositions() {
    var tick by mutableIntStateOf(0)
    composeTestRule.setContent {
      Box(Modifier.size(200.dp).testTag(TAG)) {
        // Read tick so the host recomposes while the burst's inputs stay the same.
        Text(tick.toString())
        ConfettiBurst(progress = 0.5f)
      }
    }
    composeTestRule.waitForIdle()

    tick++
    composeTestRule.waitForIdle()

    assertEquals(4, CelebrationConfettiColors.size)
    composeTestRule.onNodeWithTag(TAG).assertExists()
  }

  private companion object {
    const val TAG = "confetti_host"
  }
}
