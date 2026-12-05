// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.espresso.Espresso
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class ActivityGraphCardTest {
  @get:Rule val composeTestRule = createComposeRule()

  // Saturday; Thursday Dec 3 has two scans, Wednesday Dec 2 one, Friday Dec 4 none.
  private val today = LocalDate.of(2026, 12, 5)
  private val zone = ZoneId.systemDefault()
  private val chillon = guide("chillon", "Château de Chillon", LocalDate.of(2026, 12, 3), 9)
  private val jetDeau = guide("jet", "Jet d'Eau", LocalDate.of(2026, 12, 3), 16)
  private val zytglogge = guide("zyt", "Zytglogge", LocalDate.of(2026, 12, 2), 11)
  private val calendar = ActivityCalendar.from(listOf(chillon, jetDeau, zytglogge), today, zone)

  @Test
  fun card_rendersTitleSummaryLegendAndRecentDays() {
    setCard(calendar)

    composeTestRule.onNodeWithTag(C.Tag.profile_activity_card).assertIsDisplayed()
    composeTestRule.onNodeWithText("Activity").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.profile_activity_summary)
        .assertTextEquals("3 scans in the last year")
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_legend).assertIsDisplayed()
    composeTestRule.onNodeWithText("Less").assertIsDisplayed()
    composeTestRule.onNodeWithText("More").assertIsDisplayed()
    composeTestRule.onNodeWithTag(dayTag(today)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(dayTag(LocalDate.of(2026, 11, 30))).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_empty).assertDoesNotExist()
  }

  @Test
  fun emptyCalendar_showsEmptyMessageAndInactiveDays() {
    setCard(ActivityCalendar.from(emptyList(), today, zone))

    composeTestRule
        .onNodeWithTag(C.Tag.profile_activity_empty)
        .assertTextEquals(
            "No scans in the last year yet. Scan a monument to start your activity graph."
        )
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_summary).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(dayTag(today))
        .assertHasNoClickAction()
        .assert(SemanticsMatcher.expectValue(ActivityLevelKey, ActivityLevel.NONE))
  }

  @Test
  fun dayCells_exposeIntensityLevels() {
    // Monday Nov 30 has one scan, Tuesday two, Wednesday three and today five.
    val monday = LocalDate.of(2026, 11, 30)
    val counts = mapOf(1 to ActivityLevel.ONE, 2 to ActivityLevel.TWO, 3 to ActivityLevel.THREE)
    val busy =
        counts.keys.flatMap { count ->
          (1..count).map { guide("d$count-$it", "M", monday.plusDays(count - 1L), it) }
        } + (1..5).map { guide("max-$it", "M", today, it) }

    setCard(ActivityCalendar.from(busy, today, zone))

    counts.forEach { (count, level) ->
      composeTestRule
          .onNodeWithTag(dayTag(monday.plusDays(count - 1L)))
          .assert(SemanticsMatcher.expectValue(ActivityLevelKey, level))
    }
    composeTestRule
        .onNodeWithTag(dayTag(today))
        .assert(SemanticsMatcher.expectValue(ActivityLevelKey, ActivityLevel.FOUR_OR_MORE))
    composeTestRule
        .onNodeWithTag(dayTag(LocalDate.of(2026, 12, 3)))
        .assert(SemanticsMatcher.expectValue(ActivityLevelKey, ActivityLevel.NONE))
  }

  @Test
  fun dayCells_describeDateAndScanCountForTalkBack() {
    setCard(calendar)

    composeTestRule
        .onNodeWithTag(dayTag(LocalDate.of(2026, 12, 3)))
        .assertContentDescriptionEquals("Thursday, December 3, 2026, 2 scans")
        .assertHasClickAction()
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        .assert(
            SemanticsMatcher("has open label") {
              it.config[SemanticsActions.OnClick].label == "Show monuments"
            }
        )
    composeTestRule
        .onNodeWithTag(dayTag(LocalDate.of(2026, 12, 2)))
        .assertContentDescriptionEquals("Wednesday, December 2, 2026, 1 scan")
    composeTestRule
        .onNodeWithTag(dayTag(LocalDate.of(2026, 12, 4)))
        .assertContentDescriptionEquals("Friday, December 4, 2026, no scans")
  }

  @Test
  fun tappingActiveDay_selectsItAndOpensSheetWithItsMonuments() {
    setCard(calendar)
    val day = composeTestRule.onNodeWithTag(dayTag(LocalDate.of(2026, 12, 3)))
    day.assertIsNotSelected()

    day.performClick()

    day.assertIsSelected()
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_sheet).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.profile_activity_sheet_title)
        .assertTextEquals("December 3, 2026")
    composeTestRule
        .onNodeWithTag(C.Tag.profile_activity_sheet_count)
        .assertTextEquals("2 monuments scanned")
    composeTestRule.onNodeWithTag(itemTag(chillon)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(itemTag(jetDeau)).assertIsDisplayed()
    composeTestRule.onNodeWithText("Château de Chillon").assertIsDisplayed()
    composeTestRule.onNodeWithTag(itemTag(zytglogge)).assertDoesNotExist()
  }

  @Test
  fun tappingEmptyDay_opensNothing() {
    setCard(calendar)

    composeTestRule.onNodeWithTag(dayTag(LocalDate.of(2026, 12, 4))).performClick()

    composeTestRule.onNodeWithTag(C.Tag.profile_activity_sheet).assertDoesNotExist()
  }

  @Test
  fun backNavigation_closesSheetAndClearsSelection() {
    setCard(calendar)
    val day = composeTestRule.onNodeWithTag(dayTag(LocalDate.of(2026, 12, 3)))
    day.performClick()
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_sheet).assertIsDisplayed()

    Espresso.pressBack()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.profile_activity_sheet).assertDoesNotExist()
    day.assertIsNotSelected()
  }

  @Test
  fun monumentClick_closesSheetAndReportsGuideId() {
    val clicked = mutableListOf<String>()
    setCard(calendar, onMonumentClick = { clicked += it })
    composeTestRule.onNodeWithTag(dayTag(LocalDate.of(2026, 12, 2))).performClick()

    composeTestRule.onNodeWithTag(itemTag(zytglogge)).assertHasClickAction().performClick()

    assertEquals(listOf("zyt"), clicked)
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_sheet).assertDoesNotExist()
  }

  @Test
  fun newWeekAfterReload_isShownWhenNewestWeekWasInView() {
    var shown by mutableStateOf(calendar)
    composeTestRule.setContent {
      SampleAppTheme { ActivityGraphCard(calendar = shown, onMonumentClick = {}) }
    }
    composeTestRule.onNodeWithTag(dayTag(today)).assertIsDisplayed()

    val monday = LocalDate.of(2026, 12, 7)
    shown = ActivityCalendar.from(listOf(chillon), monday, zone)

    composeTestRule.onNodeWithTag(dayTag(monday)).assertIsDisplayed()
  }

  @Test
  fun reload_keepsUserBrowsingOlderWeeksInPlace() {
    var shown by mutableStateOf(calendar)
    composeTestRule.setContent {
      SampleAppTheme { ActivityGraphCard(calendar = shown, onMonumentClick = {}) }
    }
    val olderDay = LocalDate.of(2026, 3, 2)
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag(dayTag(olderDay)))
    composeTestRule.onNodeWithTag(dayTag(today)).assertIsNotDisplayed()

    // Same window with more scans, then a new week starting.
    shown =
        ActivityCalendar.from(
            listOf(chillon, jetDeau, zytglogge, guide("lavaux", "Lavaux", today, 10)),
            today,
            zone,
        )
    composeTestRule.onNodeWithTag(dayTag(olderDay)).assertIsDisplayed()
    shown = ActivityCalendar.from(listOf(chillon), LocalDate.of(2026, 12, 7), zone)

    composeTestRule.onNodeWithTag(dayTag(olderDay)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(dayTag(today)).assertIsNotDisplayed()
  }

  @Test
  fun reloadRemovingSelectedDayScans_closesSheetAndClearsSelection() {
    var shown by mutableStateOf(calendar)
    composeTestRule.setContent {
      SampleAppTheme { ActivityGraphCard(calendar = shown, onMonumentClick = {}) }
    }
    val day = composeTestRule.onNodeWithTag(dayTag(LocalDate.of(2026, 12, 3)))
    day.performClick()
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_sheet).assertIsDisplayed()

    // Both monuments of Thursday were deleted elsewhere; only Wednesday's scan is left.
    shown = ActivityCalendar.from(listOf(zytglogge), today, zone)

    composeTestRule.onNodeWithTag(C.Tag.profile_activity_sheet).assertDoesNotExist()
    day.assertHasNoClickAction()
  }

  @Test
  fun reloadMovingSelectedDayOutOfCalendar_closesSheet() {
    var shown by mutableStateOf(calendar)
    composeTestRule.setContent {
      SampleAppTheme { ActivityGraphCard(calendar = shown, onMonumentClick = {}) }
    }
    composeTestRule.onNodeWithTag(dayTag(LocalDate.of(2026, 12, 3))).performClick()
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_sheet).assertIsDisplayed()

    // More than a year later, December 3 has left the graph's window.
    val nextYear = LocalDate.of(2027, 12, 20)
    shown = ActivityCalendar.from(listOf(chillon, jetDeau), nextYear, zone)

    composeTestRule.onNodeWithTag(C.Tag.profile_activity_sheet).assertDoesNotExist()
    composeTestRule.onNodeWithTag(dayTag(LocalDate.of(2026, 12, 3))).assertDoesNotExist()
  }

  @Test
  fun reload_keepsSlightlyScrolledGraphInPlace() {
    var shown by mutableStateOf(calendar)
    composeTestRule.setContent {
      SampleAppTheme { ActivityGraphCard(calendar = shown, onMonumentClick = {}) }
    }
    // Drag slowly by less than one column: the newest week stays first but is partly scrolled.
    composeTestRule.onNode(hasScrollAction()).performTouchInput {
      swipe(start = center, end = center.copy(x = center.x + 56f), durationMillis = 1_000)
    }
    composeTestRule.onNodeWithTag(dayTag(today)).assertIsDisplayed()

    val monday = LocalDate.of(2026, 12, 7)
    shown = ActivityCalendar.from(listOf(chillon), monday, zone)

    composeTestRule.onNodeWithTag(dayTag(today)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(dayTag(monday)).assertIsNotDisplayed()
  }

  @Test
  fun sheet_showsPhotoOnlyForMonumentsWithOne() {
    val withPhoto = guide("photo", "Lavaux", today, 10).copy(photoBytes = byteArrayOf(1, 2, 3))
    val withoutPhoto = guide("plain", "Zytglogge", today, 12)
    setSheet(ActivityDay(today, listOf(withPhoto, withoutPhoto)))

    composeTestRule.onNodeWithTag(photoTag(withPhoto), useUnmergedTree = true).assertExists()
    composeTestRule.onNodeWithTag(itemTag(withoutPhoto)).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(photoTag(withoutPhoto), useUnmergedTree = true)
        .assertDoesNotExist()
  }

  @Test
  fun sheet_showsScanTimeOnlyWhenTheMonumentHasOne() {
    val timed = guide("timed", "Zytglogge", today, 11)
    val untimed = guide("untimed", "Lavaux", today, 12).copy(discoveryDate = null)
    setSheet(ActivityDay(today, listOf(timed, untimed)))

    val time =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(Locale.US)
            .format(today.atTime(11, 0))
    composeTestRule.onNodeWithTag(itemTag(timed)).assertTextEquals("Zytglogge", time)
    composeTestRule.onNodeWithTag(itemTag(untimed)).assertTextEquals("Lavaux")
  }

  @Test
  fun section_appliesModifierToCard() {
    composeTestRule.setContent {
      SampleAppTheme {
        ProfileOverviewActivitySection(
            uiState = ProfileOverviewUiState(hasLoaded = true, activity = calendar),
            onMonumentClick = {},
            modifier = Modifier.width(300.dp),
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.profile_activity_card).assertWidthIsEqualTo(300.dp)
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun weekdayLabels_keepTheirWidthAtTheDefaultFontScale() {
    setCard(calendar, fontScale = 1f)

    composeTestRule.onNodeWithTag(C.Tag.profile_activity_weekday_labels).assertWidthIsEqualTo(32.dp)
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun weekdayLabels_widenInsteadOfClippingAtALargeFontScale() {
    setCard(calendar, fontScale = 2f)

    val width =
        composeTestRule
            .onNodeWithTag(C.Tag.profile_activity_weekday_labels)
            .getUnclippedBoundsInRoot()
            .width
    assertTrue("weekday labels are $width wide", width > 32.dp)
  }

  @Test
  fun section_showsCardOnlyOnceOverviewHasLoaded() {
    var state by mutableStateOf(ProfileOverviewUiState(isLoading = true))
    composeTestRule.setContent {
      SampleAppTheme { ProfileOverviewActivitySection(uiState = state, onMonumentClick = {}) }
    }
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_card).assertDoesNotExist()

    state = ProfileOverviewUiState(hasLoaded = true, activity = calendar)

    composeTestRule.onNodeWithTag(C.Tag.profile_activity_card).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun card_isTranslatedInFrench() {
    setCard(calendar)

    composeTestRule.onNodeWithText("Activité").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.profile_activity_summary)
        .assertTextEquals("3 scans au cours de la dernière année")
    composeTestRule.onNodeWithText("Moins").assertIsDisplayed()
  }

  private fun setCard(
      calendar: ActivityCalendar,
      onMonumentClick: (String) -> Unit = {},
      fontScale: Float? = null,
  ) {
    composeTestRule.setContent {
      val density = LocalDensity.current
      CompositionLocalProvider(
          LocalDensity provides Density(density.density, fontScale ?: density.fontScale)
      ) {
        SampleAppTheme { ActivityGraphCard(calendar = calendar, onMonumentClick = onMonumentClick) }
      }
    }
  }

  private fun setSheet(day: ActivityDay) {
    composeTestRule.setContent {
      SampleAppTheme { ActivityDaySheetContent(day = day, onMonumentClick = {}) }
    }
  }

  private fun photoTag(guide: Guide) = C.Tag.profile_activity_sheet_photo_prefix + guide.id

  private fun dayTag(date: LocalDate) = C.Tag.profile_activity_day_prefix + date

  private fun itemTag(guide: Guide) = C.Tag.profile_activity_sheet_item_prefix + guide.id

  private fun guide(id: String, name: String, date: LocalDate, hour: Int): Guide =
      Guide(
          id = id,
          photoBytes = ByteArray(0),
          monumentName = name,
          confidence = 0.9,
          history = "History",
          facts = emptyList(),
          culture = "Culture",
          discoveryDate =
              date.atTime(LocalTime.of(hour, 0)).atZone(zone).toInstant().toEpochMilli(),
      )
}
