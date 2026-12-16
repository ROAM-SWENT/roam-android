// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.profile.FriendActivity
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.collection.formatDiscoveryDate
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class FriendRecentActivitySectionTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val activities =
      listOf(
          FriendActivity.Share("Louvre", SHARED_AT),
          FriendActivity.AchievementUnlocked(AchievementCatalog.all.first(), UNLOCKED_AT),
          FriendActivity.Scan("Louvre", SCANNED_AT),
      )

  @Test
  fun loadedActivitiesShowTheirTextAndDateInOrder() {
    showSection(ProfileSectionState.Loaded(activities))

    composeTestRule.onNodeWithText("Recent activity").assertIsDisplayed()
    assertRows("Shared Louvre", "Unlocked “First Discovery”", "Scanned Louvre")
    assertOnlyState(C.Tag.friend_profile_activity_row, count = 3)
  }

  @Test
  @Config(qualifiers = "fr")
  fun loadedActivitiesAreTranslatedIntoFrench() {
    showSection(ProfileSectionState.Loaded(activities))

    composeTestRule.onNodeWithText("Activité récente").assertIsDisplayed()
    assertRows("A partagé Louvre", "A débloqué « Première découverte »", "A scanné Louvre")
  }

  @Test
  fun noActivityShowsTheEmptyState() {
    showSection(ProfileSectionState.Loaded(emptyList()))

    composeTestRule.onNodeWithText("No recent activity").assertIsDisplayed()
    assertOnlyState(C.Tag.friend_profile_activity_empty)
  }

  @Test
  fun loadingShowsTheIndicator() {
    showSection(ProfileSectionState.Loading)

    composeTestRule.onNodeWithText("Loading recent activity…").assertIsDisplayed()
    assertOnlyState(C.Tag.friend_profile_activity_loading)
  }

  @Test
  fun errorOffersRetry() {
    var retries = 0
    showSection(ProfileSectionState.Error, onRetry = { retries++ })

    composeTestRule
        .onNodeWithText("Couldn’t load the recent activity. Try again.")
        .assertIsDisplayed()
    assertOnlyState(C.Tag.friend_profile_activity_error)
    composeTestRule
        .onNodeWithTag(C.Tag.friend_profile_activity_retry)
        .assertHeightIsAtLeast(48.dp)
        .performClick()

    assertEquals(1, retries)
  }

  @Test
  fun friendProfileShowsTheSectionUnderTheShowcase() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            activity = ProfileSectionState.Loaded(activities),
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Shared Louvre").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun friendProfileHidesTheSectionWhenTheProfileFailed() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(friendName = "Alice", errorMessage = "Failed", onBackClick = {})
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_error).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.friend_profile_activity).assertCountEquals(0)
  }

  @Test fun lightPreviewShowsEveryState() = assertPreview { FriendRecentActivityLightPreview() }

  @Test fun darkPreviewShowsEveryState() = assertPreview { FriendRecentActivityDarkPreview() }

  @Test fun frenchPreviewShowsEveryState() = assertPreview { FriendRecentActivityFrenchPreview() }

  private fun assertPreview(preview: @Composable () -> Unit) {
    composeTestRule.setContent { preview() }

    composeTestRule.onAllNodesWithTag(C.Tag.friend_profile_activity).assertCountEquals(4)
    STATE_TAGS.forEach { tag ->
      composeTestRule
          .onAllNodesWithTag(tag)
          .assertCountEquals(if (tag == C.Tag.friend_profile_activity_row) 3 else 1)
    }
  }

  private fun showSection(
      state: ProfileSectionState<List<FriendActivity>>,
      onRetry: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      SampleAppTheme { FriendRecentActivitySection(state = state, onRetry = onRetry) }
    }
  }

  private fun assertRows(vararg labels: String) {
    val rows = composeTestRule.onAllNodesWithTag(C.Tag.friend_profile_activity_row)
    labels.zip(listOf(SHARED_AT, UNLOCKED_AT, SCANNED_AT)).forEachIndexed { index, (label, date) ->
      rows[index].assertTextEquals(label, formatDiscoveryDate(date))
    }
  }

  /** Checks that the section shows [tag], [count] times, and none of its other states. */
  private fun assertOnlyState(tag: String, count: Int = 1) {
    STATE_TAGS.forEach {
      composeTestRule.onAllNodesWithTag(it).assertCountEquals(if (it == tag) count else 0)
    }
  }

  private companion object {
    const val SCANNED_AT = 1_790_000_000_000L
    const val UNLOCKED_AT = 1_791_000_000_000L
    const val SHARED_AT = 1_792_000_000_000L
    val STATE_TAGS =
        listOf(
            C.Tag.friend_profile_activity_row,
            C.Tag.friend_profile_activity_empty,
            C.Tag.friend_profile_activity_loading,
            C.Tag.friend_profile_activity_error,
        )
  }
}
