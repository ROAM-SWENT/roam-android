// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.github.roamswent.roam.resources.C
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OfflineActionDialogPreviewTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun lightPreviewShowsTheDialog() {
    composeTestRule.setContent { OfflineActionDialogLightPreview() }
    assertDialogShown()
  }

  @Test
  fun darkPreviewShowsTheDialog() {
    composeTestRule.setContent { OfflineActionDialogDarkPreview() }
    assertDialogShown()
  }

  private fun assertDialogShown() {
    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithText("Internet connection required").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog_dismiss).assertIsDisplayed()
  }
}
