// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ProfileOverviewShowcaseSectionTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val monuments =
      listOf(
          ShowcaseMonument("m1", "Chillon Castle"),
          ShowcaseMonument("m2", "Jet d'Eau"),
          ShowcaseMonument("m3", "Lavaux"),
      )

  @Test
  fun tileSize_staysAtMaximumWhenThreeTilesFit() {
    assertEquals(96.dp, showcaseTileSize(400.dp))
    assertEquals(96.dp, showcaseTileSize(308.dp))
  }

  @Test
  fun tileSize_shrinksSoThreeTilesAndGapsFit() {
    // A 360 dp phone leaves 284 dp once the screen and card padding are removed.
    assertEquals(88.dp, showcaseTileSize(284.dp))
  }

  @Test
  fun narrowPhone_fitsThreeEqualTilesInsideTheCard() {
    setSection(screenWidth = 360.dp)

    val card = composeTestRule.onNodeWithTag(C.Tag.profile_showcase_card).getBoundsInRoot()
    val widths = monuments.map { tileBounds(it.id).let { bounds -> bounds.right - bounds.left } }
    widths.forEach { assertEquals(88f, it.value, 0.5f) }
    // The last tile ends inside the card instead of being squeezed or clipped.
    assertTrue(tileBounds("m3").right <= card.right - 18.dp)
  }

  @Test
  @Config(qualifiers = "w420dp-h800dp-xhdpi")
  fun wideScreen_keepsTilesAt96Dp() {
    setSection(screenWidth = 420.dp)

    monuments.forEach {
      val bounds = tileBounds(it.id)
      assertEquals(96f, (bounds.right - bounds.left).value, 0.5f)
    }
  }

  private fun tileBounds(id: String) =
      composeTestRule.onNodeWithTag("${C.Tag.profile_showcase_item}$id").getBoundsInRoot()

  /** Shows the section with the 20 dp screen padding it has in the profile screen. */
  private fun setSection(screenWidth: Dp) {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        Box(modifier = Modifier.width(screenWidth).padding(horizontal = 20.dp)) {
          ProfileOverviewShowcaseSection(
              uiState = ProfileOverviewUiState(hasLoaded = true, showcase = monuments),
              onEditClick = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
  }
}
