// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.activityLevelColor
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.secondaryText
import com.github.roamswent.roam.ui.theme.softAccentContainer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** Weeks the graph aims to show at once on a phone; the rest is reached by scrolling. */
private const val VISIBLE_WEEKS = 10
private val MinCellSlot = 20.dp
private val MaxCellSlot = 32.dp
private val CellGap = 4.dp
private val CellShape = RoundedCornerShape(4.dp)
private val WeekdayLabelWidth = 32.dp
private val ThumbnailSize = 56.dp

/** Weekdays labelled on the left of the graph, as on GitHub, to keep the column narrow. */
private val LabelledWeekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)

/** Graph intensity of a day cell, exposed to tests because colors cannot be asserted directly. */
internal val ActivityLevelKey = SemanticsPropertyKey<ActivityLevel>("ActivityLevel")
private var SemanticsPropertyReceiver.activityLevel by ActivityLevelKey

/**
 * Renders the activity slot on the Profile Overview tab once the overview has loaded; loading and
 * errors are shown by [ProfileOverviewStatsSection], like the other overview sections.
 *
 * @param uiState Current [ProfileOverviewUiState].
 * @param onMonumentClick Called with the guide ID of a monument tapped in the day details.
 * @param modifier Modifier applied to the [ActivityGraphCard].
 */
@Composable
fun ProfileOverviewActivitySection(
    uiState: ProfileOverviewUiState,
    onMonumentClick: (guideId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
  val activity = uiState.activity
  if (uiState.hasLoaded && activity != null) {
    ActivityGraphCard(calendar = activity, onMonumentClick = onMonumentClick, modifier = modifier)
  }
}

/**
 * Card showing the user's scans of about the last year as a GitHub-style graph: one column per
 * week, Monday on top, the most recent week on the right. About [VISIBLE_WEEKS] weeks are visible
 * and older weeks are reached by scrolling horizontally. Tapping a day with scans opens a bottom
 * sheet listing its monuments.
 *
 * @param calendar The activity to show.
 * @param onMonumentClick Called with the guide ID of a monument tapped in the day details; the
 *   sheet is closed first.
 * @param modifier Modifier applied to the card.
 */
@Composable
fun ActivityGraphCard(
    calendar: ActivityCalendar,
    onMonumentClick: (guideId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
  var selectedDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
  val selectedDay = selectedDate?.let(calendar::dayOf)?.takeIf { it.scanCount > 0 }

  Card(
      modifier = modifier.fillMaxWidth().testTag(C.Tag.profile_activity_card),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.profile_activity_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        if (calendar.hasActivity) {
          Text(
              text =
                  pluralStringResource(
                      R.plurals.profile_activity_summary,
                      calendar.totalScans,
                      calendar.totalScans,
                  ),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.secondaryText,
              modifier = Modifier.testTag(C.Tag.profile_activity_summary),
          )
        } else {
          Text(
              text = stringResource(R.string.profile_activity_empty),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.secondaryText,
              modifier = Modifier.testTag(C.Tag.profile_activity_empty),
          )
        }
      }
      ActivityGraph(
          calendar = calendar,
          selectedDate = selectedDay?.date,
          onDayClick = { selectedDate = it.date },
      )
      ActivityLegend(modifier = Modifier.align(Alignment.End))
    }
  }

  if (selectedDay != null) {
    ActivityDaySheet(
        day = selectedDay,
        onDismiss = { selectedDate = null },
        onMonumentClick = { guideId ->
          selectedDate = null
          onMonumentClick(guideId)
        },
    )
  }
}

