// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.components

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class XpLevelCardTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun show(
      before: Float,
      shown: Float,
      chip: (@androidx.compose.runtime.Composable () -> Unit)? = null,
  ) {
    composeTestRule.setContent {
      SampleAppTheme(dynamicColor = false) {
        XpLevelCard(
            level = 3,
            totalXp = 450,
            nextLevelXp = 600,
            xpToNextLevel = 150,
            progressBefore = before,
            progressShown = shown,
            chip = chip,
        )
      }
    }
  }

  private fun progress(): Float =
      composeTestRule
          .onNodeWithTag(C.Tag.xp_level_card_progress)
          .fetchSemanticsNode()
          .config[SemanticsProperties.ProgressBarRangeInfo]
          .current

  @Test
  fun showsLevelAndProgressWithoutChip() {
    show(before = 0.2f, shown = 0.5f)

    composeTestRule.onNodeWithText("Level 3").assertIsDisplayed()
    composeTestRule.onNodeWithText("450 / 600 XP · 150 XP to Level 4").assertIsDisplayed()
    assertEquals(0.5f, progress(), 0f)
  }

  @Test
  fun showsChipNextToTitle() {
    show(before = 0.1f, shown = 0.5f) { XpChip(text = "+120 XP") }

    composeTestRule.onNodeWithText("+120 XP").assertIsDisplayed()
  }

  @Test
  fun emptyBarStillRenders() {
    show(before = 0f, shown = 0f)

    composeTestRule.onNodeWithTag(C.Tag.xp_level_card_progress).assertIsDisplayed()
    assertEquals(0f, progress(), 0f)
  }

  @Test
  fun outOfRangeProgressIsClamped() {
    show(before = 2f, shown = 3f)
    assertEquals(1f, progress(), 0f)
  }

  @Test
  fun negativeProgressIsClamped() {
    show(before = -1f, shown = -0.5f)
    assertEquals(0f, progress(), 0f)
  }

  @Test
  fun beforeNeverExceedsShown() {
    show(before = 0.9f, shown = 0.3f)
    assertEquals(0.3f, progress(), 0f)
  }

  @Test
  fun lightPreviewRendersChipAndLevel() {
    composeTestRule.setContent { XpLevelCardLightPreview() }

    composeTestRule.onNodeWithText("Level 3").assertIsDisplayed()
    composeTestRule.onNodeWithText("+120 XP").assertIsDisplayed()
  }

  @Test
  fun darkPreviewRendersChipAndLevel() {
    composeTestRule.setContent { XpLevelCardDarkPreview() }

    composeTestRule.onNodeWithText("Level 3").assertIsDisplayed()
    composeTestRule.onNodeWithText("+120 XP").assertIsDisplayed()
  }

  @Test
  fun chipAcceptsCustomColorsAndModifier() {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = true, dynamicColor = false) {
        XpChip(
            text = "Level up!",
            modifier = androidx.compose.ui.Modifier,
            containerColor = androidx.compose.ui.graphics.Color.Red,
            contentColor = androidx.compose.ui.graphics.Color.White,
        )
      }
    }

    composeTestRule.onNodeWithText("Level up!").assertIsDisplayed()
  }

  @Test
  fun cardAcceptsACustomModifierInDarkTheme() {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = true, dynamicColor = false) {
        XpLevelCard(
            level = 1,
            totalXp = 0,
            nextLevelXp = 100,
            xpToNextLevel = 100,
            progressBefore = 0f,
            progressShown = 0f,
            modifier = androidx.compose.ui.Modifier,
        )
      }
    }

    composeTestRule.onNodeWithText("Level 1").assertIsDisplayed()
  }

  @Test
  fun chipDefaultsApplyIndependentlyPerParameter() {
    composeTestRule.setContent {
      SampleAppTheme(dynamicColor = false) {
        androidx.compose.foundation.layout.Column {
          XpChip(text = "modifier only", modifier = androidx.compose.ui.Modifier)
          XpChip(text = "container only", containerColor = androidx.compose.ui.graphics.Color.Red)
          XpChip(text = "content only", contentColor = androidx.compose.ui.graphics.Color.Red)
        }
      }
    }

    composeTestRule.onNodeWithText("modifier only").assertIsDisplayed()
    composeTestRule.onNodeWithText("container only").assertIsDisplayed()
    composeTestRule.onNodeWithText("content only").assertIsDisplayed()
  }
}
