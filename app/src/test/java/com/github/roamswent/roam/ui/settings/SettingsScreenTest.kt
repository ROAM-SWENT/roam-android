// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Gemini 4 Hydrogen <noreply@google.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 */

package com.github.roamswent.roam.ui.settings

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.core.os.LocaleListCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.interests.UserInterestCategories
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import com.github.roamswent.roam.model.permission.NotificationPermissionDecision
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.UserProfile
import com.github.roamswent.roam.model.theme.ThemeMode
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.permission.CameraPermissionController
import com.github.roamswent.roam.ui.permission.CameraPermissionState
import com.github.roamswent.roam.ui.permission.LocationPermissionController
import com.github.roamswent.roam.ui.permission.LocationPermissionState
import com.github.roamswent.roam.ui.permission.NotificationPermissionController
import com.github.roamswent.roam.ui.permission.NotificationPermissionState
import com.github.roamswent.roam.ui.profile.ProfileTab
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.ScreenBackground
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.mockito.Mockito.timeout
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
  @get:Rule val composeTestRule = createComposeRule()
  private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
  private var appCompatActivityController:
      org.robolectric.android.controller.ActivityController<
          androidx.appcompat.app.AppCompatActivity
      >? =
      null

  @Before
  fun setUpApplicationLocales() {
    appCompatActivityController =
        org.robolectric.Robolectric.buildActivity(
                androidx.appcompat.app.AppCompatActivity::class.java
            )
            .setup()
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
  }

  @After
  fun tearDownApplicationLocales() {
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    appCompatActivityController?.close()
    appCompatActivityController = null
  }

  /** Verifies the profile, settings sections, and initial permission statuses. */
  @Test
  fun initialState_displaysSettingsButtonsAndPermissionStatuses() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState)
        .thenReturn(
            MutableStateFlow(
                SettingsUIState(
                    cameraPermissionGranted = true,
                    locationPermissionGranted = false,
                    profile = UserProfile("Victor", "victor@epfl.ch", "Google"),
                    publicProfile = PublicProfile("uid", "roamer"),
                    interests = listOf("Architecture"),
                )
            )
        )
    val (cameraController, locationController) = permissionControllers()

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
        )
      }
    }

    composeTestRule.onNodeWithText("roamer").assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_permissions_section_header))
        .assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.settings_theme_auto).assertCountEquals(1)
    composeTestRule.onNodeWithTag(C.Tag.settings_manage_permissions_button).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.settings_sign_out_button).assertIsDisplayed()
    val signOutTop =
        composeTestRule.onNodeWithTag(C.Tag.settings_sign_out_button).getUnclippedBoundsInRoot().top
    val deleteTop =
        composeTestRule
            .onNodeWithTag(C.Tag.settings_delete_account_button)
            .getUnclippedBoundsInRoot()
            .top
    assertEquals(signOutTop, deleteTop)
    composeTestRule.onNodeWithText("victor@epfl.ch").assertIsDisplayed()
    composeTestRule.onNodeWithText("Google").assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_interests_title))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("Architecture").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Camera").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Location").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Notifications").performScrollTo().assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_camera_permission))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_location_permission))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.settings_camera_permission_tag, useUnmergedTree = true)
        .assert(
            hasAnyChild(
                hasContentDescription(context.getString(R.string.settings_permission_granted))
            )
        )
    composeTestRule
        .onNodeWithTag(C.Tag.settings_location_permission_tag, useUnmergedTree = true)
        .assert(
            hasAnyChild(
                hasContentDescription(context.getString(R.string.settings_permission_denied))
            )
        )
  }

  @Test
  @Config(qualifiers = "fr-w320dp")
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun accountActions_stackInsteadOfCuttingOffLongFrenchLabels() {
    renderSettingsScreen()

    // "Se déconnecter" cannot fit half of a 320dp row, so the buttons stack at full width.
    val signOut =
        composeTestRule.onNodeWithTag(C.Tag.settings_sign_out_button).getUnclippedBoundsInRoot()
    val delete =
        composeTestRule
            .onNodeWithTag(C.Tag.settings_delete_account_button)
            .getUnclippedBoundsInRoot()
    assertTrue(delete.top >= signOut.bottom)
    assertEquals(signOut.right - signOut.left, delete.right - delete.left)

    listOf(
            C.Tag.settings_sign_out_button to R.string.settings_sign_out,
            C.Tag.settings_delete_account_button to R.string.settings_delete_account,
        )
        .forEach { (tag, label) ->
          val results = mutableListOf<TextLayoutResult>()
          composeTestRule
              .onNode(
                  hasText(context.getString(label)) and hasAnyAncestor(hasTestTag(tag)),
                  useUnmergedTree = true,
              )
              .performScrollTo()
              .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
          val layout = results.single()
          assertTrue(layout.lineCount <= 2)
          (0 until layout.lineCount).forEach { line ->
            assertFalse("$tag label is cut off", layout.isLineEllipsized(line))
          }
        }
  }

  @Test
  fun permissionRow_isOneAccessibilityNodeWithNameAndStatus() {
    renderSettingsScreen(
        mock<SettingsViewModel>().also {
          whenever(it.uiState)
              .thenReturn(MutableStateFlow(SettingsUIState(cameraPermissionGranted = true)))
        }
    )

    composeTestRule
        .onNodeWithTag(C.Tag.settings_camera_permission_tag)
        .performScrollTo()
        .assert(hasText(context.getString(R.string.settings_camera_permission)))
        .assert(hasContentDescription(context.getString(R.string.settings_permission_granted)))
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun passwordActionLabelMatchesLinkedProvider() {
    val state = MutableStateFlow(SettingsUIState())
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState).thenReturn(state)
    renderSettingsScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_button).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_set_password))
        .assertIsDisplayed()

    state.value = SettingsUIState(hasEmailPasswordProvider = true)
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_change_password))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_button).performClick()
    verify(viewModel).clearPasswordChangeFeedback()
  }

  @Test
  fun profileUsernameCanBeEditedAndSaved() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState)
        .thenReturn(
            MutableStateFlow(SettingsUIState(publicProfile = PublicProfile("uid", "roamer")))
        )
    val (cameraController, locationController) = permissionControllers()

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.settings_username_field).performTextClearance()
    composeTestRule.onNodeWithTag(C.Tag.settings_username_field).performTextInput("new_name")
    composeTestRule.onNodeWithTag(C.Tag.settings_username_save).performClick()

    verify(viewModel).renameUsername("new_name")
  }

  @Test
  fun usernameSaving_disablesFieldAndShowsProgressIndicator() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState)
        .thenReturn(
            MutableStateFlow(
                SettingsUIState(
                    publicProfile = PublicProfile("uid", "roamer"),
                    isUsernameSaving = true,
                )
            )
        )
    val (cameraController, locationController) = permissionControllers()

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.settings_username_field).assertIsNotEnabled()
    composeTestRule.onAllNodesWithTag(C.Tag.settings_username_save).assertCountEquals(0)
    composeTestRule
        .onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
        .assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun themeSegmentedButtons_allowSelectingOneTheme() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState).thenReturn(MutableStateFlow(SettingsUIState()))
    val (cameraController, locationController) = permissionControllers()
    var themeMode by mutableStateOf(ThemeMode.AUTO)

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
            themeMode = themeMode,
            onThemeModeSelected = { themeMode = it },
        )
      }
    }

    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_theme_section_header))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_theme_auto))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_theme_light))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_theme_dark))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_auto).performScrollTo().assertIsSelected()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_dark).assertIsNotSelected()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_light).assertIsNotSelected()

    composeTestRule.onNodeWithTag(C.Tag.settings_theme_dark).performScrollTo().performClick()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_auto).assertIsNotSelected()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_dark).assertIsSelected()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_light).assertIsNotSelected()

    composeTestRule.onNodeWithTag(C.Tag.settings_theme_light).performScrollTo().performClick()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_auto).assertIsNotSelected()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_dark).assertIsNotSelected()
    composeTestRule.onNodeWithTag(C.Tag.settings_theme_light).assertIsSelected()
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun settingsScreenPreservesLightColorsAndUsesDarkThemeSurfaces() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState).thenReturn(MutableStateFlow(SettingsUIState()))
    val (cameraController, locationController) = permissionControllers()
    var darkTheme by mutableStateOf(false)
    var darkBackgroundColor = 0
    var darkCardColor = 0
    var darkTitleColor = 0

    composeTestRule.setContent {
      SampleAppTheme(darkTheme = darkTheme, dynamicColor = false) {
        if (darkTheme) {
          darkBackgroundColor = MaterialTheme.colorScheme.background.toArgb()
          darkCardColor = MaterialTheme.colorScheme.surfaceVariant.toArgb()
          darkTitleColor = MaterialTheme.colorScheme.onSurface.toArgb()
        }
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
        )
      }
    }

    val lightBackground =
        composeTestRule
            .onNodeWithTag(C.Tag.settings_screen_container)
            .captureToImage()
            .asAndroidBitmap()
    val lightProfileCard =
        composeTestRule
            .onNodeWithTag(C.Tag.settings_profile_card)
            .captureToImage()
            .asAndroidBitmap()

    assertEquals(ScreenBackground.toArgb(), lightBackground.getPixel(0, 0))
    assertTrue(containsColor(lightProfileCard, Color.White.toArgb()))

    composeTestRule.runOnIdle { darkTheme = true }

    val darkBackground =
        composeTestRule
            .onNodeWithTag(C.Tag.settings_screen_container)
            .captureToImage()
            .asAndroidBitmap()
    val darkTitle = composeTestRule.onNodeWithText("Profile").captureToImage().asAndroidBitmap()
    val darkProfileCard =
        composeTestRule
            .onNodeWithTag(C.Tag.settings_profile_card)
            .captureToImage()
            .asAndroidBitmap()
    val darkPermissionsCard =
        composeTestRule
            .onNodeWithTag(C.Tag.settings_permissions_card)
            .performScrollTo()
            .captureToImage()
            .asAndroidBitmap()
    val darkInterestsCard =
        composeTestRule
            .onNodeWithTag(C.Tag.settings_interests_card)
            .performScrollTo()
            .captureToImage()
            .asAndroidBitmap()
    val darkThemeCard =
        composeTestRule
            .onNodeWithTag(C.Tag.settings_theme_card)
            .performScrollTo()
            .captureToImage()
            .asAndroidBitmap()

    assertEquals(darkBackgroundColor, darkBackground.getPixel(0, 0))
    assertNotEquals(ScreenBackground.toArgb(), darkBackground.getPixel(0, 0))
    assertTrue(containsColor(darkTitle, darkTitleColor))
    assertNotEquals(darkBackgroundColor, darkCardColor)
    assertTrue(containsColor(darkProfileCard, darkCardColor))
    assertTrue(containsColor(darkPermissionsCard, darkCardColor))
    assertTrue(containsColor(darkInterestsCard, darkCardColor))
    assertTrue(containsColor(darkThemeCard, darkCardColor))
  }

  /** Verifies that the username editor is still available while profile data is empty. */
  @Test
  fun emptyProfileName_showsUsernameEditor() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState)
        .thenReturn(
            MutableStateFlow(
                SettingsUIState(profile = UserProfile("", "", "Account")),
            )
        )
    val (cameraController, locationController) = permissionControllers()

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.settings_username_field).assertIsDisplayed()
  }

  /**
   * Verifies that camera and location status labels follow ViewModel state changes independently.
   */
  @Test
  fun permissionStateChanges_updateCameraAndLocationStatuses() {
    val viewModel = mock<SettingsViewModel>()
    val state = MutableStateFlow(SettingsUIState())
    whenever(viewModel.uiState).thenReturn(state)
    val (cameraController, locationController) = permissionControllers()

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
        )
      }
    }

    assertPermissionStatuses(cameraGranted = false, locationGranted = false)

    state.value = SettingsUIState(cameraPermissionGranted = true, locationPermissionGranted = true)
    composeTestRule.waitForIdle()
    assertPermissionStatuses(cameraGranted = true, locationGranted = true)

    state.value = SettingsUIState(cameraPermissionGranted = false, locationPermissionGranted = true)
    composeTestRule.waitForIdle()
    assertPermissionStatuses(cameraGranted = false, locationGranted = true)
  }

  @Test
  fun notificationPermissionStateChanges_updateGrantedAndDeniedStatuses() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState).thenReturn(MutableStateFlow(SettingsUIState()))
    val (cameraController, locationController) = permissionControllers()
    val notificationController = mock<NotificationPermissionController>()
    val notificationState =
        MutableStateFlow(
            NotificationPermissionState(
                isGranted = false,
                decision = NotificationPermissionDecision.DENIED,
            )
        )
    whenever(notificationController.state).thenReturn(notificationState)

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
            notificationPermissionController = notificationController,
        )
      }
    }

    assertNotificationPermissionStatus("Denied")
    notificationState.value =
        NotificationPermissionState(
            isGranted = true,
            decision = NotificationPermissionDecision.GRANTED,
        )
    composeTestRule.waitForIdle()
    assertNotificationPermissionStatus("Granted")
  }

  /** Verifies that tapping Manage Permissions invokes the provided callback. */
  @Test
  fun managePermissionsButton_invokesCallback() {
    val viewModel = mock<SettingsViewModel>()
    val state = MutableStateFlow(SettingsUIState())
    whenever(viewModel.uiState).thenReturn(state)
    val (cameraController, locationController) = permissionControllers()
    var managePermissionsClicks = 0

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
            onManagePermissionsClick = { managePermissionsClicks++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.settings_manage_permissions_button)
        .performScrollTo()
        .performClick()

    composeTestRule.runOnIdle { assertEquals(1, managePermissionsClicks) }
  }

  /** Verifies that tapping Sign Out delegates to the ViewModel and credential manager. */
  @Test
  fun logOutButton_delegatesToViewModel() {
    val viewModel = mock<SettingsViewModel>()
    val credentialManager = mock<CredentialManager>()
    whenever(viewModel.uiState).thenReturn(MutableStateFlow(SettingsUIState()))
    val (cameraController, locationController) = permissionControllers()

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            credentialManager = credentialManager,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.settings_sign_out_button).performClick()

    verify(viewModel).signOut(credentialManager)
  }

  /** Verifies that an interest can be added from the dialog and removed from its chip. */
  @Test
  fun interests_canBeAddedAndRemoved() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState)
        .thenReturn(MutableStateFlow(SettingsUIState(interests = listOf("Architecture"))))
    val (cameraController, locationController) = permissionControllers()

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
        )
      }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.settings_add_interest_button)
        .performScrollTo()
        .performClick()
    composeTestRule
        .onAllNodesWithTag(C.Tag.settings_interest_option_prefix + "Architecture")
        .assertCountEquals(0)
    composeTestRule
        .onNodeWithTag(C.Tag.settings_interest_option_prefix + "History")
        .assertIsDisplayed()
        .performClick()
    verify(viewModel).addInterest("History")
    composeTestRule
        .onNodeWithTag(C.Tag.settings_interest_remove_prefix + "Architecture")
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithContentDescription(
            context.getString(R.string.settings_remove_interest, "Architecture")
        )
        .assertIsDisplayed()

    composeTestRule
        .onNodeWithTag(C.Tag.settings_interest_remove_prefix + "Architecture")
        .performClick()
    verify(viewModel).removeInterest("Architecture")
    composeTestRule
        .onAllNodesWithTag(C.Tag.settings_interest_remove_prefix + "Ancient history")
        .assertCountEquals(0)
  }

  /** Verifies the empty state and canonical interest options. */
  @Test
  fun interests_emptyStateAndCanonicalOptionsAreDisplayed() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState).thenReturn(MutableStateFlow(SettingsUIState()))
    val (cameraController, locationController) = permissionControllers()

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
        )
      }
    }

    composeTestRule
        .onNodeWithText("No interests selected yet.")
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.settings_add_interest_button)
        .performScrollTo()
        .performClick()
    UserInterestCategories.all.forEach { category ->
      composeTestRule
          .onNodeWithTag(C.Tag.settings_interest_option_prefix + category.id)
          .assertIsDisplayed()
    }
    composeTestRule
        .onAllNodesWithTag(C.Tag.settings_interest_option_prefix + "Museums")
        .assertCountEquals(0)
  }

  /** Verifies that the add dialog handles the case where every canonical interest is selected. */
  @Test
  fun interests_whenAllSelected_showsEmptyStateMessage() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState)
        .thenReturn(MutableStateFlow(SettingsUIState(interests = UserInterestCategories.ids)))
    val (cameraController, locationController) = permissionControllers()

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
        )
      }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.settings_add_interest_button)
        .performScrollTo()
        .performClick()
    composeTestRule
        .onNodeWithText("All available interests are already selected.")
        .assertIsDisplayed()
  }

  /** Verifies that an initially available error is shown as a toast and then cleared. */
  @Test
  fun errorState_displaysToastAndClearsErrorMessage() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState)
        .thenReturn(MutableStateFlow(SettingsUIState(errorMsg = R.string.settings_error_sign_out)))
    val (cameraController, locationController) = permissionControllers()

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
        )
      }
    }
    composeTestRule.waitForIdle()

    assertEquals(
        context.getString(R.string.settings_error_sign_out),
        ShadowToast.getTextOfLatestToast(),
    )
    verify(viewModel).clearErrorMsg()
  }

  /** Verifies that an error arriving after composition is shown and then cleared. */
  @Test
  fun errorStateAppearingAfterInitialRender_displaysToastAndClearsError() {
    val viewModel = mock<SettingsViewModel>()
    val state = MutableStateFlow(SettingsUIState())

    whenever(viewModel.uiState).thenReturn(state)
    val (cameraController, locationController) = permissionControllers()

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
        )
      }
    }

    state.value = SettingsUIState(errorMsg = R.string.settings_error_sign_out)

    composeTestRule.waitForIdle()

    assertEquals(
        context.getString(R.string.settings_error_sign_out),
        ShadowToast.getTextOfLatestToast(),
    )

    verify(viewModel).clearErrorMsg()
  }

  /** Verifies that signing out notifies the caller and shows the success toast. */
  @Test
  fun signedOutState_notifiesCallerAndShowsLogoutToast() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState).thenReturn(MutableStateFlow(SettingsUIState(signedOut = true)))
    val (cameraController, locationController) = permissionControllers()
    var signedOutCallbacks = 0

    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
            onSignedOut = { signedOutCallbacks++ },
        )
      }
    }
    composeTestRule.waitForIdle()

    assertEquals(1, signedOutCallbacks)
    assertEquals(
        context.getString(R.string.settings_logout_successful),
        ShadowToast.getTextOfLatestToast(),
    )
  }

  /** Verifies that permissions are refreshed initially and again when the lifecycle resumes. */
  @Test
  fun composition_refreshesPermissionStateInitiallyAndOnResume() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState).thenReturn(MutableStateFlow(SettingsUIState()))
    val cameraController = mock<CameraPermissionController>()
    val locationController = mock<LocationPermissionController>()
    whenever(cameraController.hasPermission()).thenReturn(false, true)
    whenever(locationController.hasPermission()).thenReturn(true, false)
    val lifecycleOwner = TestLifecycleOwner()

    composeTestRule.setContent {
      CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
        SampleAppTheme {
          SettingsScreen(
              initialTab = ProfileTab.Settings,
              settingsViewModel = viewModel,
              cameraPermissionController = cameraController,
              locationPermissionController = locationController,
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    verify(viewModel).setCameraPermissionGranted(false)
    verify(viewModel).setLocationPermissionGranted(true)

    lifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    lifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
    lifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    lifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)

    lifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

    verify(viewModel, times(2)).setCameraPermissionGranted(true)
    verify(viewModel, times(2)).setLocationPermissionGranted(false)
  }

  /** Verifies that disposing the screen removes its lifecycle permission observer. */
  @Test
  @Config(qualifiers = "w320dp")
  fun composition_removesPermissionObserverWhenDisposed() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState).thenReturn(MutableStateFlow(SettingsUIState()))
    val cameraController = mock<CameraPermissionController>()
    val locationController = mock<LocationPermissionController>()
    whenever(cameraController.hasPermission()).thenReturn(false)
    whenever(locationController.hasPermission()).thenReturn(false)
    val lifecycleOwner = TestLifecycleOwner()
    var showScreen by mutableStateOf(true)

    composeTestRule.setContent {
      CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
        SampleAppTheme {
          if (showScreen) {
            SettingsScreen(
                initialTab = ProfileTab.Settings,
                settingsViewModel = viewModel,
                cameraPermissionController = cameraController,
                locationPermissionController = locationController,
            )
          }
        }
      }
    }
    composeTestRule.waitForIdle()
    showScreen = false
    composeTestRule.waitForIdle()
    lifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

    verify(viewModel).setCameraPermissionGranted(false)
    verify(viewModel).setLocationPermissionGranted(false)
    verify(cameraController).hasPermission()
    verify(locationController).hasPermission()
  }

  @Test
  fun languageCard_rendersHeaderAndOptionsUnderDefaultLocale_regressionDetectsMissingLanguagePicker() {
    renderSettingsScreen()

    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_language_section_header))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.settings_language_option_en)
        .performScrollTo()
        .assertIsDisplayed()
        .assert(hasText("English"))
    composeTestRule
        .onNodeWithTag(C.Tag.settings_language_option_fr)
        .performScrollTo()
        .assertIsDisplayed()
        .assert(hasText("Français"))
  }

  @Test
  @Config(qualifiers = "fr")
  fun languageCard_underFrenchQualifier_rendersEndonyms_regressionDetectsTranslatedEndonyms() {
    renderSettingsScreen()

    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_language_section_header))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.settings_language_option_en)
        .performScrollTo()
        .assertIsDisplayed()
        .assert(hasText("English"))
    composeTestRule
        .onNodeWithTag(C.Tag.settings_language_option_fr)
        .performScrollTo()
        .assertIsDisplayed()
        .assert(hasText("Français"))
  }

  @Test
  fun languageCard_selectionState_fallbackToEnglishWhenLocalesEmptyAndSystemNotFrench() {
    val originalDefault = java.util.Locale.getDefault()
    try {
      java.util.Locale.setDefault(java.util.Locale.ENGLISH)
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
      renderSettingsScreen()

      composeTestRule
          .onNodeWithTag(C.Tag.settings_language_option_en)
          .performScrollTo()
          .assertIsSelected()
      composeTestRule
          .onNodeWithTag(C.Tag.settings_language_option_fr)
          .performScrollTo()
          .assertIsNotSelected()
    } finally {
      java.util.Locale.setDefault(originalDefault)
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }
  }

  @Test
  fun languageCard_selectionState_fallbackToFrenchWhenLocalesEmptyAndSystemIsFrench() {
    val originalDefault = java.util.Locale.getDefault()
    try {
      java.util.Locale.setDefault(java.util.Locale.FRENCH)
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
      renderSettingsScreen()

      composeTestRule
          .onNodeWithTag(C.Tag.settings_language_option_en)
          .performScrollTo()
          .assertIsNotSelected()
      composeTestRule
          .onNodeWithTag(C.Tag.settings_language_option_fr)
          .performScrollTo()
          .assertIsSelected()
    } finally {
      java.util.Locale.setDefault(originalDefault)
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun languageCard_selectionState_englishSelectedWhenLocaleIsEn_regressionDetectsBrokenEnSelection() {
    try {
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
      renderSettingsScreen()

      composeTestRule
          .onNodeWithTag(C.Tag.settings_language_option_en)
          .performScrollTo()
          .assertIsSelected()
      composeTestRule
          .onNodeWithTag(C.Tag.settings_language_option_fr)
          .performScrollTo()
          .assertIsNotSelected()
    } finally {
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun languageCard_selectionState_frenchSelectedWhenLocaleIsFr_regressionDetectsBrokenFrSelection() {
    try {
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("fr"))
      renderSettingsScreen()

      composeTestRule
          .onNodeWithTag(C.Tag.settings_language_option_en)
          .performScrollTo()
          .assertIsNotSelected()
      composeTestRule
          .onNodeWithTag(C.Tag.settings_language_option_fr)
          .performScrollTo()
          .assertIsSelected()
    } finally {
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }
  }

  @Test
  fun languageCard_interaction_updatesApplicationLocales_regressionDetectsSwappedOrMissingDispatch() {
    try {
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
      renderSettingsScreen()

      composeTestRule
          .onNodeWithTag(C.Tag.settings_language_option_en)
          .performScrollTo()
          .performClick()
      assertEquals("en", AppCompatDelegate.getApplicationLocales()[0]?.language)

      composeTestRule
          .onNodeWithTag(C.Tag.settings_language_option_fr)
          .performScrollTo()
          .performClick()
      assertEquals("fr", AppCompatDelegate.getApplicationLocales()[0]?.language)
    } finally {
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun languageCard_tappingAlreadyExplicitlySelectedLanguage_skipsSetApplicationLocales_regressionRedundantLocaleCall() {
    try {
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
      renderSettingsScreen()

      Mockito.mockStatic(AppCompatDelegate::class.java, Mockito.CALLS_REAL_METHODS).use { mocked ->
        composeTestRule
            .onNodeWithTag(C.Tag.settings_language_option_en)
            .performScrollTo()
            .performClick()
        mocked.verify({ AppCompatDelegate.setApplicationLocales(any()) }, never())

        composeTestRule
            .onNodeWithTag(C.Tag.settings_language_option_fr)
            .performScrollTo()
            .performClick()
        mocked.verify(
            { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("fr")) },
            times(1),
        )
      }
    } finally {
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }
  }

  @Test
  fun languageCard_tappingDefaultLanguageWhenLocalesEmpty_dispatchesSetApplicationLocales() {
    val originalDefault = java.util.Locale.getDefault()
    try {
      java.util.Locale.setDefault(java.util.Locale.ENGLISH)
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
      renderSettingsScreen()

      Mockito.mockStatic(AppCompatDelegate::class.java, Mockito.CALLS_REAL_METHODS).use { mocked ->
        composeTestRule
            .onNodeWithTag(C.Tag.settings_language_option_en)
            .performScrollTo()
            .performClick()
        mocked.verify(
            { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en")) },
            times(1),
        )
      }
    } finally {
      java.util.Locale.setDefault(originalDefault)
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }
  }

  @Test
  fun avatarErrorState_displaysToast() {
    val viewModel = mock<SettingsViewModel>()
    val state =
        MutableStateFlow(SettingsUIState(avatarErrorMsg = R.string.settings_avatar_error_update))
    whenever(viewModel.uiState).thenReturn(state)

    renderSettingsScreen(viewModel)
    composeTestRule.waitForIdle()

    assertEquals(
        context.getString(R.string.settings_avatar_error_update),
        ShadowToast.getTextOfLatestToast(),
    )
    verify(viewModel).clearAvatarError()
  }

  @Test
  fun noticeState_displaysToastAndClearsIt() {
    val viewModel = mock<SettingsViewModel>()
    val state = MutableStateFlow(SettingsUIState(noticeMsg = R.string.offline_change_pending))
    whenever(viewModel.uiState).thenReturn(state)

    renderSettingsScreen(viewModel)
    composeTestRule.waitForIdle()

    assertEquals(
        context.getString(R.string.offline_change_pending),
        ShadowToast.getTextOfLatestToast(),
    )
    verify(viewModel).clearNoticeMsg()
  }

  @Test
  fun signingOutShowsProgressOnTheDisabledButton() {
    val viewModel = mock<SettingsViewModel>()
    val state = MutableStateFlow(SettingsUIState(isSigningOut = true))
    whenever(viewModel.uiState).thenReturn(state)
    renderSettingsScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.settings_sign_out_progress, true).assertExists()
    composeTestRule
        .onNodeWithTag(C.Tag.settings_sign_out_button)
        .performScrollTo()
        .assertIsNotEnabled()
        .performClick()
    verify(viewModel, never()).signOut(any())

    state.value = state.value.copy(isSigningOut = false)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.settings_sign_out_progress, true).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.settings_sign_out_button).assertIsEnabled()
  }

  @Test
  fun offlineDialogState_showsTheOfflineDialogUntilDismissed() {
    val viewModel = mock<SettingsViewModel>()
    val state = MutableStateFlow(SettingsUIState(showOfflineDialog = true))
    whenever(viewModel.uiState).thenReturn(state)
    whenever(viewModel.dismissOfflineDialog()).then {
      state.value = state.value.copy(showOfflineDialog = false)
    }

    renderSettingsScreen(viewModel)
    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog_dismiss).performClick()
    composeTestRule.waitForIdle()

    verify(viewModel).dismissOfflineDialog()
    composeTestRule.onAllNodesWithTag(C.Tag.offline_action_dialog).assertCountEquals(0)
  }

  @Test
  fun avatarPicker_validImage_uploadsProcessedPicture() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState)
        .thenReturn(
            MutableStateFlow(SettingsUIState(publicProfile = PublicProfile("uid", "roamer")))
        )

    val file = File.createTempFile("avatar", ".jpg", context.cacheDir)
    try {
      val bitmap =
          Bitmap.createBitmap(
              640,
              480,
              Bitmap.Config.ARGB_8888,
          )
      file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
      bitmap.recycle()

      renderSettingsWithPickerResult(viewModel, Uri.fromFile(file))

      composeTestRule.onNodeWithTag("settings_avatar_picker").performClick()

      val captor = argumentCaptor<ByteArray>()
      verify(viewModel, timeout(5000)).uploadAvatar(captor.capture())

      val bytes = captor.firstValue
      val decoded =
          BitmapFactory.decodeByteArray(
              bytes,
              0,
              bytes.size,
          )

      assertEquals(512, decoded.width)
      assertEquals(512, decoded.height)
      assertTrue(bytes.size < 200 * 1024)
      decoded.recycle()
    } finally {
      file.delete()
    }
  }

  @Test
  fun avatarPicker_invalidUri_reportsError() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState).thenReturn(MutableStateFlow(SettingsUIState()))

    renderSettingsWithPickerResult(
        viewModel,
        Uri.parse("content://invalid.provider/missing.jpg"),
    )

    composeTestRule.onNodeWithTag("settings_avatar_picker").performClick()

    verify(viewModel, timeout(5000)).setAvatarError(any())

    verify(viewModel, never()).uploadAvatar(any())
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun avatarPicker_cancelled_doesNotUpload() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState).thenReturn(MutableStateFlow(SettingsUIState()))

    renderSettingsWithPickerResult(viewModel, null)

    composeTestRule.onNodeWithTag("settings_avatar_picker").performClick()

    composeTestRule.waitForIdle()

    verify(viewModel, never()).uploadAvatar(any())
    verify(viewModel, never()).setAvatarError(any())
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun changePasswordDialog_submitsPasswordsAndClosesOnSuccess() {
    val viewModel = mock<SettingsViewModel>()
    val state = MutableStateFlow(SettingsUIState(hasEmailPasswordProvider = true))
    whenever(viewModel.uiState).thenReturn(state)
    renderSettingsScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_button).performClick()

    composeTestRule
        .onNodeWithTag(C.Tag.settings_password_current_field)
        .performTextInput("oldPassword123")

    composeTestRule
        .onNodeWithTag(C.Tag.settings_password_new_field)
        .performTextInput("newPassword123")

    composeTestRule
        .onNodeWithTag(C.Tag.settings_password_confirmation_field)
        .performTextInput("newPassword123")

    composeTestRule.onNodeWithTag(C.Tag.settings_password_submit).performClick()

    verify(viewModel)
        .changePassword(
            "oldPassword123",
            "newPassword123",
            "newPassword123",
        )

    state.value = state.value.copy(passwordChangeSucceeded = true)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_dialog).assertDoesNotExist()

    assertEquals(
        context.getString(R.string.settings_password_change_success),
        ShadowToast.getTextOfLatestToast(),
    )

    verify(viewModel, times(2)).clearPasswordChangeFeedback()
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun setPasswordDialog_submitsPasswordsAndClosesOnSuccess() {
    val viewModel = mock<SettingsViewModel>()
    val state = MutableStateFlow(SettingsUIState(hasEmailPasswordProvider = false))
    whenever(viewModel.uiState).thenReturn(state)
    renderSettingsScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_button).performClick()

    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_set_password_title))
        .assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.settings_password_current_field).assertDoesNotExist()

    composeTestRule
        .onNodeWithTag(C.Tag.settings_password_new_field)
        .performTextInput("newPassword123")

    composeTestRule
        .onNodeWithTag(C.Tag.settings_password_confirmation_field)
        .performTextInput("newPassword123")

    composeTestRule.onNodeWithTag(C.Tag.settings_password_submit).performClick()

    verify(viewModel)
        .setPassword(
            any(),
            any(),
            eq("newPassword123"),
            eq("newPassword123"),
        )

    state.value = state.value.copy(passwordChangeSucceeded = true)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_dialog).assertDoesNotExist()

    assertEquals(
        context.getString(R.string.settings_password_set_success),
        ShadowToast.getTextOfLatestToast(),
    )

    verify(viewModel, times(2)).clearPasswordChangeFeedback()
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun deleteAccountDialog_offlineShowsTheOfflineDialogAndKeepsTheDeleteDialog() {
    val viewModel = mock<SettingsViewModel>()
    val state = MutableStateFlow(SettingsUIState(hasEmailPasswordProvider = true))
    whenever(viewModel.uiState).thenReturn(state)
    renderSettingsScreen(viewModel)
    composeTestRule
        .onNodeWithTag(C.Tag.settings_delete_account_button)
        .performScrollTo()
        .performClick()
    composeTestRule
        .onNodeWithTag(C.Tag.settings_delete_account_password_field)
        .performTextInput("current-password")
    composeTestRule.onNodeWithTag(C.Tag.settings_delete_account_confirm).performClick()

    state.value = state.value.copy(showOfflineDialog = true)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog_dismiss).performClick()
    verify(viewModel).dismissOfflineDialog()
    composeTestRule.onNodeWithTag(C.Tag.settings_delete_account_dialog).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun deleteAccountDialog_emailAccountSubmitsShowsFailureAndDismisses() {
    val viewModel = mock<SettingsViewModel>()
    val state = MutableStateFlow(SettingsUIState(hasEmailPasswordProvider = true))
    whenever(viewModel.uiState).thenReturn(state)
    renderSettingsScreen(viewModel)

    composeTestRule
        .onNodeWithTag(C.Tag.settings_delete_account_button)
        .performScrollTo()
        .performClick()

    verify(viewModel).clearAccountDeletionFeedback()
    composeTestRule.onNodeWithTag(C.Tag.settings_delete_account_dialog).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.settings_delete_account_password_field)
        .performTextInput("current-password")
    composeTestRule.onNodeWithTag(C.Tag.settings_delete_account_confirm).performClick()

    verify(viewModel).deleteAccount(any(), any(), eq("current-password"))
    state.value =
        state.value.copy(accountDeletionErrorMsg = R.string.settings_delete_account_network)
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_delete_account_network))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.settings_delete_account_dialog).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.settings_delete_account_cancel).performClick()

    composeTestRule.onNodeWithTag(C.Tag.settings_delete_account_dialog).assertDoesNotExist()
    verify(viewModel, times(2)).clearAccountDeletionFeedback()
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun deleteAccountDialog_googleAccountSubmitsWithoutPasswordAndCanDismiss() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState).thenReturn(MutableStateFlow(SettingsUIState()))
    renderSettingsScreen(viewModel)

    composeTestRule
        .onNodeWithTag(C.Tag.settings_delete_account_button)
        .performScrollTo()
        .performClick()

    composeTestRule.onNodeWithTag(C.Tag.settings_delete_account_password_field).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.settings_delete_account_confirm).performClick()
    verify(viewModel).deleteAccount(any(), any(), eq(""))

    composeTestRule.onNodeWithTag(C.Tag.settings_delete_account_cancel).performClick()
    composeTestRule.onNodeWithTag(C.Tag.settings_delete_account_dialog).assertDoesNotExist()
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun deleteAccountDialog_loadingDisablesPasswordAndActions() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState)
        .thenReturn(
            MutableStateFlow(
                SettingsUIState(hasEmailPasswordProvider = true, isAccountDeleting = true)
            )
        )
    renderSettingsScreen(viewModel)

    composeTestRule
        .onNodeWithTag(C.Tag.settings_delete_account_button)
        .performScrollTo()
        .performClick()

    listOf(
            C.Tag.settings_delete_account_password_field,
            C.Tag.settings_delete_account_password_visibility,
            C.Tag.settings_delete_account_confirm,
            C.Tag.settings_delete_account_cancel,
        )
        .forEach { tag ->
          composeTestRule.onNodeWithTag(tag, useUnmergedTree = true).assertIsNotEnabled()
        }
    composeTestRule.onNodeWithTag(C.Tag.settings_delete_account_dialog).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun deleteAccountDialog_passwordVisibilityCanBeToggled() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState)
        .thenReturn(MutableStateFlow(SettingsUIState(hasEmailPasswordProvider = true)))
    renderSettingsScreen(viewModel)

    composeTestRule
        .onNodeWithTag(C.Tag.settings_delete_account_button)
        .performScrollTo()
        .performClick()

    val field =
        composeTestRule.onNodeWithTag(
            C.Tag.settings_delete_account_password_field,
            useUnmergedTree = true,
        )
    val password = "password123"
    val maskedPassword = "\u2022".repeat(password.length)

    fun displayedText(): String {
      val results = mutableListOf<TextLayoutResult>()
      field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
      return results.first().layoutInput.text.text
    }

    field.performTextInput(password)
    assertEquals(maskedPassword, displayedText())
    composeTestRule
        .onNodeWithTag(C.Tag.settings_delete_account_password_visibility, useUnmergedTree = true)
        .performSemanticsAction(SemanticsActions.OnClick)
    assertEquals(password, displayedText())
    composeTestRule
        .onNodeWithTag(C.Tag.settings_delete_account_password_visibility, useUnmergedTree = true)
        .performSemanticsAction(SemanticsActions.OnClick)
    assertEquals(maskedPassword, displayedText())
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun changePasswordDialog_passwordVisibilityCanBeToggled() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState)
        .thenReturn(MutableStateFlow(SettingsUIState(hasEmailPasswordProvider = true)))
    renderSettingsScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_button).performClick()

    val fields =
        listOf(
            C.Tag.settings_password_current_field to C.Tag.settings_password_current_visibility,
            C.Tag.settings_password_new_field to C.Tag.settings_password_new_visibility,
            C.Tag.settings_password_confirmation_field to
                C.Tag.settings_password_confirmation_visibility,
        )

    val password = "password123"
    val maskedPassword = "\u2022".repeat(password.length)

    fields.forEach { (fieldTag, visibilityTag) ->
      val field = composeTestRule.onNodeWithTag(fieldTag, useUnmergedTree = true)
      val toggle = composeTestRule.onNodeWithTag(visibilityTag, useUnmergedTree = true)

      fun displayedText(): String {
        val results = mutableListOf<TextLayoutResult>()
        field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first().layoutInput.text.text
      }

      field.performTextInput(password)
      assertEquals(maskedPassword, displayedText())

      toggle.performSemanticsAction(SemanticsActions.OnClick)
      assertEquals(password, displayedText())

      toggle.performSemanticsAction(SemanticsActions.OnClick)
      assertEquals(maskedPassword, displayedText())
    }
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun changePasswordDialog_loadingDisablesAllControls() {
    val viewModel = mock<SettingsViewModel>()
    val state = MutableStateFlow(SettingsUIState(hasEmailPasswordProvider = true))
    whenever(viewModel.uiState).thenReturn(state)
    renderSettingsScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_button).performClick()

    state.value = state.value.copy(isPasswordChanging = true)
    composeTestRule.waitForIdle()

    val disabledTags =
        listOf(
            C.Tag.settings_password_current_field,
            C.Tag.settings_password_new_field,
            C.Tag.settings_password_confirmation_field,
            C.Tag.settings_password_current_visibility,
            C.Tag.settings_password_new_visibility,
            C.Tag.settings_password_confirmation_visibility,
            C.Tag.settings_password_submit,
            C.Tag.settings_password_cancel,
        )

    disabledTags.forEach { tag ->
      composeTestRule.onNodeWithTag(tag, useUnmergedTree = true).assertIsNotEnabled()
    }

    composeTestRule
        .onNode(
            hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_dialog).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun changePasswordDialog_displaysErrorAndRemainsOpen() {
    val viewModel = mock<SettingsViewModel>()
    val state = MutableStateFlow(SettingsUIState(hasEmailPasswordProvider = true))
    whenever(viewModel.uiState).thenReturn(state)
    renderSettingsScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_button).performClick()

    val errorRes = R.string.settings_error_sign_out

    state.value = state.value.copy(passwordChangeErrorMsg = errorRes)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText(context.getString(errorRes)).assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_dialog).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "w320dp")
  fun changePasswordDialog_cancelClosesDialogAndClearsFeedback() {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState)
        .thenReturn(MutableStateFlow(SettingsUIState(hasEmailPasswordProvider = true)))
    renderSettingsScreen(viewModel)

    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_button).performClick()

    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_dialog).assertIsDisplayed()

    composeTestRule.onNodeWithTag(C.Tag.settings_password_cancel).performClick()

    composeTestRule.onNodeWithTag(C.Tag.settings_change_password_dialog).assertDoesNotExist()

    verify(viewModel, times(2)).clearPasswordChangeFeedback()
    verify(viewModel, never()).changePassword(any(), any(), any())
  }

  @Test
  fun targetScrollForBottomAnchor_preservesBottomAnchorWhenContentGrows() {
    assertEquals(1350, targetScrollForBottomAnchor(newMaxValue = 1350, distanceFromBottom = 0))
    assertEquals(1310, targetScrollForBottomAnchor(newMaxValue = 1350, distanceFromBottom = 40))
  }

  @Test
  fun targetScrollForBottomAnchor_clampsShrinkingAndBoundaryInputs() {
    assertEquals(0, targetScrollForBottomAnchor(newMaxValue = 20, distanceFromBottom = 50))
    assertEquals(0, targetScrollForBottomAnchor(newMaxValue = 0, distanceFromBottom = 0))
    assertEquals(0, targetScrollForBottomAnchor(newMaxValue = 0, distanceFromBottom = 25))
    assertEquals(0, targetScrollForBottomAnchor(newMaxValue = -10, distanceFromBottom = 5))
    assertEquals(500, targetScrollForBottomAnchor(newMaxValue = 500, distanceFromBottom = -5))
  }

  @Test
  fun syncScrollToBottomAnchor_shiftsWhenContentGrowsAndNoOpsWhenAtTarget() {
    verifySyncScrollToBottomAnchor(distanceFromBottom = 0, verifyNoOpAtTarget = true)
  }

  @Test
  fun syncScrollToBottomAnchor_preservesNonZeroDistanceFromBottom() {
    verifySyncScrollToBottomAnchor(distanceFromBottom = 40, verifyNoOpAtTarget = false)
  }

  private fun verifySyncScrollToBottomAnchor(
      distanceFromBottom: Int,
      verifyNoOpAtTarget: Boolean,
  ) {
    var contentHeight by mutableStateOf(400.dp)
    lateinit var scrollState: ScrollState
    lateinit var scope: CoroutineScope

    composeTestRule.setContent {
      scrollState = rememberScrollState()
      scope = rememberCoroutineScope()
      Box(modifier = Modifier.height(200.dp).fillMaxWidth()) {
        Column(modifier = Modifier.verticalScroll(scrollState)) {
          Box(modifier = Modifier.height(contentHeight).fillMaxWidth())
        }
      }
    }

    composeTestRule.waitForIdle()
    val initialMax = scrollState.maxValue
    val initialTarget = initialMax - distanceFromBottom
    assertTrue("Expected initial target > 0", initialTarget > 0)

    composeTestRule.runOnIdle { scope.launch { scrollState.scrollTo(initialTarget) } }
    composeTestRule.waitForIdle()
    assertEquals(distanceFromBottom, scrollState.maxValue - scrollState.value)

    if (verifyNoOpAtTarget) {
      composeTestRule.runOnIdle { syncScrollToBottomAnchor(scrollState, distanceFromBottom) }
      assertEquals(initialTarget, scrollState.value)
    }

    contentHeight = 550.dp
    composeTestRule.waitForIdle()
    assertTrue("Expected maxValue to grow", scrollState.maxValue > initialMax)

    composeTestRule.runOnIdle { syncScrollToBottomAnchor(scrollState, distanceFromBottom) }

    assertEquals(distanceFromBottom, scrollState.maxValue - scrollState.value)
    assertTrue(scrollState.value > initialTarget)
  }

  @Test
  fun languageSwitch_keepsLanguageCardAnchoredWhenContentGrows() {
    val uiState = MutableStateFlow(SettingsUIState(interests = listOf("Architecture")))
    var configuration by mutableStateOf(englishConfiguration())
    renderConstrainedSettingsScreen(uiState, configuration = { configuration })

    composeTestRule
        .onNodeWithTag(C.Tag.settings_language_card)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.settings_language_option_fr).performClick()
    composeTestRule.waitForIdle()
    assertEquals("fr", AppCompatDelegate.getApplicationLocales().toLanguageTags())

    val topBefore =
        composeTestRule.onNodeWithTag(C.Tag.settings_language_card).getUnclippedBoundsInRoot().top

    // Switch LocalConfiguration to French and grow content height to trigger the layout sync.
    configuration = Configuration(configuration).apply { setLocale(Locale.FRENCH) }
    uiState.value = uiState.value.copy(interests = UserInterestCategories.ids)
    composeTestRule.waitForIdle()

    val topAfter =
        composeTestRule.onNodeWithTag(C.Tag.settings_language_card).getUnclippedBoundsInRoot().top
    assertTrue(
        "Expected LanguageCard to stay anchored (before=$topBefore, after=$topAfter)",
        abs(topAfter.value - topBefore.value) <= 1f,
    )

    // Clicking the already-selected language is a safe no-op.
    composeTestRule.onNodeWithTag(C.Tag.settings_language_option_fr).performClick()
    composeTestRule.waitForIdle()
    assertEquals("fr", AppCompatDelegate.getApplicationLocales().toLanguageTags())
  }

  @Test
  fun languageSwitch_tabSwitchClearsPendingAnchor() {
    val uiState = MutableStateFlow(SettingsUIState(interests = listOf("Architecture")))
    var configuration by mutableStateOf(englishConfiguration())
    renderConstrainedSettingsScreen(uiState, configuration = { configuration })

    composeTestRule
        .onNodeWithTag(C.Tag.settings_language_card)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.settings_language_option_fr).performClick()
    composeTestRule.waitForIdle()

    // Switch away to Overview and back to Settings via semantics click without scrolling, so
    // onTabSelected (not scrollState.isScrollInProgress) is what clears the armed pending anchor.
    composeTestRule
        .onNodeWithTag(C.Tag.profile_tab_overview)
        .performSemanticsAction(SemanticsActions.OnClick)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(C.Tag.settings_language_card).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(C.Tag.profile_tab_settings)
        .performSemanticsAction(SemanticsActions.OnClick)
    composeTestRule.waitForIdle()

    val topBefore =
        composeTestRule.onNodeWithTag(C.Tag.settings_language_card).getUnclippedBoundsInRoot().top

    configuration = Configuration(configuration).apply { setLocale(Locale.FRENCH) }
    uiState.value = uiState.value.copy(interests = UserInterestCategories.ids)
    composeTestRule.waitForIdle()

    val topAfter =
        composeTestRule.onNodeWithTag(C.Tag.settings_language_card).getUnclippedBoundsInRoot().top
    assertTrue(
        "Expected LanguageCard to move down after tab switch cleared anchor (before=$topBefore, after=$topAfter)",
        topAfter > topBefore,
    )
  }

  @Test
  fun languageSwitch_clearsPendingAnchorWhenLocaleChangesWithoutHeightChange() {
    val uiState = MutableStateFlow(SettingsUIState(interests = listOf("Architecture")))
    var configuration by mutableStateOf(englishConfiguration())
    renderConstrainedSettingsScreen(uiState, configuration = { configuration })

    composeTestRule
        .onNodeWithTag(C.Tag.settings_language_card)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.settings_language_option_fr).performClick()
    composeTestRule.waitForIdle()

    configuration = Configuration(configuration).apply { setLocale(Locale.FRENCH) }
    composeTestRule.waitForIdle()

    val topBefore =
        composeTestRule.onNodeWithTag(C.Tag.settings_language_card).getUnclippedBoundsInRoot().top
    uiState.value = uiState.value.copy(interests = UserInterestCategories.ids)
    composeTestRule.waitForIdle()

    val topAfter =
        composeTestRule.onNodeWithTag(C.Tag.settings_language_card).getUnclippedBoundsInRoot().top
    assertTrue(
        "Expected LanguageCard to move down after anchor was cleared (before=$topBefore, after=$topAfter)",
        topAfter > topBefore,
    )
  }

  private fun englishConfiguration(): Configuration =
      Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }

  private fun renderConstrainedSettingsScreen(
      uiState: MutableStateFlow<SettingsUIState>,
      configuration: (() -> Configuration)? = null,
  ) {
    val viewModel = mock<SettingsViewModel>()
    whenever(viewModel.uiState).thenReturn(uiState)
    val (cameraController, locationController) = permissionControllers()
    composeTestRule.setContent {
      val content: @Composable () -> Unit = {
        SampleAppTheme {
          Box(modifier = Modifier.height(400.dp).fillMaxWidth()) {
            SettingsScreen(
                initialTab = ProfileTab.Settings,
                settingsViewModel = viewModel,
                cameraPermissionController = cameraController,
                locationPermissionController = locationController,
            )
          }
        }
      }
      if (configuration != null) {
        CompositionLocalProvider(LocalConfiguration provides configuration()) { content() }
      } else {
        content()
      }
    }
  }

  private fun renderSettingsWithPickerResult(
      viewModel: SettingsViewModel,
      uri: Uri?,
  ) {
    val registry =
        object : ActivityResultRegistry() {
          override fun <I, O> onLaunch(
              requestCode: Int,
              contract: ActivityResultContract<I, O>,
              input: I,
              options: ActivityOptionsCompat?,
          ) {
            dispatchResult(
                requestCode,
                if (uri == null) Activity.RESULT_CANCELED else Activity.RESULT_OK,
                uri?.let { Intent().apply { data = it } },
            )
          }
        }

    val owner =
        object : ActivityResultRegistryOwner {
          override val activityResultRegistry = registry
        }

    val (cameraController, locationController) = permissionControllers()

    composeTestRule.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
        SampleAppTheme {
          SettingsScreen(
              initialTab = ProfileTab.Settings,
              settingsViewModel = viewModel,
              cameraPermissionController = cameraController,
              locationPermissionController = locationController,
          )
        }
      }
    }
  }

  private fun renderSettingsScreen(
      viewModel: SettingsViewModel =
          mock<SettingsViewModel>().also {
            whenever(it.uiState).thenReturn(MutableStateFlow(SettingsUIState()))
          }
  ) {
    val (cameraController, locationController) = permissionControllers()
    composeTestRule.setContent {
      SampleAppTheme {
        SettingsScreen(
            initialTab = ProfileTab.Settings,
            settingsViewModel = viewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
        )
      }
    }
  }

  private fun permissionControllers():
      Pair<CameraPermissionController, LocationPermissionController> {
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

    return cameraController to locationController
  }

  private fun containsColor(bitmap: Bitmap, color: Int): Boolean {
    for (y in 0 until bitmap.height) {
      for (x in 0 until bitmap.width) {
        if (bitmap.getPixel(x, y) == color) return true
      }
    }
    return false
  }

  private fun assertPermissionStatuses(cameraGranted: Boolean, locationGranted: Boolean) {
    val cameraStatus = if (cameraGranted) "Granted" else "Denied"
    val locationStatus = if (locationGranted) "Granted" else "Denied"
    composeTestRule
        .onNodeWithTag(C.Tag.settings_camera_permission_tag, useUnmergedTree = true)
        .assert(hasAnyChild(hasContentDescription(cameraStatus)))
    composeTestRule
        .onNodeWithTag(C.Tag.settings_location_permission_tag, useUnmergedTree = true)
        .assert(hasAnyChild(hasContentDescription(locationStatus)))
  }

  private fun assertNotificationPermissionStatus(status: String) {
    composeTestRule
        .onNodeWithTag(C.Tag.settings_notification_permission, useUnmergedTree = true)
        .assert(hasAnyChild(hasContentDescription(status)))
  }

  private class TestLifecycleOwner : LifecycleOwner {
    val registry = LifecycleRegistry(this)

    override val lifecycle: Lifecycle
      get() = registry
  }
}
