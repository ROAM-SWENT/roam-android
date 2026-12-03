/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.profile

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FriendProfileScreenTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Test
  fun showsFriendProfileTitleAndBackButton() {
    var backClicks = 0
    composeTestRule.setContent {
      SampleAppTheme { FriendProfileScreen(friendName = "Alice", onBackClick = { backClicks++ }) }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.friend_profile_title)
        .assertIsDisplayed()
        .assertTextEquals("Alice's profile")
    composeTestRule
        .onNodeWithTag(C.Tag.friend_profile_back_button)
        .assertIsDisplayed()
        .assertContentDescriptionEquals("Back")
        .performClick()

    assertEquals(1, backClicks)
  }

  @Test
  fun showsProfileCardAndStatsAndHidesMissingLevel() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            stats = FriendProfileStats(monumentsScanned = 12, citiesVisited = 4, friendsCount = 8),
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_header_card).assertIsDisplayed()
    composeTestRule.onNodeWithText("Alice").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.friend_profile_level).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_stats).assertIsDisplayed()
    composeTestRule.onNodeWithText("12").assertIsDisplayed()
    composeTestRule.onNodeWithText("4").assertIsDisplayed()
    composeTestRule.onNodeWithText("8").assertIsDisplayed()
  }

  @Test
  fun showsLevelWhenProvided() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            level = FriendProfileLevel(number = 3, name = "Explorer"),
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_level).assertTextEquals("Level 3 · Explorer")
  }

  @Test
  fun centersEmptyShowcaseMessage() {
    composeTestRule.setContent {
      SampleAppTheme { FriendProfileScreen(friendName = "Alice", onBackClick = {}) }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.friend_profile_showcase_empty)
        .assertIsDisplayed()
        .assertTextEquals("No discoveries to show yet.")
  }

  @Test
  fun showsShowcaseItemsAndReportsActions() {
    val item =
        FriendShowcaseItem(
            "eiffel",
            "Eiffel Tower",
            "Paris, France",
            photoReference = "https://example.com/eiffel.jpg",
        )
    var readItem: FriendShowcaseItem? = null
    var wishlistedItem: FriendShowcaseItem? = null
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            showcase = listOf(item),
            onReadGuide = { readItem = it },
            onWishlistClick = { wishlistedItem = it },
            onBackClick = {},
        )
      }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.friend_profile_showcase_title)
        .assertTextEquals("Monument showcase")
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_showcase_card).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_showcase_photo).assertIsDisplayed()
    composeTestRule.onNodeWithText("Eiffel Tower").assertIsDisplayed()
    composeTestRule.onNodeWithText("Paris, France").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_read_guide).performClick()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_wishlist_button).performClick()

    assertEquals(item, readItem)
    assertEquals(item, wishlistedItem)
  }

  @Test
  fun rendersShowcasePhotoBytesWithoutNeedingAStoredReference() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            showcase =
                listOf(
                    FriendShowcaseItem(
                        "guide",
                        "Tower",
                        "Geneva, Switzerland",
                        photoBytes = byteArrayOf(),
                    )
                ),
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_showcase_photo).assertIsDisplayed()
  }

  @Test
  fun showsPrivateMessageInsteadOfReadGuideAction() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            showcase =
                listOf(
                    FriendShowcaseItem(
                        "private-guide",
                        "Statue of Liberty",
                        "New York, United States",
                        isPrivate = true,
                    )
                ),
            onReadGuide = { error("Private guides must not be opened") },
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithText("This guide is private").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.friend_profile_read_guide).assertCountEquals(0)
  }

  @Test
  fun rendersPopulatedPreview() {
    composeTestRule.setContent { FriendProfileScreenPreview() }

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_screen).assertIsDisplayed()
    composeTestRule.onNodeWithText("Alice's profile").assertIsDisplayed()
    composeTestRule.onNodeWithText("Monument showcase").assertIsDisplayed()
  }
}
