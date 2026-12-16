// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EmptyStateTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test fun lightTheme_stacksIconTitleAndSubtitle() = assertStacked(darkTheme = false)

  @Test fun darkTheme_stacksIconTitleAndSubtitle() = assertStacked(darkTheme = true)

  private fun assertStacked(darkTheme: Boolean) {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = darkTheme) {
        EmptyState(
            icon = Icons.Outlined.FavoriteBorder,
            title = "Nothing here",
            subtitle = "Add something",
            iconModifier = Modifier.testTag("icon"),
        )
      }
    }

    val icon =
        composeTestRule
            .onNodeWithTag("icon")
            .assertWidthIsEqualTo(56.dp)
            .assertHeightIsEqualTo(56.dp)
            .getBoundsInRoot()
    val title = composeTestRule.onNodeWithText("Nothing here").assertIsDisplayed().getBoundsInRoot()
    val subtitle =
        composeTestRule.onNodeWithText("Add something").assertIsDisplayed().getBoundsInRoot()
    assertTrue(icon.bottom <= title.top)
    assertTrue(title.bottom <= subtitle.top)
  }
}
