// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfettiBurstTest {
  private val colors = listOf(Color.Red, Color.Blue)

  @Test
  fun sameSeedGivesTheSameBurst() {
    assertEquals(confettiParticles(20, colors, seed = 3), confettiParticles(20, colors, seed = 3))
  }

  @Test
  fun particlesCycleThroughTheColorsAndMixShapes() {
    val particles = confettiParticles(6, colors, seed = 1)

    assertEquals(
        listOf(Color.Red, Color.Blue, Color.Red, Color.Blue, Color.Red, Color.Blue),
        particles.map { it.color },
    )
    assertTrue(particles.any { it.isDot } && particles.any { !it.isDot })
    assertTrue(particles.filter { it.isDot }.all { it.widthDp == it.heightDp })
  }

  @Test(expected = IllegalArgumentException::class)
  fun noColorsIsRejected() {
    confettiParticles(3, emptyList(), seed = 1)
  }
}