@Composable
private fun ActivityGraph(
    calendar: ActivityCalendar,
    selectedDate: LocalDate?,
    onDayClick: (ActivityDay) -> Unit,
) {
  val locale = currentLocale()
  val dayFormatter =
      remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
  val listState = rememberLazyListState()
  KeepNewestWeekInView(listState = listState, newestWeek = calendar.weeks.last().startDate)
  BoxWithConstraints(modifier = Modifier.fillMaxWidth().testTag(C.Tag.profile_activity_graph)) {
    // Each slot is a cell plus its gap and is fully tappable, so taps between cells still land.
    val slot = ((maxWidth - WeekdayLabelWidth) / VISIBLE_WEEKS).coerceIn(MinCellSlot, MaxCellSlot)
    Row {
      WeekdayLabels(slot = slot, locale = locale)
      LazyRow(
          // Reversed so the most recent week starts, and stays, at the right edge.
          reverseLayout = true,
          state = listState,
          modifier = Modifier.weight(1f),
      ) {
        items(calendar.weeks.asReversed(), key = { it.startDate.toEpochDay() }) { week ->
          Column(modifier = Modifier.width(slot)) {
            MonthLabel(week = week, isFirstWeek = week === calendar.weeks.first(), locale = locale)
            week.days.forEach { day ->
              DayCell(
                  day = day,
                  slot = slot,
                  isSelected = day.date == selectedDate,
                  description = dayDescription(day, dayFormatter),
                  onClick = { onDayClick(day) },
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Shows a week that starts while the graph is open, such as after a reload on a Monday, when the
 * user was looking at the newest week; without it the list keeps the previous week in place and the
 * new one stays hidden. A user browsing older weeks is left where they are.
 */
@Composable
private fun KeepNewestWeekInView(listState: LazyListState, newestWeek: LocalDate) {
  val handled = remember { HandledNewestWeek(newestWeek) }
  // A side effect runs after composition but before the list measures the new weeks, so it still
  // sees the position the user was at, and the request is applied in that same measure. The list
  // position read here is not observed, so scrolling does not recompose the graph.
  SideEffect {
    if (handled.week != newestWeek) {
      handled.week = newestWeek
      if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
        listState.requestScrollToItem(0)
      }
    }
  }
}

/** The newest week [KeepNewestWeekInView] last handled, so it acts only when a new one starts. */
private class HandledNewestWeek(var week: LocalDate)

@Composable
private fun WeekdayLabels(slot: Dp, locale: Locale) {
  // A minimum width, so larger fonts widen the column instead of clipping the labels.
  Column(
      modifier =
          Modifier.widthIn(min = WeekdayLabelWidth).clearAndSetSemantics {
            testTag = C.Tag.profile_activity_weekday_labels
          }
  ) {
    // Same height as the month labels so the rows line up with the cells.
    GraphLabel(text = "")
    DayOfWeek.entries.forEach { dayOfWeek ->
      Box(modifier = Modifier.height(slot), contentAlignment = Alignment.CenterStart) {
        if (dayOfWeek in LabelledWeekdays) {
          // Larger fonts may overflow into the unlabelled rows around it instead of being cut.
          GraphLabel(
              text = dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
              modifier = Modifier.wrapContentHeight(unbounded = true),
          )
        }
      }
    }
  }
}

/**
 * Date whose month labels [week], or `null` for no label: the first of a month when the month
 * starts in [week], else the start of the graph's first week when that still falls in the month's
 * first seven days, so the oldest month is named without repeating a label the next week shows.
 */
internal fun monthLabelDate(week: ActivityWeek, isFirstWeek: Boolean): LocalDate? {
  val firstOfMonth = week.days.firstOrNull { it.date.dayOfMonth == 1 }?.date
  return firstOfMonth ?: week.startDate.takeIf { isFirstWeek && it.dayOfMonth <= 7 }
}

/** Labels a week with its month as decided by [monthLabelDate]. */
@Composable
private fun MonthLabel(week: ActivityWeek, isFirstWeek: Boolean, locale: Locale) {
  GraphLabel(
      text =
          monthLabelDate(week, isFirstWeek)
              ?.month
              ?.getDisplayName(TextStyle.SHORT, locale)
              .orEmpty(),
      // Month names are wider than a column; they overflow into the following empty labels.
      modifier =
          Modifier.wrapContentWidth(Alignment.Start, unbounded = true).clearAndSetSemantics {},
  )
}

@Composable
private fun GraphLabel(text: String, modifier: Modifier = Modifier) {
  Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.secondaryText,
      maxLines = 1,
      modifier = modifier,
  )
}

@Composable
private fun DayCell(
    day: ActivityDay,
    slot: Dp,
    isSelected: Boolean,
    description: String,
    onClick: () -> Unit,
) {
  val hasScans = day.scanCount > 0
  val openLabel = stringResource(R.string.profile_activity_open_day)
  Box(
      modifier =
          Modifier.size(slot)
              .testTag(C.Tag.profile_activity_day_prefix + day.date)
              .then(
                  if (hasScans) {
                    Modifier.clickable(
                        onClickLabel = openLabel,
                        role = Role.Button,
                        onClick = onClick,
                    )
                  } else {
                    Modifier
                  }
              )
              // Replaces the semantics of the cell drawing only; the click above is kept.
              .clearAndSetSemantics {
                contentDescription = description
                activityLevel = day.level
                if (hasScans) selected = isSelected
              }
              .padding(CellGap / 2)
              .clip(CellShape)
              .background(MaterialTheme.activityLevelColor(day.level.ordinal))
              .then(
                  if (isSelected) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CellShape)
                  } else {
                    Modifier
                  }
              )
  )
}

@Composable
private fun ActivityLegend(modifier: Modifier) {
  Row(
      modifier = modifier.testTag(C.Tag.profile_activity_legend),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    GraphLabel(text = stringResource(R.string.profile_activity_legend_less))
    ActivityLevel.entries.forEach { level ->
      Box(
          modifier =
              Modifier.size(12.dp)
                  .clip(CellShape)
                  .background(MaterialTheme.activityLevelColor(level.ordinal))
      )
    }
    GraphLabel(text = stringResource(R.string.profile_activity_legend_more))
  }
}

@Composable
private fun dayDescription(day: ActivityDay, formatter: DateTimeFormatter): String {
  val date = formatter.format(day.date)
  return if (day.scanCount == 0) {
    stringResource(R.string.profile_activity_day_no_scans, date)
  } else {
    pluralStringResource(R.plurals.profile_activity_day_scans, day.scanCount, day.scanCount, date)
  }
}

/**
 * Bottom sheet listing the monuments scanned on [day]. It closes through [onDismiss] on swipe,
 * outside tap or back navigation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActivityDaySheet(
    day: ActivityDay,
    onDismiss: () -> Unit,
    onMonumentClick: (guideId: String) -> Unit,
) {
  ModalBottomSheet(
      onDismissRequest = onDismiss,
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
      modifier = Modifier.testTag(C.Tag.profile_activity_sheet),
  ) {
    ActivityDaySheetContent(day = day, onMonumentClick = onMonumentClick)
  }
}

/** Content of [ActivityDaySheet]: the date, the number of scans and one row per monument. */
@Composable
internal fun ActivityDaySheetContent(
    day: ActivityDay,
    onMonumentClick: (guideId: String) -> Unit,
) {
  val locale = currentLocale()
  val dateFormatter =
      remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale) }
  val timeFormatter =
      remember(locale) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale) }
  Column(
      modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
          text = dateFormatter.format(day.date),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.semantics { heading() }.testTag(C.Tag.profile_activity_sheet_title),
      )
      Text(
          text =
              pluralStringResource(
                  R.plurals.profile_activity_sheet_count,
                  day.scanCount,
                  day.scanCount,
              ),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.secondaryText,
          modifier = Modifier.testTag(C.Tag.profile_activity_sheet_count),
      )
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      items(day.guides, key = Guide::id) { guide ->
        ActivityMonumentRow(
            guide = guide,
            time =
                guide.discoveryDate?.let {
                  timeFormatter.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()))
                },
            onClick = { onMonumentClick(guide.id) },
        )
      }
    }
  }
}

