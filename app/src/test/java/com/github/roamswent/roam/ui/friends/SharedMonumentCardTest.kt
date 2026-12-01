/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.friends

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class SharedMonumentCardTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val now = 1_000_000_000_000L

  private fun ageAfterDays(days: Long) = shareAge(now - TimeUnit.DAYS.toMillis(days), now)

  @Test
  fun shareAgeRoundsDownToLargestUnit() {
    assertEquals(ShareAge(0, ShareAgeUnit.DAY), ageAfterDays(0))
    assertEquals(ShareAge(3, ShareAgeUnit.DAY), ageAfterDays(3))
    assertEquals(ShareAge(1, ShareAgeUnit.WEEK), ageAfterDays(7))
    assertEquals(ShareAge(3, ShareAgeUnit.WEEK), ageAfterDays(25))
    assertEquals(ShareAge(1, ShareAgeUnit.MONTH), ageAfterDays(30))
    assertEquals(ShareAge(11, ShareAgeUnit.MONTH), ageAfterDays(364))
    assertEquals(ShareAge(2, ShareAgeUnit.YEAR), ageAfterDays(800))
  }

  @Test
  fun shareAgeIgnoresFutureShares() {
    assertEquals(ShareAge(0, ShareAgeUnit.DAY), shareAge(now + 5_000, now))
  }

  @Test
  fun sortedByMostRecentShareOrdersNewestFirst() {
    fun card(id: String, at: Long?) =
        SharedMonumentCardState(
            ownerUid = "friend",
            guideId = id,
            friendName = "Ada",
            sharedAtMillis = at,
            monumentName = "Panthéon",
        )

    val sorted =
        listOf(card("old", 1), card("undated", null), card("new", 3), card("mid", 2))
            .sortedByMostRecentShare()

    assertEquals(listOf("new", "mid", "old", "undated"), sorted.map { it.guideId })
    assertEquals("friend/new", sorted.first().id)
  }

  private val card =
      SharedMonumentCardState(
          ownerUid = "friend",
          guideId = "1",
          friendName = "Ada Lovelace",
          sharedAtMillis = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(2),
          monumentName = "Panthéon",
          city = "Paris",
          country = "France",
      )

  private fun show(
      state: SharedMonumentCardState,
      onReadGuide: () -> Unit = {},
      onToggleWishlist: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      SampleAppTheme { SharedMonumentCard(state, onReadGuide, onToggleWishlist) }
    }
  }

  @Test
  fun showsFriendMonumentAndLocation() {
    show(card.copy(city = "Paris", country = "France"))

    composeTestRule.onNodeWithText("Ada Lovelace").assertIsDisplayed()
    composeTestRule.onNodeWithText("shared · 2 days ago").assertIsDisplayed()
    composeTestRule.onNodeWithText("Panthéon").assertIsDisplayed()
    composeTestRule.onNodeWithText("Paris, France").assertIsDisplayed()
    composeTestRule.onNodeWithText("Read the guide").assertIsDisplayed()
    composeTestRule.onNodeWithText("Add to wishlist").assertIsDisplayed()
  }

  @Test
  fun readGuideAndBookmarkInvokeCallbacks() {
    var guideClicks = 0
    var wishlistClicks = 0
    show(card, { guideClicks++ }, { wishlistClicks++ })

    composeTestRule.onNodeWithText("Read the guide").performClick()
    composeTestRule.onNodeWithContentDescription("Add to wishlist").performClick()

    assertEquals(1, guideClicks)
    assertEquals(1, wishlistClicks)
  }

  @Test
  fun wishlistedCardShowsSavedStateAndRemoveAction() {
    show(card.copy(isWishlisted = true))

    composeTestRule.onNodeWithText("On your wishlist").assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Remove from wishlist").assertIsDisplayed()
  }

  @Test
  fun rendersPhotoBytes() {
    val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(Color.MAGENTA)
    val bytes =
        ByteArrayOutputStream().use {
          bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
          it.toByteArray()
        }
    show(card.copy(photoBytes = bytes))

    val photo = composeTestRule.onNodeWithContentDescription("Photo of Panthéon")
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      val image = photo.captureToImage().asAndroidBitmap()
      image.getPixel(image.width / 2, image.height / 2) == Color.MAGENTA
    }
  }

  @Test
  fun showsOnlyNonBlankLocationParts() {
    composeTestRule.setContent {
      SampleAppTheme {
        androidx.compose.foundation.layout.Column {
          SharedMonumentCard(card.copy(city = " ", country = " Hong Kong "), {}, {})
          SharedMonumentCard(card.copy(city = " Paris ", country = "\t"), {}, {})
          SharedMonumentCard(card.copy(city = " ", country = ""), {}, {})
        }
      }
    }
    composeTestRule.onNodeWithText("Hong Kong").assertIsDisplayed()
    composeTestRule.onNodeWithText("Paris").assertIsDisplayed()
    composeTestRule.onNodeWithText(", Hong Kong").assertDoesNotExist()
    composeTestRule.onNodeWithText("Paris, ").assertDoesNotExist()
    composeTestRule.onNodeWithText(",").assertDoesNotExist()
    assertEquals(
        2,
        composeTestRule.onAllNodesWithTag("shared_monument_location").fetchSemanticsNodes().size,
    )
  }

  @Test
  fun legacyShareShowsNoInventedDate() {
    show(card.copy(sharedAtMillis = null))
    composeTestRule.onNodeWithText("shared").assertIsDisplayed()
    composeTestRule.onNodeWithText("shared ·", substring = true).assertDoesNotExist()
  }

  @Test
  fun englishNarrowLargeFontLinkIsAccessibleAndNotSqueezed() {
    assertResponsiveLayout(Locale.ENGLISH, "Read the guide", "Add to wishlist", false)
  }

  @Test
  fun english360DpSavedLinkIsAccessibleAndNotSqueezed() {
    assertResponsiveLayout(
        Locale.ENGLISH,
        "Read the guide",
        "On your wishlist",
        false,
        360,
        1f,
        true,
    )
  }

  @Test
  fun frenchNarrowLargeFontLinkIsAccessibleAndNotSqueezedInDarkTheme() {
    assertResponsiveLayout(Locale.FRENCH, "Lire le guide", "Ajouter aux envies", true)
  }

  private fun assertResponsiveLayout(
      locale: Locale,
      link: String,
      status: String,
      dark: Boolean,
      width: Int = 320,
      fontScale: Float = 2f,
      saved: Boolean = false,
  ) {
    composeTestRule.setContent {
      val context = LocalContext.current
      val configuration = android.content.res.Configuration(LocalConfiguration.current)
      configuration.setLocale(locale)
      val localizedContext = context.createConfigurationContext(configuration)
      val density = LocalDensity.current
      CompositionLocalProvider(
          LocalContext provides localizedContext,
          LocalConfiguration provides configuration,
          LocalDensity provides Density(density.density, fontScale = fontScale),
      ) {
        SampleAppTheme(darkTheme = dark, dynamicColor = false) {
          SharedMonumentCard(card.copy(isWishlisted = saved), {}, {}, Modifier.width(width.dp))
        }
      }
    }
    val button = composeTestRule.onNodeWithText(link)
    val buttonNode = button.fetchSemanticsNode()
    assertEquals(Role.Button, buttonNode.config[SemanticsProperties.Role])
    val bounds = button.getUnclippedBoundsInRoot()
    assertTrue(bounds.bottom - bounds.top >= 48.dp)
    assertTrue(bounds.right - bounds.left >= 48.dp)
    val layouts = mutableListOf<TextLayoutResult>()
    composeTestRule.onNodeWithText(link, useUnmergedTree = true).performSemanticsAction(
        SemanticsActions.GetTextLayoutResult
    ) {
      it(layouts)
    }
    assertEquals(1, layouts.single().lineCount)
    assertEquals(link.length, layouts.single().getLineEnd(0, visibleEnd = true))
    assertTrue(
        bounds.right - bounds.left >=
            (layouts.single().size.width / composeTestRule.density.density).dp + 20.dp
    )
    val statusBounds = composeTestRule.onNodeWithText(status).getUnclippedBoundsInRoot()
    assertTrue(statusBounds.top >= bounds.bottom || statusBounds.left >= bounds.right)
  }

  @Test
  fun showsOnlyTheKnownPartOfThePlace() {
    show(card.copy(city = null, country = "France"))
    composeTestRule.onNodeWithText("France").assertIsDisplayed()
  }

  @Test
  fun hidesPlaceAndDateWhenUnknown() {
    show(card.copy(city = null, country = null, sharedAtMillis = null))

    composeTestRule.onNodeWithText("shared").assertIsDisplayed()
    composeTestRule.onNodeWithText("Paris, France").assertDoesNotExist()
  }

  @Test
  fun missingFriendNameUsesLocalizedEnglishFallback() {
    show(card.copy(friendName = null))
    composeTestRule.onNodeWithText("Friend").assertIsDisplayed()
    composeTestRule.onNodeWithText("friend").assertDoesNotExist()
  }

  @Test
  fun missingFriendNameUsesLocalizedFrenchFallback() {
    composeTestRule.setContent {
      val context = LocalContext.current
      val configuration = android.content.res.Configuration(LocalConfiguration.current)
      configuration.setLocale(Locale.FRENCH)
      CompositionLocalProvider(
          LocalContext provides context.createConfigurationContext(configuration),
          LocalConfiguration provides configuration,
      ) {
        SampleAppTheme { SharedMonumentCard(card.copy(friendName = null), {}, {}) }
      }
    }
    composeTestRule.onNodeWithText("Ami").assertIsDisplayed()
    composeTestRule.onNodeWithText("friend").assertDoesNotExist()
  }

  @Test
  fun previewsRenderEveryAge() {
    composeTestRule.setContent { SharedMonumentCardsLightPreview() }
    composeTestRule.onNodeWithText("Ada Lovelace").assertIsDisplayed()
  }

  @Test
  fun darkPreviewRenders() {
    composeTestRule.setContent { SharedMonumentCardsDarkPreview() }
    composeTestRule.onNodeWithText("Ada Lovelace").assertIsDisplayed()
  }

  @Test
  fun formatsEveryAgeUnit() {
    val ages = listOf(2L, 9L, 65L, 800L)
    composeTestRule.setContent {
      SampleAppTheme {
        androidx.compose.foundation.layout.Column(Modifier.verticalScroll(rememberScrollState())) {
          ages.forEach { days ->
            SharedMonumentCard(
                card.copy(
                    guideId = "$days",
                    friendName = "F$days",
                    sharedAtMillis = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days),
                ),
                onReadGuide = {},
                onToggleWishlist = {},
            )
          }
        }
      }
    }
    composeTestRule.onNodeWithText("F800").performScrollTo().assertIsDisplayed()
  }
}
