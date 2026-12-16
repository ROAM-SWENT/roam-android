// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.profile

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.collection.formatDiscoveryDate
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class FriendProfileScreenTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Test
  fun showsFriendProfileTitleAndBackButton() {
    var backClicks = 0
    composeTestRule.setContent {
      SampleAppTheme { FriendProfileScreen(friendName = "Alice", onBackClick = { backClicks++ }) }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.friend_profile_title)
        .assertIsDisplayed()
        .assertTextEquals("Alice's profile")
    composeTestRule
        .onNodeWithTag(C.Tag.friend_profile_back_button)
        .assertIsDisplayed()
        .assertContentDescriptionEquals("Back")
        .performClick()

    assertEquals(1, backClicks)
  }

  @Test
  fun header_staysBelowCameraCutoutTallerThanStatusBar() {
    val cutoutTopPx = 160
    setContentWithInsets(
        WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 48, 0, 0))
            .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(0, cutoutTopPx, 0, 0))
            .build()
    )

    assertHeaderBelow(with(composeTestRule.density) { cutoutTopPx.toDp() })
  }

  @Test
  fun header_staysClearOfSideCutout() {
    // Curved "waterfall" screens report side cutouts even in portrait.
    val sideCutoutPx = 64
    setContentWithInsets(
        WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 48, 0, 0))
            .setInsets(
                WindowInsetsCompat.Type.displayCutout(),
                Insets.of(sideCutoutPx, 0, sideCutoutPx, 0),
            )
            .build()
    )

    val sideCutout = with(composeTestRule.density) { sideCutoutPx.toDp() }
    val backLeft =
        composeTestRule.onNodeWithTag(C.Tag.friend_profile_back_button).getBoundsInRoot().left
    // The 20 dp screen margin starts after the cutout, not under it.
    assertTrue(
        "back left ($backLeft) must clear the side cutout ($sideCutout) and margin",
        backLeft >= sideCutout + 20.dp,
    )
  }

  @Test
  fun header_staysBelowStatusBarWithoutCutout() {
    val statusBarTopPx = 72
    setContentWithInsets(
        WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusBarTopPx, 0, 0))
            .build()
    )

    assertHeaderBelow(with(composeTestRule.density) { statusBarTopPx.toDp() })
  }

  @Test
  fun header_keepsItsSpacingWithoutInsets() {
    composeTestRule.setContent {
      SampleAppTheme { FriendProfileScreen(friendName = "Alice", onBackClick = {}) }
    }

    // Without any inset, the header keeps its original 28 dp top margin.
    val backTop =
        composeTestRule.onNodeWithTag(C.Tag.friend_profile_back_button).getBoundsInRoot().top
    assertTrue("back button top ($backTop) must keep the 28 dp margin", backTop >= 28.dp)
    assertTrue("back button top ($backTop) must not move down", backTop < 28.dp + 8.dp)
  }

  @Test
  fun showsProfileCardAndStatsAndHidesMissingLevel() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            stats = FriendProfileStats(monumentsScanned = 12, citiesVisited = 4, friendsCount = 8),
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_header_card).assertIsDisplayed()
    composeTestRule.onNodeWithText("Alice").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.friend_profile_level).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_stats).assertIsDisplayed()
    composeTestRule.onNodeWithText("12").assertIsDisplayed()
    composeTestRule.onNodeWithText("4").assertIsDisplayed()
    composeTestRule.onNodeWithText("8").assertIsDisplayed()
  }

  @Test
  fun showsLevelWhenProvided() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            level = FriendProfileLevel(number = 3, name = "Explorer"),
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_level).assertTextEquals("Level 3 · Explorer")
  }

  @Test
  fun centersEmptyShowcaseMessage() {
    composeTestRule.setContent {
      SampleAppTheme { FriendProfileScreen(friendName = "Alice", onBackClick = {}) }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.friend_profile_showcase_empty)
        .assertIsDisplayed()
        .assertTextEquals("No discoveries to show yet.")
  }

  @Test
  fun showsShowcaseItemsAndReportsActions() {
    val item =
        FriendShowcaseItem(
            "eiffel",
            "Eiffel Tower",
            " Paris, France, ",
            photoReference = "https://example.com/eiffel.jpg",
            discoveryDate = 1_791_806_400_000,
        )
    var readItem: FriendShowcaseItem? = null
    var wishlistedItem: FriendShowcaseItem? = null
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            showcase = ProfileSectionState.Loaded(listOf(item)),
            onReadGuide = { readItem = it },
            onWishlistClick = { wishlistedItem = it },
            onBackClick = {},
        )
      }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.friend_profile_showcase_title)
        .assertTextEquals("Monument showcase")
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_showcase_card).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_showcase_photo).assertIsDisplayed()
    composeTestRule.onNodeWithText("Eiffel Tower").assertIsDisplayed()
    composeTestRule.onNodeWithText("Paris, France").assertIsDisplayed()
    composeTestRule.onNodeWithText(formatDiscoveryDate(1_791_806_400_000)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_read_guide).performClick()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_wishlist_button).performClick()

    assertEquals(item, readItem)
    assertEquals(item, wishlistedItem)
  }

  @Test
  fun hidesMissingShowcaseLocationAndScanDate() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            showcase =
                ProfileSectionState.Loaded(
                    listOf(FriendShowcaseItem("undated", "Unknown monument", " , "))
                ),
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Unknown monument").assertIsDisplayed()
    composeTestRule.onNodeWithText(" , ").assertDoesNotExist()
    composeTestRule.onNodeWithText("null").assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_read_guide).assertIsDisplayed()
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun rendersValidShowcasePhotoBytes() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            showcase =
                ProfileSectionState.Loaded(
                    listOf(
                        FriendShowcaseItem(
                            "guide",
                            "Tower",
                            "Geneva, Switzerland",
                            photoBytes = validPngBytes(),
                        )
                    )
                ),
            onBackClick = {},
        )
      }
    }

    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.friend_profile_showcase_loaded_photo)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_showcase_loaded_photo).assertIsDisplayed()
    composeTestRule
        .onAllNodesWithTag(C.Tag.friend_profile_showcase_missing_photo)
        .assertCountEquals(0)
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun showsFallbackForInvalidOrEmptyShowcasePhotoBytes() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            showcase =
                ProfileSectionState.Loaded(
                    listOf(
                        FriendShowcaseItem(
                            "invalid",
                            "Invalid",
                            "Geneva, Switzerland",
                            photoBytes = byteArrayOf(1, 2, 3),
                        ),
                        FriendShowcaseItem(
                            "empty",
                            "Empty",
                            "Geneva, Switzerland",
                            photoBytes = byteArrayOf(),
                        ),
                    )
                ),
            onBackClick = {},
        )
      }
    }

    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.friend_profile_showcase_photo_error, useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule
        .onAllNodesWithTag(C.Tag.friend_profile_showcase_missing_photo)
        .assertCountEquals(2)
  }

  @Test
  fun showsPrivateMessageInsteadOfReadGuideAction() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            showcase =
                ProfileSectionState.Loaded(
                    listOf(
                        FriendShowcaseItem(
                            "private-guide",
                            "Statue of Liberty",
                            "New York, United States",
                            isPrivate = true,
                        )
                    )
                ),
            onReadGuide = { error("Private guides must not be opened") },
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithText("This guide is private").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.friend_profile_read_guide).assertCountEquals(0)
  }

  @Test
  fun rendersPopulatedPreview() {
    composeTestRule.setContent { FriendProfileScreenPreview() }

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_screen).assertIsDisplayed()
    composeTestRule.onNodeWithText("Alice's profile").assertIsDisplayed()
    composeTestRule.onNodeWithText("Monument showcase").assertIsDisplayed()
  }

  @Test
  fun showsProfileErrorAndInvokesRetry() {
    var retries = 0
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            errorMessage = "Could not load this profile. Try again.",
            onRetry = { retries++ },
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_error).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_retry).performClick()
    assertEquals(1, retries)
  }

  @Test
  fun loadingShowsProgressInsteadOfProfileOrErrors() {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        FriendProfileScreen(
            friendName = "Alice",
            isLoading = true,
            errorMessage = "Profile error",
            wishlistErrorMessage = "Wishlist error",
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_loading).assertIsDisplayed()
    composeTestRule
        .onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_content).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_showcase_empty).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_error).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_wishlist_error).assertDoesNotExist()
  }

  @Test
  fun unknownFriendCountShowsADash() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            stats = FriendProfileStats(monumentsScanned = 9, friendsCount = null),
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithText("9").assertIsDisplayed()
    composeTestRule.onNodeWithText("–").assertIsDisplayed()
  }

  @Test
  fun showcaseLoadingKeepsTheProfileVisible() {
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            showcase = ProfileSectionState.Loading,
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_content).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_showcase_loading).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_showcase_empty).assertDoesNotExist()
  }

  @Test
  fun showcaseErrorKeepsTheProfileVisibleAndOffersRetry() {
    var retries = 0
    composeTestRule.setContent {
      SampleAppTheme {
        FriendProfileScreen(
            friendName = "Alice",
            showcase = ProfileSectionState.Error,
            onRetryShowcase = { retries++ },
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_content).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_showcase_error).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_showcase_empty).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_showcase_retry).performClick()
    assertEquals(1, retries)
  }

  @Test
  fun wishlistErrorKeepsProfileAndShowcaseVisible() {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = true, dynamicColor = false) {
        FriendProfileScreen(
            friendName = "Alice",
            wishlistErrorMessage = "Could not update wishlist",
            showcase =
                ProfileSectionState.Loaded(listOf(FriendShowcaseItem("guide", "Tower", "Paris"))),
            onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.friend_profile_wishlist_error).assertIsDisplayed()
    composeTestRule.onNodeWithText("Could not update wishlist").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_content).assertIsDisplayed()
    composeTestRule.onNodeWithText("Tower").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_error).assertDoesNotExist()
  }

  @Test
  fun comparesPhotoBytesByContent() {
    val first = FriendShowcaseItem("id", "Name", "", photoBytes = byteArrayOf(1, 2))
    val same = FriendShowcaseItem("id", "Name", "", photoBytes = byteArrayOf(1, 2))
    val different = FriendShowcaseItem("id", "Name", "", photoBytes = byteArrayOf(1, 3))

    assertEquals(first, same)
    assertEquals(first.hashCode(), same.hashCode())
    assertNotEquals(first, different)
  }

  @Test
  fun showcaseItemEqualityIncludesEveryFieldAndNullablePhotos() {
    val item =
        FriendShowcaseItem(
            "id",
            "Name",
            "Paris",
            photoReference = "photo",
            photoBytes = byteArrayOf(1, 2),
            isWishlisted = true,
            isPrivate = true,
        )
    val equal = item.copy(photoBytes = byteArrayOf(1, 2))
    val dated = item.copy(discoveryDate = 1L)
    val sameDated = item.copy(discoveryDate = 1L)
    val different =
        listOf(
            item.copy(id = "other"),
            item.copy(title = "Other"),
            item.copy(location = "Other"),
            item.copy(photoReference = null),
            item.copy(photoReference = "other"),
            item.copy(photoBytes = null),
            item.copy(photoBytes = byteArrayOf(1, 3)),
            item.copy(isWishlisted = false),
            item.copy(isPrivate = false),
            item.copy(discoveryDate = 1L),
        )

    assertEquals(item, item)
    assertNotEquals(item, null)
    assertNotEquals(item, "not a showcase item")
    assertEquals(item, equal)
    assertEquals(item.hashCode(), equal.hashCode())
    assertEquals(dated, sameDated)
    assertEquals(dated.hashCode(), sameDated.hashCode())
    different.forEach {
      assertNotEquals(item, it)
      assertNotEquals(it, item)
    }

    val withoutPhoto = item.copy(photoReference = null, photoBytes = null)
    val sameWithoutPhoto = withoutPhoto.copy()
    assertEquals(withoutPhoto, sameWithoutPhoto)
    assertEquals(withoutPhoto.hashCode(), sameWithoutPhoto.hashCode())
  }

  private fun setContentWithInsets(insets: WindowInsetsCompat) {
    composeTestRule.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        SampleAppTheme { FriendProfileScreen(friendName = "Alice", onBackClick = {}) }
      }
    }
    composeTestRule.waitForIdle()
  }

  /** Asserts that the title and the back button both start below [insetBottom]. */
  private fun assertHeaderBelow(insetBottom: Dp) {
    val titleTop = composeTestRule.onNodeWithTag(C.Tag.friend_profile_title).getBoundsInRoot().top
    val backTop =
        composeTestRule.onNodeWithTag(C.Tag.friend_profile_back_button).getBoundsInRoot().top
    assertTrue("title top ($titleTop) must clear the inset ($insetBottom)", titleTop >= insetBottom)
    assertTrue("back top ($backTop) must clear the inset ($insetBottom)", backTop >= insetBottom)
  }

  private fun validPngBytes(): ByteArray {
    val bitmap = Bitmap.createBitmap(128, 96, Bitmap.Config.ARGB_8888)
    return ByteArrayOutputStream().use { output ->
      bitmap.eraseColor(Color.CYAN)
      check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
      bitmap.recycle()
      output.toByteArray()
    }
  }
}