@Composable
private fun ActivityMonumentRow(guide: Guide, time: String?, onClick: () -> Unit) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(14.dp))
              .clickable(
                  onClickLabel = stringResource(R.string.profile_activity_open_monument),
                  role = Role.Button,
                  onClick = onClick,
              )
              .testTag(C.Tag.profile_activity_sheet_item_prefix + guide.id)
              .padding(vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    MonumentThumbnail(guide)
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
          text = guide.monumentName,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
      )
      if (time != null) {
        Text(
            text = time,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.secondaryText,
        )
      }
    }
  }
}

@Composable
private fun MonumentThumbnail(guide: Guide) {
  val shape = RoundedCornerShape(12.dp)
  if (guide.photoBytes.isNotEmpty()) {
    SubcomposeAsyncImage(
        model = guide.photoBytes,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier =
            Modifier.size(ThumbnailSize)
                .clip(shape)
                .testTag(C.Tag.profile_activity_sheet_photo_prefix + guide.id),
    )
  } else {
    Surface(
        modifier = Modifier.size(ThumbnailSize),
        shape = shape,
        color = MaterialTheme.softAccentContainer,
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
            imageVector = Icons.Outlined.AccountBalance,
            contentDescription = null,
            tint = MaterialTheme.accentIcon,
        )
      }
    }
  }
}

@Composable private fun currentLocale(): Locale = LocalConfiguration.current.locales[0]
