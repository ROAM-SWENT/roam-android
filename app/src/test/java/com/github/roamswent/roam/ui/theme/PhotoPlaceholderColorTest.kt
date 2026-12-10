// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhotoPlaceholderColorTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun colorsIn(darkTheme: Boolean): List<Color> {
    val colors = mutableListOf<Color>()
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = darkTheme, dynamicColor = false) {
        colors += MaterialTheme.photoPlaceholder
        colors += MaterialTheme.screenBackground
        colors += MaterialTheme.cardContainer
      }
    }
    composeTestRule.waitForIdle()
    return colors
  }

  @Test
  fun lightThemeUsesTheCollectionPlaceholder() {
    assertEquals(CollectionPlaceholder, colorsIn(darkTheme = false)[0])
  }

  @Test
  fun darkPlaceholderDiffersFromTheBackgroundAndTheCard() {
    val (placeholder, background, card) = colorsIn(darkTheme = true)

    assertNotEquals(background, placeholder)
    assertNotEquals(card, placeholder)
  }
}
