// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.github.roamswent.roam.resources.C
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActivityGraphPreviewTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val days = previewActivityCalendar().weeks.flatMap(ActivityWeek::days)

  @Test
  fun previewCalendar_coversAYearAndEveryIntensityLevel() {
    assertEquals(ActivityCalendar.DEFAULT_WEEK_COUNT, previewActivityCalendar().weeks.size)
    assertEquals(LocalDate.of(2026, 12, 5), days.last().date)
    assertEquals(ActivityLevel.entries.toSet(), days.map(ActivityDay::level).toSet())
  }

  @Test
  fun previewCalendar_isBusierInRecentMonths() {
    val recent = days.takeLast(60)
    val older = days.dropLast(60)

    assertTrue(scansPerDay(recent) > scansPerDay(older))
  }

  @Test
  fun previewCalendar_isDeterministic() {
    assertEquals(previewActivityCalendar(), previewActivityCalendar())
  }

  @Test
  fun lightPreviewShowsActivity() {
    composeTestRule.setContent { PreviewActivityGraphLight() }
    assertActivityPreview()
  }

  @Test
  fun darkPreviewShowsActivity() {
    composeTestRule.setContent { PreviewActivityGraphDark() }
    assertActivityPreview()
  }

  @Test
  fun emptyPreviewShowsEmptyMessage() {
    composeTestRule.setContent { PreviewActivityGraphEmpty() }

    composeTestRule.onNodeWithTag(C.Tag.profile_activity_empty).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_summary).assertDoesNotExist()
  }

  @Test
  fun dayDetailsPreviewShowsTheBusiestDay() {
    val busiest = days.maxBy(ActivityDay::scanCount)

    composeTestRule.setContent { PreviewActivityDayDetails() }

    composeTestRule.onNodeWithTag(C.Tag.profile_activity_sheet_title).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.profile_activity_sheet_item_prefix + busiest.guides.first().id)
        .assertIsDisplayed()
  }

  private fun assertActivityPreview() {
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_card).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_summary).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_legend).assertIsDisplayed()
  }

  private fun scansPerDay(days: List<ActivityDay>): Double =
      days.sumOf(ActivityDay::scanCount).toDouble() / days.size
}
