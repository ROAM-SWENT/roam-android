/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.home

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.toSize
import androidx.test.core.app.ApplicationProvider
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.collection.formatDiscoveryDate
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        // Home scrolls vertically, so the section is rendered in a scrolling column as it is there.
        Column(Modifier.verticalScroll(rememberScrollState())) {
          RecentScansSection(state = state, onGuideClick = onGuideClick)
        }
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

  @Test
  fun cardsSitTwoPerRowAndWrapDownwards() {
    render(RecentScansUiState(isLoading = false, guides = listOf(PANTHEON, CHILLON, LAUSANNE)))

    composeTestRule.onNodeWithTag(C.Tag.home_recent_scans_grid).assertIsDisplayed()
    val (first, second, third) = cardBounds()
    assertEquals(first.top, second.top, TOLERANCE)
    assertTrue(second.left > first.right)
    assertEquals(first.left, third.left, TOLERANCE)
    assertTrue(third.top > first.bottom)
  }

  @Test
  fun everyCardHasTheSameSizeWhateverItsNameAndDate() {
    // Panthéon: short name and a date. Chillon: no date. Lausanne: a name longer than two lines.
    render(RecentScansUiState(isLoading = false, guides = listOf(PANTHEON, CHILLON, LAUSANNE)))

    val bounds = cardBounds()
    bounds.forEach { card ->
      assertEquals(bounds[0].width, card.width, TOLERANCE)
      assertEquals(bounds[0].height, card.height, TOLERANCE)
    }
  }

  @Test
  fun loneLastCardKeepsItsColumnWidth() {
    render(RecentScansUiState(isLoading = false, guides = listOf(PANTHEON)))
    val section = composeTestRule.onNodeWithTag(C.Tag.home_recent_scans_grid).fetchSemanticsNode()

    val card = cardBounds().single()

    assertTrue(card.width < section.boundsInRoot.width / 2)
    assertEquals(section.boundsInRoot.left, card.left, TOLERANCE)
  }

  @Test
  fun tenGuidesShowTenCardsInFiveRows() {
    val guides = (1..10).map { guide("g$it", "Monument $it", PANTHEON_DATE) }
    render(RecentScansUiState(isLoading = false, guides = guides))

    val bounds = cardBounds()
    assertEquals(10, bounds.size)
    assertEquals(5, bounds.map { it.top }.distinct().size)
  }

  private fun cardBounds(): List<Rect> =
      composeTestRule.onAllNodesWithTag(C.Tag.home_recent_scan_card).fetchSemanticsNodes().map {
        // Position and size are not clipped to the screen, unlike boundsInRoot, so cards below the
        // Robolectric viewport still report where they are.
        Rect(it.positionInRoot, it.size.toSize())
      }

  private companion object {
    const val TOLERANCE = 0.5f
    const val PANTHEON_DATE = 1_790_000_000_000L
    val PANTHEON = guide("pantheon", "Panthéon", PANTHEON_DATE)
    val CHILLON = guide("chillon", "Château de Chillon", null)
    val LAUSANNE =
        guide(
            "lausanne",
            "Cathédrale Notre-Dame de Lausanne et son beffroi médiéval",
            PANTHEON_DATE,
        )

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
