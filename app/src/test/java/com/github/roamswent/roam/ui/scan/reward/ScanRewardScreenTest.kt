// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.scan.reward

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.leaderboard.LeaderboardEntry
import com.github.roamswent.roam.model.xp.LeaderboardMove
import com.github.roamswent.roam.model.xp.ScanReward
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScanRewardScreenTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val badge =
      requireNotNull(AchievementCatalog.findById(AchievementCatalog.ID_FIRST_DISCOVERY))
  private val move =
      LeaderboardMove(
          userUid = "me",
          before =
              listOf(
                  LeaderboardEntry("ada", "Ada", 42, rank = 1, level = 4),
                  LeaderboardEntry("grace", "Grace", 5, rank = 2, level = 3),
                  LeaderboardEntry("me", "Victor", 5, rank = 3, level = 3),
              ),
          after =
              listOf(
                  LeaderboardEntry("ada", "Ada", 42, rank = 1, level = 4),
                  LeaderboardEntry("me", "Victor", 6, rank = 2, level = 3),
                  LeaderboardEntry("grace", "Grace", 5, rank = 3, level = 3),
              ),
      )

  private var continued = 0

  private fun show(reward: ScanReward, animate: Boolean = true) {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        ScanRewardScreen(
            reward = reward,
            monumentName = "Panthéon",
            image = ColorPainter(Color.Transparent),
            onContinue = { continued++ },
            animate = animate,
        )
      }
    }
  }

  @Test
  fun continueAppearsOnlyOnceTheAnimationEnds() {
    composeTestRule.mainClock.autoAdvance = false
    show(ScanReward(330, 120, listOf(badge), move))

    composeTestRule.mainClock.advanceTimeBy(100)
    composeTestRule.onNodeWithTag(C.Tag.scan_reward_continue).assertDoesNotExist()

    composeTestRule.mainClock.advanceTimeBy(10_000)
    composeTestRule.onNodeWithTag(C.Tag.scan_reward_continue).assertIsDisplayed()
  }

  @Test
  fun tapSkipsToTheEndAndContinueOpensTheGuide() {
    composeTestRule.mainClock.autoAdvance = false
    show(ScanReward(330, 120, listOf(badge), move))
    composeTestRule.mainClock.advanceTimeBy(100)

    composeTestRule.onNodeWithTag(C.Tag.scan_reward_screen).performClick()
    composeTestRule.mainClock.advanceTimeBy(100)

    composeTestRule.onNodeWithTag(C.Tag.scan_reward_continue).assertIsDisplayed().performClick()
    assertEquals(1, continued)
  }

  @Test
  fun fullRewardShowsXpBadgeAndLeaderboard() {
    show(ScanReward(330, 120, listOf(badge), move), animate = false)

    composeTestRule
        .onNodeWithTag(C.Tag.scan_reward_xp_gained)
        .assertIsDisplayed()
        .assertTextEquals("+120 XP")
    composeTestRule.onNodeWithText("Panthéon discovered!").assertIsDisplayed()
    composeTestRule.onNodeWithText("+20 discovery · +100 badge").assertIsDisplayed()
    composeTestRule.onNodeWithText("450 / 600 XP · 150 XP to Level 4").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.scan_reward_badge).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.scan_reward_leaderboard).assertIsDisplayed()
    composeTestRule.onNodeWithText("You moved up 1 place").assertIsDisplayed()
  }

  @Test
  fun xpOnlyRewardLeavesBadgeAndLeaderboardOut() {
    show(ScanReward(330, 20), animate = false)

    composeTestRule.onNodeWithText("+20 discovery").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.scan_reward_badge).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.scan_reward_leaderboard).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.scan_reward_level_up).assertDoesNotExist()
  }

  @Test
  fun levelUpShowsTheNewLevel() {
    show(ScanReward(200, 120, listOf(badge)), animate = false)

    composeTestRule.onNodeWithTag(C.Tag.scan_reward_level_up).assertIsDisplayed()
    composeTestRule.onNodeWithText("Level 3").assertIsDisplayed()
    composeTestRule.onNodeWithText("320 / 600 XP · 280 XP to Level 4").assertIsDisplayed()
  }

  @Test
  fun badgeOnlyRewardShowsItsBreakdown() {
    show(ScanReward(330, 100, listOf(badge)), animate = false)

    composeTestRule.onNodeWithText("+100 badge").assertIsDisplayed()
  }

  @Test
  fun animatedLevelUpPlaysToTheEnd() {
    composeTestRule.mainClock.autoAdvance = false
    show(ScanReward(200, 120, listOf(badge), move))

    composeTestRule.mainClock.advanceTimeBy(10_000)

    composeTestRule.onNodeWithTag(C.Tag.scan_reward_level_up).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.scan_reward_continue).assertIsDisplayed()
  }

  @Test
  fun tapAfterTheEndKeepsTheEndState() {
    show(ScanReward(330, 20), animate = false)

    composeTestRule.onNodeWithTag(C.Tag.scan_reward_screen).performClick()

    composeTestRule.onNodeWithTag(C.Tag.scan_reward_continue).assertIsDisplayed()
  }

  @Test
  fun systemAnimationSettingIsReadByDefault() {
    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = true, dynamicColor = false) {
        ScanRewardScreen(
            reward = ScanReward(330, 20),
            monumentName = "Panthéon",
            image = ColorPainter(Color.Transparent),
            onContinue = {},
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(10_000)
    composeTestRule.onNodeWithTag(C.Tag.scan_reward_continue).assertIsDisplayed()
  }

  @Test
  fun previewsRenderEveryVariant() {
    composeTestRule.setContent {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        Box(Modifier.height(844.dp)) { ScanRewardFullLightPreview() }
        Box(Modifier.height(844.dp)) { ScanRewardFullDarkPreview() }
        Box(Modifier.height(844.dp)) { ScanRewardLevelUpLightPreview() }
        Box(Modifier.height(844.dp)) { ScanRewardXpOnlyDarkPreview() }
      }
    }

    composeTestRule.onAllNodesWithTag(C.Tag.scan_reward_screen).assertCountEquals(4)
  }
}
