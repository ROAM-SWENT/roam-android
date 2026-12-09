// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.ui.theme.CelebrationConfettiColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** One confetti piece, in units of the canvas size so it scales with the screen. */
internal data class ConfettiParticle(
    val angle: Float,
    val speed: Float,
    val spin: Float,
    val widthDp: Float,
    val heightDp: Float,
    val color: Color,
    val isDot: Boolean,
)

/**
 * The same [count] particles for the same [seed], so a burst looks the same on every run and in
 * tests.
 */
internal fun confettiParticles(count: Int, colors: List<Color>, seed: Int): List<ConfettiParticle> {
  require(colors.isNotEmpty()) { "colors must not be empty" }
  val random = Random(seed)
  return List(count) { index ->
    val isDot = index % 3 == 0
    val width = if (isDot) 6f + random.nextFloat() * 3f else 4f + random.nextFloat() * 3f
    ConfettiParticle(
        angle = (random.nextFloat() * 2f * PI).toFloat(),
        speed = 0.35f + random.nextFloat() * 0.55f,
        spin = random.nextFloat() * 720f - 360f,
        widthDp = width,
        heightDp = if (isDot) width else 10f + random.nextFloat() * 6f,
        color = colors[index % colors.size],
        isDot = isDot,
    )
  }
}

/**
 * A confetti burst from the centre of its bounds at [progress] 0, falling and fading out by
 * [progress] 1. The caller drives [progress], so it can run, skip or freeze the burst.
 */
@Composable
fun ConfettiBurst(
    progress: Float,
    modifier: Modifier = Modifier,
    colors: List<Color> = CelebrationConfettiColors,
    particleCount: Int = DEFAULT_PARTICLE_COUNT,
    seed: Int = DEFAULT_SEED,
) {
  val particles =
      remember(colors, particleCount, seed) { confettiParticles(particleCount, colors, seed) }
  if (progress <= 0f || progress >= 1f) return
  Canvas(modifier = modifier) {
    val origin = Offset(size.width / 2f, size.height / 2f)
    val reach = size.minDimension * 0.75f
    // Fast at first, then slowed by drag, while gravity pulls the pieces down.
    val travel = 1f - (1f - progress) * (1f - progress)
    val fall = progress * progress * size.height * GRAVITY
    val alpha = if (progress < FADE_START) 1f else (1f - progress) / (1f - FADE_START)
    particles.forEach { particle ->
      val center =
          Offset(
              origin.x + cos(particle.angle) * particle.speed * reach * travel,
              origin.y + sin(particle.angle) * particle.speed * reach * travel + fall,
          )
      val pieceSize = Size(particle.widthDp.dp.toPx(), particle.heightDp.dp.toPx())
      if (particle.isDot) {
        drawCircle(particle.color, pieceSize.width / 2f, center, alpha)
      } else {
        rotate(particle.spin * progress, center) {
          drawRect(
              color = particle.color,
              topLeft = Offset(center.x - pieceSize.width / 2f, center.y - pieceSize.height / 2f),
              size = pieceSize,
              alpha = alpha,
          )
        }
      }
    }
  }
}

private const val DEFAULT_PARTICLE_COUNT = 60
private const val DEFAULT_SEED = 7
private const val GRAVITY = 0.35f
private const val FADE_START = 0.65f
