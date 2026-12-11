// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.network.WriteNotConfirmedException
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.model.showcase.ShowcaseRepository
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import java.util.Base64
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowToast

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

                  override suspend fun getSelectedMonumentIds(): List<String> = emptyList()

                  override suspend fun isSharingGuides(): Boolean = false

                  override suspend fun saveSelectedMonumentIds(
                      monumentIds: List<String>,
                      shareGuides: Boolean,
                  ) = Unit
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
  fun noSelectedMonuments_showsMessageWithoutReorderHint() {
    val viewModel =
        EditShowcaseViewModel(
            TestRepository(monuments = listOf(ShowcaseMonument("m1", "Monument 1")))
        )
    setContent(viewModel)

    composeTestRule.onNodeWithText("No monuments selected yet.").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Drag to reorder your discoveries.").assertCountEquals(0)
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

                  override suspend fun getSelectedMonumentIds(): List<String> =
                      listOf("m1", "m2", "m3")

                  override suspend fun isSharingGuides(): Boolean = false

                  override suspend fun saveSelectedMonumentIds(
                      monumentIds: List<String>,
                      shareGuides: Boolean,
                  ) = Unit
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

  @Test
  fun selectedCardsKeepSameWidthAndStayCentered() {
    val viewModel =
        EditShowcaseViewModel(
            TestRepository(
                monuments =
                    listOf(
                        ShowcaseMonument("m1", "Monument 1"),
                        ShowcaseMonument("m2", "Monument 2"),
                    )
            )
        )
    setContent(viewModel)

    val screenBounds =
        composeTestRule.onNodeWithTag(C.Tag.edit_showcase_screen).getUnclippedBoundsInRoot()
    composeTestRule.onNodeWithTag("${C.Tag.edit_showcase_monument_prefix}m1").performClick()
    val oneCard =
        composeTestRule
            .onNodeWithTag("${C.Tag.edit_showcase_selected_monument_prefix}m1")
            .getUnclippedBoundsInRoot()

    composeTestRule.onNodeWithTag("${C.Tag.edit_showcase_monument_prefix}m2").performClick()
    val firstCard =
        composeTestRule
            .onNodeWithTag("${C.Tag.edit_showcase_selected_monument_prefix}m1")
            .getUnclippedBoundsInRoot()
    val secondCard =
        composeTestRule
            .onNodeWithTag("${C.Tag.edit_showcase_selected_monument_prefix}m2")
            .getUnclippedBoundsInRoot()

    assertEquals(
        (oneCard.right - oneCard.left).value,
        (firstCard.right - firstCard.left).value,
        0.1f,
    )
    assertEquals(
        ((screenBounds.left + screenBounds.right) / 2f).value,
        ((firstCard.left + secondCard.right) / 2f).value,
        0.1f,
    )
  }

  @Test
  fun emptyRepository_showsEmptyState() {
    val viewModel = EditShowcaseViewModel(TestRepository(monuments = emptyList()))
    setContent(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_empty).assertIsDisplayed()
    composeTestRule.onNodeWithText("Choose from your collection").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_search).assertIsDisplayed()
  }

  @Test
  fun loadingRepository_showsLoadingState() {
    val viewModel =
        EditShowcaseViewModel(
            TestRepository(
                monuments = emptyList(),
                blockLoading = true,
            )
        )
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        EditShowcaseScreen(viewModel = viewModel, onBackClick = {})
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_loading).assertIsDisplayed()
  }

  @Test
  fun repositoryError_canBeRetried() {
    val repository = TestRepository(monuments = listOf(ShowcaseMonument("m1", "Monument 1")))
    repository.failLoading = true
    val viewModel = EditShowcaseViewModel(repository)
    setContent(viewModel)

    composeTestRule
        .onNodeWithText("Couldn’t load your monuments. Please try again.")
        .assertIsDisplayed()
    repository.failLoading = false
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_retry_button).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Choose from your collection").assertIsDisplayed()
  }

  @Test
  fun searchFiltersByNameAndLocation() {
    val viewModel =
        EditShowcaseViewModel(
            TestRepository(
                monuments =
                    listOf(
                        ShowcaseMonument("m1", "Tower", "Paris, France"),
                        ShowcaseMonument("m2", "Bridge", "London, United Kingdom"),
                    )
            )
        )
    setContent(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_search).performTextInput("Paris")
    composeTestRule.onNodeWithTag("${C.Tag.edit_showcase_monument_prefix}m1").assertIsDisplayed()
    composeTestRule
        .onAllNodesWithTag("${C.Tag.edit_showcase_monument_prefix}m2")
        .assertCountEquals(0)
  }

  @Test
  fun searchWithNoMatches_showsEmptySearchState() {
    val viewModel =
        EditShowcaseViewModel(
            TestRepository(monuments = listOf(ShowcaseMonument("m1", "Tower", "Paris, France")))
        )
    setContent(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_search).performTextInput("Berlin")

    composeTestRule.onNodeWithText("No monuments match your search.").assertIsDisplayed()
    composeTestRule
        .onAllNodesWithTag("${C.Tag.edit_showcase_monument_prefix}m1")
        .assertCountEquals(0)
  }

  @Test
  fun removingSelectedMonument_updatesSelection() {
    val viewModel =
        EditShowcaseViewModel(
            TestRepository(
                monuments = listOf(ShowcaseMonument("m1", "Monument 1")),
                selectedIds = listOf("m1"),
            )
        )
    setContent(viewModel)

    composeTestRule.onNodeWithContentDescription("Remove from showcase").performClick()

    composeTestRule.onNodeWithText("0/3").assertIsDisplayed()
  }

  @Test
  fun monumentPhotoBranches_renderAvailableImagesAndFallback() {
    val viewModel =
        EditShowcaseViewModel(
            TestRepository(
                monuments =
                    listOf(
                        ShowcaseMonument("missing", "Missing"),
                        ShowcaseMonument("reference", "Reference", photoReference = "thumb-ref"),
                    )
            )
        )
    setContent(viewModel)

    composeTestRule
        .onAllNodesWithTag(C.Tag.edit_showcase_missing_image, useUnmergedTree = true)
        .assertCountEquals(1)
    composeTestRule.onNodeWithText("Reference").assertIsDisplayed()
  }

  @Test
  fun monumentPhotoBytes_renderValidImageAndFallbackForInvalidBytes() {
    val viewModel =
        EditShowcaseViewModel(
            TestRepository(
                monuments =
                    listOf(
                        ShowcaseMonument(
                            "valid-bytes",
                            "Valid bytes",
                            photoBytes = validPhotoBytes(),
                        ),
                        ShowcaseMonument(
                            "invalid-bytes",
                            "Invalid bytes",
                            photoBytes = byteArrayOf(),
                        ),
                    )
            )
        )
    setContent(viewModel)

    composeTestRule.onNodeWithText("Valid bytes").assertIsDisplayed()
    composeTestRule.onNodeWithText("Invalid bytes").assertIsDisplayed()
    composeTestRule.waitUntil(timeoutMillis = 2_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.edit_showcase_missing_image, useUnmergedTree = true)
          .fetchSemanticsNodes()
          .size == 1
    }
    composeTestRule
        .onAllNodesWithTag(C.Tag.edit_showcase_missing_image, useUnmergedTree = true)
        .assertCountEquals(1)
  }

  @Test
  fun save_navigatesBackAfterSuccessfulPersistence() {
    var backClicked = false
    val viewModel = EditShowcaseViewModel(TestRepository(monuments = emptyList()))
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        EditShowcaseScreen(viewModel = viewModel, onBackClick = { backClicked = true })
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_save_button).performClick()
    composeTestRule.waitForIdle()

    assertTrue(backClicked)
    // A confirmed save needs no notice.
    assertNull(ShadowToast.getTextOfLatestToast())
  }

  @Test
  fun saveOffline_showsTheOfflineDialogAndKeepsTheEditorOpen() {
    val repository = TestRepository(monuments = listOf(ShowcaseMonument("m1", "Monument 1")))
    var backClicked = false
    val viewModel = EditShowcaseViewModel(repository, networkStatus = NetworkStatus { false })
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        EditShowcaseScreen(viewModel = viewModel, onBackClick = { backClicked = true })
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_monument_prefix + "m1").performClick()
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_save_button).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.edit_showcase_save_error).assertCountEquals(0)
    assertFalse(repository.saveStarted)
    assertFalse(backClicked)

    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog_dismiss).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(C.Tag.offline_action_dialog).assertCountEquals(0)
    composeTestRule.onNodeWithText("1/3").assertIsDisplayed()
  }

  @Test
  fun saveNotConfirmedByTheServer_saysItIsSentLaterAndCloses() {
    val repository = TestRepository(monuments = emptyList())
    repository.notConfirmed = true
    var backClicked = false
    val viewModel = EditShowcaseViewModel(repository)
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        EditShowcaseScreen(viewModel = viewModel, onBackClick = { backClicked = true })
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_save_button).performClick()
    composeTestRule.waitForIdle()

    assertTrue(backClicked)
    assertEquals(
        ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.offline_change_pending),
        ShadowToast.getTextOfLatestToast(),
    )
    composeTestRule.onAllNodesWithTag(C.Tag.edit_showcase_save_error).assertCountEquals(0)
  }

  @Test
  fun saving_showsProgressIndicatorUntilPersistenceCompletes() {
    val saveGate = CompletableDeferred<Unit>()
    val repository = TestRepository(monuments = emptyList(), saveGate = saveGate)
    val viewModel = EditShowcaseViewModel(repository)
    setContent(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_save_button).performClick()
    composeTestRule.waitUntil(timeoutMillis = 1_000) { repository.saveStarted }
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_saving).assertIsDisplayed()

    saveGate.complete(Unit)
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(C.Tag.edit_showcase_saving).assertCountEquals(0)
  }

  @Test
  fun saving_disablesSelectionAndRemoval() {
    val saveGate = CompletableDeferred<Unit>()
    val repository =
        TestRepository(
            monuments = listOf(ShowcaseMonument("m1", "Monument 1")),
            selectedIds = listOf("m1"),
            saveGate = saveGate,
        )
    val viewModel = EditShowcaseViewModel(repository)
    setContent(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_save_button).performClick()
    composeTestRule.waitUntil(timeoutMillis = 1_000) { repository.saveStarted }

    composeTestRule.onNodeWithTag("${C.Tag.edit_showcase_monument_prefix}m1").assertIsNotEnabled()
    composeTestRule.onNodeWithContentDescription("Remove from showcase").assertIsNotEnabled()

    saveGate.complete(Unit)
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(C.Tag.edit_showcase_saving).assertCountEquals(0)
  }

  @Test
  fun saveError_keepsEditorOpenAndAllowsRetry() {
    val repository = TestRepository(monuments = listOf(ShowcaseMonument("m1", "Monument 1")))
    var backClicked = false
    repository.failSaving = true
    val viewModel = EditShowcaseViewModel(repository)
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        EditShowcaseScreen(viewModel = viewModel, onBackClick = { backClicked = true })
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_monument_prefix + "m1").performClick()
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_save_button).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_save_error).assertIsDisplayed()
    composeTestRule.onNodeWithText("1/3").assertIsDisplayed()
    composeTestRule.onNodeWithText("Choose from your collection").assertIsDisplayed()

    repository.failSaving = false
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_save_button).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(C.Tag.edit_showcase_save_error).assertCountEquals(0)
    assertEquals(listOf("m1"), repository.savedIds)
    assertTrue(backClicked)
  }

  @Test
  fun previewImage_isUsedForCollectionPhotos() {
    val viewModel =
        EditShowcaseViewModel(
            TestRepository(monuments = listOf(ShowcaseMonument("m1", "Monument 1")))
        )
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        EditShowcaseScreen(
            viewModel = viewModel,
            onBackClick = {},
            previewImageRes = R.drawable.roam_logo,
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Monument 1").assertIsDisplayed()
  }

  @Test
  fun preview_rendersSampleShowcase() {
    composeTestRule.setContent { EditShowcaseScreenPreview() }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Edit showcase").assertIsDisplayed()
    composeTestRule.onNodeWithText("Choose from your collection").assertIsDisplayed()
  }

  @Test
  fun shareGuidesCard_explainsBothChoicesAndSavesTheToggle() {
    val repository =
        TestRepository(
            monuments = listOf(ShowcaseMonument("m1", "Monument 1")),
            selectedIds = listOf("m1"),
        )
    setContent(EditShowcaseViewModel(repository))

    composeTestRule.onNodeWithText("Let friends read these guides").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_share_guides).assertIsOff()
    composeTestRule
        .onNodeWithTag(C.Tag.edit_showcase_share_guides_note, useUnmergedTree = true)
        .assertTextEquals(
            "Friends only see the name, photo and city of each monument. Your guides stay private."
        )

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_share_guides).performClick()

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_share_guides).assertIsOn()
    composeTestRule
        .onNodeWithTag(C.Tag.edit_showcase_share_guides_note, useUnmergedTree = true)
        .assertTextEquals(
            "Friends who see your showcase can open and read the full guide of each monument, " +
                "even if you haven’t shared it with them."
        )
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_save_button).performClick()
    composeTestRule.waitForIdle()

    assertEquals(true, repository.savedShareGuides)
  }

  @Test
  fun shareGuidesCard_showsTheSavedChoiceAndIsDisabledWhileSaving() {
    val saveGate = CompletableDeferred<Unit>()
    val repository =
        TestRepository(monuments = emptyList(), saveGate = saveGate, sharesGuides = true)
    setContent(EditShowcaseViewModel(repository))

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_share_guides).assertIsOn()
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_save_button).performClick()
    composeTestRule.waitUntil(timeoutMillis = 1_000) { repository.saveStarted }

    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_share_guides).assertIsNotEnabled()
    saveGate.complete(Unit)
  }

  @Test
  fun shareGuidesCard_staysReadableAtTheLargestFontScale() {
    val viewModel =
        EditShowcaseViewModel(
            TestRepository(monuments = listOf(ShowcaseMonument("m1", "Monument 1")))
        )
    composeTestRule.setContent {
      val density = LocalDensity.current
      CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
        SampleAppTheme(darkTheme = false, dynamicColor = false) {
          EditShowcaseScreen(viewModel = viewModel, onBackClick = {})
        }
      }
    }
    composeTestRule.waitForIdle()

    // The note wraps instead of being cut, and the card grows to hold it.
    val note =
        composeTestRule.onNodeWithTag(C.Tag.edit_showcase_share_guides_note, useUnmergedTree = true)
    note.assertIsDisplayed()
    val noteBounds = note.getUnclippedBoundsInRoot()
    val cardBounds =
        composeTestRule.onNodeWithTag(C.Tag.edit_showcase_share_guides).getUnclippedBoundsInRoot()
    assertTrue(noteBounds.bottom <= cardBounds.bottom)
    assertTrue(cardBounds.bottom - cardBounds.top >= 48.dp)
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_share_guides).performClick().assertIsOn()
  }

  @Test
  fun shareGuidesCardPreviews_renderInLightAndDarkThemes() {
    composeTestRule.setContent {
      Column {
        ShowcaseGuideSharingCardLightPreview()
        ShowcaseGuideSharingCardDarkPreview()
      }
    }

    composeTestRule.onAllNodesWithTag(C.Tag.edit_showcase_share_guides).assertCountEquals(2)
  }

  @Test
  fun messagesStayCenteredWhenTheyWrap() {
    setContent(EditShowcaseViewModel(TestRepository(monuments = emptyList())))

    // Longer translations wrap: every line must stay centered, not only the first.
    assertCentered("No monuments selected yet.")
    assertCentered("You have no scanned monuments to feature yet.")
    assertCentered("0 of 3 selected · You can change these anytime")
  }

  @Test
  fun reorderHintNoResultsAndErrorStayCenteredWhenTheyWrap() {
    val repository =
        TestRepository(
            monuments = listOf(ShowcaseMonument("m1", "Tower")),
            selectedIds = listOf("m1"),
        )
    val viewModel = EditShowcaseViewModel(repository)
    setContent(viewModel)

    assertCentered("Drag to reorder your discoveries.")
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_search).performTextInput("zzz")
    assertCentered("No monuments match your search.")

    repository.failLoading = true
    composeTestRule.runOnIdle { viewModel.load() }
    composeTestRule.waitForIdle()
    assertCentered("Couldn’t load your monuments. Please try again.")
  }

  /** Asserts that the text [text] is laid out centered, so its wrapped lines are centered too. */
  private fun assertCentered(text: String) {
    val layouts = mutableListOf<TextLayoutResult>()
    composeTestRule.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(
        SemanticsActions.GetTextLayoutResult
    ) {
      it(layouts)
    }
    assertEquals(text, TextAlign.Center, layouts.single().layoutInput.style.textAlign)
  }

  private fun setContent(viewModel: EditShowcaseViewModel) {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        EditShowcaseScreen(viewModel = viewModel, onBackClick = {})
      }
    }
    composeTestRule.waitForIdle()
  }

  private fun validPhotoBytes(): ByteArray {
    return Base64.getDecoder()
        .decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk" +
                "+A8AAQUBAScY42YAAAAASUVORK5CYII="
        )
  }

  private class TestRepository(
      private val monuments: List<ShowcaseMonument>,
      private val selectedIds: List<String> = emptyList(),
      private val blockLoading: Boolean = false,
      private val saveGate: CompletableDeferred<Unit>? = null,
      private val sharesGuides: Boolean = false,
  ) : ShowcaseRepository {
    var failLoading = false
    var failSaving = false
    var notConfirmed = false
    var saveStarted = false
    var savedIds: List<String> = emptyList()
    var savedShareGuides: Boolean? = null

    override suspend fun getAvailableMonuments(): List<ShowcaseMonument> {
      if (blockLoading) kotlinx.coroutines.awaitCancellation()
      if (failLoading) error("load failed")
      return monuments
    }

    override suspend fun getSelectedMonumentIds(): List<String> = selectedIds

    override suspend fun isSharingGuides(): Boolean = sharesGuides

    override suspend fun saveSelectedMonumentIds(monumentIds: List<String>, shareGuides: Boolean) {
      saveStarted = true
      if (failSaving) error("save failed")
      if (notConfirmed) throw WriteNotConfirmedException()
      saveGate?.await()
      savedIds = monumentIds
      savedShareGuides = shareGuides
    }
  }
}
