// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PillTabSelectorTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun selectsTheTappedTabOnly() {
    composeTestRule.setContent {
      var selected by remember { mutableStateOf("a") }
      SampleAppTheme {
        PillTabSelector(
            tabs = listOf(PillTab("a", "Alpha", "tab_a"), PillTab("b", "Beta", "tab_b")),
            selected = selected,
            onSelected = { selected = it },
        )
      }
    }

    composeTestRule.onNodeWithTag("tab_a").assertIsSelected()
    composeTestRule.onNodeWithTag("tab_b").assertIsNotSelected()
    composeTestRule.onNodeWithText("Beta").performClick()
    composeTestRule.onNodeWithTag("tab_b").assertIsSelected()
    composeTestRule.onNodeWithTag("tab_a").assertIsNotSelected()
  }
}
