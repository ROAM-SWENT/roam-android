// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.components

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoamLoadingIndicatorTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun showsSpinnerAndMessageUnderTag() {
    composeTestRule.setContent {
      SampleAppTheme { RoamLoadingIndicator(message = "Loading things…", testTag = "loader") }
    }

    composeTestRule.onNodeWithTag("loader").assertIsDisplayed()
    composeTestRule.onNodeWithText("Loading things…").assertIsDisplayed()
    composeTestRule
        .onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
        .assertIsDisplayed()
  }

  @Test
  fun omitsMessageWhenNoneGiven() {
    composeTestRule.setContent { SampleAppTheme { RoamLoadingIndicator(testTag = "loader") } }

    composeTestRule.onNodeWithTag("loader").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Loading", substring = true).assertCountEquals(0)
  }
}
