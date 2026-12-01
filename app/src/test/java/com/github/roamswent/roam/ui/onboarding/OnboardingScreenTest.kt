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
import com.github.roamswent.roam.model.onboarding.FakeOnboardingRepository
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OnboardingScreenTest {
  @get:Rule val composeTestRule = createComposeRule()
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val repository = FakeOnboardingRepository()
  private var finishedCalls = 0

  private fun render(): OnboardingViewModel {
    val viewModel = OnboardingViewModel(repository, USER_ID)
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
    assertTrue(USER_ID in repository.completedUserIds.value)
    assertEquals(false, viewModel.uiState.value.isFinished)
  }

  @Test
  fun skip_finishesFromAnySlide() {
    render()

    composeTestRule.onNodeWithTag(C.Tag.onboarding_next).performClick()
    composeTestRule.onNodeWithTag(C.Tag.onboarding_skip).performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, finishedCalls)
    assertTrue(USER_ID in repository.completedUserIds.value)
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
    val viewModel = OnboardingViewModel(repository, USER_ID)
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

  private companion object {
    const val USER_ID = "user-1"
  }
}
