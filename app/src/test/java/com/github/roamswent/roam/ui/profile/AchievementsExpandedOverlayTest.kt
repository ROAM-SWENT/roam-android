// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.profile

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.achievement.AchievementProgress
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class AchievementsExpandedOverlayTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val defsById = AchievementCatalog.all.associateBy { it.id }

  private fun progressFor(
      id: String,
      currentCount: Int,
      unlockedAtMillis: Long? = null,
  ): AchievementProgress =
      AchievementProgress(
          definition = defsById.getValue(id),
          currentCount = currentCount,
          unlockedAtMillis = unlockedAtMillis,
      )

  private fun mixedAchievements(): List<AchievementProgress> =
      listOf(
          // Obtained: older first in input, should sort newest-first (first_share before
          // first_discovery)
          progressFor(
              id = AchievementCatalog.ID_FIRST_DISCOVERY,
              currentCount = 1,
              unlockedAtMillis = 1_700_000_000_000L,
          ),
          progressFor(
              id = AchievementCatalog.ID_FIRST_SHARE,
              currentCount = 1,
              unlockedAtMillis = 1_710_000_000_000L,
          ),
          // In progress: lower ratio first in input, should sort 4/5 -> 2/3 -> 1/10
          progressFor(id = AchievementCatalog.ID_MONUMENTS_10, currentCount = 1),
          progressFor(id = AchievementCatalog.ID_CITIES_3, currentCount = 2),
          progressFor(id = AchievementCatalog.ID_MONUMENTS_5, currentCount = 4),
      )

  private fun renderOverlay(
      achievements: List<AchievementProgress>,
      darkTheme: Boolean = false,
      modifier: Modifier? = null,
      onDismiss: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = darkTheme) {
        if (modifier == null) {
          AchievementsExpandedOverlay(achievements = achievements, onDismiss = onDismiss)
        } else {
          AchievementsExpandedOverlay(
              achievements = achievements,
              onDismiss = onDismiss,
              modifier = modifier,
          )
        }
      }
    }
  }

  private fun scrollListToTag(tag: String) {
    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_overlay_list)
        .performScrollToNode(hasTestTag(tag))
  }

  @Test
  fun populatedState_displaysHeadersDatesRatiosAndSortedOrderInLightTheme() {
    val achievements = mixedAchievements()
    val expectedDateOlder =
        DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault())
            .format(Date(1_700_000_000_000L))
    val expectedDateNewer =
        DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault())
            .format(Date(1_710_000_000_000L))

    renderOverlay(achievements = achievements, darkTheme = false)

    composeTestRule.onNodeWithTag(C.Tag.profile_achievements_overlay_card).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_overlay_title)
        .assertIsDisplayed()
        .assertTextEquals("Achievements · 2 / 5")
    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_obtained_header)
        .assertIsDisplayed()
        .assertTextEquals("Obtained (2)")
    composeTestRule
        .onAllNodesWithTag(C.Tag.profile_achievements_obtained_empty)
        .assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_achievements_all_unlocked).assertCountEquals(0)

    val newerTag =
        C.Tag.profile_achievement_obtained_item_prefix + AchievementCatalog.ID_FIRST_SHARE
    val olderTag =
        C.Tag.profile_achievement_obtained_item_prefix + AchievementCatalog.ID_FIRST_DISCOVERY
    composeTestRule
        .onNodeWithTag(newerTag, useUnmergedTree = true)
        .assertIsDisplayed()
        .assert(hasAnyDescendant(hasText("Unlocked $expectedDateNewer")))
    composeTestRule
        .onNodeWithTag(olderTag, useUnmergedTree = true)
        .assertIsDisplayed()
        .assert(hasAnyDescendant(hasText("Unlocked $expectedDateOlder")))

    val newerTop = composeTestRule.onNodeWithTag(newerTag).getBoundsInRoot().top
    val olderTop = composeTestRule.onNodeWithTag(olderTag).getBoundsInRoot().top
    assertTrue("Expected newer obtained achievement above older one", newerTop < olderTop)

    scrollListToTag(C.Tag.profile_achievements_in_progress_header)
    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_in_progress_header)
        .assertIsDisplayed()
        .assertTextEquals("In progress (3)")

    val firstInProgressTag =
        C.Tag.profile_achievement_in_progress_item_prefix + AchievementCatalog.ID_MONUMENTS_5
    val secondInProgressTag =
        C.Tag.profile_achievement_in_progress_item_prefix + AchievementCatalog.ID_CITIES_3
    val thirdInProgressTag =
        C.Tag.profile_achievement_in_progress_item_prefix + AchievementCatalog.ID_MONUMENTS_10

    scrollListToTag(firstInProgressTag)
    composeTestRule
        .onNodeWithTag(firstInProgressTag, useUnmergedTree = true)
        .assertIsDisplayed()
        .assert(hasAnyDescendant(hasText("4 / 5")))

    scrollListToTag(secondInProgressTag)
    composeTestRule
        .onNodeWithTag(secondInProgressTag, useUnmergedTree = true)
        .assertIsDisplayed()
        .assert(hasAnyDescendant(hasText("2 / 3")))

    scrollListToTag(thirdInProgressTag)
    composeTestRule
        .onNodeWithTag(thirdInProgressTag, useUnmergedTree = true)
        .assertIsDisplayed()
        .assert(hasAnyDescendant(hasText("1 / 10")))

    val firstTop = composeTestRule.onNodeWithTag(firstInProgressTag).getBoundsInRoot().top
    val secondTop = composeTestRule.onNodeWithTag(secondInProgressTag).getBoundsInRoot().top
    val thirdTop = composeTestRule.onNodeWithTag(thirdInProgressTag).getBoundsInRoot().top
    assertTrue("Expected 4/5 above 2/3", firstTop < secondTop)
    assertTrue("Expected 2/3 above 1/10", secondTop < thirdTop)
  }

  @Test
  fun populatedState_rendersObtainedInProgressAndDividersInDarkTheme() {
    renderOverlay(
        achievements = mixedAchievements(),
        darkTheme = true,
        modifier = Modifier.padding(2.dp),
    )

    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_overlay_title)
        .assertIsDisplayed()
        .assertTextEquals("Achievements · 2 / 5")
    composeTestRule
        .onNodeWithTag(
            C.Tag.profile_achievement_obtained_item_prefix + AchievementCatalog.ID_FIRST_SHARE
        )
        .assertIsDisplayed()
    val inProgressTag =
        C.Tag.profile_achievement_in_progress_item_prefix + AchievementCatalog.ID_MONUMENTS_5
    scrollListToTag(inProgressTag)
    composeTestRule.onNodeWithTag(inProgressTag).assertIsDisplayed()
  }

  @Test
  fun emptyObtainedState_displaysEmptyMessageAndAllInProgressItems() {
    val lockedOnly =
        listOf(
            progressFor(id = AchievementCatalog.ID_MONUMENTS_5, currentCount = 2),
            progressFor(id = AchievementCatalog.ID_CITIES_3, currentCount = 1),
        )

    renderOverlay(achievements = lockedOnly)

    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_overlay_title)
        .assertTextEquals("Achievements · 0 / 2")
    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_obtained_header)
        .assertTextEquals("Obtained (0)")
    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_obtained_empty)
        .assertIsDisplayed()
        .assertTextEquals("No achievements unlocked yet.")
    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_in_progress_header)
        .assertTextEquals("In progress (2)")
    composeTestRule
        .onNodeWithTag(
            C.Tag.profile_achievement_in_progress_item_prefix + AchievementCatalog.ID_MONUMENTS_5
        )
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(
            C.Tag.profile_achievement_in_progress_item_prefix + AchievementCatalog.ID_CITIES_3
        )
        .assertIsDisplayed()
  }

  @Test
  fun allUnlockedState_displaysObtainedItemsAndAllUnlockedMessage() {
    val unlockedOnly =
        listOf(
            progressFor(
                id = AchievementCatalog.ID_FIRST_DISCOVERY,
                currentCount = 1,
                unlockedAtMillis = 1_700_000_000_000L,
            ),
            progressFor(
                id = AchievementCatalog.ID_FIRST_FRIEND,
                currentCount = 1,
                unlockedAtMillis = 1_720_000_000_000L,
            ),
        )

    renderOverlay(achievements = unlockedOnly)

    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_overlay_title)
        .assertTextEquals("Achievements · 2 / 2")
    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_obtained_header)
        .assertTextEquals("Obtained (2)")
    composeTestRule
        .onNodeWithTag(
            C.Tag.profile_achievement_obtained_item_prefix + AchievementCatalog.ID_FIRST_FRIEND
        )
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(
            C.Tag.profile_achievement_obtained_item_prefix + AchievementCatalog.ID_FIRST_DISCOVERY
        )
        .assertIsDisplayed()
    scrollListToTag(C.Tag.profile_achievements_all_unlocked)
    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_in_progress_header)
        .assertTextEquals("In progress (0)")
    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_all_unlocked)
        .assertIsDisplayed()
        .assertTextEquals("All achievements unlocked!")
  }

  @Test
  fun dismissalPaths_closeButtonScrimAndSystemBackInvokeOnDismiss() {
    var dismissCount = 0
    renderOverlay(achievements = mixedAchievements(), onDismiss = { dismissCount++ })

    composeTestRule.onNodeWithTag(C.Tag.profile_achievements_overlay_close).performClick()
    assertEquals(1, dismissCount)

    composeTestRule.onNodeWithTag(C.Tag.profile_achievements_overlay_scrim).performTouchInput {
      click(Offset(2f, 2f))
    }
    assertEquals(2, dismissCount)

    composeTestRule.runOnIdle { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
    assertEquals(3, dismissCount)
  }

  @Test
  fun tappingNonInteractiveOverlayContent_doesNotDismissOrExposeClickAction() {
    var dismissCount = 0
    renderOverlay(achievements = mixedAchievements(), onDismiss = { dismissCount++ })

    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_overlay_card)
        .assertIsDisplayed()
        .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))

    composeTestRule.onNodeWithTag(C.Tag.profile_achievements_overlay_title).performClick()
    composeTestRule.onNodeWithTag(C.Tag.profile_achievements_obtained_header).performClick()

    assertEquals(0, dismissCount)
    composeTestRule.onNodeWithTag(C.Tag.profile_achievements_overlay_card).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun frenchLocale_rendersLocalizedHeadersAndUnlockDate() {
    val timestampMillis = 1_700_000_000_000L
    val expectedDate =
        DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.FRENCH).format(Date(timestampMillis))
    val achievements =
        listOf(
            progressFor(
                id = AchievementCatalog.ID_FIRST_DISCOVERY,
                currentCount = 1,
                unlockedAtMillis = timestampMillis,
            ),
            progressFor(id = AchievementCatalog.ID_MONUMENTS_5, currentCount = 3),
        )

    renderOverlay(achievements = achievements)

    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_overlay_title)
        .assertIsDisplayed()
        .assertTextEquals("Succès · 1 / 2")
    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_obtained_header)
        .assertIsDisplayed()
        .assertTextEquals("Obtenus (1)")
    composeTestRule
        .onNodeWithTag(
            C.Tag.profile_achievement_obtained_item_prefix + AchievementCatalog.ID_FIRST_DISCOVERY,
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
        .assert(hasAnyDescendant(hasText("Débloqué le $expectedDate")))
    composeTestRule
        .onNodeWithTag(C.Tag.profile_achievements_in_progress_header)
        .assertIsDisplayed()
        .assertTextEquals("En cours (1)")
  }
}
