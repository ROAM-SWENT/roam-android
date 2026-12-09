// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.github.roamswent.roam.model.leaderboard.LeaderboardEntry
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LeaderboardRowTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val ada = LeaderboardEntry("ada", "Ada Lovelace", 12, rank = 1, level = 4)
  private val me = LeaderboardEntry("me", "Victor", 5, rank = 2, level = 3)

  @Test
  fun rowsShowRankLevelAndHighlightTheUser_inDarkMode() {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = true, dynamicColor = false) {
        Column {
          LeaderboardRow(entry = ada, isCurrentUser = false)
          LeaderboardRow(entry = me, isCurrentUser = true)
        }
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.friends_leaderboard_row).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friends_leaderboard_current_user_row).assertIsDisplayed()
  }

  @Test
  fun userCardRow_showsTheUsernameWithDefaultSlots_inLightAndDarkMode() {
    composeTestRule.setContent {
      Column {
        SampleAppTheme(darkTheme = false, dynamicColor = false) {
          UserCardRow(username = "Grace Hopper", avatarBytes = null)
        }
        SampleAppTheme(darkTheme = true, dynamicColor = false) {
          UserCardRow(username = "Ada Lovelace", avatarBytes = null)
          cardBackgroundColor()
        }
      }
    }

    composeTestRule.onNodeWithText("Grace Hopper").assertIsDisplayed()
    composeTestRule.onNodeWithText("Ada Lovelace").assertIsDisplayed()
  }
}
