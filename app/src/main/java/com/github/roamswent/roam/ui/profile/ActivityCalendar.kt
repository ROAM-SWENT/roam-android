// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import com.github.roamswent.roam.model.guide.Guide
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Intensity of one day of the profile activity graph, from the number of guides saved that day. */
enum class ActivityLevel {
  /** No guide saved that day. */
  NONE,

  /** One guide saved that day. */
  ONE,

  /** Two guides saved that day. */
  TWO,

  /** Three guides saved that day. */
  THREE,

  /** Four or more guides saved that day. */
  FOUR_OR_MORE;

  companion object {
    /** Returns the level for [scanCount] guides saved on one day; zero or less is [NONE]. */
    fun fromScanCount(scanCount: Int): ActivityLevel =
        when {
          scanCount <= 0 -> NONE
          scanCount == 1 -> ONE
          scanCount == 2 -> TWO
          scanCount == 3 -> THREE
          else -> FOUR_OR_MORE
        }
  }
}

/**
 * One calendar day of the activity graph.
 *
 * @property date The calendar day, in the time zone the calendar was built with.
 * @property guides The guides saved on [date], newest first, for the day details.
 */
data class ActivityDay(
    val date: LocalDate,
    val guides: List<Guide> = emptyList(),
) {
  /** Number of guides saved on [date]. */
  val scanCount: Int
    get() = guides.size

  /** Graph intensity of this day. */
  val level: ActivityLevel
    get() = ActivityLevel.fromScanCount(scanCount)
}

/**
 * One column of the activity graph: the days of one week, starting on Monday.
 *
 * Every week has seven days except the last week of a calendar, which stops at its end date.
 *
 * @property days The days of the week in order, the first one a Monday.
 */
data class ActivityWeek(val days: List<ActivityDay>) {
  /** The Monday this week starts on. */
  val startDate: LocalDate
    get() = days.first().date
}

/**
 * The user's saved guides grouped by calendar day, laid out as Monday-first weeks for the profile
 * activity graph. Build it with [from].
 *
 * @property weeks The weeks of the calendar, oldest first; the last one contains the end date.
 * @throws IllegalArgumentException if [weeks] is empty.
 */
data class ActivityCalendar(val weeks: List<ActivityWeek>) {
  init {
    require(weeks.isNotEmpty()) { "An activity calendar needs at least one week" }
  }

  /** The first day of the calendar, always a Monday. */
  val startDate: LocalDate = weeks.first().startDate

  /** The last day of the calendar, the day it was built for. */
  val endDate: LocalDate = weeks.last().days.last().date

  /** Number of guides saved within the calendar. */
  val totalScans: Int = weeks.sumOf { week -> week.days.sumOf(ActivityDay::scanCount) }

  /** Whether at least one guide was saved within the calendar. */
  val hasActivity: Boolean
    get() = totalScans > 0

  /** Returns the day for [date], or `null` when [date] is outside the calendar. */
  fun dayOf(date: LocalDate): ActivityDay? {
    if (date < startDate || date > endDate) return null
    val index = ChronoUnit.DAYS.between(startDate, date).toInt()
    return weeks[index / DAYS_PER_WEEK].days[index % DAYS_PER_WEEK]
  }

  companion object {
    /** Default number of weeks: the current week and the 52 before it, about one year. */
    const val DEFAULT_WEEK_COUNT = 53

    private const val DAYS_PER_WEEK = 7

    /**
     * Groups [guides] by the calendar day of their [Guide.discoveryDate] in [zone], over the
     * [weekCount] Monday-first weeks that end with [today].
     *
     * Guides without a discovery date, or whose day falls outside the calendar, are left out.
     *
     * @throws IllegalArgumentException if [weekCount] is not positive.
     */
    fun from(
        guides: List<Guide>,
        today: LocalDate,
        zone: ZoneId,
        weekCount: Int = DEFAULT_WEEK_COUNT,
    ): ActivityCalendar {
      require(weekCount > 0) { "weekCount must be positive" }
      val startDate =
          today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(weekCount - 1L)
      val guidesByDate =
          guides
              .mapNotNull { guide ->
                guide.discoveryDate?.let { millis ->
                  Instant.ofEpochMilli(millis).atZone(zone).toLocalDate() to guide
                }
              }
              .filter { (date, _) -> date in startDate..today }
              .groupBy(keySelector = { it.first }, valueTransform = { it.second })
              .mapValues { (_, dayGuides) -> dayGuides.sortedWith(NEWEST_FIRST) }
      val weeks =
          (0 until weekCount).map { weekIndex ->
            val monday = startDate.plusWeeks(weekIndex.toLong())
            ActivityWeek(
                (0 until DAYS_PER_WEEK)
                    .map { monday.plusDays(it.toLong()) }
                    .filter { it <= today }
                    .map { date -> ActivityDay(date, guidesByDate[date].orEmpty()) }
            )
          }
      return ActivityCalendar(weeks)
    }

    private val NEWEST_FIRST = compareByDescending<Guide> { it.discoveryDate }.thenBy(Guide::id)
  }
}
