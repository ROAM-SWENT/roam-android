// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActivityMonthLabelTest {

  @Test
  fun weekContainingFirstOfMonth_isLabelledWithThatDay() {
    // Monday Nov 30 to Sunday Dec 6.
    val week = week(LocalDate.of(2026, 11, 30))

    assertEquals(LocalDate.of(2026, 12, 1), monthLabelDate(week, isFirstWeek = false))
    assertEquals(LocalDate.of(2026, 12, 1), monthLabelDate(week, isFirstWeek = true))
  }

  @Test
  fun firstWeekEarlyInItsMonth_isLabelledWithItsStart() {
    val second = LocalDate.of(2025, 12, 2)
    val seventh = LocalDate.of(2025, 12, 7)

    assertEquals(second, monthLabelDate(week(second), isFirstWeek = true))
    assertEquals(seventh, monthLabelDate(week(seventh), isFirstWeek = true))
  }

  @Test
  fun firstWeekLateInItsMonth_isNotLabelled() {
    // Starts on the 8th: the month began a week earlier, outside the graph.
    assertNull(monthLabelDate(week(LocalDate.of(2025, 12, 8)), isFirstWeek = true))
  }

  @Test
  fun laterWeekWithoutFirstOfMonth_isNotLabelled() {
    assertNull(monthLabelDate(week(LocalDate.of(2025, 12, 2)), isFirstWeek = false))
  }

  private fun week(start: LocalDate) =
      ActivityWeek((0L until 7L).map { ActivityDay(start.plusDays(it)) })
}
