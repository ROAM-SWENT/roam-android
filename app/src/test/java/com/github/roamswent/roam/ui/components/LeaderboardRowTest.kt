// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Mistral Vibe <vibe@mistral.ai>

package com.github.roamswent.roam.ui.components

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.github.roamswent.roam.model.leaderboard.LeaderboardEntry
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import java.io.ByteArrayOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class LeaderboardRowTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val ada = LeaderboardEntry("ada", "Ada Lovelace", 12, rank = 1, level = 4)
  private val me = LeaderboardEntry("me", "Victor", 5, rank = 2, level = 3)

  /** Encodes a small solid PNG so the avatar decodes in the Robolectric native graphics mode. */
  private fun encodedPng(): ByteArray {
    val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(android.graphics.Color.RED)
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    bitmap.recycle()
    return out.toByteArray()
  }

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

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun rowWithAvatarBytesShowsDecodedAvatarInsteadOfInitial() {
    val entry = LeaderboardEntry("bob", "Bobby", 3, rank = 1, level = 2, avatarBytes = encodedPng())

    composeTestRule.setContent {
      SampleAppTheme { LeaderboardRow(entry = entry, isCurrentUser = false) }
    }

    composeTestRule.onNodeWithText("Bobby").assertIsDisplayed()
    composeTestRule.onNodeWithText("B").assertDoesNotExist()
  }

  @Test
  fun rowWithoutAvatarBytesFallsBackToInitial() {
    val entry = LeaderboardEntry("bob", "Bobby", 3, rank = 1, level = 2, avatarBytes = null)

    composeTestRule.setContent {
      SampleAppTheme { LeaderboardRow(entry = entry, isCurrentUser = false) }
    }

    composeTestRule.onNodeWithText("Bobby").assertIsDisplayed()
    composeTestRule.onNodeWithText("B").assertIsDisplayed()
  }
}
