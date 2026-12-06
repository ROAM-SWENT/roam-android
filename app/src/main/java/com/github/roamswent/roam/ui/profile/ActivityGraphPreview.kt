// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.screenBackground
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

// Preview-only fake data: nothing in the app uses it.

private val previewToday = LocalDate.of(2026, 12, 5)
private val previewZone = ZoneId.of("Europe/Zurich")

private val previewMonuments =
    listOf(
        "Château de Chillon",
        "Jet d'Eau",
        "Cathédrale de Lausanne",
        "Kapellbrücke",
        "Zytglogge",
        "Fraumünster",
    )

/**
 * Number of scans on the day [daysAgo] days before [previewToday]: a deterministic pattern with
 * every intensity level, busier in recent months, like a traveller's year.
 */
private fun previewScanCount(daysAgo: Int): Int {
  val noise = (daysAgo * 37 + daysAgo / 7 * 11) % 13
  val recentBoost = if (daysAgo < 60) 2 else 0
  return when {
    noise + recentBoost < 8 -> 0
    noise + recentBoost < 10 -> 1
    noise + recentBoost < 12 -> 2
    noise + recentBoost < 13 -> 3
    else -> 4 + daysAgo % 2
  }
}

private fun previewGuide(date: LocalDate, index: Int): Guide =
    Guide(
        id = "preview-$date-$index",
        photoBytes = ByteArray(0),
        monumentName = previewMonuments[(date.dayOfYear + index) % previewMonuments.size],
        confidence = 0.9,
        history = "",
        facts = emptyList(),
        culture = "",
        discoveryDate =
            date
                .atTime(LocalTime.of(9 + index * 2, 15))
                .atZone(previewZone)
                .toInstant()
                .toEpochMilli(),
    )

internal fun previewActivityCalendar(): ActivityCalendar {
  val guides =
      (0 until ActivityCalendar.DEFAULT_WEEK_COUNT * 7).flatMap { daysAgo ->
        val date = previewToday.minusDays(daysAgo.toLong())
        (0 until previewScanCount(daysAgo)).map { previewGuide(date, it) }
      }
  return ActivityCalendar.from(guides, previewToday, previewZone)
}

@Composable
private fun ActivityPreviewFrame(darkTheme: Boolean, content: @Composable () -> Unit) {
  SampleAppTheme(darkTheme = darkTheme, dynamicColor = false) {
    Surface(color = MaterialTheme.screenBackground) {
      Box(modifier = Modifier.padding(20.dp)) { content() }
    }
  }
}

@Preview(name = "Activity - Light", widthDp = 360)
@Composable
internal fun PreviewActivityGraphLight() {
  ActivityPreviewFrame(darkTheme = false) {
    ActivityGraphCard(calendar = previewActivityCalendar(), onMonumentClick = {})
  }
}

@Preview(name = "Activity - Dark", widthDp = 360)
@Composable
internal fun PreviewActivityGraphDark() {
  ActivityPreviewFrame(darkTheme = true) {
    ActivityGraphCard(calendar = previewActivityCalendar(), onMonumentClick = {})
  }
}

@Preview(name = "Activity - Empty", widthDp = 360)
@Composable
internal fun PreviewActivityGraphEmpty() {
  ActivityPreviewFrame(darkTheme = false) {
    ActivityGraphCard(
        calendar = ActivityCalendar.from(emptyList(), previewToday, previewZone),
        onMonumentClick = {},
    )
  }
}

@Preview(name = "Activity - Day details", widthDp = 360)
@Composable
internal fun PreviewActivityDayDetails() {
  val busiestDay =
      previewActivityCalendar().weeks.flatMap(ActivityWeek::days).maxBy(ActivityDay::scanCount)
  SampleAppTheme(darkTheme = false, dynamicColor = false) {
    Surface { ActivityDaySheetContent(day = busiestDay, onMonumentClick = {}) }
  }
}
