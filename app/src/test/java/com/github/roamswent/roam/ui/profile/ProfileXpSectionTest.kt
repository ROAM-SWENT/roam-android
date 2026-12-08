// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.roamswent.roam.model.xp.UserXp
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProfileXpSectionTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private fun show(state: XpUiState, onRetry: () -> Unit = {}) {
    composeTestRule.setContent {
      SampleAppTheme(dynamicColor = false) {
        ProfileOverviewXpSection(uiState = state, onRetry = onRetry)
      }
    }
  }

  @Test
  fun loadedXp_showsLevelAndProgress() {
    show(XpUiState(xp = UserXp(450)))

    composeTestRule.onNodeWithTag(C.Tag.xp_level_card).assertIsDisplayed()
    composeTestRule.onNodeWithText("Level 3").assertIsDisplayed()
    composeTestRule.onNodeWithText("450 / 600 XP · 150 XP to Level 4").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.xp_level_card_progress).assertIsDisplayed()
  }

  @Test
  fun initialLoad_showsLoadingCard() {
    show(XpUiState(isLoading = true))

    composeTestRule.onNodeWithTag(C.Tag.xp_level_card_loading).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.xp_level_card).assertDoesNotExist()
  }

  @Test
  fun error_showsMessageAndRetries() {
    var retries = 0
    show(XpUiState(error = IllegalStateException("offline"))) { retries++ }

    composeTestRule.onNodeWithTag(C.Tag.xp_level_card_error).assertIsDisplayed()
    composeTestRule.onNodeWithText("Your XP could not be loaded.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.xp_level_card_retry).performClick()

    assertEquals(1, retries)
  }

  @Test
  fun knownXp_staysVisibleWhileRefreshFails() {
    show(XpUiState(xp = UserXp(120), error = IllegalStateException("offline")))

    composeTestRule.onNodeWithTag(C.Tag.xp_level_card).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.xp_level_card_error).assertDoesNotExist()
  }

  @Test
  fun zeroXp_showsLevelOneAtStart() {
    show(XpUiState(xp = UserXp(0)))

    composeTestRule.onNodeWithText("Level 1").assertIsDisplayed()
    composeTestRule.onNodeWithText("0 / 100 XP · 100 XP to Level 2").assertIsDisplayed()
  }

  @Test
  fun levelBoundary_showsNextLevelWithEmptyBar() {
    show(XpUiState(xp = UserXp(100)))

    composeTestRule.onNodeWithText("Level 2").assertIsDisplayed()
    composeTestRule.onNodeWithText("100 / 300 XP · 200 XP to Level 3").assertIsDisplayed()
  }

  @Test
  fun unseenState_showsLoadingCard() {
    show(XpUiState())

    composeTestRule.onNodeWithTag(C.Tag.xp_level_card_loading).assertIsDisplayed()
  }

  @Test
  fun previewsRender() {
    composeTestRule.setContent { ProfileOverviewXpSectionLightPreview() }
    composeTestRule.onNodeWithTag(C.Tag.xp_level_card).assertIsDisplayed()
  }

  @Test
  fun darkPreviewRenders() {
    composeTestRule.setContent { ProfileOverviewXpSectionDarkPreview() }
    composeTestRule.onNodeWithTag(C.Tag.xp_level_card).assertIsDisplayed()
  }

  @Test
  fun errorPreviewRenders() {
    composeTestRule.setContent { ProfileOverviewXpSectionErrorPreview() }
    composeTestRule.onNodeWithTag(C.Tag.xp_level_card_error).assertIsDisplayed()
  }

  @Test
  fun everyStateAcceptsACustomModifier() {
    composeTestRule.setContent {
      SampleAppTheme(dynamicColor = false) {
        androidx.compose.foundation.layout.Column {
          listOf(
                  XpUiState(xp = UserXp(5)),
                  XpUiState(error = IllegalStateException()),
                  XpUiState(isLoading = true),
              )
              .forEach {
                ProfileOverviewXpSection(
                    uiState = it,
                    onRetry = {},
                    modifier = androidx.compose.ui.Modifier,
                )
              }
        }
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.xp_level_card).assertIsDisplayed()
  }
}
