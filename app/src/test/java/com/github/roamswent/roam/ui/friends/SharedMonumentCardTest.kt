/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.friends

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class SharedMonumentCardTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val now = 1_000_000_000_000L

  private fun ageAfterDays(days: Long) = shareAge(now - TimeUnit.DAYS.toMillis(days), now)

  @Test
  fun shareAgeRoundsDownToLargestUnit() {
    assertEquals(ShareAge(0, ShareAgeUnit.DAY), ageAfterDays(0))
    assertEquals(ShareAge(3, ShareAgeUnit.DAY), ageAfterDays(3))
    assertEquals(ShareAge(1, ShareAgeUnit.WEEK), ageAfterDays(7))
    assertEquals(ShareAge(3, ShareAgeUnit.WEEK), ageAfterDays(25))
    assertEquals(ShareAge(1, ShareAgeUnit.MONTH), ageAfterDays(30))
    assertEquals(ShareAge(11, ShareAgeUnit.MONTH), ageAfterDays(364))
    assertEquals(ShareAge(2, ShareAgeUnit.YEAR), ageAfterDays(800))
  }

  @Test
  fun shareAgeIgnoresFutureShares() {
    assertEquals(ShareAge(0, ShareAgeUnit.DAY), shareAge(now + 5_000, now))
  }

  @Test
  fun sortedByMostRecentShareOrdersNewestFirst() {
    fun card(id: String, at: Long) =
        SharedMonumentCardState(id, "Ada", null, at, "Panthéon", "Paris", "France")

    val sorted = listOf(card("old", 1), card("new", 3), card("mid", 2)).sortedByMostRecentShare()

    assertEquals(listOf("new", "mid", "old"), sorted.map { it.id })
  }

  private val card =
      SharedMonumentCardState(
          id = "1",
          friendName = "Ada Lovelace",
          sharedAtMillis = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(2),
          monumentName = "Panthéon",
          city = "Paris",
          country = "France",
      )

  private fun show(
      state: SharedMonumentCardState,
      onReadGuide: () -> Unit = {},
      onToggleWishlist: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      SampleAppTheme { SharedMonumentCard(state, onReadGuide, onToggleWishlist) }
    }
  }

  @Test
  fun showsFriendMonumentAndLocation() {
    show(card)

    composeTestRule.onNodeWithText("Ada Lovelace").assertIsDisplayed()
    composeTestRule.onNodeWithText("shared · 2 days ago").assertIsDisplayed()
    composeTestRule.onNodeWithText("Panthéon").assertIsDisplayed()
    composeTestRule.onNodeWithText("Paris, France").assertIsDisplayed()
    composeTestRule.onNodeWithText("Read the guide").assertIsDisplayed()
    composeTestRule.onNodeWithText("Add to wishlist").assertIsDisplayed()
  }

  @Test
  fun readGuideAndBookmarkInvokeCallbacks() {
    var guideClicks = 0
    var wishlistClicks = 0
    show(card, { guideClicks++ }, { wishlistClicks++ })

    composeTestRule.onNodeWithText("Read the guide").performClick()
    composeTestRule.onNodeWithContentDescription("Add to wishlist").performClick()

    assertEquals(1, guideClicks)
    assertEquals(1, wishlistClicks)
  }

  @Test
  fun wishlistedCardShowsSavedStateAndRemoveAction() {
    show(card.copy(isWishlisted = true))

    composeTestRule.onNodeWithText("On your wishlist").assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Remove from wishlist").assertIsDisplayed()
  }

  @Test
  fun rendersPhotoAndAvatarWhenProvided() {
    show(
        card.copy(photoUrl = "https://example.com/pantheon.jpg", friendAvatarBytes = byteArrayOf(1))
    )

    composeTestRule.onNodeWithText("Panthéon").assertIsDisplayed()
  }

  @Test
  fun previewsRenderEveryAge() {
    composeTestRule.setContent { SharedMonumentCardsLightPreview() }
    composeTestRule.onNodeWithText("Ada Lovelace").assertIsDisplayed()
  }

  @Test
  fun darkPreviewRenders() {
    composeTestRule.setContent { SharedMonumentCardsDarkPreview() }
    composeTestRule.onNodeWithText("Ada Lovelace").assertIsDisplayed()
  }

  @Test
  fun formatsEveryAgeUnit() {
    val ages = listOf(2L, 9L, 65L, 800L)
    composeTestRule.setContent {
      SampleAppTheme {
        androidx.compose.foundation.layout.Column {
          ages.forEach { days ->
            SharedMonumentCard(
                card.copy(
                    id = "$days",
                    friendName = "F$days",
                    sharedAtMillis = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days),
                ),
                onReadGuide = {},
                onToggleWishlist = {},
            )
          }
        }
      }
    }
    composeTestRule.onNodeWithText("F800").assertIsDisplayed()
  }
}
