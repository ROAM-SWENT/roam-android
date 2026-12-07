/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.onboarding

import android.content.Context
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import com.github.roamswent.roam.R
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OnboardingScreenTest {
  @get:Rule val composeTestRule = createComposeRule()
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private var finishedCalls = 0

  private fun render(): OnboardingViewModel {
    val viewModel = OnboardingViewModel()
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        OnboardingRoute(viewModel, onFinished = { finishedCalls++ })
      }
    }
    return viewModel
  }

  private fun assertShowsPage(page: OnboardingPage) {
    composeTestRule.onNodeWithText(context.getString(page.title)).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.onboarding_page_indicator)
        .assertContentDescriptionEquals(
            context.getString(R.string.onboarding_page_indicator, page.ordinal + 1, 5)
        )
    composeTestRule
        .onNodeWithTag(C.Tag.onboarding_illustration_prefix + page.name.lowercase())
        .assertIsDisplayed()
  }

  @Test
  fun everyPageHasItsOwnFigmaIllustration() {
    val illustrations = OnboardingPage.entries.map { it.illustration }
    assertEquals(OnboardingPage.entries.size, illustrations.toSet().size)
    assertEquals(
        listOf(
            R.drawable.onboarding_scan,
            R.drawable.onboarding_guide,
            R.drawable.onboarding_collection,
            R.drawable.onboarding_explore,
            R.drawable.onboarding_friends,
        ),
        illustrations,
    )
  }

  @Test
  fun firstSlide_showsScanFeatureWithSkipAndNext() {
    render()

    composeTestRule.onNodeWithTag(C.Tag.onboarding_screen).assertIsDisplayed()
    assertShowsPage(OnboardingPage.SCAN)
    composeTestRule.onNodeWithText(context.getString(OnboardingPage.SCAN.body)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.onboarding_skip).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.onboarding_next)
        .assertTextEquals(context.getString(R.string.onboarding_next))
  }

  @Test
  fun next_walksThroughEveryFeatureThenGetStartedFinishes() {
    val viewModel = render()

    OnboardingPage.entries.drop(1).forEach { page ->
      composeTestRule.onNodeWithTag(C.Tag.onboarding_next).performClick()
      composeTestRule.waitForIdle()
      assertShowsPage(page)
    }
    composeTestRule.onNodeWithTag(C.Tag.onboarding_skip).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(C.Tag.onboarding_next)
        .assertTextEquals(context.getString(R.string.onboarding_get_started))
        .performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, finishedCalls)
    assertEquals(false, viewModel.uiState.value.isFinished)
  }

  @Test
  fun skip_finishesFromAnySlide() {
    render()

    composeTestRule.onNodeWithTag(C.Tag.onboarding_next).performClick()
    composeTestRule.onNodeWithTag(C.Tag.onboarding_skip).performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, finishedCalls)
  }

  @Test
  fun swipe_movesBetweenSlidesInBothDirections() {
    val viewModel = render()

    composeTestRule.onNodeWithTag(C.Tag.onboarding_pager).performTouchInput { swipeLeft() }
    composeTestRule.waitForIdle()
    assertShowsPage(OnboardingPage.GUIDE)
    assertEquals(1, viewModel.uiState.value.page)

    composeTestRule.onNodeWithTag(C.Tag.onboarding_pager).performTouchInput { swipeRight() }
    composeTestRule.waitForIdle()
    assertShowsPage(OnboardingPage.SCAN)
    assertEquals(0, viewModel.uiState.value.page)
  }

  @Test
  fun darkTheme_rendersEverySlide() {
    val viewModel = OnboardingViewModel()
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = true, dynamicColor = false) {
        OnboardingRoute(viewModel, onFinished = {})
      }
    }

    OnboardingPage.entries.forEach { page ->
      assertShowsPage(page)
      if (page != OnboardingPage.FRIENDS) {
        composeTestRule.onNodeWithTag(C.Tag.onboarding_next).performClick()
        composeTestRule.waitForIdle()
      }
    }
  }
}
