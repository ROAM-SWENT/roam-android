// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.model.showcase.ShowcaseRepository
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EditShowcaseScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun selectionCountAndFooter_updateWhenMonumentsAreSelected() {
    val viewModel =
        EditShowcaseViewModel(
            repository =
                object : ShowcaseRepository {
                  private val monuments =
                      listOf(
                          ShowcaseMonument("m1", "Monument 1"),
                          ShowcaseMonument("m2", "Monument 2"),
                      )

                  override suspend fun getAvailableMonuments(): List<ShowcaseMonument> = monuments

                  override suspend fun getSelectedMonumentIds(): Set<String> = emptySet()

                  override suspend fun saveSelectedMonumentIds(monumentIds: List<String>) = Unit
                },
        )

    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        EditShowcaseScreen(viewModel = viewModel, onBackClick = {})
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("0/3").assertIsDisplayed()
    composeTestRule
        .onNodeWithText("0 of 3 selected · You can change these anytime")
        .assertIsDisplayed()

    composeTestRule.onNodeWithTag("${C.Tag.edit_showcase_monument_prefix}m1").performClick()

    composeTestRule.onNodeWithText("1/3").assertIsDisplayed()
    composeTestRule
        .onNodeWithText("1 of 3 selected · You can change these anytime")
        .assertIsDisplayed()
  }

  @Test
  fun draggingSelectedMonument_updatesItsPosition() {
    val viewModel =
        EditShowcaseViewModel(
            repository =
                object : ShowcaseRepository {
                  private val monuments =
                      listOf(
                          ShowcaseMonument("m1", "Monument 1"),
                          ShowcaseMonument("m2", "Monument 2"),
                          ShowcaseMonument("m3", "Monument 3"),
                      )

                  override suspend fun getAvailableMonuments(): List<ShowcaseMonument> = monuments

                  override suspend fun getSelectedMonumentIds(): Set<String> =
                      linkedSetOf("m1", "m2", "m3")

                  override suspend fun saveSelectedMonumentIds(monumentIds: List<String>) = Unit
                },
        )

    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        EditShowcaseScreen(viewModel = viewModel, onBackClick = {})
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag("${C.Tag.edit_showcase_selected_monument_prefix}m1")
        .performTouchInput { swipeRight() }

    composeTestRule.onNodeWithTag("${C.Tag.edit_showcase_position_prefix}m1").assertTextEquals("2")
  }
}
