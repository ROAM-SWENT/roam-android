// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import android.graphics.Bitmap
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.UserProfile
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.model.xp.UserXp
import com.github.roamswent.roam.model.xp.XpRepository
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.permission.CameraPermissionController
import com.github.roamswent.roam.ui.permission.CameraPermissionState
import com.github.roamswent.roam.ui.permission.LocationPermissionController
import com.github.roamswent.roam.ui.permission.LocationPermissionState
import com.github.roamswent.roam.ui.settings.SettingsScreen
import com.github.roamswent.roam.ui.settings.SettingsUIState
import com.github.roamswent.roam.ui.settings.SettingsViewModel
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ProfileTabsScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun defaultOverviewTab_displaysProfileTitleHeaderAndHidesSettings() {
    renderProfileScreen(
        state =
            SettingsUIState(
                profile = UserProfile("Roamer", "roamer@example.com", "Google"),
                publicProfile = PublicProfile("uid-1", "roamer_handle"),
            )
    )

    composeTestRule
        .onNodeWithTag(C.Tag.profile_title)
        .assertIsDisplayed()
        .assertTextEquals("Profile")
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_overview).assertIsDisplayed().assertIsSelected()
    composeTestRule
        .onNodeWithTag(C.Tag.profile_tab_settings)
        .assertIsDisplayed()
        .assertIsNotSelected()
    composeTestRule.onNodeWithTag(C.Tag.profile_overview_container).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.profile_overview_header_card).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.profile_settings_container).assertCountEquals(0)

    composeTestRule.onNodeWithText("roamer_handle").assertIsDisplayed()
    composeTestRule.onNodeWithText("roamer@example.com").assertIsDisplayed()
    composeTestRule.onNodeWithText("Google").assertIsDisplayed()
  }

  @Test
  fun clickingTabs_switchesBetweenOverviewAndSettings() {
    renderProfileScreen()

    composeTestRule.onNodeWithTag(C.Tag.profile_overview_container).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.profile_settings_container).assertCountEquals(0)

    composeTestRule.onNodeWithTag(C.Tag.profile_tab_settings).performClick()
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_settings).assertIsSelected()
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_overview).assertIsNotSelected()
    composeTestRule.onNodeWithTag(C.Tag.profile_settings_container).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.profile_overview_container).assertCountEquals(0)

    composeTestRule.onNodeWithTag(C.Tag.profile_tab_overview).performClick()
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_overview).assertIsSelected()
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_settings).assertIsNotSelected()
    composeTestRule.onNodeWithTag(C.Tag.profile_overview_container).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.profile_settings_container).assertCountEquals(0)
  }

  @Test
  fun initialTabSettings_rendersSettingsImmediately() {
    renderProfileScreen(initialTab = ProfileTab.Settings)

    composeTestRule.onNodeWithTag(C.Tag.profile_tab_settings).assertIsSelected()
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_overview).assertIsNotSelected()
    composeTestRule.onNodeWithTag(C.Tag.profile_settings_container).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.profile_overview_container).assertCountEquals(0)
  }

  @Test
  fun overviewHeader_fallsBackToEmailWhenUsernameBlank() {
    renderProfileScreen(
        state =
            SettingsUIState(
                profile = UserProfile("", "fallback@example.com", "Email"),
                publicProfile = null,
            )
    )

    composeTestRule.onNodeWithTag(C.Tag.profile_overview_header_card).assertIsDisplayed()
    composeTestRule.onNodeWithText("Email").assertIsDisplayed()
    // Both displayName and email show fallback@example.com when username is blank
    composeTestRule.onAllNodesWithText("fallback@example.com").assertCountEquals(2)
    composeTestRule.onNodeWithText("?").assertIsDisplayed()
  }

  @Test
  fun overviewContent_hidesBlankEmailAndBlankProviderAndRendersCustomSlots() {
    composeTestRule.setContent {
      SampleAppTheme {
        ProfileOverviewContent(
            header =
                ProfileOverviewHeader(
                    initial = "A",
                    displayName = "Alice",
                    email = "   ",
                    provider = "  ",
                    avatarBytes = null,
                ),
            modifier = Modifier.padding(4.dp),
            statsSection = { Text("Stats Slot Content") },
            achievementsSection = { Text("Achievements Slot Content") },
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.profile_overview_container).assertIsDisplayed()
    composeTestRule.onNodeWithText("Alice").assertIsDisplayed()
    composeTestRule.onNodeWithText("A").assertIsDisplayed()
    composeTestRule.onNodeWithText("Stats Slot Content").assertIsDisplayed()
    composeTestRule.onNodeWithText("Achievements Slot Content").assertIsDisplayed()
    composeTestRule.onNodeWithText("   ").assertDoesNotExist()
    composeTestRule.onNodeWithText("  ").assertDoesNotExist()
  }

  @Test
  fun showcaseSection_rendersSelectedMonumentsAndEditAction() {
    var editClicks = 0
    composeTestRule.setContent {
      SampleAppTheme {
        ProfileOverviewShowcaseSection(
            uiState =
                ProfileOverviewUiState(
                    hasLoaded = true,
                    showcase =
                        listOf(
                            ShowcaseMonument("eiffel", "Eiffel Tower"),
                            ShowcaseMonument("colosseum", "Colosseum"),
                        ),
                ),
            onEditClick = { editClicks++ },
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.profile_showcase_card).assertIsDisplayed()
    composeTestRule.onNodeWithText("Monument showcase").assertIsDisplayed()
    composeTestRule.onNodeWithText("Your best discoveries").assertIsDisplayed()
    composeTestRule.onNodeWithText("Eiffel Tower").assertIsDisplayed()
    composeTestRule.onNodeWithText("Colosseum").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.profile_showcase_edit).performClick()
    assertEquals(1, editClicks)
  }

  @Test
  fun settingsScreen_forwardsShowcaseEditAction() {
    val overviewViewModel = mock<ProfileOverviewViewModel>()
    whenever(overviewViewModel.uiState)
        .thenReturn(MutableStateFlow(ProfileOverviewUiState(hasLoaded = true)))
    var editClicks = 0

    renderProfileScreen(
        profileOverviewViewModel = overviewViewModel,
        onEditShowcaseClick = { editClicks++ },
    )

    composeTestRule.onNodeWithTag(C.Tag.profile_showcase_edit).performScrollTo().performClick()
    assertEquals(1, editClicks)
  }

  @Test
  fun settingsScreen_showsActivityAndForwardsMonumentClick() {
    val today = LocalDate.now()
    val guide =
        Guide(
            id = "guide-1",
            photoBytes = ByteArray(0),
            monumentName = "Zytglogge",
            confidence = 0.9,
            history = "History",
            facts = emptyList(),
            culture = "Culture",
            discoveryDate = System.currentTimeMillis(),
        )
    val overviewViewModel = mock<ProfileOverviewViewModel>()
    whenever(overviewViewModel.uiState)
        .thenReturn(
            MutableStateFlow(
                ProfileOverviewUiState(
                    hasLoaded = true,
                    activity = ActivityCalendar.from(listOf(guide), today, ZoneId.systemDefault()),
                )
            )
        )
    val clicked = mutableListOf<String>()

    renderProfileScreen(
        profileOverviewViewModel = overviewViewModel,
        onMonumentClick = { clicked += it },
    )

    composeTestRule.onNodeWithTag(C.Tag.profile_activity_card).performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_day_prefix + today).performClick()
    composeTestRule
        .onNodeWithTag(C.Tag.profile_activity_sheet_item_prefix + "guide-1")
        .performClick()
    assertEquals(listOf("guide-1"), clicked)
  }

  @Test
  fun showcaseSection_usesSquareThumbnailsAndCentersItems() {
    composeTestRule.setContent {
      SampleAppTheme {
        ProfileOverviewShowcaseSection(
            uiState =
                ProfileOverviewUiState(
                    hasLoaded = true,
                    showcase =
                        listOf(
                            ShowcaseMonument("bytes", "Bytes", photoBytes = samplePngBytes()),
                            ShowcaseMonument(
                                "reference",
                                "Reference",
                                photoReference = "image",
                            ),
                            ShowcaseMonument("missing", "Missing"),
                        ),
                ),
            onEditClick = {},
        )
      }
    }

    val cardBounds =
        composeTestRule.onNodeWithTag(C.Tag.profile_showcase_card).getUnclippedBoundsInRoot()
    val imageBounds =
        listOf("bytes", "reference", "missing").map {
          composeTestRule
              .onNodeWithTag("${C.Tag.profile_showcase_image}$it")
              .getUnclippedBoundsInRoot()
        }

    imageBounds.forEach { bounds ->
      assertEquals(
          bounds.right.value - bounds.left.value,
          bounds.bottom.value - bounds.top.value,
          0.1f,
      )
    }
    val groupCenter = (imageBounds.first().left.value + imageBounds.last().right.value) / 2
    val cardCenter = (cardBounds.left.value + cardBounds.right.value) / 2
    assertEquals(cardCenter, groupCenter, 1f)
  }

  @Test
  fun showcaseSection_rendersEmptyMessage() {
    composeTestRule.setContent {
      SampleAppTheme {
        ProfileOverviewShowcaseSection(
            uiState = ProfileOverviewUiState(hasLoaded = true),
            onEditClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.profile_showcase_empty).assertIsDisplayed()
    composeTestRule.onNodeWithText("No discoveries to show yet.").assertIsDisplayed()
  }

  @Test
  fun showcaseSection_staysHiddenBeforeInitialLoad() {
    composeTestRule.setContent {
      SampleAppTheme {
        ProfileOverviewShowcaseSection(
            uiState = ProfileOverviewUiState(isLoading = true),
            onEditClick = {},
        )
      }
    }

    composeTestRule.onAllNodesWithTag(C.Tag.profile_showcase_card).assertCountEquals(0)
  }

  @Test
  fun overviewContent_rendersWithAvatarBytesAndLightDarkThemes() {
    val pngBytes = samplePngBytes()
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = true) {
        ProfileTabSelector(
            selectedTab = ProfileTab.Overview,
            onTabSelected = {},
            modifier = Modifier.padding(4.dp),
        )
        ProfileOverviewContent(
            header =
                ProfileOverviewHeader(
                    initial = "R",
                    displayName = "Roamer",
                    email = "roamer@example.com",
                    provider = "Google",
                    avatarBytes = pngBytes,
                )
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.profile_overview_header_card).assertIsDisplayed()
    composeTestRule.onNodeWithText("Roamer").assertIsDisplayed()
    composeTestRule.onNodeWithText("roamer@example.com").assertIsDisplayed()
    composeTestRule.onNodeWithText("Google").assertIsDisplayed()
  }

  @Test
  fun settingsScreen_rendersInDarkTheme() {
    renderProfileScreen(darkTheme = true)

    composeTestRule.onNodeWithTag(C.Tag.profile_title).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.profile_overview_header_card).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_settings).performClick()
    composeTestRule.onNodeWithTag(C.Tag.profile_settings_container).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun frenchLocale_displaysLocalizedProfileAndTabLabels() {
    renderProfileScreen()

    composeTestRule.onNodeWithTag(C.Tag.profile_title).assertTextEquals("Profil")
    composeTestRule.onNodeWithText("Vue d'ensemble").assertIsDisplayed()
    composeTestRule.onNodeWithText("Paramètres").assertIsDisplayed()
  }

  @Test
  fun profileOverviewHeader_equalsAndHashCodeCoverAllBranches() {
    val bytesA = byteArrayOf(1, 2, 3)
    val bytesACopy = byteArrayOf(1, 2, 3)
    val bytesB = byteArrayOf(4, 5, 6)

    val base = ProfileOverviewHeader("R", "Roamer", "a@b.com", "Google", bytesA)
    val sameContent = ProfileOverviewHeader("R", "Roamer", "a@b.com", "Google", bytesACopy)
    val diffBytes = ProfileOverviewHeader("R", "Roamer", "a@b.com", "Google", bytesB)
    val nullBytes1 = ProfileOverviewHeader("R", "Roamer", "a@b.com", "Google", null)
    val nullBytes2 = ProfileOverviewHeader("R", "Roamer", "a@b.com", "Google", null)
    val diffInitial = ProfileOverviewHeader("X", "Roamer", "a@b.com", "Google", bytesA)
    val diffName = ProfileOverviewHeader("R", "Other", "a@b.com", "Google", bytesA)
    val diffEmail = ProfileOverviewHeader("R", "Roamer", "x@y.com", "Google", bytesA)
    val diffProvider = ProfileOverviewHeader("R", "Roamer", "a@b.com", "Email", bytesA)

    assertTrue(base.equals(base))
    assertEquals(base, sameContent)
    assertEquals(base.hashCode(), sameContent.hashCode())
    assertEquals(nullBytes1, nullBytes2)
    assertEquals(nullBytes1.hashCode(), nullBytes2.hashCode())

    assertNotEquals(base, diffBytes)
    assertNotEquals(base, nullBytes1)
    assertNotEquals(nullBytes1, base)
    assertNotEquals(base, diffInitial)
    assertNotEquals(base, diffName)
    assertNotEquals(base, diffEmail)
    assertNotEquals(base, diffProvider)
    assertFalse(base.equals("not a header"))
    assertFalse(base.equals(null))
  }

  private class FakeXpRepository(private val results: MutableList<() -> UserXp>) : XpRepository {
    var observes = 0

    override suspend fun getXp(): UserXp = results.first()()

    override suspend fun getXpForUser(userId: String): UserXp = results.first()()

    override fun observeXp(): Flow<UserXp> = flow {
      observes++
      emit(results.removeFirst()())
    }
  }

  @Test
  fun settingsScreen_showsXpLevelCardFromTheXpViewModel() {
    val repository = FakeXpRepository(mutableListOf({ UserXp(450) }))

    withEagerMain {
      renderProfileScreen(
          profileOverviewViewModel = loadedOverviewViewModel(),
          xpViewModel = XpViewModel(repository),
      )
    }

    composeTestRule.onNodeWithTag(C.Tag.xp_level_card).performScrollTo()
    composeTestRule.onNodeWithTag(C.Tag.xp_level_card).assertExists()
    composeTestRule.onNodeWithText("Level 3").assertExists()
  }

  @Test
  fun settingsScreen_retryReloadsTheXpAfterAnError() {
    val repository =
        FakeXpRepository(mutableListOf({ throw IllegalStateException("offline") }, { UserXp(450) }))

    withEagerMain {
      renderProfileScreen(
          profileOverviewViewModel = loadedOverviewViewModel(),
          xpViewModel = XpViewModel(repository),
      )

      composeTestRule.onNodeWithTag(C.Tag.xp_level_card_retry).performScrollTo().performClick()

      composeTestRule.onNodeWithTag(C.Tag.xp_level_card).performScrollTo()
      assertEquals(2, repository.observes)
    }
  }

  /**
   * Runs [block] with `Dispatchers.Main` set to an eager dispatcher, so the view model's
   * `viewModelScope` never depends on a main dispatcher another test left installed.
   */
  @OptIn(ExperimentalCoroutinesApi::class)
  private fun withEagerMain(block: () -> Unit) {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    try {
      block()
    } finally {
      Dispatchers.resetMain()
    }
  }

  private fun loadedOverviewViewModel(): ProfileOverviewViewModel {
    val overviewViewModel = mock<ProfileOverviewViewModel>()
    whenever(overviewViewModel.uiState)
        .thenReturn(MutableStateFlow(ProfileOverviewUiState(hasLoaded = true)))
    return overviewViewModel
  }

  private fun renderProfileScreen(
      state: SettingsUIState = SettingsUIState(),
      initialTab: ProfileTab? = null,
      darkTheme: Boolean = false,
      profileOverviewViewModel: ProfileOverviewViewModel? = null,
      xpViewModel: XpViewModel? = null,
      onEditShowcaseClick: () -> Unit = {},
      onMonumentClick: (String) -> Unit = {},
  ) {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState).thenReturn(MutableStateFlow(state))
    val cameraController = mock<CameraPermissionController>()
    whenever(cameraController.state)
        .thenReturn(MutableStateFlow(CameraPermissionState.NotDetermined))
    val locationController = mock<LocationPermissionController>()
    whenever(locationController.state)
        .thenReturn(
            MutableStateFlow(
                LocationPermissionState(
                    isGranted = false,
                    decision = LocationPermissionDecision.NOT_ASKED,
                )
            )
        )

    composeTestRule.setContent {
      SampleAppTheme(darkTheme = darkTheme) {
        if (initialTab == null) {
          SettingsScreen(
              settingsViewModel = viewModel,
              profileOverviewViewModel = profileOverviewViewModel,
              xpViewModel = xpViewModel,
              cameraPermissionController = cameraController,
              locationPermissionController = locationController,
              onEditShowcaseClick = onEditShowcaseClick,
              onMonumentClick = onMonumentClick,
          )
        } else {
          SettingsScreen(
              settingsViewModel = viewModel,
              profileOverviewViewModel = profileOverviewViewModel,
              xpViewModel = xpViewModel,
              cameraPermissionController = cameraController,
              locationPermissionController = locationController,
              initialTab = initialTab,
              onEditShowcaseClick = onEditShowcaseClick,
              onMonumentClick = onMonumentClick,
          )
        }
      }
    }
  }

  private fun samplePngBytes(): ByteArray {
    val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    return out.toByteArray()
  }
}
