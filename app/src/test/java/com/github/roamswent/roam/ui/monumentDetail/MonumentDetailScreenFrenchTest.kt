// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.github.roamswent.roam.ui.monumentDetail

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** French-locale tests of the Continue / sharing actions of [MonumentDetailScreen]. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "fr-w411dp-h891dp")
class MonumentDetailScreenFrenchTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val shortGuide =
      MonumentGuide(
          monumentName = "Tour Eiffel",
          confidence = 0.92,
          history = "Construite en 1889.",
          facts = emptyList(),
          culture = "",
          language = "fr",
      )

  private fun show(
      sharingState: MonumentDetailSharingState = MonumentDetailSharingState(),
      onBackClick: () -> Unit = {},
      onShareClick: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      SampleAppTheme {
        MonumentDetailScreen(
            image = ColorPainter(Color.LightGray),
            guide = shortGuide,
            onBackClick = onBackClick,
            onShareClick = onShareClick,
            sharingState = sharingState,
            showSharingControls = true,
            showSharingAction = true,
        )
      }
    }
    composeTestRule.mainClock.advanceTimeBy(1_000)
    composeTestRule.waitForIdle()
  }

  @Test
  fun shortGuideShowsFrenchContinueAboveFrenchShareAction() {
    show()

    composeTestRule.onNodeWithText("Continuer").assertIsDisplayed()
    composeTestRule.onNodeWithText("Partager avec des amis").assertIsDisplayed()
    composeTestRule.onNodeWithText("Continue").assertDoesNotExist()
    composeTestRule.onNodeWithText("Share with friends").assertDoesNotExist()
  }

  @Test
  fun sharedGuideShowsFrenchContinueAndManageSharing() {
    show(
        MonumentDetailSharingState(
            settings = MonumentShareSettings(audience = ShareAudience.ALL_FOLLOWERS)
        )
    )

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_continue_button).assertIsDisplayed()
    composeTestRule.onNodeWithText("Gérer le partage").assertIsDisplayed()
    composeTestRule.onNodeWithText("Manage sharing").assertDoesNotExist()
  }

  @Test
  fun frenchContinueInvokesBackWithoutSharing() {
    var backClicks = 0
    var shareClicks = 0
    show(onBackClick = { backClicks++ }, onShareClick = { shareClicks++ })

    composeTestRule.onNodeWithText("Continuer").performClick()

    assertEquals(1, backClicks)
    assertEquals(0, shareClicks)
  }

  @Test
  fun frenchShareActionInvokesShareWithoutClosing() {
    var backClicks = 0
    var shareClicks = 0
    show(onBackClick = { backClicks++ }, onShareClick = { shareClicks++ })

    composeTestRule.onNodeWithText("Partager avec des amis").performClick()

    assertEquals(0, backClicks)
    assertEquals(1, shareClicks)
  }

  @Test
  fun tooFarGuideShowsSingleFrenchContinueButton() {
    show(MonumentDetailSharingState(unavailableBecauseTooFar = true))

    composeTestRule.onAllNodesWithTag(C.Tag.monument_detail_continue_button).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_share_button).assertIsDisplayed()
    composeTestRule.onNodeWithText("Continuer").assertIsDisplayed()
    composeTestRule.onNodeWithText("Partager avec des amis").assertDoesNotExist()
  }

  @Test
  fun savingDisablesBothFrenchActions() {
    show(
        MonumentDetailSharingState(
            settings = MonumentShareSettings(audience = ShareAudience.ALL_FOLLOWERS),
            isSaving = true,
        )
    )

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_continue_button).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_share_button).assertIsNotEnabled()
  }

  @Test
  fun frenchMatchPercentIsShown() {
    show()

    composeTestRule.onNodeWithText("92% de correspondance").assertIsDisplayed()
  }

  @Test
  fun guideEndIsReachedWhenNothingLeftToScroll() {
    assertTrue(isGuideEndReached(false, 0, wasReached = false, continueExtraPx = 100))
  }

  @Test
  fun guideEndIsNotReachedWhileScrollableAndNotPreviouslyReached() {
    assertFalse(isGuideEndReached(true, 10, wasReached = false, continueExtraPx = 100))
  }

  @Test
  fun guideEndStaysReachedWithinContinueExtraOnceReached() {
    assertTrue(isGuideEndReached(true, 100, wasReached = true, continueExtraPx = 100))
    assertFalse(isGuideEndReached(true, 101, wasReached = true, continueExtraPx = 100))
  }
}
