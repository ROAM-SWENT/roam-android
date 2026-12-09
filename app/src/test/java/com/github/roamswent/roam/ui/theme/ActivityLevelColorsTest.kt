// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActivityLevelColorsTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Colors for intensities -1 to 5, so both clamped ends are included, then the card color. */
  private fun colorsIn(darkTheme: Boolean): List<Color> {
    val colors = mutableListOf<Color>()
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = darkTheme, dynamicColor = false) {
        (-1..5).forEach { colors += MaterialTheme.activityLevelColor(it) }
        colors += MaterialTheme.cardContainer
      }
    }
    composeTestRule.waitForIdle()
    return colors
  }

  @Test
  fun lightThemeUsesTheLightActivityColors() {
    val colors = colorsIn(darkTheme = false)

    assertEquals(
        listOf(
            ActivityLevelNoneLight,
            ActivityLevelOneLight,
            ActivityLevelTwoLight,
            ActivityLevelThreeLight,
            ActivityLevelFourOrMoreLight,
        ),
        colors.subList(1, 6),
    )
    assertEquals(ActivityLevelNoneLight, colors[0])
    assertEquals(ActivityLevelFourOrMoreLight, colors[6])
  }

  @Test
  fun darkThemeColorsDifferFromCardAndBrightenWithActivity() {
    val colors = colorsIn(darkTheme = true)
    val levels = colors.subList(1, 6)
    val card = colors[7]

    levels.forEach { assertNotEquals(card, it) }
    assertEquals(5, levels.toSet().size)
    levels.drop(1).zipWithNext().forEach { (lower, higher) ->
      assertTrue(higher.luminance() > lower.luminance())
    }
    assertEquals(levels.first(), colors[0])
    assertEquals(levels.last(), colors[6])
  }
}
