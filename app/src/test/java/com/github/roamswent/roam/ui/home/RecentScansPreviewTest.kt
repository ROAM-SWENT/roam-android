// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.home

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import com.github.roamswent.roam.resources.C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecentScansPreviewTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun previewDataCoversAnOddCountALongNameAndAMissingDate() {
    assertEquals(1, previewRecentScans.size % RECENT_SCANS_COLUMNS)
    assertNull(previewRecentScans.last().discoveryDate)
  }

  @Test
  fun gridLightPreviewShowsOneCardPerGuide() {
    composeTestRule.setContent { RecentScansGridLightPreview() }
    assertGridPreview()
  }

  @Test
  fun gridDarkPreviewShowsOneCardPerGuide() {
    composeTestRule.setContent { RecentScansGridDarkPreview() }
    assertGridPreview()
  }

  @Test
  fun emptyLightPreviewShowsTheHint() {
    composeTestRule.setContent { RecentScansEmptyLightPreview() }
    composeTestRule.onNodeWithTag(C.Tag.home_recent_scans_empty).assertIsDisplayed()
  }

  @Test
  fun emptyDarkPreviewShowsTheHint() {
    composeTestRule.setContent { RecentScansEmptyDarkPreview() }
    composeTestRule.onNodeWithTag(C.Tag.home_recent_scans_empty).assertIsDisplayed()
  }

  private fun assertGridPreview() {
    composeTestRule.onNodeWithTag(C.Tag.home_recent_scans_grid).assertIsDisplayed()
    composeTestRule
        .onAllNodesWithTag(C.Tag.home_recent_scan_card)
        .assertCountEquals(previewRecentScans.size)
  }
}
