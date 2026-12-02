/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.home

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.collection.formatDiscoveryDate
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecentScansSectionTest {
  @get:Rule val composeTestRule = createComposeRule()
  private val context = ApplicationProvider.getApplicationContext<Context>()

  private fun render(
      state: RecentScansUiState,
      darkTheme: Boolean = false,
      onGuideClick: (String) -> Unit = {},
  ) {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = darkTheme, dynamicColor = false) {
        RecentScansSection(state = state, onGuideClick = onGuideClick)
      }
    }
  }

  @Test
  fun showsTitleAndOneCardPerGuideWithNameAndDate() {
    render(RecentScansUiState(isLoading = false, guides = listOf(PANTHEON, CHILLON)))

    composeTestRule
        .onNodeWithText(context.getString(R.string.home_recent_scans_title))
        .assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.home_recent_scan_card).assertCountEquals(2)
    composeTestRule.onNodeWithText("Panthéon").assertIsDisplayed()
    composeTestRule.onNodeWithText(formatDiscoveryDate(PANTHEON_DATE)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.home_recent_scans_empty).assertDoesNotExist()
  }

  @Test
  fun tappingACardOpensItsGuide() {
    var opened: String? = null
    render(
        RecentScansUiState(isLoading = false, guides = listOf(PANTHEON, CHILLON)),
        onGuideClick = { opened = it },
    )

    composeTestRule.onAllNodesWithTag(C.Tag.home_recent_scan_card).onFirst().performClick()

    assertEquals("pantheon", opened)
  }

  @Test
  fun emptyCollectionShowsHint() {
    render(RecentScansUiState(isLoading = false))

    composeTestRule.onNodeWithTag(C.Tag.home_recent_scans_empty).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.home_recent_scans_empty))
        .assertIsDisplayed()
  }

  @Test
  fun loadingShowsNeitherCardsNorHint() {
    render(RecentScansUiState(isLoading = true))

    composeTestRule.onAllNodesWithTag(C.Tag.home_recent_scan_card).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.home_recent_scans_empty).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.home_recent_scans_error).assertDoesNotExist()
  }

  @Test
  fun errorWithoutGuidesShowsErrorMessage() {
    render(RecentScansUiState(isLoading = false, hasError = true))

    composeTestRule
        .onNodeWithText(context.getString(R.string.home_recent_scans_error))
        .assertIsDisplayed()
  }

  @Test
  fun errorWithGuidesKeepsShowingThem() {
    render(RecentScansUiState(isLoading = false, guides = listOf(PANTHEON), hasError = true))

    composeTestRule.onAllNodesWithTag(C.Tag.home_recent_scan_card).assertCountEquals(1)
    composeTestRule.onNodeWithTag(C.Tag.home_recent_scans_error).assertDoesNotExist()
  }

  @Test
  fun darkThemeRendersCards() {
    render(RecentScansUiState(isLoading = false, guides = listOf(PANTHEON)), darkTheme = true)

    composeTestRule.onNodeWithText("Panthéon").assertIsDisplayed()
  }

  private companion object {
    const val PANTHEON_DATE = 1_790_000_000_000L
    val PANTHEON = guide("pantheon", "Panthéon", PANTHEON_DATE)
    val CHILLON = guide("chillon", "Château de Chillon", null)

    fun guide(id: String, name: String, date: Long?) =
        Guide(
            id = id,
            photoBytes = ByteArray(0),
            monumentName = name,
            confidence = 0.9,
            history = "",
            facts = emptyList(),
            culture = "",
            discoveryDate = date,
        )
  }
}
