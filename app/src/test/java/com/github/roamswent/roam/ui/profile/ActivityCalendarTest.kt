// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import com.github.roamswent.roam.model.guide.Guide
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityCalendarTest {

  // 2026-12-05 is a Saturday; its week starts on Monday 2026-11-30.
  private val today = LocalDate.of(2026, 12, 5)
  private val zurich = ZoneId.of("Europe/Zurich")

  @Test
  fun emptyHistory_coversAboutOneYearWithoutActivity() {
    val calendar = ActivityCalendar.from(emptyList(), today, zurich)

    assertEquals(ActivityCalendar.DEFAULT_WEEK_COUNT, calendar.weeks.size)
    assertEquals(LocalDate.of(2025, 12, 1), calendar.startDate)
    assertEquals(today, calendar.endDate)
    assertEquals(0, calendar.totalScans)
    assertFalse(calendar.hasActivity)
    assertTrue(
        calendar.weeks.flatMap(ActivityWeek::days).all {
          it.guides.isEmpty() && it.level == ActivityLevel.NONE
        }
    )
  }

  @Test
  fun weeks_startOnMondayAndLastWeekEndsToday() {
    val calendar = ActivityCalendar.from(emptyList(), today, zurich)

    calendar.weeks.forEach { assertEquals(DayOfWeek.MONDAY, it.startDate.dayOfWeek) }
    calendar.weeks.dropLast(1).forEach { week ->
      assertEquals(7, week.days.size)
      assertEquals(DayOfWeek.SUNDAY, week.days.last().date.dayOfWeek)
    }
    val lastWeek = calendar.weeks.last()
    assertEquals(LocalDate.of(2026, 11, 30), lastWeek.startDate)
    assertEquals(
        (0L..5L).map { LocalDate.of(2026, 11, 30).plusDays(it) },
        lastWeek.days.map { it.date },
    )
    val allDates = calendar.weeks.flatMap(ActivityWeek::days).map(ActivityDay::date)
    allDates.zipWithNext().forEach { (day, next) -> assertEquals(day.plusDays(1), next) }
  }

  @Test
  fun weeks_whenTodayIsMonday_lastWeekHasOnlyToday() {
    val monday = LocalDate.of(2026, 11, 30)

    val calendar = ActivityCalendar.from(emptyList(), monday, zurich)

    assertEquals(listOf(monday), calendar.weeks.last().days.map(ActivityDay::date))
    assertEquals(DayOfWeek.MONDAY, calendar.startDate.dayOfWeek)
  }

  @Test
  fun weeks_whenTodayIsSunday_lastWeekIsComplete() {
    val sunday = LocalDate.of(2026, 12, 6)

    val calendar = ActivityCalendar.from(emptyList(), sunday, zurich)

    assertEquals(7, calendar.weeks.last().days.size)
    assertEquals(LocalDate.of(2026, 11, 30), calendar.weeks.last().startDate)
  }

  @Test
  fun guidesOnSameDay_areGroupedNewestFirst() {
    val morning = guide("morning", at(2026, 12, 3, 8, 0))
    val evening = guide("evening", at(2026, 12, 3, 21, 30))

    val calendar = ActivityCalendar.from(listOf(morning, evening), today, zurich)

    val day = calendar.dayOf(LocalDate.of(2026, 12, 3))!!
    assertEquals(2, day.scanCount)
    assertEquals(ActivityLevel.TWO, day.level)
    assertEquals(listOf("evening", "morning"), day.guides.map(Guide::id))
    assertEquals(2, calendar.totalScans)
  }

  @Test
  fun guidesOnSameInstant_areOrderedById() {
    val instant = at(2026, 12, 3, 12, 0)

    val calendar =
        ActivityCalendar.from(listOf(guide("b", instant), guide("a", instant)), today, zurich)

    assertEquals(
        listOf("a", "b"),
        calendar.dayOf(LocalDate.of(2026, 12, 3))!!.guides.map(Guide::id),
    )
  }

  @Test
  fun guidesOnDifferentDays_areKeptApart() {
    val calendar =
        ActivityCalendar.from(
            listOf(guide("g1", at(2026, 12, 1, 10, 0)), guide("g2", at(2026, 12, 2, 10, 0))),
            today,
            zurich,
        )

    assertEquals(listOf("g1"), calendar.dayOf(LocalDate.of(2026, 12, 1))!!.guides.map(Guide::id))
    assertEquals(listOf("g2"), calendar.dayOf(LocalDate.of(2026, 12, 2))!!.guides.map(Guide::id))
    assertEquals(0, calendar.dayOf(LocalDate.of(2026, 12, 4))!!.scanCount)
  }

  @Test
  fun level_followsScanCountThresholds() {
    assertEquals(ActivityLevel.NONE, ActivityLevel.fromScanCount(-1))
    assertEquals(ActivityLevel.NONE, ActivityLevel.fromScanCount(0))
    assertEquals(ActivityLevel.ONE, ActivityLevel.fromScanCount(1))
    assertEquals(ActivityLevel.TWO, ActivityLevel.fromScanCount(2))
    assertEquals(ActivityLevel.THREE, ActivityLevel.fromScanCount(3))
    assertEquals(ActivityLevel.FOUR_OR_MORE, ActivityLevel.fromScanCount(4))
    assertEquals(ActivityLevel.FOUR_OR_MORE, ActivityLevel.fromScanCount(25))
  }

  @Test
  fun dayLevels_dependOnNumberOfGuidesThatDay() {
    val guides =
        (1..5).flatMap { count ->
          (1..count).map { index -> guide("d$count-$index", at(2026, 11, count, 12, index)) }
        }

    val calendar = ActivityCalendar.from(guides, today, zurich)

    assertEquals(
        listOf(
            ActivityLevel.ONE,
            ActivityLevel.TWO,
            ActivityLevel.THREE,
            ActivityLevel.FOUR_OR_MORE,
            ActivityLevel.FOUR_OR_MORE,
        ),
        (1..5).map { calendar.dayOf(LocalDate.of(2026, 11, it))!!.level },
    )
    assertEquals(ActivityLevel.NONE, calendar.dayOf(LocalDate.of(2026, 11, 6))!!.level)
    assertEquals(15, calendar.totalScans)
  }

  @Test
  fun guidesWithoutDiscoveryDate_areExcluded() {
    val dated = guide("dated", at(2026, 12, 2, 9, 0))
    val legacy = guide("legacy", discoveryDate = null)

    val calendar = ActivityCalendar.from(listOf(dated, legacy), today, zurich)

    assertEquals(1, calendar.totalScans)
    assertTrue(
        calendar.weeks.flatMap(ActivityWeek::days).flatMap(ActivityDay::guides).none {
          it.id == "legacy"
        }
    )
  }

  @Test
  fun onlyUndatedGuides_giveEmptyActivity() {
    val calendar =
        ActivityCalendar.from(listOf(guide("legacy", discoveryDate = null)), today, zurich)

    assertFalse(calendar.hasActivity)
  }

  @Test
  fun days_areComputedInGivenTimeZone() {
    // 23:30 UTC on Dec 3 is already 00:30 on Dec 4 in Zurich (UTC+1 in winter).
    val lateUtc =
        guide(
            "late",
            LocalDateTime.of(2026, 12, 3, 23, 30).toInstant(ZoneOffset.UTC).toEpochMilli(),
        )

    val inZurich = ActivityCalendar.from(listOf(lateUtc), today, zurich)
    val inUtc = ActivityCalendar.from(listOf(lateUtc), today, ZoneOffset.UTC)

    assertEquals(1, inZurich.dayOf(LocalDate.of(2026, 12, 4))!!.scanCount)
    assertEquals(0, inZurich.dayOf(LocalDate.of(2026, 12, 3))!!.scanCount)
    assertEquals(1, inUtc.dayOf(LocalDate.of(2026, 12, 3))!!.scanCount)
    assertEquals(0, inUtc.dayOf(LocalDate.of(2026, 12, 4))!!.scanCount)
  }

  @Test
  fun localMidnight_startsNewDay() {
    val midnight = LocalDate.of(2026, 12, 4).atStartOfDay(zurich).toInstant().toEpochMilli()
    val justBefore = guide("before", midnight - 1)
    val atMidnight = guide("midnight", midnight)

    val calendar = ActivityCalendar.from(listOf(justBefore, atMidnight), today, zurich)

    assertEquals(
        listOf("before"),
        calendar.dayOf(LocalDate.of(2026, 12, 3))!!.guides.map(Guide::id),
    )
    assertEquals(
        listOf("midnight"),
        calendar.dayOf(LocalDate.of(2026, 12, 4))!!.guides.map(Guide::id),
    )
  }

  @Test
  fun guidesAcrossMondayBoundary_fallInDifferentWeeks() {
    // Sunday 2026-11-29 23:59 and Monday 2026-11-30 00:00 in Zurich.
    val sunday = guide("sunday", at(2026, 11, 29, 23, 59))
    val monday = guide("monday", at(2026, 11, 30, 0, 0))

    val calendar = ActivityCalendar.from(listOf(sunday, monday), today, zurich)

    val previousWeek = calendar.weeks[calendar.weeks.size - 2]
    val currentWeek = calendar.weeks.last()
    assertEquals(listOf("sunday"), previousWeek.days.last().guides.map(Guide::id))
    assertEquals(DayOfWeek.SUNDAY, previousWeek.days.last().date.dayOfWeek)
    assertEquals(listOf("monday"), currentWeek.days.first().guides.map(Guide::id))
  }

  @Test
  fun windowBoundaries_includeFirstDayAndTodayOnly() {
    val start = LocalDate.of(2025, 12, 1)
    val firstDay = guide("first", start.atStartOfDay(zurich).toInstant().toEpochMilli())
    val beforeWindow = guide("before", start.atStartOfDay(zurich).toInstant().toEpochMilli() - 1)
    val lastMoment =
        guide("today", today.plusDays(1).atStartOfDay(zurich).toInstant().toEpochMilli() - 1)
    val future = guide("future", today.plusDays(1).atStartOfDay(zurich).toInstant().toEpochMilli())

    val calendar =
        ActivityCalendar.from(listOf(firstDay, beforeWindow, lastMoment, future), today, zurich)

    assertEquals(listOf("first"), calendar.dayOf(start)!!.guides.map(Guide::id))
    assertEquals(listOf("today"), calendar.dayOf(today)!!.guides.map(Guide::id))
    assertEquals(2, calendar.totalScans)
  }

  @Test
  fun weekCount_controlsWindowLength() {
    val calendar = ActivityCalendar.from(emptyList(), today, zurich, weekCount = 2)

    assertEquals(2, calendar.weeks.size)
    assertEquals(LocalDate.of(2026, 11, 23), calendar.startDate)
  }

  @Test
  fun nonPositiveWeekCount_isRejected() {
    assertThrows(IllegalArgumentException::class.java) {
      ActivityCalendar.from(emptyList(), today, zurich, weekCount = 0)
    }
  }

  @Test
  fun emptyWeeks_areRejected() {
    assertThrows(IllegalArgumentException::class.java) { ActivityCalendar(emptyList()) }
  }

  @Test
  fun dayOf_returnsNullOutsideWindow() {
    val calendar = ActivityCalendar.from(emptyList(), today, zurich)

    assertNull(calendar.dayOf(LocalDate.of(2025, 11, 30)))
    assertNull(calendar.dayOf(today.plusDays(1)))
    assertEquals(LocalDate.of(2025, 12, 1), calendar.dayOf(LocalDate.of(2025, 12, 1))!!.date)
    assertEquals(today, calendar.dayOf(today)!!.date)
  }

  @Test
  fun dayGuides_keepFullGuidesForDayDetails() {
    val saved =
        guide("g1", at(2026, 12, 2, 15, 0))
            .copy(monumentName = "Chillon Castle", photoBytes = byteArrayOf(7, 8, 9))

    val calendar = ActivityCalendar.from(listOf(saved), today, zurich)

    val shown = calendar.dayOf(LocalDate.of(2026, 12, 2))!!.guides.single()
    assertSame(saved, shown)
    assertEquals("Chillon Castle", shown.monumentName)
  }

  private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
      LocalDateTime.of(year, month, day, hour, minute).atZone(zurich).toInstant().toEpochMilli()

  private fun guide(id: String, discoveryDate: Long?): Guide =
      Guide(
          id = id,
          photoBytes = byteArrayOf(1),
          monumentName = "Monument $id",
          confidence = 0.9,
          history = "History",
          facts = emptyList(),
          culture = "Culture",
          discoveryDate = discoveryDate,
      )
}
