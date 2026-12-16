// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 * Co-authored-by: Codex <codex@openai.com>
 * Co-authored-by: Gemini 3.8 Flash <noreply@google.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.github.roamswent.roam.model.ai.ImagePayload
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.authentication.AuthenticatedUser
import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.FakeMonumentSharingRepository
import com.github.roamswent.roam.model.guide.FakeSavedGuideRepository
import com.github.roamswent.roam.model.guide.FirestoreSavedGuideRepository
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.model.guide.newestFirst
import com.github.roamswent.roam.model.interests.SharedPreferencesUserInterestsRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.notification.NotificationInstallationRepository
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import com.github.roamswent.roam.model.permission.NotificationPermissionDecision
import com.github.roamswent.roam.model.permission.SharedPreferencesLocationPermissionDecisionRepository
import com.github.roamswent.roam.model.permission.SharedPreferencesNotificationPermissionDecisionRepository
import com.github.roamswent.roam.model.profile.CachedFriendProfile
import com.github.roamswent.roam.model.profile.FirestoreFriendProfileRepository
import com.github.roamswent.roam.model.profile.FriendActivity
import com.github.roamswent.roam.model.profile.FriendActivityRepository
import com.github.roamswent.roam.model.profile.FriendProfileRepository
import com.github.roamswent.roam.model.profile.FriendShowcaseEntry
import com.github.roamswent.roam.model.profile.ProfileRepository
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileChange
import com.github.roamswent.roam.model.profile.PublicProfileException
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.profile.UserProfile
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.model.showcase.ShowcaseRepository
import com.github.roamswent.roam.model.wishlist.FirestoreWishlistRepository
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.repository.CaptureSender
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.authentication.AuthUIState
import com.github.roamswent.roam.ui.authentication.SignInViewModel
import com.github.roamswent.roam.ui.collection.FakeWishlistRepository
import com.github.roamswent.roam.ui.explore.ExploreBitmapDescriptorShadow
import com.github.roamswent.roam.ui.explore.ExploreCameraUpdateShadow
import com.github.roamswent.roam.ui.explore.ExploreFilter
import com.github.roamswent.roam.ui.explore.ExploreFilterPreferences
import com.github.roamswent.roam.ui.explore.ExploreFilterSelection
import com.github.roamswent.roam.ui.explore.ExploreMapViewShadow
import com.github.roamswent.roam.ui.explore.ExploreViewModel
import com.github.roamswent.roam.ui.explore.exploreViewModelKey
import com.github.roamswent.roam.ui.home.HomeViewModel
import com.github.roamswent.roam.ui.home.RefreshProfileOnResume
import com.github.roamswent.roam.ui.navigation.Routes
import com.github.roamswent.roam.ui.notifications.FriendRequestNotificationData
import com.github.roamswent.roam.ui.notifications.FriendRequestNotifications
import com.github.roamswent.roam.ui.notifications.NotificationNavigation
import com.github.roamswent.roam.ui.notifications.NotificationNavigationParser
import com.github.roamswent.roam.ui.notifications.NotificationNavigationRequest
import com.github.roamswent.roam.ui.permission.LocationPermissionController
import com.github.roamswent.roam.ui.profile.ActivityCalendar
import com.github.roamswent.roam.ui.profile.ProfileOverviewUiState
import com.github.roamswent.roam.ui.profile.ProfileOverviewViewModel
import com.github.roamswent.roam.ui.settings.SettingsUIState
import com.github.roamswent.roam.ui.settings.SettingsViewModel
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.UiSettings
import com.google.android.gms.maps.model.Marker
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkConstructor
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import io.mockk.verify
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify as verifyMockito
import org.mockito.kotlin.whenever
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
class MainActivityNavigationTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val locationDecisionRepository =
      SharedPreferencesLocationPermissionDecisionRepository(
          ApplicationProvider.getApplicationContext()
      )
  private val notificationDecisionRepository =
      SharedPreferencesNotificationPermissionDecisionRepository(
          ApplicationProvider.getApplicationContext()
      )
  private val locationPermissions =
      arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)

  @Before
  fun configureCameraAvailability() {
    val application: Application = ApplicationProvider.getApplicationContext()
    shadowOf(application.packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA_ANY, true)
    shadowOf(application).denyPermissions(Manifest.permission.CAMERA, *locationPermissions)
    application
        .getSharedPreferences("location_permission", Context.MODE_PRIVATE)
        .edit()
        .clear()
        .commit()
    notificationDecisionRepository.saveDecision(NotificationPermissionDecision.DENIED)
  }

  @After
  fun clearLocationDecision() {
    (ApplicationProvider.getApplicationContext() as Application)
        .getSharedPreferences("location_permission", Context.MODE_PRIVATE)
        .edit()
        .clear()
        .commit()
    (ApplicationProvider.getApplicationContext() as Application)
        .getSharedPreferences("notification_permission", Context.MODE_PRIVATE)
        .edit()
        .clear()
        .commit()
  }

  @Test
  @Config(shadows = [ExploreMapViewShadow::class, ExploreCameraUpdateShadow::class])
  fun signedInHomeWarmsExploreOnceAndSwitchingAccountsUsesSeparateState() {
    val first = testUser(uid = "explorer-a")
    val second = testUser(uid = "explorer-b")
    val authState = MutableStateFlow(AuthUIState(user = first))
    val authViewModel = mock<SignInViewModel>()
    whenever(authViewModel.uiState).thenReturn(authState)
    val recent = MutableSharedFlow<List<Guide>>(replay = 1)
    val firstGuides = MutableSharedFlow<List<Guide>>(replay = 1)
    val secondGuides = MutableStateFlow<List<Guide>>(emptyList())
    val guide =
        Guide(
            id = "eiffel",
            photoBytes = ByteArray(0),
            monumentName = "Eiffel Tower",
            confidence = 0.9,
            history = "",
            facts = emptyList(),
            culture = "",
            location = Coordinates(48.85826, 2.29450),
        )
    assertTrue(firstGuides.tryEmit(listOf(guide)))
    val map = mock<GoogleMap>()
    whenever(map.uiSettings).thenReturn(mock<UiSettings>())
    whenever(map.addMarker(any())).thenReturn(mock<Marker>())
    whenever(map.addPolygon(any())).thenReturn(mock<com.google.android.gms.maps.model.Polygon>())
    ExploreMapViewShadow.map = map
    val context = ApplicationProvider.getApplicationContext<Context>()
    val preferences = context.getSharedPreferences("explore_filters", Context.MODE_PRIVATE)
    val mine = ExploreFilterSelection(setOf(ExploreFilter.MINE))
    ExploreFilterPreferences(preferences, first.uid).save(mine)
    lateinit var navController: NavHostController
    fun exploreModel(uid: String): ExploreViewModel =
        ViewModelProvider(navController.getBackStackEntry(Routes.Home))[
            exploreViewModelKey(uid), ExploreViewModel::class.java]

    val firestore = mockk<FirebaseFirestore>(relaxed = true)
    val auth = mockk<FirebaseAuth>(relaxed = true)
    every { auth.currentUser } returns null
    mockkObject(RoamFirestore)
    mockkStatic(FirebaseAuth::class)
    mockkConstructor(FirestoreSavedGuideRepository::class, FirestoreWishlistRepository::class)
    try {
      every { RoamFirestore.instance } returns firestore
      every { FirebaseAuth.getInstance() } returns auth
      every { anyConstructed<FirestoreSavedGuideRepository>().observeRecentGuides(any()) } returns
          recent
      every { anyConstructed<FirestoreSavedGuideRepository>().observeSavedGuides() } answers
          {
            if (authState.value.user?.uid == first.uid) firstGuides else secondGuides
          }
      every { anyConstructed<FirestoreWishlistRepository>().observeWishlist() } returns
          MutableStateFlow(emptyList())

      composeTestRule.activity.setContent {
        val controller = rememberNavController()
        SideEffect { navController = controller }
        SampleAppTheme { RoamApp(authViewModel, navController = controller) }
      }
      waitAndAssertDisplayed(C.Tag.sign_in_screen_container)
      composeTestRule.runOnIdle { navController.navigate(Routes.Home) }
      waitAndAssertDisplayed(C.Tag.home_loading_indicator)
      assertEquals(0, firstGuides.subscriptionCount.value)
      assertTrue(recent.tryEmit(emptyList()))
      waitAndAssertDisplayed(C.Tag.home_screen_container)
      composeTestRule.waitUntil(5_000) { firstGuides.subscriptionCount.value == 1 }
      val warmed = composeTestRule.runOnIdle { exploreModel(first.uid) }
      composeTestRule.waitUntil(5_000) {
        warmed.monuments.value.singleOrNull()?.guideId == guide.id
      }
      assertEquals(mine, warmed.filteredMap.value.selection)

      composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
      waitAndAssertDisplayed(C.Tag.explore_screen_container)
      composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
      waitAndAssertDisplayed(C.Tag.home_screen_container)
      composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
      waitAndAssertDisplayed(C.Tag.explore_screen_container)
      composeTestRule.runOnIdle {
        assertSame(warmed, exploreModel(first.uid))
        assertEquals(listOf(guide.id), warmed.monuments.value.map { it.guideId })
      }
      composeTestRule.waitUntil(5_000) {
        warmed.filteredMap.value.personal.singleOrNull()?.guideId == guide.id
      }
      assertEquals(1, firstGuides.subscriptionCount.value)

      val secondGuide = guide.copy(id = "new-account-guide", monumentName = "Other museum")
      composeTestRule.runOnIdle {
        secondGuides.value = listOf(secondGuide)
        authState.value = AuthUIState(user = second)
      }
      composeTestRule.waitUntil(5_000) { secondGuides.subscriptionCount.value == 1 }
      val switched = composeTestRule.runOnIdle { exploreModel(second.uid) }
      assertNotSame(warmed, switched)
      assertEquals(ExploreFilterSelection(), switched.filteredMap.value.selection)
      composeTestRule.waitUntil(
          conditionDescription = "the new account displays its own saved guide",
          timeoutMillis = 5_000,
      ) {
        switched.filteredMap.value.personal.singleOrNull()?.guideId == secondGuide.id
      }
      assertEquals(listOf(guide.id), warmed.monuments.value.map { it.guideId })
    } finally {
      unmockkConstructor(FirestoreWishlistRepository::class)
      unmockkConstructor(FirestoreSavedGuideRepository::class)
      unmockkStatic(FirebaseAuth::class)
      unmockkObject(RoamFirestore)
    }
  }

  /** A new account sees onboarding after registering its username; skipping it opens Home. */
  @Test
  fun newAccountSeesOnboardingAfterRegistrationThenHome() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        publicProfileRepositoryOverride = TestPublicProfileRepository(initialProfile = null),
    )
    registerUsername()

    waitAndAssertDisplayed(C.Tag.onboarding_screen)
    assertEquals(listOf(Routes.Onboarding), backStackRoutes(checkNotNull(navController[0])))
    composeTestRule.onNodeWithTag(C.Tag.onboarding_skip).performClick()

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertEquals(listOf(Routes.Home), backStackRoutes(checkNotNull(navController[0])))
  }

  /** The Home card replays onboarding for existing users, and finishing returns to Home. */
  @Test
  fun homeCardReplaysOnboardingThenReturnsHome() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = mock())),
        onNavControllerReady = { navController[0] = it },
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    composeTestRule.onNodeWithTag(C.Tag.home_presentation_card).performClick()

    waitAndAssertDisplayed(C.Tag.onboarding_screen)
    composeTestRule.onNodeWithTag(C.Tag.onboarding_skip).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertEquals(listOf(Routes.Home), backStackRoutes(checkNotNull(navController[0])))
  }

  /** Get started on the replay returns to Home without any permission prompt. */
  @Test
  fun onboardingReplayGetStartedReturnsHomeWithoutPermissionRequest() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = mock())),
        onNavControllerReady = { navController[0] = it },
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.home_presentation_card).performClick()
    waitAndAssertDisplayed(C.Tag.onboarding_screen)

    repeat(5) { composeTestRule.onNodeWithTag(C.Tag.onboarding_next).performClick() }

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertEquals(listOf(Routes.Home), backStackRoutes(checkNotNull(navController[0])))
    assertNull(shadowOf(composeTestRule.activity).lastRequestedPermission)
  }

  /** Onboarding runs before the location permission prompt, which follows Get started. */
  @Test
  fun onboardingGetStartedRequestsLocationPermission() {
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        publicProfileRepositoryOverride = TestPublicProfileRepository(initialProfile = null),
    )
    registerUsername()
    waitAndAssertDisplayed(C.Tag.onboarding_screen)
    assertNull(shadowOf(composeTestRule.activity).lastRequestedPermission)

    repeat(5) { composeTestRule.onNodeWithTag(C.Tag.onboarding_next).performClick() }

    waitForLocationPermissionRequest()
  }

  /** Signing in to an existing account, on any device, goes straight to Home. */
  @Test
  fun signInWithExistingProfileSkipsOnboarding() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val authState = MutableStateFlow(AuthUIState())
    renderApp(authState)
    waitAndAssertDisplayed(C.Tag.sign_in_screen_container)

    authState.value = AuthUIState(user = testUser())

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.onboarding_screen).assertDoesNotExist()
  }

  /** A notification tap received during onboarding waits until Home, then opens Friends. */
  @Test
  fun notificationLaunchWaitsForOnboarding() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        notificationNavigationOnLaunch =
            NotificationNavigationRequest(
                NotificationNavigation.Friends,
                preserveBackStack = false,
            ),
        publicProfileRepositoryOverride = TestPublicProfileRepository(initialProfile = null),
    )
    registerUsername()
    waitAndAssertDisplayed(C.Tag.onboarding_screen)
    composeTestRule.waitForIdle()
    assertEquals(Routes.Onboarding, navController[0]?.currentDestination?.route)

    composeTestRule.onNodeWithTag(C.Tag.onboarding_skip).performClick()

    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      navController[0]?.currentDestination?.route == Routes.Friends
    }
    assertEquals(
        listOf(Routes.Home, Routes.Friends),
        backStackRoutes(checkNotNull(navController[0])),
    )
  }

  private fun registerUsername() {
    waitAndAssertDisplayed(C.Tag.register_profile_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.register_profile_username).performTextInput("traveler_1")
    composeTestRule.onNodeWithTag(C.Tag.register_profile_submit).performClick()
  }

  @Test
  fun startsAtSignInWithoutAccessToHomeOrScan() {
    renderApp(MutableStateFlow(AuthUIState()))
    waitAndAssertDisplayed(C.Tag.sign_in_screen_container)
    waitForGone(C.Tag.home_screen_container)
    waitForGone(C.Tag.scan_camera_screen)
  }

  @Test
  fun signUpButtonNavigatesToSignUpScreen() {
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState()),
        onNavControllerReady = { navController[0] = it },
    )

    waitAndAssertDisplayed(C.Tag.sign_in_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.sign_up_button).performClick()

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController[0]?.currentDestination?.route == Routes.SignUp
    }
    composeTestRule.onNodeWithTag(C.Tag.sign_up_screen_container).assertIsDisplayed()
  }

  @Test
  fun forgotPasswordNavigatesWithPrefilledEmailAndBackToSignIn() {
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState()),
        onNavControllerReady = { navController[0] = it },
    )

    waitAndAssertDisplayed(C.Tag.sign_in_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.sign_in_email).performTextInput("traveler@example.com")
    composeTestRule.onNodeWithTag(C.Tag.forgot_password_button).performClick()

    waitAndAssertDisplayed(C.Tag.forgot_password_screen_container)
    composeTestRule
        .onNodeWithTag(C.Tag.forgot_password_email)
        .assertTextEquals("Email", "traveler@example.com", includeEditableText = true)
    composeTestRule.onNodeWithTag(C.Tag.forgot_password_back).performClick()

    waitAndAssertDisplayed(C.Tag.sign_in_screen_container)
    assertEquals(Routes.SignIn, navController[0]?.currentDestination?.route)
  }

  @Test
  fun unverifiedEmailUserIsBlockedAtEmailVerification() {
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = mockEmailUser())),
        onNavControllerReady = { navController[0] = it },
    )

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController[0]?.currentDestination?.route == Routes.EmailVerification
    }
    composeTestRule.onNodeWithTag(C.Tag.email_verification_screen_container).assertIsDisplayed()
    waitForGone(C.Tag.home_screen_container)
  }

  @Test
  fun emailVerificationInvokesSignedInTestOverrideWhenVerified() {
    val authState = MutableStateFlow(AuthUIState(user = mockEmailUser()))
    val authViewModel = mock<SignInViewModel>()
    whenever(authViewModel.uiState).thenReturn(authState)
    doAnswer {
          it.getArgument<() -> Unit>(0).invoke()
          Unit
        }
        .whenever(authViewModel)
        .checkEmailVerification(any())
    var signedInController: LocationPermissionController? = null
    renderApp(
        authState,
        authViewModelOverride = authViewModel,
        onSignedInOverride = { signedInController = it },
    )

    waitAndAssertDisplayed(C.Tag.email_verification_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.email_verification_check).performClick()

    composeTestRule.runOnIdle { assertNotNull(signedInController) }
    verifyMockito(authViewModel).checkEmailVerification(any())
  }

  @Test
  fun emailVerificationBackSignsOutAndClearsTheBackStack() {
    val authState = MutableStateFlow(AuthUIState(user = mockEmailUser()))
    val authViewModel = mock<SignInViewModel>()
    whenever(authViewModel.uiState).thenReturn(authState)
    lateinit var navController: NavHostController
    renderApp(
        authState,
        authViewModelOverride = authViewModel,
        onNavControllerReady = { navController = it },
    )

    waitAndAssertDisplayed(C.Tag.email_verification_screen_container)
    composeTestRule
        .onNodeWithText(
            ApplicationProvider.getApplicationContext<Context>()
                .getString(R.string.email_verification_back)
        )
        .performClick()

    waitAndAssertDisplayed(C.Tag.sign_in_screen_container)
    verifyMockito(authViewModel).signOut()
    assertEquals(listOf(Routes.SignIn), backStackRoutes(navController))
  }

  /** Notification deep links wait for authentication, then open the Friends tab. */
  @Test
  fun notificationLaunchOpensFriendsAfterAuthentication() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        notificationNavigationOnLaunch =
            NotificationNavigationRequest(
                NotificationNavigation.Friends,
                preserveBackStack = false,
            ),
    )

    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      navController[0]?.currentDestination?.route == Routes.Friends
    }
    composeTestRule.onNodeWithTag(C.Tag.friends_title).assertIsDisplayed()
    assertEquals(Routes.Friends, navController[0]?.currentDestination?.route)
    assertEquals(
        listOf(Routes.Home, Routes.Friends),
        backStackRoutes(checkNotNull(navController[0])),
    )
  }

  @Test
  fun notificationLaunchWaitsForSignInBeforeOpeningFriends() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val authState = MutableStateFlow(AuthUIState())
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        authState,
        onNavControllerReady = { navController[0] = it },
        notificationNavigationOnLaunch =
            NotificationNavigationRequest(
                NotificationNavigation.Friends,
                preserveBackStack = false,
            ),
    )

    waitAndAssertDisplayed(C.Tag.sign_in_screen_container)
    assertNotEquals(Routes.Friends, navController[0]?.currentDestination?.route)

    authState.value = AuthUIState(user = testUser())

    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      navController[0]?.currentDestination?.route == Routes.Friends
    }
    composeTestRule.onNodeWithTag(C.Tag.friends_title).assertIsDisplayed()
  }

  @Test
  fun notificationTapFromAnotherScreenNavigatesToFriends() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val navController = arrayOfNulls<NavHostController>(1)
    val notificationEvents =
        MutableSharedFlow<NotificationNavigationRequest>(extraBufferCapacity = 1)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        notificationNavigationEvents = notificationEvents,
    )

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    navigateToSettings(checkNotNull(navController[0]))
    waitAndAssertDisplayed(C.Tag.profile_overview_container)
    composeTestRule.runOnIdle {
      assertTrue(
          notificationEvents.tryEmit(
              NotificationNavigationRequest(
                  NotificationNavigation.Friends,
                  preserveBackStack = true,
              )
          )
      )
    }

    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      navController[0]?.currentDestination?.route == Routes.Friends
    }

    composeTestRule.onNodeWithTag(C.Tag.friends_title).assertIsDisplayed()
    assertEquals(
        listOf(Routes.Home, Routes.Settings, Routes.Friends),
        backStackRoutes(checkNotNull(navController[0])),
    )
    composeTestRule.runOnIdle { navController[0]?.popBackStack() }
    waitAndAssertDisplayed(C.Tag.profile_overview_container)
  }

  @Test
  fun sharedMonumentNotificationNavigatesToSharedDetail() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val navController = arrayOfNulls<NavHostController>(1)
    val notificationEvents =
        MutableSharedFlow<NotificationNavigationRequest>(extraBufferCapacity = 1)
    val guide =
        Guide(
            id = "guide-1",
            photoBytes = ByteArray(0),
            monumentName = "The Tower",
            confidence = 0.9,
            history = "History",
            facts = emptyList(),
            culture = "Culture",
        )
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        notificationNavigationEvents = notificationEvents,
        monumentSharingRepository = FakeMonumentSharingRepository(mapOf("alice" to listOf(guide))),
    )

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    navigateToSettings(checkNotNull(navController[0]))
    composeTestRule.runOnIdle {
      assertTrue(
          notificationEvents.tryEmit(
              NotificationNavigationRequest(
                  NotificationNavigation.SharedMonument("alice", "guide-1"),
                  preserveBackStack = true,
              )
          )
      )
    }

    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      navController[0]?.currentDestination?.route == Routes.SharedMonumentDetailPattern
    }
    composeTestRule.runOnIdle { navController[0]?.popBackStack() }
    waitAndAssertDisplayed(C.Tag.profile_overview_container)
  }

  @Test
  fun sharedMonumentNotificationLaunchNavigatesToSharedDetailAndPopsHome() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val navController = arrayOfNulls<NavHostController>(1)
    val guide =
        Guide(
            id = "guide-1",
            photoBytes = ByteArray(0),
            monumentName = "The Tower",
            confidence = 0.9,
            history = "History",
            facts = emptyList(),
            culture = "Culture",
        )
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        notificationNavigationOnLaunch =
            NotificationNavigationRequest(
                NotificationNavigation.SharedMonument("alice", "guide-1"),
                preserveBackStack = false,
            ),
        monumentSharingRepository = FakeMonumentSharingRepository(mapOf("alice" to listOf(guide))),
    )

    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      navController[0]?.currentDestination?.route == Routes.SharedMonumentDetailPattern
    }
    assertEquals(
        listOf(Routes.Home, Routes.SharedMonumentDetailPattern),
        backStackRoutes(checkNotNull(navController[0])),
    )
    composeTestRule.runOnIdle { navController[0]?.popBackStack() }
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertEquals(Routes.Home, navController[0]?.currentDestination?.route)
  }

  @Test
  fun sharedMonumentOpenedFromFriendsShowsBackArrow() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        monumentSharingRepository = FakeMonumentSharingRepository(),
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)

    composeTestRule.runOnIdle {
      checkNotNull(navController[0]).navigate(Routes.sharedMonumentDetail("friend", "guide"))
    }
    waitAndAssertDisplayed(C.Tag.shared_monument_detail_not_found)
    composeTestRule
        .onNodeWithTag(C.Tag.monument_detail_back_button)
        .assertContentDescriptionEquals("Back")

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_back_button).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)
  }

  /** Existing server tokens are removed when notification permission is not granted. */
  @Test
  fun notificationPermissionDenialUnregistersTheDeviceToken() {
    val application: Application = ApplicationProvider.getApplicationContext()
    shadowOf(application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    notificationDecisionRepository.saveDecision(NotificationPermissionDecision.DENIED)
    val installationRepository = FakeNotificationInstallationRepository()

    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        notificationInstallationRepositoryOverride = installationRepository,
    )

    composeTestRule.waitUntil(timeoutMillis = 10_000) { installationRepository.removeCalls > 0 }
    assertEquals(0, installationRepository.synchronizeCalls)
  }

  /** Granted Android 13+ access enables synchronization of this installation's FCM token. */
  @Test
  fun notificationPermissionGrantRegistersTheDeviceToken() {
    val application: Application = ApplicationProvider.getApplicationContext()
    shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    notificationDecisionRepository.saveDecision(NotificationPermissionDecision.GRANTED)
    val installationRepository = FakeNotificationInstallationRepository()

    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        notificationInstallationRepositoryOverride = installationRepository,
    )

    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      installationRepository.synchronizeCalls > 0
    }
    assertEquals(0, installationRepository.removeCalls)
  }

  @Test
  fun notificationInstallationSynchronizationFailureDoesNotCrashApp() {
    val application: Application = ApplicationProvider.getApplicationContext()
    shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    notificationDecisionRepository.saveDecision(NotificationPermissionDecision.GRANTED)
    val installationRepository =
        FakeNotificationInstallationRepository(synchronizeFailure = IllegalStateException())

    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        notificationInstallationRepositoryOverride = installationRepository,
    )

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertEquals(1, installationRepository.synchronizeCalls)
  }

  @Test
  fun notificationInstallationRemovalFailureDoesNotCrashApp() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    notificationDecisionRepository.saveDecision(NotificationPermissionDecision.DENIED)
    val installationRepository =
        FakeNotificationInstallationRepository(removeFailure = IllegalStateException())

    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        notificationInstallationRepositoryOverride = installationRepository,
    )

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertEquals(1, installationRepository.removeCalls)
  }

  @Test
  fun firstSuccessfulSignInRequestsLocationAndGrantNavigatesToHome() {
    val authState = MutableStateFlow(AuthUIState())
    renderApp(authState)

    waitAndAssertDisplayed(C.Tag.sign_in_screen_container)
    waitForGone(C.Tag.home_screen_container)

    authState.value = AuthUIState(user = testUser())

    val request = waitForLocationPermissionRequest()
    assertEquals(locationPermissions.toSet(), request.requestedPermissions.toSet())
    waitForGone(C.Tag.home_screen_container)
    dispatchLocationPermissionResult(request, granted = true)

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    waitForGone(C.Tag.scan_camera_screen)
    assertEquals(LocationPermissionDecision.GRANTED, locationDecisionRepository.getDecision())
  }

  @Test
  fun authenticatedUserWithoutPublicProfileMustRegisterBeforeLocationPermission() {
    val repository = TestPublicProfileRepository(initialProfile = null)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        publicProfileRepositoryOverride = repository,
    )

    registerProfileAndContinue(repository)
  }

  @Test
  fun successfulSignInWithoutPublicProfileMustRegisterBeforeLocationPermission() {
    val repository = TestPublicProfileRepository(initialProfile = null)
    val authState = MutableStateFlow(AuthUIState())
    renderApp(authState, publicProfileRepositoryOverride = repository)

    authState.value = AuthUIState(user = testUser())

    registerProfileAndContinue(repository)
  }

  @Test
  fun backFromUsernameRegistrationSignsOutAndReturnsToSignIn() {
    val authState = MutableStateFlow(AuthUIState(user = testUser()))
    renderApp(
        authState,
        publicProfileRepositoryOverride = TestPublicProfileRepository(initialProfile = null),
    )

    waitAndAssertDisplayed(C.Tag.register_profile_screen_container)
    composeTestRule.activity.onBackPressedDispatcher.onBackPressed()

    waitAndAssertDisplayed(C.Tag.sign_in_google_button)
    waitForGone(C.Tag.register_profile_screen_container)
    assertNull(authState.value.user)
  }

  @Test
  fun backFromUsernameRegistrationSignOutFailureShowsErrorAndStaysOnRegistration() {
    val failure = IllegalStateException("Unable to sign out")
    val authState = MutableStateFlow(AuthUIState(user = testUser()))
    renderApp(
        authState,
        publicProfileRepositoryOverride = TestPublicProfileRepository(initialProfile = null),
        signOutFailure = failure,
    )

    waitAndAssertDisplayed(C.Tag.register_profile_screen_container)
    composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    val expectedMessage = composeTestRule.activity.getString(R.string.settings_error_sign_out)
    composeTestRule.waitUntil { ShadowToast.getTextOfLatestToast() == expectedMessage }

    assertEquals(expectedMessage, ShadowToast.getTextOfLatestToast())
    composeTestRule.onNodeWithTag(C.Tag.register_profile_screen_container).assertIsDisplayed()
    assertTrue(
        composeTestRule
            .onAllNodesWithTag(C.Tag.sign_in_google_button)
            .fetchSemanticsNodes()
            .isEmpty()
    )
  }

  @Test
  fun profileCheckFailureShowsLocalizedFallbackToast() {
    val repository = TestPublicProfileRepository(profileCheckFailure = Exception())
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        publicProfileRepositoryOverride = repository,
    )
    val expectedMessage = composeTestRule.activity.getString(R.string.register_profile_check_error)

    composeTestRule.waitUntil { ShadowToast.getTextOfLatestToast() == expectedMessage }

    assertEquals(expectedMessage, ShadowToast.getTextOfLatestToast())
  }

  @Test
  fun profileCheckFailureShowsTranslatedToastOnceAcrossNavigation() {
    val navController = arrayOfNulls<NavHostController>(1)
    val repository =
        TestPublicProfileRepository(
            profileCheckFailure = IllegalStateException("Unable to check profile"),
        )
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        publicProfileRepositoryOverride = repository,
        onNavControllerReady = { navController[0] = it },
    )
    val expectedMessage = composeTestRule.activity.getString(R.string.register_profile_check_error)
    composeTestRule.waitUntil { ShadowToast.getTextOfLatestToast() == expectedMessage }
    val toastsShown = ShadowToast.shownToastCount()

    composeTestRule.runOnIdle { checkNotNull(navController[0]).navigate(Routes.SignUp) }
    composeTestRule.waitForIdle()

    assertEquals(toastsShown, ShadowToast.shownToastCount())
  }

  @Test
  fun usernameRegistrationFailureDisplaysLocalizedFallbackError() {
    val repository =
        TestPublicProfileRepository(
            initialProfile = null,
            registrationFailure = Exception(""),
        )
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        publicProfileRepositoryOverride = repository,
    )
    waitAndAssertDisplayed(C.Tag.register_profile_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.register_profile_submit).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.register_profile_username).performTextInput("traveler_1")
    val submitButton = composeTestRule.onNodeWithTag(C.Tag.register_profile_submit)
    submitButton.performClick()

    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.register_profile_error))
        .assertIsDisplayed()

    repository.registrationFailure = PublicProfileException.UsernameTaken()
    submitButton.performClick()
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.settings_username_error_taken))
        .assertIsDisplayed()
  }

  private fun registerProfileAndContinue(repository: TestPublicProfileRepository) {
    waitAndAssertDisplayed(C.Tag.register_profile_screen_container)
    waitForGone(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.register_profile_username).performTextInput("traveler_1")
    composeTestRule.onNodeWithTag(C.Tag.register_profile_submit).performClick()

    waitAndAssertDisplayed(C.Tag.onboarding_screen)
    assertEquals("traveler_1", repository.registeredUsername)
    composeTestRule.onNodeWithTag(C.Tag.onboarding_skip).performClick()

    val request = waitForLocationPermissionRequest()
    waitForGone(C.Tag.home_screen_container)
    dispatchLocationPermissionResult(request, granted = true)

    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  @Test
  fun signInClickOverrideRunsAndNavigatesToHome() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val authViewModel = mock<SignInViewModel>()
    val authState = MutableStateFlow(AuthUIState())
    whenever(authViewModel.uiState).thenReturn(authState)
    var signInClickCount = 0

    composeTestRule.activity.setContent {
      SampleAppTheme {
        RoamApp(
            authViewModel = authViewModel,
            testOverrides =
                RoamAppTestOverrides(
                    onSignInClick = { _ -> signInClickCount++ },
                    publicProfileRepository = TestPublicProfileRepository(),
                    authRepository = fakeAuthRepository(authState),
                ),
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.sign_in_google_button).performClick()

    assertEquals(1, signInClickCount)
    composeTestRule.waitForIdle()
    waitAndAssertDisplayed(C.Tag.sign_in_screen_container)
    authState.value = AuthUIState(user = testUser())
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertNull(shadowOf(composeTestRule.activity).lastRequestedPermission)
  }

  @Test
  fun firstSuccessfulSignInWithPreGrantedLocationNavigatesAndPersistsGrant() {
    shadowOf(composeTestRule.activity).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
    val authState = MutableStateFlow(AuthUIState())
    renderApp(authState)

    authState.value = AuthUIState(user = testUser())

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertNull(shadowOf(composeTestRule.activity).lastRequestedPermission)
    assertEquals(LocationPermissionDecision.GRANTED, locationDecisionRepository.getDecision())
  }

  @Test
  fun firstSuccessfulSignInNavigatesToHomeAndPersistsLocationDenial() {
    val authState = MutableStateFlow(AuthUIState())
    renderApp(authState)

    authState.value = AuthUIState(user = testUser())

    val request = waitForLocationPermissionRequest()
    dispatchLocationPermissionResult(request, granted = false)

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertEquals(LocationPermissionDecision.DENIED, locationDecisionRepository.getDecision())
  }

  @Test
  fun persistedGrantNavigatesDirectlyToHomeWithoutRequestingLocation() {
    signInWithPersistedLocationDecision(LocationPermissionDecision.GRANTED)
  }

  @Test
  fun persistedDenialNavigatesDirectlyToHomeWithoutRequestingLocation() {
    signInWithPersistedLocationDecision(LocationPermissionDecision.DENIED)
  }

  @Test
  fun firstSignInRequestsNotificationWhenLocationDecisionAlreadyExists() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    notificationDecisionRepository.saveDecision(NotificationPermissionDecision.NOT_ASKED)
    shadowOf(composeTestRule.activity).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val authState = MutableStateFlow(AuthUIState())
    renderApp(authState)

    authState.value = AuthUIState(user = testUser())

    val request = waitForNotificationPermissionRequest()
    assertEquals(
        setOf(Manifest.permission.POST_NOTIFICATIONS),
        request.requestedPermissions.toSet(),
    )
    dispatchNotificationPermissionResult(request, granted = false)

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertEquals(
        NotificationPermissionDecision.DENIED,
        notificationDecisionRepository.getDecision(),
    )
  }

  @Test
  fun managePermissionsOpensApplicationSettings() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(onNavControllerReady = { navController = it })

    navigateToSettings(navController)
    waitAndAssertDisplayed(C.Tag.profile_tab_settings)
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_settings).performClick()

    composeTestRule
        .onNodeWithTag(C.Tag.settings_manage_permissions_button)
        .performScrollTo()
        .assertIsDisplayed()
        .performSemanticsAction(SemanticsActions.OnClick)

    composeTestRule.waitForIdle()

    val intent = shadowOf(composeTestRule.activity).nextStartedActivity
    assertNotNull(intent)
    assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
    assertEquals(
        composeTestRule.activity.packageName,
        intent.data?.schemeSpecificPart,
    )
  }

  @Test
  fun dockHomeTabFromFriendsPopsBackToSingleHomeEntry() {
    assertHomeTabPopsToSingleHomeEntry(
        C.Tag.dock_tab_friends,
        C.Tag.friends_screen_container,
    )
  }

  @Test
  fun collectionDestinationShowsSavedGuides() {
    lateinit var navController: NavHostController
    val guide =
        Guide(
            id = "eiffel",
            photoBytes = ByteArray(0),
            monumentName = "Eiffel Tower",
            confidence = 0.9,
            history = "History",
            facts = emptyList(),
            culture = "Culture",
        )
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(listOf(guide)),
    )

    composeTestRule.runOnIdle { navController.navigate(Routes.Collection) }

    waitAndAssertDisplayed(C.Tag.collection_grid)
    composeTestRule.onAllNodesWithTag(C.Tag.collection_card).assertCountEquals(1)
  }

  @Test
  fun editShowcaseDestinationRendersAndBackReturnsHome() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(onNavControllerReady = { navController = it })

    composeTestRule.runOnIdle { navController.navigate(Routes.EditShowcase) }

    waitAndAssertDisplayed(C.Tag.edit_showcase_screen)
    assertEquals(Routes.EditShowcase, navController.currentDestination?.route)
    composeTestRule.onNodeWithTag(C.Tag.edit_showcase_back_button).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertEquals(Routes.Home, navController.currentDestination?.route)
  }

  @Test
  fun editShowcaseDestinationListsMonumentsFromTheInjectedShowcaseRepository() {
    lateinit var navController: NavHostController
    val showcase =
        object : ShowcaseRepository {
          override suspend fun getAvailableMonuments() =
              listOf(ShowcaseMonument(id = "pantheon", name = "Pantheon"))

          override suspend fun getSelectedMonumentIds() = emptyList<String>()

          override suspend fun isSharingGuides() = false

          override suspend fun saveSelectedMonumentIds(
              monumentIds: List<String>,
              shareGuides: Boolean,
          ) = Unit
        }
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        showcaseRepository = showcase,
    )

    composeTestRule.runOnIdle { navController.navigate(Routes.EditShowcase) }

    waitAndAssertDisplayed(C.Tag.edit_showcase_monument_prefix + "pantheon")
  }

  @Test
  fun selectingGalleryImageFromCollectionNavigatesToGalleryReview() {
    val registry = RecordingActivityResultRegistry()
    val registryOwner =
        object : ActivityResultRegistryOwner {
          override val activityResultRegistry: ActivityResultRegistry = registry
        }
    lateinit var navController: NavHostController
    val savedGuide =
        Guide(
            id = "eiffel",
            photoBytes = ByteArray(0),
            monumentName = "Eiffel Tower",
            confidence = 0.9,
            history = "History",
            facts = emptyList(),
            culture = "Culture",
        )
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(listOf(savedGuide)),
        activityResultRegistryOwner = registryOwner,
    )

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_grid)
    composeTestRule.onNodeWithTag(C.Tag.collection_gallery_button).performClick()
    assertTrue(registry.launchedContract is ActivityResultContracts.PickVisualMedia)

    registry.dispatchResult(Activity.RESULT_CANCELED, null)
    composeTestRule.waitForIdle()
    assertEquals(Routes.Collection, navController.currentDestination?.route)

    composeTestRule.onNodeWithTag(C.Tag.collection_gallery_button).performClick()
    val selectedImageUri = Uri.parse("content://media/external/images/media/120 with space")
    registry.dispatchResult(Activity.RESULT_OK, Intent().setData(selectedImageUri))

    waitAndAssertDisplayed(C.Tag.scan_review_screen)
    val arguments = requireNotNull(navController.currentBackStackEntry?.arguments)
    assertEquals(selectedImageUri.toString(), arguments.getString("uri"))
    assertTrue(arguments.getBoolean("gallery"))
    assertTrue(arguments.getBoolean("fromCollection"))
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  @Config(
      shadows =
          [
              ExploreMapViewShadow::class,
              ExploreCameraUpdateShadow::class,
              ExploreBitmapDescriptorShadow::class,
          ]
  )
  fun tappingTheSavedGuideMapOpensExploreAtTheMonumentAndBackReturnsToTheGuide() {
    val map = mock<GoogleMap>()
    whenever(map.uiSettings).thenReturn(mock<UiSettings>())
    whenever(map.addMarker(any())).thenReturn(mock<Marker>())
    doAnswer { invocation ->
          invocation.getArgument<GoogleMap.OnMapLoadedCallback?>(0)?.onMapLoaded()
          null
        }
        .whenever(map)
        .setOnMapLoadedCallback(anyOrNull())
    ExploreMapViewShadow.map = map
    ExploreBitmapDescriptorShadow.failDescriptorCreation = false
    lateinit var navController: NavHostController
    val location = Coordinates(48.85826, 2.29450)
    val guide =
        Guide(
            id = "eiffel",
            photoBytes = ByteArray(0),
            monumentName = "Eiffel Tower",
            confidence = 0.9,
            history = "Built in 1889.",
            facts = emptyList(),
            culture = "A landmark in Paris.",
            monumentLocation = location,
        )
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(listOf(guide)),
        isOnlineOverride = true,
    )
    composeTestRule.runOnIdle { navController.navigate(Routes.Collection) }
    waitAndAssertDisplayed(C.Tag.collection_grid)
    composeTestRule.onNodeWithTag(C.Tag.collection_card).performClick()
    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_map).performScrollTo().performClick()

    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    composeTestRule.runOnIdle {
      assertEquals(Routes.Explore, navController.currentDestination?.route)
      assertArrayEquals(
          doubleArrayOf(location.latitude, location.longitude),
          navController.currentBackStackEntry
              ?.savedStateHandle
              ?.get(Routes.ExploreMonumentLocation),
          0.0,
      )
    }

    composeTestRule.activity.onBackPressedDispatcher.onBackPressed()

    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_map).performScrollTo().assertIsDisplayed()
  }

  @Test
  fun tappingASavedMonumentOpensItsDetailAndBackReturnsToCollection() {
    lateinit var navController: NavHostController
    val guide =
        Guide(
            id = "eiffel",
            photoBytes = ByteArray(0),
            monumentName = "Eiffel Tower",
            confidence = 0.9,
            history = "Built in 1889.",
            facts = listOf("It grows taller in summer."),
            culture = "A symbol of Paris.",
        )
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(listOf(guide)),
    )
    composeTestRule.runOnIdle { navController.navigate(Routes.Collection) }
    waitAndAssertDisplayed(C.Tag.collection_grid)

    composeTestRule.onNodeWithTag(C.Tag.collection_card).performClick()

    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_title).assertTextEquals("Eiffel Tower")
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_history).assertTextEquals("Built in 1889.")
    assertEquals(
        listOf(Routes.Home, Routes.Collection, Routes.MonumentDetailPattern),
        backStackRoutes(navController),
    )

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_back_button).performClick()

    waitAndAssertDisplayed(C.Tag.collection_grid)
    assertEquals(listOf(Routes.Home, Routes.Collection), backStackRoutes(navController))
  }

  @Test
  fun monumentTappedInProfileActivityOpensItsDetail() {
    lateinit var navController: NavHostController
    val today = LocalDate.now()
    val guide =
        Guide(
            id = "eiffel",
            photoBytes = ByteArray(0),
            monumentName = "Eiffel Tower",
            confidence = 0.9,
            history = "Built in 1889.",
            facts = emptyList(),
            culture = "A symbol of Paris.",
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
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(listOf(guide)),
        profileOverviewViewModel = overviewViewModel,
    )
    navigateToSettings(navController)
    waitFor(C.Tag.profile_activity_card)
    composeTestRule.onNodeWithTag(C.Tag.profile_activity_card).performScrollTo()

    composeTestRule.onNodeWithTag(C.Tag.profile_activity_day_prefix + today).performClick()
    composeTestRule
        .onNodeWithTag(C.Tag.profile_activity_sheet_item_prefix + "eiffel")
        .performClick()

    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_title).assertTextEquals("Eiffel Tower")
    assertEquals(
        listOf(Routes.Home, Routes.Settings, Routes.MonumentDetailPattern),
        backStackRoutes(navController),
    )
  }

  /** Home lists recent scans from the shared repository; tapping one opens its guide. */
  @Test
  fun recentScanOnHomeOpensItsGuide() {
    lateinit var navController: NavHostController
    val guide =
        Guide(
            id = "eiffel",
            photoBytes = ByteArray(0),
            monumentName = "Eiffel Tower",
            confidence = 0.9,
            history = "Built in 1889.",
            facts = emptyList(),
            culture = "A symbol of Paris.",
        )
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(listOf(guide)),
    )
    waitAndAssertDisplayed(C.Tag.home_recent_scan_card)

    composeTestRule.onNodeWithTag(C.Tag.home_recent_scan_card).performClick()

    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_title).assertTextEquals("Eiffel Tower")
    assertEquals(
        listOf(Routes.Home, Routes.MonumentDetailPattern),
        backStackRoutes(navController),
    )
  }

  /** Home keeps its ViewModel across tabs, so returning to it retries a failed observation. */
  @Test
  fun returningToHomeRetriesFailedRecentScans() {
    val guide =
        Guide(
            id = "eiffel",
            photoBytes = ByteArray(0),
            monumentName = "Eiffel Tower",
            confidence = 0.9,
            history = "Built in 1889.",
            facts = emptyList(),
            culture = "A symbol of Paris.",
        )
    val repository =
        FakeSavedGuideRepository(listOf(guide)).apply { loadError = IllegalStateException() }
    showAuthenticatedHome(savedGuideRepository = repository)
    waitAndAssertDisplayed(C.Tag.home_recent_scans_error)

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)
    repository.loadError = null
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()

    waitAndAssertDisplayed(C.Tag.home_recent_scan_card)
  }

  @Test
  fun scannedMonumentAppearsInCollectionThroughTheSharedRepository() {
    lateinit var navController: NavHostController
    val savedGuides = FakeSavedGuideRepository()
    val photo = ImagePayload(byteArrayOf(4, 5, 6), "image/jpeg")
    val sender =
        object : CaptureSender {
          override suspend fun send(uri: Uri): Result<MonumentGuide> =
              Result.success(
                  MonumentGuide(
                      monumentName = "Eiffel Tower",
                      confidence = 0.9,
                      history = "History",
                      facts = emptyList(),
                      culture = "Culture",
                      language = "en",
                      photo = photo,
                  )
              )
        }
    val capture = File.createTempFile("scan", ".jpg", composeTestRule.activity.cacheDir)
    val bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    capture.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
    bitmap.recycle()
    SharedPreferencesUserInterestsRepository(composeTestRule.activity).skipInterests()
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = savedGuides,
        captureSender = sender,
    )

    composeTestRule.runOnIdle {
      navController.navigate(
          "${Routes.ScanReview}?uri=${Uri.encode(Uri.fromFile(capture).toString())}"
      )
    }
    waitAndAssertDisplayed(C.Tag.scan_review_screen)
    composeTestRule.onNodeWithTag(C.Tag.scan_validate_button).performClick()
    waitAndAssertDisplayed(C.Tag.monument_detail_screen_container)
    composeTestRule.runOnIdle { navController.navigate(Routes.Collection) }

    // The scan flow saved into the same repository the collection reads.
    waitAndAssertDisplayed(C.Tag.collection_grid)
    composeTestRule.onAllNodesWithTag(C.Tag.collection_card).assertCountEquals(1)
    capture.delete()
  }

  @Test
  fun dockedScreenContentReachesIntoDockBumpOnEveryDockedScreen() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(),
    )

    assertContentReachesDockBump(C.Tag.home_screen_container)

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)
    assertContentReachesDockBump(C.Tag.friends_screen_container)

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)
    assertContentReachesDockBump(C.Tag.collection_screen)

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    assertContentReachesDockBump(C.Tag.explore_screen_container)

    composeTestRule.runOnIdle {
      assertEquals(Routes.Explore, navController.currentDestination?.route)
    }
  }

  @Test
  fun friendsDockTabShowsFriendsAndHomeTabReturnsHome() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(onNavControllerReady = { navController = it })

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    waitAndAssertDisplayed(C.Tag.friends_title)
    composeTestRule.onNodeWithTag(C.Tag.friends_title).assertTextEquals("Friends")
    composeTestRule.runOnIdle {
      assertEquals(Routes.Friends, navController.currentDestination?.route)
    }

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.runOnIdle { assertEquals(Routes.Home, navController.currentDestination?.route) }
  }

  /**
   * Pins the bottom dock navigation contract: the back stack after each step. Sign-in pops SignIn
   * inclusively, tabs stack destinations above the Home root, the Home tab pops back to that root,
   * and no flow ever duplicates entries.
   */
  @Test
  fun signInToHomeLeavesSingleHomeEntryOnBackStack() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(onNavControllerReady = { navController = it })

    assertEquals(listOf(Routes.Home), backStackRoutes(navController))
  }

  @Test
  fun dockFriendsTabFromHomeStacksFriendsAboveHome() {
    assertTabStacksAboveHome(
        C.Tag.dock_tab_friends,
        C.Tag.friends_screen_container,
        Routes.Friends,
    )
  }

  @Test
  fun alternatingDockTabsNeverDuplicateBackStackEntries() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(onNavControllerReady = { navController = it })

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)

    assertEquals(listOf(Routes.Home, Routes.Friends), backStackRoutes(navController))
  }

  @Test
  fun systemBackFromFriendsReturnsToSingleHomeEntry() {
    assertSystemBackPopsToSingleHomeEntry(
        C.Tag.dock_tab_friends,
        C.Tag.friends_screen_container,
    )
  }

  @Test
  fun systemBackFromHomeFinishesActivity() {
    showAuthenticatedHome()

    composeTestRule.activity.onBackPressedDispatcher.onBackPressed()

    composeTestRule.waitUntil { composeTestRule.activity.isFinishing }
  }

  @Test
  fun tappingSelectedDockTabLeavesBackStackUnchanged() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(onNavControllerReady = { navController = it })

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    composeTestRule.waitForIdle()
    assertEquals(listOf(Routes.Home), backStackRoutes(navController))

    composeTestRule.runOnIdle { navController.navigate(Routes.Friends) }
    waitAndAssertDisplayed(C.Tag.friends_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    composeTestRule.waitForIdle()
    assertEquals(listOf(Routes.Home, Routes.Friends), backStackRoutes(navController))
  }

  @Test
  fun dockCollectionTabFromHomeStacksCollectionAboveHome() {
    assertTabStacksAboveHome(
        C.Tag.dock_tab_collection,
        C.Tag.collection_screen,
        Routes.Collection,
    )
  }

  @Test
  fun dockExploreTabFromHomeStacksExploreAboveHome() {
    assertTabStacksAboveHome(
        C.Tag.dock_tab_explore,
        C.Tag.explore_screen_container,
        Routes.Explore,
    )
  }

  @Test
  fun crossDockTabTapReplacesDestinationWithoutStacking() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(),
    )

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_screen_container)

    assertEquals(listOf(Routes.Home, Routes.Explore), backStackRoutes(navController))
  }

  @Test
  fun dockHomeTabFromCollectionPopsBackToSingleHomeEntry() {
    assertHomeTabPopsToSingleHomeEntry(C.Tag.dock_tab_collection, C.Tag.collection_screen)
  }

  @Test
  fun dockHomeTabFromExplorePopsBackToSingleHomeEntry() {
    assertHomeTabPopsToSingleHomeEntry(
        C.Tag.dock_tab_explore,
        C.Tag.explore_screen_container,
    )
  }

  @Test
  fun systemBackFromCollectionReturnsToSingleHomeEntry() {
    assertSystemBackPopsToSingleHomeEntry(C.Tag.dock_tab_collection, C.Tag.collection_screen)
  }

  @Test
  fun systemBackFromExploreReturnsToSingleHomeEntry() {
    assertSystemBackPopsToSingleHomeEntry(C.Tag.dock_tab_explore, C.Tag.explore_screen_container)
  }

  @Test
  fun tappingSelectedDockTabOnCollectionAndExploreLeavesStackUnchanged() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(),
    )

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    composeTestRule.waitForIdle()
    assertEquals(listOf(Routes.Home, Routes.Collection), backStackRoutes(navController))

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    composeTestRule.waitForIdle()
    assertEquals(listOf(Routes.Home, Routes.Explore), backStackRoutes(navController))
  }

  @Test
  fun alternatingAllDockTabsNeverDuplicatesBackStackEntries() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(),
    )

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)
    assertEquals(listOf(Routes.Home, Routes.Friends), backStackRoutes(navController))

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)
    assertEquals(listOf(Routes.Home, Routes.Collection), backStackRoutes(navController))

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    assertEquals(listOf(Routes.Home, Routes.Explore), backStackRoutes(navController))

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)
    assertEquals(listOf(Routes.Home, Routes.Friends), backStackRoutes(navController))
  }

  @Test
  fun exploreHomeTabReturnsToSingleHomeEntry() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(onNavControllerReady = { navController = it })

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertEquals(listOf(Routes.Home), backStackRoutes(navController))
  }

  /**
   * Collection and Explore remain accessible offline, since both read saved guides from the local
   * cache, while Friends requires internet.
   */
  @Test
  fun offlineFriendsIsBlockedButCollectionAndExploreRemainAccessible() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(),
        isOnlineOverride = false,
    )

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)
    composeTestRule.onAllNodesWithTag(C.Tag.offline_action_dialog).assertCountEquals(0)
    composeTestRule.runOnIdle {
      assertEquals(Routes.Collection, navController.currentDestination?.route)
    }

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    composeTestRule.onAllNodesWithTag(C.Tag.offline_action_dialog).assertCountEquals(0)
    composeTestRule.runOnIdle {
      assertEquals(Routes.Explore, navController.currentDestination?.route)
    }

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    waitAndAssertDisplayed(C.Tag.offline_action_dialog)
    composeTestRule.runOnIdle { assertEquals(Routes.Home, navController.currentDestination?.route) }
    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog_dismiss).performClick()
    waitForGone(C.Tag.offline_action_dialog)

    composeTestRule.onAllNodesWithTag(C.Tag.offline_action_dialog).assertCountEquals(0)
    composeTestRule.runOnIdle { assertEquals(Routes.Home, navController.currentDestination?.route) }
  }

  /**
   * The dock carries five slots on every docked screen: home, explore, the scan action, collection
   * and friends all render, and every tab is enabled except the one marking the current screen as
   * selected.
   */
  @Test
  fun dockShowsAllFiveSlotsEnabledOnEveryDockedScreen() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(),
    )
    assertDockSlotsEnabledOn(
        C.Tag.home_screen_container,
        C.Tag.dock_tab_explore,
        C.Tag.dock_tab_collection,
        C.Tag.dock_tab_friends,
    )

    navigateToSettings(navController)
    assertDockSlotsEnabledOn(
        C.Tag.profile_overview_container,
        C.Tag.dock_tab_home,
        C.Tag.dock_tab_explore,
        C.Tag.dock_tab_collection,
        C.Tag.dock_tab_friends,
    )

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    assertDockSlotsEnabledOn(
        C.Tag.collection_screen,
        C.Tag.dock_tab_home,
        C.Tag.dock_tab_explore,
        C.Tag.dock_tab_friends,
    )

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    assertDockSlotsEnabledOn(
        C.Tag.explore_screen_container,
        C.Tag.dock_tab_home,
        C.Tag.dock_tab_collection,
        C.Tag.dock_tab_friends,
    )
  }

  @Test
  fun dockIsAbsentOnSignIn() {
    renderApp(MutableStateFlow(AuthUIState()))
    waitAndAssertDisplayed(C.Tag.sign_in_screen_container)

    composeTestRule.onNodeWithTag(C.Tag.dock_container).assertDoesNotExist()
  }

  @Test
  fun dockIsAbsentOnScanAndScanReview() {
    shadowOf(composeTestRule.activity).grantPermissions(Manifest.permission.CAMERA)
    lateinit var navController: NavHostController
    showAuthenticatedHome(onNavControllerReady = { navController = it })

    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()
    waitAndAssertDisplayed(C.Tag.scan_camera_screen)
    composeTestRule.onNodeWithTag(C.Tag.dock_container).assertDoesNotExist()

    composeTestRule.runOnIdle {
      navController.navigate("${Routes.ScanReview}?uri=${Uri.encode("content://test/photo.jpg")}")
    }
    waitAndAssertDisplayed(C.Tag.scan_review_screen)
    composeTestRule.onNodeWithTag(C.Tag.dock_container).assertDoesNotExist()
  }

  @Test
  fun offlineScanIsBlockedButProfileRemainsAccessible() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        isOnlineOverride = false,
    )

    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()
    waitAndAssertDisplayed(C.Tag.offline_action_dialog)
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertNull(shadowOf(composeTestRule.activity).lastRequestedPermission)

    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog_dismiss).performClick()
    waitForGone(C.Tag.offline_action_dialog)

    composeTestRule.onNodeWithTag(C.Tag.home_profile_button).performClick()
    waitAndAssertDisplayed(C.Tag.profile_overview_container)
    composeTestRule.onAllNodesWithTag(C.Tag.offline_action_dialog).assertCountEquals(0)
    composeTestRule.runOnIdle {
      assertEquals(Routes.Settings, navController.currentDestination?.route)
    }

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onAllNodesWithTag(C.Tag.offline_action_dialog).assertCountEquals(0)
    composeTestRule.runOnIdle { assertEquals(Routes.Home, navController.currentDestination?.route) }
  }

  @Test
  fun profileButtonsFromFriendsAndExploreOpenSettings() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(),
    )

    val tabs =
        listOf(
            C.Tag.dock_tab_friends to C.Tag.friends_screen_container,
            C.Tag.dock_tab_explore to C.Tag.explore_screen_container,
        )
    for ((tab, screen) in tabs) {
      composeTestRule.onNodeWithTag(tab).performClick()
      waitAndAssertDisplayed(screen)
      val profileTag =
          if (tab == C.Tag.dock_tab_explore) C.Tag.explore_profile_button
          else C.Tag.home_profile_button
      composeTestRule.onNodeWithTag(profileTag).performClick()

      waitAndAssertDisplayed(C.Tag.profile_overview_container)
      composeTestRule.runOnIdle {
        assertEquals(Routes.Settings, navController.currentDestination?.route)
      }
    }
  }

  @Test
  fun profileButtonFromCollectionReturnsToCollection() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(),
    )

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)
    composeTestRule.onNodeWithTag(C.Tag.collection_profile_button).performClick()
    waitAndAssertDisplayed(C.Tag.profile_overview_container)

    composeTestRule.runOnIdle { navController.popBackStack() }
    waitAndAssertDisplayed(C.Tag.collection_screen)
    assertEquals(Routes.Collection, navController.currentDestination?.route)
  }

  @Test
  fun profileButtonFromExploreReturnsToExplore() {
    lateinit var navController: NavHostController
    showAuthenticatedHome(onNavControllerReady = { navController = it })

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.explore_profile_button).performClick()
    waitAndAssertDisplayed(C.Tag.profile_overview_container)

    composeTestRule.runOnIdle { navController.popBackStack() }
    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    assertEquals(Routes.Explore, navController.currentDestination?.route)
  }

  @Test
  fun switchingProfileTabsDoesNotAddBackStackEntry() {
    val navController = showAuthenticatedHomeWithNavController()

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_screen_container)

    composeTestRule.onNodeWithTag(C.Tag.explore_profile_button).performClick()
    waitAndAssertDisplayed(C.Tag.profile_overview_container)
    assertEquals(
        listOf(Routes.Home, Routes.Explore, Routes.Settings),
        backStackRoutes(navController),
    )

    composeTestRule.onNodeWithTag(C.Tag.profile_tab_settings).performClick()
    waitAndAssertDisplayed(C.Tag.profile_settings_container)
    assertEquals(
        listOf(Routes.Home, Routes.Explore, Routes.Settings),
        backStackRoutes(navController),
    )

    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    assertEquals(Routes.Explore, navController.currentDestination?.route)

    composeTestRule.onNodeWithTag(C.Tag.explore_profile_button).performClick()
    waitAndAssertDisplayed(C.Tag.profile_overview_container)
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_settings).performClick()
    waitAndAssertDisplayed(C.Tag.profile_settings_container)
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_overview).performClick()
    waitAndAssertDisplayed(C.Tag.profile_overview_container)

    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    assertEquals(Routes.Explore, navController.currentDestination?.route)
  }

  @Test
  fun signedOutStateReturnsToSignInWithoutAutomaticallySigningInAgain() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val context = ApplicationProvider.getApplicationContext<Context>()
    val notificationManager = context.getSystemService(NotificationManager::class.java)
    shadowOf(notificationManager).setNotificationsEnabled(true)
    FriendRequestNotifications.showFriendRequest(
        context,
        FriendRequestNotificationData("sign-out-request", "alice", "Alice", "user"),
    )
    val authState = MutableStateFlow(AuthUIState(user = testUser()))
    val settingsViewModel = mock<SettingsViewModel>()
    whenever(settingsViewModel.uiState)
        .thenReturn(MutableStateFlow(SettingsUIState(signedOut = true)))
    var signInClickCount = 0
    lateinit var navController: NavHostController
    renderApp(
        authState,
        onSignInClickOverride = { _ -> signInClickCount++ },
        onNavControllerReady = { navController = it },
        settingsViewModel = settingsViewModel,
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    // Switching tabs saves Collection's back stack, which sign-out must discard.
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    navigateToSettings(navController)
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.sign_in_screen_container)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    waitForGone(C.Tag.home_screen_container)
    composeTestRule.waitForIdle()

    assertEquals(AuthUIState(signOutCompleted = true), authState.value)
    assertEquals(0, signInClickCount)
    assertTrue(shadowOf(notificationManager).allNotifications.isEmpty())
    composeTestRule.runOnIdle { assertFalse(navController.clearBackStack(Routes.Collection)) }
  }

  @Test
  fun signedOutUserCannotRestorePreviousNavigationState() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val authState = MutableStateFlow(AuthUIState(user = testUser()))
    val settingsState = MutableStateFlow(SettingsUIState())
    val settingsViewModel = mock<SettingsViewModel>()
    whenever(settingsViewModel.uiState).thenReturn(settingsState)
    lateinit var navController: NavHostController
    renderApp(
        authState,
        onSignInClickOverride = { _ -> authState.value = AuthUIState(user = testUser()) },
        onNavControllerReady = { navController = it },
        settingsViewModel = settingsViewModel,
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)
    val userACollectionEntryId = composeTestRule.runOnIdle {
      requireNotNull(navController.currentBackStackEntry).id
    }

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    val userAExploreEntryId = composeTestRule.runOnIdle {
      requireNotNull(navController.currentBackStackEntry).id
    }

    composeTestRule.runOnIdle {
      navController.navigate(Routes.Settings) {
        popUpTo(Routes.Home) {
          inclusive = false
          saveState = true
        }
        launchSingleTop = true
        restoreState = true
      }
    }
    waitAndAssertDisplayed(C.Tag.profile_overview_container)
    val userASettingsEntryId = composeTestRule.runOnIdle {
      requireNotNull(navController.currentBackStackEntry).id
    }

    composeTestRule.runOnIdle { settingsState.value = SettingsUIState(signedOut = true) }
    waitAndAssertDisplayed(C.Tag.sign_in_screen_container)
    composeTestRule.runOnIdle {
      listOf(Routes.Settings, Routes.Friends, Routes.Collection, Routes.Explore).forEach {
        assertFalse(navController.clearBackStack(it))
      }
      settingsState.value = SettingsUIState()
    }

    composeTestRule.onNodeWithTag(C.Tag.sign_in_google_button).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)
    val userBCollectionEntryId = composeTestRule.runOnIdle {
      requireNotNull(navController.currentBackStackEntry).id
    }
    assertNotEquals(userACollectionEntryId, userBCollectionEntryId)

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore).performClick()
    waitAndAssertDisplayed(C.Tag.explore_screen_container)
    val userBExploreEntryId = composeTestRule.runOnIdle {
      requireNotNull(navController.currentBackStackEntry).id
    }
    assertNotEquals(userAExploreEntryId, userBExploreEntryId)

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.home_profile_button).performClick()
    waitAndAssertDisplayed(C.Tag.profile_overview_container)
    val userBSettingsEntryId = composeTestRule.runOnIdle {
      requireNotNull(navController.currentBackStackEntry).id
    }
    assertNotEquals(userASettingsEntryId, userBSettingsEntryId)
  }

  @Test
  fun loginCanBeStartedAgainFromSignedOutState() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val authState = MutableStateFlow(AuthUIState(user = testUser()))
    var signInClickCount = 0
    lateinit var navController: NavHostController
    renderApp(
        authState,
        onSignInClickOverride = { _ ->
          signInClickCount++
          authState.value = AuthUIState(user = testUser())
        },
        onNavControllerReady = { navController = it },
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    navigateToSettings(navController)
    authState.value = AuthUIState(signOutCompleted = true)
    composeTestRule.runOnIdle {
      navController.navigate(Routes.SignIn) { popUpTo(navController.graph.id) { inclusive = true } }
    }
    waitAndAssertDisplayed(C.Tag.sign_in_screen_container)

    composeTestRule.onNodeWithTag(C.Tag.sign_in_google_button).performClick()

    assertEquals(1, signInClickCount)
    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  @Test
  fun revokedPersistedGrantStillNavigatesWithoutRequestingLocation() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.GRANTED)
    val authState = MutableStateFlow(AuthUIState())
    renderApp(authState)

    authState.value = AuthUIState(user = testUser())

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertNull(shadowOf(composeTestRule.activity).lastRequestedPermission)
    assertEquals(LocationPermissionDecision.GRANTED, locationDecisionRepository.getDecision())
  }

  @Test
  fun backFromScanReturnsToAuthenticatedHome() {
    shadowOf(composeTestRule.activity).grantPermissions(Manifest.permission.CAMERA)
    showAuthenticatedHome()

    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()
    waitAndAssertDisplayed(C.Tag.scan_camera_screen)

    composeTestRule.activity.onBackPressedDispatcher.onBackPressed()

    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  @Test
  fun scanEntryNavigatesToScanDestination() {
    showAuthenticatedHome()
    shadowOf(composeTestRule.activity).grantPermissions(Manifest.permission.CAMERA)
    waitFor(C.Tag.dock_scan_button)
    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()

    waitAndAssertDisplayed(C.Tag.scan_camera_screen)
    waitForGone(C.Tag.home_screen_container)
  }

  @Test
  fun denyShowsPermissionDialogWithoutNavigating() {
    showAuthenticatedHome()
    waitFor(C.Tag.dock_scan_button)
    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()
    dispatchCameraPermissionResult()

    waitAndAssertDisplayed(C.Tag.camera_permission_dialog)
    waitForGone(C.Tag.scan_camera_screen)
    composeTestRule.onNodeWithTag(C.Tag.camera_permission_settings_button).assertIsDisplayed()
  }

  @Test
  fun dismissingPermissionDialogLeavesHomeDisplayed() {
    showAuthenticatedHome()
    waitFor(C.Tag.dock_scan_button)
    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()
    dispatchCameraPermissionResult()
    waitAndAssertDisplayed(C.Tag.camera_permission_dialog)

    composeTestRule.onNodeWithTag(C.Tag.camera_permission_dismiss_button).performClick()

    waitForGone(C.Tag.camera_permission_dialog)
    waitForGone(C.Tag.scan_camera_screen)
    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  @Test
  fun denialAfterDismissShowsDialogAgain() {
    showAuthenticatedHome()
    waitFor(C.Tag.dock_scan_button)
    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()
    val firstPermissionRequest = dispatchCameraPermissionResult()
    waitAndAssertDisplayed(C.Tag.camera_permission_dialog)
    waitForGone(C.Tag.scan_camera_screen)

    composeTestRule.onNodeWithTag(C.Tag.camera_permission_dismiss_button).performClick()
    waitForGone(C.Tag.camera_permission_dialog)
    composeTestRule.onAllNodesWithTag(C.Tag.camera_permission_dialog).assertCountEquals(0)
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    waitForGone(C.Tag.scan_camera_screen)

    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()
    val secondPermissionRequest = permissionRequest()
    assertNotSame(firstPermissionRequest, secondPermissionRequest)
    dispatchCameraPermissionResult(secondPermissionRequest)

    waitAndAssertDisplayed(C.Tag.camera_permission_dialog)
    waitForGone(C.Tag.scan_camera_screen)
  }

  @Test
  fun unavailableCameraDoesNotRequestPermissionOrNavigate() {
    val application: Application = ApplicationProvider.getApplicationContext()
    shadowOf(application.packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA_ANY, false)
    showAuthenticatedHome()
    waitFor(C.Tag.dock_scan_button)

    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()

    waitForGone(C.Tag.camera_permission_dialog)
    waitForGone(C.Tag.scan_camera_screen)
    assertNull(shadowOf(composeTestRule.activity).lastRequestedPermission)
  }

  @Test
  fun unavailableCameraDisablesScanButton() {
    val application: Application = ApplicationProvider.getApplicationContext()
    shadowOf(application.packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA_ANY, false)
    showAuthenticatedHome()
    waitFor(C.Tag.dock_scan_button)

    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).assertIsNotEnabled()
  }

  @Test
  fun openingSettingsFromPermissionDialog() {
    showAuthenticatedHome()
    waitFor(C.Tag.dock_scan_button)

    composeTestRule.onNodeWithTag(C.Tag.dock_scan_button).performClick()

    dispatchCameraPermissionResult()
    waitAndAssertDisplayed(C.Tag.camera_permission_dialog)

    composeTestRule.onNodeWithTag(C.Tag.camera_permission_settings_button).performClick()

    waitForGone(C.Tag.camera_permission_dialog)
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    val intent = shadowOf(composeTestRule.activity).nextStartedActivity

    assertNotNull(intent)
    assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
    assertEquals(
        composeTestRule.activity.packageName,
        intent.data?.schemeSpecificPart,
    )
  }

  @Test
  fun scanReviewWithUriDisplaysReviewScreen() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val authViewModel = mock<SignInViewModel>()
    val authState = MutableStateFlow(AuthUIState(user = testUser()))
    whenever(authViewModel.uiState).thenReturn(authState)

    lateinit var navController: NavHostController

    composeTestRule.activity.setContent {
      val controller = rememberNavController()
      SideEffect { navController = controller }

      SampleAppTheme {
        RoamApp(
            authViewModel,
            controller,
            testOverrides =
                RoamAppTestOverrides(
                    publicProfileRepository = TestPublicProfileRepository(),
                    authRepository = fakeAuthRepository(authState),
                ),
        )
      }
    }

    waitAndAssertDisplayed(C.Tag.home_screen_container)

    composeTestRule.runOnIdle {
      navController.navigate("${Routes.ScanReview}?uri=${Uri.encode("content://test/photo.jpg")}")
    }

    waitAndAssertDisplayed(C.Tag.scan_review_screen)

    composeTestRule.runOnIdle { navController.navigate(Routes.ScanReview) }

    waitForGone(C.Tag.scan_review_screen)

    composeTestRule.runOnIdle {
      assertNull(navController.currentBackStackEntry?.arguments?.getString("uri"))
    }
  }

  @Test
  fun scanReviewWithValidImageDisplaysWithoutTestOverrides() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val firestore = mockk<FirebaseFirestore>(relaxed = true)
    val auth = mockk<FirebaseAuth>(relaxed = true)
    val navController = arrayOfNulls<NavHostController>(1)
    val imageFile = File.createTempFile("scan-review", ".jpg", composeTestRule.activity.cacheDir)
    val bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    imageFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
    bitmap.recycle()

    mockkObject(RoamFirestore)
    mockkStatic(FirebaseAuth::class)
    try {
      every { RoamFirestore.instance } returns firestore
      every { FirebaseAuth.getInstance() } returns auth
      every { auth.currentUser } returns null

      renderApp(
          MutableStateFlow(AuthUIState()),
          onNavControllerReady = { navController[0] = it },
          useTestOverrides = false,
      )
      composeTestRule.runOnIdle {
        checkNotNull(navController[0])
            .navigate("${Routes.ScanReview}?uri=${Uri.encode(Uri.fromFile(imageFile).toString())}")
      }

      waitAndAssertDisplayed(C.Tag.scan_review_screen)
      composeTestRule.onNodeWithTag(C.Tag.scan_review_photo).assertIsDisplayed()
      composeTestRule.onNodeWithTag(C.Tag.scan_retake_button).assertIsDisplayed()
      composeTestRule.onNodeWithTag(C.Tag.scan_validate_button).assertIsDisplayed()
    } finally {
      imageFile.delete()
      unmockkStatic(FirebaseAuth::class)
      unmockkObject(RoamFirestore)
    }
  }

  @Test
  fun mainActivityCreatesComposeContent() {
    val authViewModel = mock<SignInViewModel>()
    whenever(authViewModel.uiState).thenReturn(MutableStateFlow(AuthUIState()))

    val controller = Robolectric.buildActivity(MainActivity::class.java).create()

    try {
      ViewModelProvider(
          controller.get(),
          object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
              return authViewModel as T
            }
          },
      )[SignInViewModel::class.java]

      controller.start().resume().visible()

      waitAndAssertDisplayed(C.Tag.main_screen_container)
    } finally {
      controller.pause().stop().destroy()
    }
  }

  @Test
  fun mainActivityOnCreate_parsesNotificationIntentOnFreshLaunch() {
    mockkObject(NotificationNavigationParser)
    every { NotificationNavigationParser.parse(any()) } returns NotificationNavigation.Friends
    val launchIntent = Intent(FriendRequestNotifications.ACTION_OPEN_FRIENDS)
    val controller = Robolectric.buildActivity(MainActivity::class.java, launchIntent)

    try {
      controller.create().start().resume()

      verify(exactly = 1) { NotificationNavigationParser.parse(any()) }
    } finally {
      controller.destroy()
      unmockkObject(NotificationNavigationParser)
    }
  }

  @Test
  fun mainActivityOnCreate_doesNotParseNotificationIntentAfterRecreation() {
    mockkObject(NotificationNavigationParser)
    every { NotificationNavigationParser.parse(any()) } returns NotificationNavigation.Friends
    val launchIntent = Intent(FriendRequestNotifications.ACTION_OPEN_FRIENDS)
    val controller = Robolectric.buildActivity(MainActivity::class.java, launchIntent)

    try {
      controller.create(android.os.Bundle()).start().resume()

      verify(exactly = 0) { NotificationNavigationParser.parse(any()) }
    } finally {
      controller.destroy()
      unmockkObject(NotificationNavigationParser)
    }
  }

  @Test
  fun mainActivityOnNewIntent_parsesNotificationNavigation() {
    val controller = Robolectric.buildActivity(MainActivity::class.java).create()
    mockkObject(NotificationNavigationParser)
    every { NotificationNavigationParser.parse(any()) } returns NotificationNavigation.Friends
    val notificationIntent = Intent(FriendRequestNotifications.ACTION_OPEN_FRIENDS)

    try {
      MainActivity::class
          .java
          .getDeclaredMethod("onNewIntent", Intent::class.java)
          .apply { isAccessible = true }
          .invoke(controller.get(), notificationIntent)

      verify(exactly = 1) { NotificationNavigationParser.parse(notificationIntent) }
    } finally {
      controller.destroy()
      unmockkObject(NotificationNavigationParser)
    }
  }

  @Test
  fun mainActivityOnNewIntent_ignoresUnsupportedIntent() {
    val controller = Robolectric.buildActivity(MainActivity::class.java).create()
    mockkObject(NotificationNavigationParser)
    every { NotificationNavigationParser.parse(any()) } returns null
    val unsupportedIntent = Intent("unsupported")

    try {
      MainActivity::class
          .java
          .getDeclaredMethod("onNewIntent", Intent::class.java)
          .apply { isAccessible = true }
          .invoke(controller.get(), unsupportedIntent)

      verify(exactly = 1) { NotificationNavigationParser.parse(unsupportedIntent) }
    } finally {
      controller.destroy()
      unmockkObject(NotificationNavigationParser)
    }
  }

  @Test
  fun mainActivityOnCreate_populatesEmptyApplicationLocalesImmediately_regressionMissingSnapDefaultLocale() {
    val originalDefault = java.util.Locale.getDefault()
    java.util.Locale.setDefault(java.util.Locale.FRENCH)
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    assertTrue(AppCompatDelegate.getApplicationLocales().isEmpty)

    val controller = Robolectric.buildActivity(MainActivity::class.java).create()
    try {
      assertFalse(AppCompatDelegate.getApplicationLocales().isEmpty)
      assertEquals("fr", AppCompatDelegate.getApplicationLocales()[0]?.language)
    } finally {
      controller.destroy()
      AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
      java.util.Locale.setDefault(originalDefault)
    }
  }

  @Test
  fun usernameRegistrationTrimsWhitespaceBeforeSubmission() {
    val repository = TestPublicProfileRepository(initialProfile = null)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        publicProfileRepositoryOverride = repository,
    )

    waitAndAssertDisplayed(C.Tag.register_profile_screen_container)

    composeTestRule
        .onNodeWithTag(C.Tag.register_profile_username)
        .performTextInput("  Michael_Jordan     ")

    composeTestRule.onNodeWithTag(C.Tag.register_profile_submit).performClick()

    composeTestRule.waitUntil { repository.registeredUsername != null }

    assertEquals("Michael_Jordan", repository.registeredUsername)
  }

  @Test
  fun switchingTabsFromProfileDoesNotRestoreProfileLater() {
    val navController = showAuthenticatedHomeWithNavController()

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)

    composeTestRule.onNodeWithTag(C.Tag.collection_profile_button).performClick()
    waitAndAssertDisplayed(C.Tag.profile_overview_container)

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)

    assertEquals(
        listOf(Routes.Home, Routes.Friends),
        backStackRoutes(navController),
    )

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_collection).performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)

    assertEquals(
        listOf(Routes.Home, Routes.Collection),
        backStackRoutes(navController),
    )

    waitForGone(C.Tag.profile_overview_container)
  }

  @Test
  fun collectionDockTabFromProfileReturnsToCollection() {
    assertDockTabReturnsFromProfile(
        C.Tag.dock_tab_collection,
        C.Tag.collection_screen,
        C.Tag.collection_profile_button,
        Routes.Collection,
    )
  }

  @Test
  fun friendsDockTabFromProfileReturnsToFriends() {
    assertDockTabReturnsFromProfile(
        C.Tag.dock_tab_friends,
        C.Tag.friends_screen_container,
        C.Tag.home_profile_button,
        Routes.Friends,
    )
  }

  @Test
  fun exploreDockTabFromProfileReturnsToExplore() {
    assertDockTabReturnsFromProfile(
        C.Tag.dock_tab_explore,
        C.Tag.explore_screen_container,
        C.Tag.explore_profile_button,
        Routes.Explore,
    )
  }

  @Test
  fun homeDockTabFromProfileReturnsToHome() {
    val navController = showAuthenticatedHomeWithNavController()

    composeTestRule.onNodeWithTag(C.Tag.home_profile_button).performClick()

    waitAndAssertDisplayed(C.Tag.profile_overview_container)

    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()

    waitAndAssertDisplayed(C.Tag.home_screen_container)

    assertEquals(
        listOf(Routes.Home),
        backStackRoutes(navController),
    )
  }

  private fun assertDockTabReturnsFromProfile(
      tabTag: String,
      screenTag: String,
      profileTag: String,
      route: String,
  ) {
    val navController = showAuthenticatedHomeWithNavController()

    composeTestRule.onNodeWithTag(tabTag).performClick()
    waitAndAssertDisplayed(screenTag)

    composeTestRule.onNodeWithTag(profileTag).performClick()
    waitAndAssertDisplayed(C.Tag.profile_overview_container)

    assertEquals(
        listOf(Routes.Home, route, Routes.Settings),
        backStackRoutes(navController),
    )

    composeTestRule.onNodeWithTag(tabTag).performClick()
    waitAndAssertDisplayed(screenTag)

    assertEquals(
        listOf(Routes.Home, route),
        backStackRoutes(navController),
    )

    waitForGone(C.Tag.profile_overview_container)
  }

  @Test
  fun profileAvatarIsRefreshedOnResume() {
    assertAvatarRefreshOnResume(
        initialAvatar = byteArrayOf(1, 2, 3),
        updatedAvatar = byteArrayOf(4, 5, 6),
    )
  }

  @Test
  fun removedProfileAvatarIsRefreshedOnResume() {
    assertAvatarRefreshOnResume(
        initialAvatar = byteArrayOf(1, 2, 3),
        updatedAvatar = null,
    )
  }

  @Test
  fun newProfileAvatarIsRefreshedOnResume() {
    assertAvatarRefreshOnResume(
        initialAvatar = null,
        updatedAvatar = byteArrayOf(4, 5, 6),
    )
  }

  /**
   * Issue #394: an avatar removal whose Firestore write is still pending when Settings is popped
   * updates Home as soon as the write commits, without Settings being composed or a resume.
   */
  @Test
  fun avatarRemovalCommittingAfterLeavingSettingsUpdatesHome() {
    HomeViewModel.clearProfileCacheForTests()
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val repository =
        TestPublicProfileRepository(
            initialProfile =
                PublicProfile("test-user", "test_user", avatarBytes = pngAvatarBytes()),
        )
    lateinit var navController: NavHostController
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser(displayName = "Test User"))),
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(),
        publicProfileRepositoryOverride = repository,
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    // Home shows the profile photo, not the fallback initial.
    composeTestRule.waitUntil { profileBubbleTexts().isEmpty() }

    // Open Settings, then leave it while the avatar removal write is still in flight.
    composeTestRule.runOnIdle { navController.navigate(Routes.Settings) }
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle {
      assertEquals(Routes.Settings, navController.currentDestination?.route)
    }
    composeTestRule.runOnIdle { navController.popBackStack() }
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.waitForIdle()

    // The removal commits now, with Settings long gone from composition.
    composeTestRule.runOnIdle {
      repository.commitProfileChange(PublicProfileChange.AvatarUpdated("test-user", null))
    }

    // Home falls back to the profile initial, without any activity resume.
    composeTestRule.waitUntil { profileBubbleTexts().isNotEmpty() }
    assertEquals(listOf("T"), profileBubbleTexts())
  }

  private fun assertAvatarRefreshOnResume(
      initialAvatar: ByteArray?,
      updatedAvatar: ByteArray?,
  ) {
    val repository =
        TestPublicProfileRepository(
            initialProfile =
                PublicProfile(
                    "test-user",
                    "test_user",
                    avatarBytes = initialAvatar,
                )
        )

    val user = testUser(uid = "test-user")

    val authRepository = mock<AuthRepository>()
    whenever(authRepository.currentUser()).thenReturn(user)
    whenever(authRepository.currentUserFlow()).thenReturn(emptyFlow())

    lateinit var viewModel: HomeViewModel
    lateinit var lifecycle: LifecycleRegistry

    composeTestRule.runOnUiThread {
      HomeViewModel.clearProfileCacheForTests()

      viewModel = HomeViewModel(authRepository, repository)

      val owner =
          object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
          }

      lifecycle = owner.lifecycle
      lifecycle.currentState = Lifecycle.State.STARTED

      composeTestRule.activity.setContent {
        CompositionLocalProvider(LocalLifecycleOwner provides owner) {
          RefreshProfileOnResume(viewModel)
        }
      }
    }

    composeTestRule.waitForIdle()

    assertArrayEquals(initialAvatar, viewModel.avatarBytes.value)

    composeTestRule.runOnIdle {
      repository.setAvatar(updatedAvatar)

      // The avatar must remain unchanged before ON_RESUME.
      assertArrayEquals(initialAvatar, viewModel.avatarBytes.value)

      lifecycle.currentState = Lifecycle.State.RESUMED
    }

    composeTestRule.waitUntil { viewModel.avatarBytes.value.contentEquals(updatedAvatar) }

    assertArrayEquals(updatedAvatar, viewModel.avatarBytes.value)
  }

  private fun permissionRequest(): org.robolectric.shadows.ShadowActivity.PermissionsRequest {
    return checkNotNull(shadowOf(composeTestRule.activity).lastRequestedPermission)
  }

  private fun waitForLocationPermissionRequest():
      org.robolectric.shadows.ShadowActivity.PermissionsRequest {
    composeTestRule.waitUntil {
      shadowOf(composeTestRule.activity)
          .lastRequestedPermission
          ?.requestedPermissions
          ?.contains(Manifest.permission.ACCESS_FINE_LOCATION) == true
    }
    return permissionRequest()
  }

  private fun waitForNotificationPermissionRequest():
      org.robolectric.shadows.ShadowActivity.PermissionsRequest {
    composeTestRule.waitUntil {
      shadowOf(composeTestRule.activity)
          .lastRequestedPermission
          ?.requestedPermissions
          ?.contains(Manifest.permission.POST_NOTIFICATIONS) == true
    }
    return permissionRequest()
  }

  private fun dispatchNotificationPermissionResult(
      request: org.robolectric.shadows.ShadowActivity.PermissionsRequest,
      granted: Boolean,
  ) {
    if (granted) {
      shadowOf(composeTestRule.activity).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    } else {
      shadowOf(composeTestRule.activity).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }
    val result =
        if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
    composeTestRule.activity.onRequestPermissionsResult(
        request.requestCode,
        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
        intArrayOf(result),
    )
  }

  private fun dispatchLocationPermissionResult(
      request: org.robolectric.shadows.ShadowActivity.PermissionsRequest,
      granted: Boolean,
  ) {
    if (granted) {
      shadowOf(composeTestRule.activity)
          .grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
    } else {
      shadowOf(composeTestRule.activity).denyPermissions(*locationPermissions)
    }
    val result =
        if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
    composeTestRule.activity.onRequestPermissionsResult(
        request.requestCode,
        locationPermissions,
        intArrayOf(result, result),
    )
  }

  private fun signInWithPersistedLocationDecision(decision: LocationPermissionDecision) {
    locationDecisionRepository.saveDecision(decision)
    val authState = MutableStateFlow(AuthUIState())
    renderApp(authState)

    authState.value = AuthUIState(user = testUser())

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertNull(shadowOf(composeTestRule.activity).lastRequestedPermission)
    assertEquals(decision, locationDecisionRepository.getDecision())
  }

  private fun showAuthenticatedHome(
      onNavControllerReady: (NavHostController) -> Unit = {},
      savedGuideRepository: FakeSavedGuideRepository? = null,
      isOnlineOverride: Boolean? = true,
      captureSender: CaptureSender? = null,
      activityResultRegistryOwner: ActivityResultRegistryOwner? = null,
      profileOverviewViewModel: ProfileOverviewViewModel? = null,
      showcaseRepository: ShowcaseRepository? = null,
  ) {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = onNavControllerReady,
        savedGuideRepository = savedGuideRepository,
        profileOverviewViewModel = profileOverviewViewModel,
        isOnlineOverride = isOnlineOverride,
        captureSender = captureSender,
        activityResultRegistryOwner = activityResultRegistryOwner,
        showcaseRepository = showcaseRepository,
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)
  }

  @Test
  fun friendCollectionRouteShowsMonumentsSharedByTheFriendAndOpensTheirDetail() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val shared =
        Guide(
            id = "shared-1",
            photoBytes = ByteArray(0),
            monumentName = "Louvre",
            confidence = 0.9,
            history = "A museum.",
            facts = emptyList(),
            culture = "French.",
            shareSettings = MonumentShareSettings(audience = ShareAudience.ALL_FRIENDS),
        )
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        monumentSharingRepository =
            FakeMonumentSharingRepository(mapOf("friend-uid" to listOf(shared))),
        wishlistRepository = FakeWishlistRepository(),
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    composeTestRule.runOnIdle {
      checkNotNull(navController[0]).navigate(Routes.friendCollection("friend-uid", "Alice"))
    }

    waitAndAssertDisplayed(C.Tag.collection_screen)
    composeTestRule.onNodeWithTag(C.Tag.collection_title).assertTextEquals("Alice's monuments")
    composeTestRule.onNodeWithTag(C.Tag.dock_container).assertIsDisplayed()
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithTag(C.Tag.collection_card).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag(C.Tag.collection_card).performClick()

    waitAndAssertDisplayed(C.Tag.monument_detail_title)
    composeTestRule.onNodeWithTag(C.Tag.dock_container).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_title).assertTextEquals("Louvre")
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_wishlist_button).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.monument_detail_back_button)
        .assertContentDescriptionEquals("Back")
        .performClick()
    waitAndAssertDisplayed(C.Tag.collection_screen)
    composeTestRule.onNodeWithTag(C.Tag.dock_container).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.collection_back_button).performClick()
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      navController[0]?.currentDestination?.route != Routes.FriendCollectionPattern
    }
  }

  @Test
  fun friendCardOpensProfileAndTransfersAvatarState() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val friendRepository = mockk<FriendRepository>()
    coEvery { friendRepository.getFriends() } returns listOf(Friendship("f", "friend-uid"))
    coEvery { friendRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendRepository.getBlockedUids() } returns emptySet()
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        publicProfileRepositoryOverride =
            TestPublicProfileRepository(
                profiles =
                    mapOf(
                        "friend-uid" to
                            PublicProfile(
                                uid = "friend-uid",
                                username = "Alice",
                                avatarBytes = byteArrayOf(1, 2, 3),
                            )
                    )
            ),
        friendRepository = friendRepository,
        friendProfileRepository =
            object : FriendProfileRepository {
              override suspend fun getProfile(friendUid: String) =
                  PublicProfile(uid = friendUid, username = "Alice", verifiedMonumentCount = 9)

              override suspend fun getShowcase(friendUid: String) =
                  listOf(
                      FriendShowcaseEntry(
                          id = "shared-guide",
                          title = "Louvre",
                          location = "Paris, France",
                      )
                  )

              override suspend fun getAcceptedFriendCount(friendUid: String) = 5

              override suspend fun getShowcasedGuide(friendUid: String, guideId: String): Guide =
                  Guide(
                      id = guideId,
                      photoBytes = byteArrayOf(),
                      monumentName = "Louvre",
                      confidence = 1.0,
                      history = "History",
                      facts = emptyList(),
                      culture = "Culture",
                  )
            },
        wishlistRepository = FakeWishlistRepository(),
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithTag(C.Tag.friends_friend_row).fetchSemanticsNodes().isNotEmpty()
    }

    composeTestRule.onNodeWithTag(C.Tag.friends_friend_row).performClick()

    waitAndAssertDisplayed(C.Tag.friend_profile_screen)
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_title).assertTextEquals("Alice's profile")
    composeTestRule.onNodeWithText("9").assertIsDisplayed()
    composeTestRule.onNodeWithText("5").assertIsDisplayed()
    composeTestRule.onNodeWithText("Louvre").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.dock_container).assertIsDisplayed()
    assertEquals(Routes.FriendProfilePattern, navController[0]?.currentDestination?.route)

    // The guide comes from the friend's showcase, not from monument sharing.
    composeTestRule.onNodeWithTag(C.Tag.friend_profile_read_guide).performClick()
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      navController[0]?.currentDestination?.route == Routes.ShowcasedGuidePattern
    }
    waitAndAssertDisplayed(C.Tag.monument_detail_title)
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_title).assertTextEquals("Louvre")
    composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    waitAndAssertDisplayed(C.Tag.friend_profile_screen)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)
    assertEquals(Routes.Friends, navController[0]?.currentDestination?.route)
  }

  @Test
  fun friendProfileRouteCreatesDefaultRepositoriesAndMapsShowcaseState() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val firestore = mockk<FirebaseFirestore>(relaxed = true)
    val auth = mockk<FirebaseAuth>(relaxed = true)
    val showcase =
        listOf(
            FriendShowcaseEntry(
                id = "private-guide",
                title = "Louvre",
                location = "Paris, France",
                photoReference = "photo-reference",
                photoBytes = byteArrayOf(1, 2, 3),
                isWishlisted = true,
                isPrivate = true,
            )
        )
    mockkObject(RoamFirestore)
    mockkStatic(FirebaseAuth::class)
    mockkConstructor(FirestoreFriendProfileRepository::class)
    mockkConstructor(FirestoreWishlistRepository::class)
    val friendRepository = mockk<FriendRepository>()
    coEvery { friendRepository.getFriends() } returns listOf(Friendship("f", "friend-uid"))
    coEvery { friendRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendRepository.getBlockedUids() } returns emptySet()
    try {
      every { RoamFirestore.instance } returns firestore
      every { FirebaseAuth.getInstance() } returns auth
      coEvery {
        anyConstructed<FirestoreFriendProfileRepository>().getProfile("friend-uid")
      } returns PublicProfile("friend-uid", "Alice", verifiedMonumentCount = 9)
      coEvery {
        anyConstructed<FirestoreFriendProfileRepository>().getShowcase("friend-uid")
      } returns showcase
      coEvery {
        anyConstructed<FirestoreFriendProfileRepository>().getAcceptedFriendCount("friend-uid")
      } returns 5
      coEvery { anyConstructed<FirestoreWishlistRepository>().isWishlisted(any()) } returns true
      renderApp(
          MutableStateFlow(AuthUIState(user = testUser())),
          publicProfileRepositoryOverride =
              TestPublicProfileRepository(
                  profiles = mapOf("friend-uid" to PublicProfile("friend-uid", "Alice"))
              ),
          savedGuideRepository = FakeSavedGuideRepository(),
          friendRepository = friendRepository,
      )
      waitAndAssertDisplayed(C.Tag.home_screen_container)
      composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
      waitAndAssertDisplayed(C.Tag.friends_screen_container)
      composeTestRule.waitUntil(timeoutMillis = 10_000) {
        composeTestRule
            .onAllNodesWithTag(C.Tag.friends_friend_row)
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
      composeTestRule.onNodeWithTag(C.Tag.friends_friend_row).performClick()
      waitAndAssertDisplayed(C.Tag.friend_profile_screen)
      composeTestRule.onNodeWithTag(C.Tag.friend_profile_title).assertTextEquals("Alice's profile")
      composeTestRule.onNodeWithText("9").assertIsDisplayed()
      composeTestRule.onNodeWithText("Louvre").assertIsDisplayed()
      composeTestRule.onNodeWithText("This guide is private").assertIsDisplayed()
    } finally {
      unmockkConstructor(FirestoreWishlistRepository::class)
      unmockkConstructor(FirestoreFriendProfileRepository::class)
      unmockkStatic(FirebaseAuth::class)
      unmockkObject(RoamFirestore)
    }
  }

  @Test
  fun friendProfileLoadFailureShowsLocalizedErrorWithoutTestOverrides() {
    val firestore = mockk<FirebaseFirestore>(relaxed = true)
    val auth = mockk<FirebaseAuth>(relaxed = true)
    val navController = arrayOfNulls<NavHostController>(1)
    mockkObject(RoamFirestore)
    mockkStatic(FirebaseAuth::class)
    mockkConstructor(FirestoreFriendProfileRepository::class)
    try {
      every { RoamFirestore.instance } returns firestore
      every { FirebaseAuth.getInstance() } returns auth
      every { auth.currentUser } returns null
      coEvery { anyConstructed<FirestoreFriendProfileRepository>().getShowcase(any()) } returns
          emptyList()
      coEvery {
        anyConstructed<FirestoreFriendProfileRepository>().getAcceptedFriendCount(any())
      } returns 0
      coEvery { anyConstructed<FirestoreFriendProfileRepository>().getProfile("friend-uid") } throws
          IllegalStateException("profile load failed")
      coEvery {
        anyConstructed<FirestoreFriendProfileRepository>().getShowcasedGuide(any(), any())
      } returns null

      renderApp(
          MutableStateFlow(AuthUIState()),
          onNavControllerReady = { navController[0] = it },
          useTestOverrides = false,
      )
      composeTestRule.runOnIdle { checkNotNull(navController[0]).navigate(Routes.Friends) }
      waitAndAssertDisplayed(C.Tag.friends_screen_container)
      composeTestRule.runOnIdle {
        checkNotNull(navController[0]).navigate(Routes.friendProfile("friend-uid", "Alice"))
      }

      waitAndAssertDisplayed(C.Tag.friend_profile_error)
      composeTestRule
          .onNodeWithText(composeTestRule.activity.getString(R.string.friend_profile_error))
          .assertIsDisplayed()

      composeTestRule.runOnIdle {
        checkNotNull(navController[0]).navigate(Routes.friendCollection("friend-uid", "Alice"))
      }
      waitAndAssertDisplayed(C.Tag.collection_screen)
      composeTestRule.runOnIdle {
        checkNotNull(navController[0])
            .navigate(Routes.sharedMonumentDetail("friend-uid", "guide-1"))
      }
      composeTestRule.waitUntil(timeoutMillis = 10_000) {
        navController[0]?.currentDestination?.route == Routes.SharedMonumentDetailPattern
      }
      composeTestRule.runOnIdle {
        checkNotNull(navController[0]).navigate(Routes.showcasedGuide("friend-uid", "guide-1"))
      }
      composeTestRule.waitUntil(timeoutMillis = 10_000) {
        navController[0]?.currentDestination?.route == Routes.ShowcasedGuidePattern
      }
    } finally {
      unmockkConstructor(FirestoreFriendProfileRepository::class)
      unmockkStatic(FirebaseAuth::class)
      unmockkObject(RoamFirestore)
    }
  }

  @Test
  fun friendProfileWishlistFailureShowsLocalizedError() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val friendProfileRepository = mockk<FriendProfileRepository>()
    val wishlistRepository = mockk<WishlistRepository>()
    every { friendProfileRepository.getCachedProfile("friend-uid") } returns CachedFriendProfile()
    coEvery { friendProfileRepository.getProfile("friend-uid") } returns
        PublicProfile("friend-uid", "Alice")
    coEvery { friendProfileRepository.getAcceptedFriendCount("friend-uid") } returns 0
    coEvery { friendProfileRepository.getShowcase("friend-uid") } returns
        listOf(
            FriendShowcaseEntry(
                id = "guide-1",
                title = "Louvre",
                location = "Paris, France",
                wishlistKey = "friend-uid:guide-1",
            )
        )
    coEvery { wishlistRepository.isWishlisted(any()) } returns false
    coEvery { wishlistRepository.addToWishlist(any()) } throws
        IllegalStateException("wishlist update failed")

    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        friendProfileRepository = friendProfileRepository,
        wishlistRepository = wishlistRepository,
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.runOnIdle {
      checkNotNull(navController[0]).navigate(Routes.friendProfile("friend-uid", "Alice"))
    }
    waitAndAssertDisplayed(C.Tag.friend_profile_showcase_card)

    composeTestRule
        .onNodeWithTag(C.Tag.friend_profile_wishlist_button)
        .performScrollTo()
        .performClick()

    waitAndAssertDisplayed(C.Tag.friend_profile_wishlist_error)
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.friend_profile_wishlist_error))
        .assertIsDisplayed()
  }

  @Test
  fun friendProfileShowsRecentActivityAfterRetry() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val friendProfileRepository = mockk<FriendProfileRepository>()
    every { friendProfileRepository.getCachedProfile("friend-uid") } returns CachedFriendProfile()
    coEvery { friendProfileRepository.getProfile("friend-uid") } returns
        PublicProfile("friend-uid", "Alice")
    coEvery { friendProfileRepository.getAcceptedFriendCount("friend-uid") } returns 0
    coEvery { friendProfileRepository.getShowcase("friend-uid") } returns emptyList()
    val friendActivityRepository = mockk<FriendActivityRepository>()
    coEvery { friendActivityRepository.getRecentActivity("friend-uid") } throws
        IllegalStateException("offline") andThen
        listOf(FriendActivity.Scan("Louvre", 10L))
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        friendProfileRepository = friendProfileRepository,
        friendActivityRepository = friendActivityRepository,
        wishlistRepository = mockk(relaxed = true),
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.runOnIdle {
      checkNotNull(navController[0]).navigate(Routes.friendProfile("friend-uid", "Alice"))
    }
    waitAndAssertDisplayed(C.Tag.friend_profile_screen)
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.friend_profile_activity_retry)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule
        .onNodeWithTag(C.Tag.friend_profile_activity_retry)
        .performScrollTo()
        .performClick()

    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.friend_profile_activity_row)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithText("Scanned Louvre").performScrollTo().assertIsDisplayed()
  }

  /**
   * Issue #394: the friend profile route reads the avatar passed through the navigation saved state
   * only while the friend profile is still loading. Once the loaded profile has no avatar bytes,
   * the screen must fall back to the initial instead of showing the stale saved-state avatar.
   */
  @Test
  fun friendProfileUsesSavedStateAvatarOnlyWhileProfileIsLoading() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val friendRepository = mockk<FriendRepository>()
    coEvery { friendRepository.getFriends() } returns listOf(Friendship("f", "friend-uid"))
    coEvery { friendRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendRepository.getBlockedUids() } returns emptySet()
    val friendProfile = CompletableDeferred<PublicProfile>()
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        publicProfileRepositoryOverride =
            TestPublicProfileRepository(
                profiles =
                    mapOf(
                        "friend-uid" to
                            PublicProfile(
                                uid = "friend-uid",
                                username = "Alice",
                                avatarBytes = pngAvatarBytes(),
                            )
                    ),
            ),
        friendRepository = friendRepository,
        friendProfileRepository =
            object : FriendProfileRepository {
              override suspend fun getProfile(friendUid: String) = friendProfile.await()

              override suspend fun getShowcase(friendUid: String) = emptyList<FriendShowcaseEntry>()

              override suspend fun getAcceptedFriendCount(friendUid: String) = 0

              override suspend fun getShowcasedGuide(friendUid: String, guideId: String): Guide? =
                  null
            },
        wishlistRepository = FakeWishlistRepository(),
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithTag(C.Tag.friends_friend_row).fetchSemanticsNodes().isNotEmpty()
    }

    composeTestRule.onNodeWithTag(C.Tag.friends_friend_row).performClick()

    // The friend profile is loading: the avatar argument comes from the saved state.
    waitAndAssertDisplayed(C.Tag.friend_profile_screen)
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.friend_profile_loading)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    friendProfile.complete(PublicProfile("friend-uid", "Alice", verifiedMonumentCount = 9))

    // The loaded profile has no avatar bytes, so the initial must replace the stale saved-state
    // avatar instead of the pre-fix fallback to the bytes passed from the friends list.
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithText("A").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("A").assertIsDisplayed()
  }

  @Test
  fun wishlistCardOpensSharedGuideAndReturnsToCollection() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val shared =
        Guide(
            id = "shared-1",
            photoBytes = ByteArray(0),
            monumentName = "Louvre",
            confidence = 0.9,
            history = "A museum.",
            facts = emptyList(),
            culture = "French.",
            shareSettings = MonumentShareSettings(audience = ShareAudience.ALL_FRIENDS),
        )
    val wishlist = FakeWishlistRepository()
    val key = WishlistMonumentKey.forGuide("friend-uid", shared)
    wishlist.items.value =
        listOf(WishlistItem(key, "friend-uid", shared.id, shared.monumentName, 1))
    wishlist.guides[key] = shared
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        monumentSharingRepository =
            FakeMonumentSharingRepository(mapOf("friend-uid" to listOf(shared))),
        wishlistRepository = wishlist,
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.runOnIdle { checkNotNull(navController[0]).navigate(Routes.Collection) }
    waitAndAssertDisplayed(C.Tag.collection_screen)
    composeTestRule.onNodeWithTag(C.Tag.collection_filter_wishlist).performClick()
    waitAndAssertDisplayed(C.Tag.collection_wishlist_card)
    composeTestRule.onNodeWithTag(C.Tag.collection_wishlist_card).performClick()
    waitAndAssertDisplayed(C.Tag.monument_detail_title)
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_title).assertTextEquals("Louvre")
    composeTestRule.mainClock.autoAdvance = false
    composeTestRule
        .onNodeWithTag(C.Tag.monument_detail_back_button)
        .assertContentDescriptionEquals("Back")
        .performClick()
    composeTestRule.mainClock.advanceTimeBy(32)
    composeTestRule
        .onNodeWithTag(C.Tag.monument_detail_back_button)
        .assertContentDescriptionEquals("Back")
    composeTestRule.mainClock.autoAdvance = true
    waitAndAssertDisplayed(C.Tag.collection_wishlist_card)
  }

  @Test
  fun friendCollectionButtonOpensCollectionAndHomeDockReturnsHome() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val friendRepository = mockk<FriendRepository>()
    coEvery { friendRepository.getFriends() } returns listOf(Friendship("f", "friend-uid"))
    coEvery { friendRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendRepository.getBlockedUids() } returns emptySet()
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        publicProfileRepositoryOverride =
            TestPublicProfileRepository(
                profiles = mapOf("friend-uid" to PublicProfile("friend-uid", "Alice"))
            ),
        friendRepository = friendRepository,
        monumentSharingRepository = FakeMonumentSharingRepository(),
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.friends_view_collection)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.onNodeWithTag(C.Tag.friends_view_collection).performClick()

    waitAndAssertDisplayed(C.Tag.collection_screen)
    composeTestRule.onNodeWithTag(C.Tag.collection_title).assertTextEquals("Alice's monuments")
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).assertIsEnabled().performClick()
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertEquals(Routes.Home, navController[0]?.currentDestination?.route)
    assertEquals(listOf(Routes.Home), backStackRoutes(checkNotNull(navController[0])))
  }

  @Test
  fun readingASharedGuideFromFriendsOpensItsDetail() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val friendRepository = mockk<FriendRepository>()
    coEvery { friendRepository.getFriends() } returns listOf(Friendship("f", "friend-uid"))
    coEvery { friendRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendRepository.getBlockedUids() } returns emptySet()
    val guide =
        Guide(
            id = "guide-1",
            photoBytes = byteArrayOf(1),
            monumentName = "Panthéon",
            confidence = 1.0,
            history = "",
            facts = emptyList(),
            culture = "",
            shareSettings = MonumentShareSettings(audience = ShareAudience.ALL_FRIENDS),
        )
    val navController = arrayOfNulls<NavHostController>(1)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController[0] = it },
        publicProfileRepositoryOverride =
            TestPublicProfileRepository(
                profiles = mapOf("friend-uid" to PublicProfile("friend-uid", "Alice"))
            ),
        friendRepository = friendRepository,
        monumentSharingRepository =
            FakeMonumentSharingRepository(mapOf("friend-uid" to listOf(guide))),
        wishlistRepository = FakeWishlistRepository(),
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    waitAndAssertDisplayed(C.Tag.friends_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.friends_tab_shared).performClick()
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithText("Read the guide").fetchSemanticsNodes().isNotEmpty()
    }

    composeTestRule.onNodeWithText("Read the guide").performClick()

    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      navController[0]?.currentDestination?.route == Routes.SharedMonumentDetailPattern
    }
  }

  @Test
  fun friendCollectionButtonWorksWithEmptyUsername() {
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    val friendRepository = mockk<FriendRepository>()
    coEvery { friendRepository.getFriends() } returns listOf(Friendship("f", "friend-uid"))
    coEvery { friendRepository.getIncomingRequests() } returns emptyList()
    coEvery { friendRepository.getOutgoingRequests() } returns emptyList()
    coEvery { friendRepository.getBlockedUids() } returns emptySet()
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        publicProfileRepositoryOverride =
            TestPublicProfileRepository(
                profiles = mapOf("friend-uid" to PublicProfile("friend-uid", ""))
            ),
        friendRepository = friendRepository,
        monumentSharingRepository = FakeMonumentSharingRepository(),
    )
    waitAndAssertDisplayed(C.Tag.home_screen_container)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_friends).performClick()
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.friends_view_collection)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.onNodeWithTag(C.Tag.friends_view_collection).performClick()

    waitAndAssertDisplayed(C.Tag.collection_screen)
    composeTestRule.onNodeWithTag(C.Tag.collection_title).assertTextEquals("friend-uid's monuments")
  }

  private fun navigateToSettings(navController: NavHostController) {
    composeTestRule.runOnIdle { navController.navigate(Routes.Settings) }
  }

  private fun assertContentReachesDockBump(contentTag: String) {
    val contentBottom =
        composeTestRule
            .onAllNodesWithTag(contentTag)
            .fetchSemanticsNodes(atLeastOneRootRequired = true)
            .single()
            .boundsInRoot
            .bottom
    val dockTop =
        composeTestRule
            .onAllNodesWithTag(C.Tag.dock_container)
            .fetchSemanticsNodes(atLeastOneRootRequired = true)
            .single()
            .boundsInRoot
            .top
    val bumpTop = dockTop + with(composeTestRule.density) { 36.dp.toPx() }

    assertTrue(
        "$contentTag bottom $contentBottom must reach dock bar top $bumpTop",
        contentBottom >= bumpTop,
    )
  }

  /** Asserts the five dock slots render: home, explore, the scan action, collection, friends. */
  /** Renders Home with a fake saved-guide repository and returns the app's nav controller. */
  private fun showAuthenticatedHomeWithNavController(): NavHostController {
    lateinit var navController: NavHostController
    showAuthenticatedHome(
        onNavControllerReady = { navController = it },
        savedGuideRepository = FakeSavedGuideRepository(),
    )
    return navController
  }

  /** Taps [tabTag] from Home and asserts its screen stacked [route] above the single Home root. */
  private fun assertTabStacksAboveHome(tabTag: String, screenTag: String, route: String) {
    val navController = showAuthenticatedHomeWithNavController()

    composeTestRule.onNodeWithTag(tabTag).performClick()
    waitAndAssertDisplayed(screenTag)

    assertEquals(listOf(Routes.Home, route), backStackRoutes(navController))
  }

  /** Enters [tabTag]'s screen, taps the Home tab, and asserts only the Home root remains. */
  private fun assertHomeTabPopsToSingleHomeEntry(tabTag: String, screenTag: String) {
    val navController = showAuthenticatedHomeWithNavController()

    composeTestRule.onNodeWithTag(tabTag).performClick()
    waitAndAssertDisplayed(screenTag)
    composeTestRule.onNodeWithTag(C.Tag.dock_tab_home).performClick()

    waitAndAssertDisplayed(C.Tag.home_screen_container)
    assertEquals(listOf(Routes.Home), backStackRoutes(navController))
  }

  /** Enters [tabTag]'s screen, presses system back, and asserts only the Home root remains. */
  private fun assertSystemBackPopsToSingleHomeEntry(tabTag: String, screenTag: String) {
    val navController = showAuthenticatedHomeWithNavController()

    composeTestRule.onNodeWithTag(tabTag).performClick()
    waitAndAssertDisplayed(screenTag)

    composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    waitAndAssertDisplayed(C.Tag.home_screen_container)

    assertEquals(listOf(Routes.Home), backStackRoutes(navController))
  }

  /**
   * Waits for [screenTag], asserts the five dock slots render, and asserts every [enabledTabs]
   * entry enabled: the screen's own tab is the disabled-because-selected one.
   */
  private fun assertDockSlotsEnabledOn(screenTag: String, vararg enabledTabs: String) {
    waitAndAssertDisplayed(screenTag)
    assertDockShowsAllFiveSlots()
    enabledTabs.forEach { composeTestRule.onNodeWithTag(it).assertIsEnabled() }
  }

  private fun assertDockShowsAllFiveSlots() {
    waitAndAssertDisplayed(C.Tag.dock_tab_home)
    waitAndAssertDisplayed(C.Tag.dock_tab_explore)
    waitAndAssertDisplayed(C.Tag.dock_scan_button)
    waitAndAssertDisplayed(C.Tag.dock_tab_collection)
    waitAndAssertDisplayed(C.Tag.dock_tab_friends)
  }

  /**
   * Issue #415: a returning user must not see Home before its recent scans arrive. The profile is
   * answered first; Home must stay hidden until the first recent-scans result, and then show the
   * username, the profile picture and the recent scans on its first visible frame.
   */
  @Test
  fun homeStaysHiddenUntilRecentScansAreLoaded() {
    val profiles = GatedPublicProfileRepository(coldStartProfile())
    val savedGuides = GatedSavedGuideRepository(listOf(coldStartGuide()))
    renderColdStart(profiles, savedGuides)

    assertHomeHiddenWhilePending("profile and recent scans are pending")
    assertTrue("The app never asked for the profile.", profiles.hasPendingRequests)

    answerProfileRequestsWhileHomeIsHidden(profiles) {
      assertHomeHiddenWhilePending("recent scans are pending")
    }

    savedGuides.releaseFirstResult()
    assertFirstHomeFrameIsLoaded()
  }

  /**
   * Issue #415: a returning user must not see Home before its profile arrives. The recent scans are
   * available first; every profile request is answered one round at a time, and Home must show the
   * username, the profile picture and the recent scans on its first visible frame.
   */
  @Test
  fun homeStaysHiddenUntilProfileIsLoaded() {
    val profiles = GatedPublicProfileRepository(coldStartProfile())
    val savedGuides = GatedSavedGuideRepository(listOf(coldStartGuide()))
    savedGuides.releaseFirstResult()
    renderColdStart(profiles, savedGuides)

    assertHomeHiddenWhilePending("the profile is pending")
    assertTrue("The app never asked for the profile.", profiles.hasPendingRequests)

    answerProfileRequestsWhileHomeIsHidden(profiles) {}
    assertFirstHomeFrameIsLoaded()
  }

  /**
   * Issue #415: Home opened without the sign-in path, as when Android restores the app after ending
   * it in the background, shows its loading state until its own profile read and recent scans end.
   */
  @Test
  fun homeOpenedDirectlyShowsLoadingUntilItsDataIsLoaded() {
    HomeViewModel.clearProfileCacheForTests()
    val profiles = GatedPublicProfileRepository(coldStartProfile())
    val savedGuides = GatedSavedGuideRepository(listOf(coldStartGuide()))
    lateinit var navController: NavHostController
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser())),
        onNavControllerReady = { navController = it },
        savedGuideRepository = savedGuides,
        publicProfileRepositoryOverride = profiles,
    )
    composeTestRule.runOnIdle { navController.navigate(Routes.Home) }

    waitAndAssertDisplayed(C.Tag.home_loading_indicator)
    assertHomeHiddenWhilePending("profile and recent scans are pending")
    savedGuides.releaseFirstResult()
    assertHomeHiddenWhilePending("the profile is pending")

    answerProfileRequestsWhileHomeIsHidden(profiles) {}
    assertFirstHomeFrameIsLoaded()
  }

  private fun coldStartProfile() =
      PublicProfile(
          uid = "test-user",
          username = "roam_explorer",
          avatarBytes = pngAvatarBytes(),
      )

  private fun coldStartGuide() =
      Guide(
          id = "eiffel",
          photoBytes = ByteArray(0),
          monumentName = "Eiffel Tower",
          confidence = 0.9,
          history = "Built in 1889.",
          facts = emptyList(),
          culture = "A symbol of Paris.",
          discoveryDate = 1_700_000_000_000L,
      )

  private fun pngAvatarBytes(): ByteArray {
    val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
    val out = java.io.ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    bitmap.recycle()
    return out.toByteArray()
  }

  /** Starts the app as on a cold launch: signed in, permissions already decided, no cache. */
  private fun renderColdStart(
      profiles: GatedPublicProfileRepository,
      savedGuides: GatedSavedGuideRepository,
  ) {
    HomeViewModel.clearProfileCacheForTests()
    locationDecisionRepository.saveDecision(LocationPermissionDecision.DENIED)
    renderApp(
        MutableStateFlow(AuthUIState(user = testUser(displayName = "Test User"))),
        savedGuideRepository = savedGuides,
        publicProfileRepositoryOverride = profiles,
    )
    composeTestRule.waitForIdle()
  }

  /**
   * Answers every pending profile request, one round at a time, until the app stops asking or Home
   * appears. [afterEachRound] runs after every round, whether Home appeared or not.
   */
  private fun answerProfileRequestsWhileHomeIsHidden(
      profiles: GatedPublicProfileRepository,
      afterEachRound: () -> Unit,
  ) {
    repeat(MAX_PROFILE_ROUNDS) {
      if (!profiles.hasPendingRequests || isHomeVisible()) return
      profiles.answerPendingRequests()
      composeTestRule.waitForIdle()
      afterEachRound()
    }
  }

  private fun isHomeVisible(): Boolean =
      composeTestRule
          .onAllNodesWithTag(C.Tag.home_screen_container)
          .fetchSemanticsNodes()
          .isNotEmpty()

  private fun assertHomeHiddenWhilePending(pending: String) {
    composeTestRule.waitForIdle()
    if (isHomeVisible()) {
      throw AssertionError("Home is visible while $pending. ${homeFrameDescription()}")
    }
  }

  private fun assertFirstHomeFrameIsLoaded() {
    composeTestRule.waitForIdle()
    assertTrue("Home never appeared once its data was available.", isHomeVisible())
    val frame = homeFrameDescription()
    val expectedGreeting =
        composeTestRule.activity.getString(R.string.home_greeting_format, "roam_explorer")
    assertTrue(
        "First Home frame must greet the user by username. $frame",
        greetingText() == expectedGreeting,
    )
    assertTrue(
        "First Home frame must show the profile picture, not the fallback initial. $frame",
        profileBubbleTexts().isEmpty(),
    )
    assertTrue(
        "First Home frame must show the recent scans. $frame",
        recentScanCardCount() > 0,
    )
  }

  private fun greetingText(): String? =
      composeTestRule
          .onAllNodesWithTag(C.Tag.home_greeting_subtitle, useUnmergedTree = true)
          .fetchSemanticsNodes()
          .firstOrNull()
          ?.config
          ?.getOrNull(SemanticsProperties.Text)
          ?.joinToString("") { it.text }

  /** Texts drawn inside the profile bubble; only the fallback initial draws one. */
  private fun profileBubbleTexts(): List<String> =
      composeTestRule
          .onAllNodes(
              hasAnyAncestor(hasTestTag(C.Tag.home_profile_button)) and
                  SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
              useUnmergedTree = true,
          )
          .fetchSemanticsNodes()
          .flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }

  private fun recentScanCardCount(): Int =
      composeTestRule
          .onAllNodesWithTag(C.Tag.home_recent_scan_card, useUnmergedTree = true)
          .fetchSemanticsNodes()
          .size

  private fun homeFrameDescription(): String =
      "Home frame: greeting=${greetingText()}, profileBubbleTexts=${profileBubbleTexts()}, " +
          "recentScanCards=${recentScanCardCount()}."

  /**
   * Public profiles answered like a network: every [getCurrentProfile] call waits until the test
   * answers it with [answerPendingRequests], so no request is ever answered synchronously.
   */
  private class GatedPublicProfileRepository(private val profile: PublicProfile) :
      PublicProfileRepository {
    private val pendingRequests = mutableListOf<CompletableDeferred<Unit>>()

    val hasPendingRequests: Boolean
      get() = pendingRequests.isNotEmpty()

    fun answerPendingRequests() {
      val answered = pendingRequests.toList()
      pendingRequests.clear()
      answered.forEach { it.complete(Unit) }
    }

    override suspend fun getCurrentProfile(): PublicProfile? {
      val response = CompletableDeferred<Unit>()
      pendingRequests += response
      try {
        response.await()
      } finally {
        pendingRequests -= response
      }
      return profile
    }

    override suspend fun getProfile(uid: String): PublicProfile? = null

    override suspend fun registerUsername(username: String): PublicProfile =
        error("Not used in navigation tests")

    override suspend fun renameUsername(username: String): PublicProfile =
        error("Not used in navigation tests")

    override suspend fun uploadAvatar(imageBytes: ByteArray): PublicProfile =
        error("Not used in navigation tests")

    override suspend fun removeAvatar(): PublicProfile = error("Not used in navigation tests")

    override suspend fun searchProfiles(prefix: String): List<PublicProfile> = emptyList()

    override suspend fun updatePrivacySettings(
        isPublic: Boolean,
        allowFriendRequests: Boolean,
    ): PublicProfile = error("Not used in navigation tests")
  }

  /** Saved guides whose observations emit nothing until [releaseFirstResult] is called. */
  private class GatedSavedGuideRepository(
      guides: List<Guide>,
      private val delegate: FakeSavedGuideRepository = FakeSavedGuideRepository(guides),
  ) : SavedGuideRepository by delegate {
    private val firstResult = CompletableDeferred<Unit>()

    fun releaseFirstResult() {
      firstResult.complete(Unit)
    }

    override fun observeSavedGuides(): Flow<List<Guide>> = flow {
      firstResult.await()
      emitAll(delegate.observeSavedGuides())
    }

    override fun observeRecentGuides(limit: Int): Flow<List<Guide>> =
        observeSavedGuides().map { newestFirst(it, limit) }
  }

  /**
   * Returns the screen routes on the navigation back stack, read on the UI thread. The NavGraph
   * root entry has a null route and is not a screen, so it is filtered out.
   */
  private fun backStackRoutes(navController: NavHostController): List<String> =
      composeTestRule.runOnIdle {
        navController.currentBackStack.value.mapNotNull { it.destination.route }
      }

  private fun renderApp(
      authState: MutableStateFlow<AuthUIState>,
      onSignInClickOverride: ((() -> Unit) -> Unit)? = null,
      onSignedInOverride: ((LocationPermissionController) -> Unit)? = null,
      authViewModelOverride: SignInViewModel? = null,
      onNavControllerReady: (NavHostController) -> Unit = {},
      settingsViewModel: SettingsViewModel? = null,
      profileOverviewViewModel: ProfileOverviewViewModel? = null,
      savedGuideRepository: SavedGuideRepository? = null,
      isOnlineOverride: Boolean? = true,
      publicProfileRepositoryOverride: PublicProfileRepository = TestPublicProfileRepository(),
      captureSender: CaptureSender? = null,
      signOutFailure: Throwable? = null,
      notificationNavigationOnLaunch: NotificationNavigationRequest? = null,
      notificationInstallationRepositoryOverride: NotificationInstallationRepository? = null,
      notificationNavigationEvents: Flow<NotificationNavigationRequest> = emptyFlow(),
      monumentSharingRepository: MonumentSharingRepository? = null,
      friendRepository: FriendRepository? = null,
      friendProfileRepository: FriendProfileRepository? = null,
      friendActivityRepository: FriendActivityRepository? = null,
      wishlistRepository: WishlistRepository? = null,
      activityResultRegistryOwner: ActivityResultRegistryOwner? = null,
      showcaseRepository: ShowcaseRepository? = null,
      useTestOverrides: Boolean = true,
  ) {
    val authViewModel = authViewModelOverride ?: mock()
    whenever(authViewModel.uiState).thenReturn(authState)
    val friends =
        friendRepository
            ?: mockk<FriendRepository>().also { repository ->
              coEvery { repository.getFriends() } returns emptyList()
              coEvery { repository.getIncomingRequests() } returns emptyList()
              coEvery { repository.getOutgoingRequests() } returns emptyList()
              coEvery { repository.getBlockedUids() } returns emptySet()
            }
    val privateProfileRepository =
        object : ProfileRepository {
          override suspend fun initializePrivateProfile(): Result<Unit> = Result.success(Unit)

          override suspend fun loadProfile(): Result<UserProfile> =
              Result.success(UserProfile("", "", "Account"))
        }
    doAnswer {
          authState.value = AuthUIState(signOutCompleted = true)
          Unit
        }
        .whenever(authViewModel)
        .clearSignedInUser()
    if (signOutFailure == null) {
      doAnswer {
            authState.value = AuthUIState(signOutCompleted = true)
            Result.success(Unit)
          }
          .whenever(authViewModel)
          .signOut()
    } else {
      doReturn(Result.failure<Unit>(signOutFailure)).whenever(authViewModel).signOut()
    }
    composeTestRule.activity.setContent {
      val navController = rememberNavController()
      SideEffect { onNavControllerReady(navController) }
      val appContent: @Composable () -> Unit = {
        SampleAppTheme {
          RoamApp(
              authViewModel,
              navController = navController,
              testOverrides =
                  if (useTestOverrides)
                      RoamAppTestOverrides(
                          captureSender = captureSender,
                          onSignInClick = onSignInClickOverride,
                          onSignedIn = onSignedInOverride,
                          settingsViewModel = settingsViewModel,
                          profileOverviewViewModel = profileOverviewViewModel,
                          savedGuideRepository = savedGuideRepository,
                          isOnline = isOnlineOverride,
                          publicProfileRepository = publicProfileRepositoryOverride,
                          privateProfileRepository = privateProfileRepository,
                          notificationInstallationRepository =
                              notificationInstallationRepositoryOverride,
                          monumentSharingRepository = monumentSharingRepository,
                          friendRepository = friends,
                          friendProfileRepository = friendProfileRepository,
                          friendActivityRepository = friendActivityRepository,
                          showcaseRepository = showcaseRepository,
                          wishlistRepository = wishlistRepository,
                          authRepository = fakeAuthRepository(authState),
                      )
                  else null,
              notificationNavigationOnLaunch = notificationNavigationOnLaunch,
              notificationNavigationEvents = notificationNavigationEvents,
          )
        }
      }
      if (activityResultRegistryOwner == null) {
        appContent()
      } else {
        CompositionLocalProvider(
            LocalActivityResultRegistryOwner provides activityResultRegistryOwner,
        ) {
          appContent()
        }
      }
    }
  }

  @Test
  fun signUpWithUnverifiedEmailNavigatesToEmailVerification() {
    val authState = MutableStateFlow(AuthUIState())
    lateinit var navController: NavHostController

    renderApp(
        authState,
        onNavControllerReady = { navController = it },
    )

    waitAndAssertDisplayed(C.Tag.sign_in_screen_container)

    composeTestRule.runOnIdle { navController.navigate(Routes.SignUp) }

    waitAndAssertDisplayed(C.Tag.sign_up_screen_container)

    val user =
        testUser(
            email = "roam@example.com",
            isEmailVerified = false,
            hasEmailPasswordProvider = true,
        )

    composeTestRule.runOnIdle { authState.value = AuthUIState(user = user) }

    waitAndAssertDisplayed(C.Tag.email_verification_screen_container)

    composeTestRule.runOnIdle {
      assertEquals(
          Routes.EmailVerification,
          navController.currentDestination?.route,
      )
    }
  }

  private fun testUser(
      uid: String = "test-user",
      displayName: String? = "Test User",
      email: String? = "test@example.com",
      isEmailVerified: Boolean = true,
      hasEmailPasswordProvider: Boolean = false,
  ): AuthenticatedUser =
      AuthenticatedUser(
          uid = uid,
          displayName = displayName,
          email = email,
          isEmailVerified = isEmailVerified,
          hasEmailPasswordProvider = hasEmailPasswordProvider,
      )

  private fun mockEmailUser(): AuthenticatedUser =
      testUser(
          uid = "test-user",
          isEmailVerified = false,
          hasEmailPasswordProvider = true,
      )

  private fun fakeAuthRepository(authState: MutableStateFlow<AuthUIState>): AuthRepository =
      object : AuthRepository {
        override suspend fun signInWithGoogle(
            credential: androidx.credentials.Credential
        ): Result<AuthenticatedUser> = Result.failure(UnsupportedOperationException())

        override fun currentUser(): AuthenticatedUser? = authState.value.user

        override fun currentUserFlow(): Flow<AuthenticatedUser?> = emptyFlow()

        override fun signOut(): Result<Unit> = Result.success(Unit)
      }

  private class RecordingActivityResultRegistry : ActivityResultRegistry() {
    private var launchedRequestCode: Int? = null
    var launchedContract: ActivityResultContract<*, *>? = null
      private set

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
      launchedRequestCode = requestCode
      launchedContract = contract
    }

    fun dispatchResult(resultCode: Int, intent: Intent?) {
      dispatchResult(checkNotNull(launchedRequestCode), resultCode, intent)
    }
  }

  private class TestPublicProfileRepository(
      initialProfile: PublicProfile? = PublicProfile("test-user", "test_user"),
      private val profileCheckFailure: Exception? = null,
      var registrationFailure: Exception? = null,
      private val profiles: Map<String, PublicProfile> = emptyMap(),
  ) : PublicProfileRepository {
    private var profile = initialProfile
    private val profileChanges = MutableSharedFlow<PublicProfileChange>(extraBufferCapacity = 16)
    var registeredUsername: String? = null
      private set

    override suspend fun getCurrentProfile(): PublicProfile? {
      profileCheckFailure?.let { throw it }
      return profile
    }

    override fun observeProfileChanges(): Flow<PublicProfileChange> = profileChanges

    /** Simulates a Firestore write committing the given field-scoped change. */
    fun commitProfileChange(change: PublicProfileChange) {
      profileChanges.tryEmit(change)
    }

    override suspend fun getProfile(uid: String): PublicProfile? = profiles[uid]

    override suspend fun registerUsername(username: String): PublicProfile {
      registrationFailure?.let { throw it }
      registeredUsername = username
      return PublicProfile("test-user", username).also { profile = it }
    }

    fun setAvatar(avatarBytes: ByteArray?) {
      profile = checkNotNull(profile).copy(avatarBytes = avatarBytes)
    }

    override suspend fun renameUsername(username: String): PublicProfile =
        error("Not used in navigation tests")

    override suspend fun uploadAvatar(imageBytes: ByteArray): PublicProfile =
        error("Not used in navigation tests")

    override suspend fun removeAvatar(): PublicProfile = error("Not used in navigation tests")

    override suspend fun searchProfiles(prefix: String): List<PublicProfile> = emptyList()

    override suspend fun updatePrivacySettings(
        isPublic: Boolean,
        allowFriendRequests: Boolean,
    ): PublicProfile = error("Not used in navigation tests")
  }

  private fun dispatchCameraPermissionResult() = dispatchCameraPermissionResult(permissionRequest())

  private fun dispatchCameraPermissionResult(
      permissionRequest: org.robolectric.shadows.ShadowActivity.PermissionsRequest
  ): org.robolectric.shadows.ShadowActivity.PermissionsRequest {
    composeTestRule.activity.onRequestPermissionsResult(
        permissionRequest.requestCode,
        arrayOf(Manifest.permission.CAMERA),
        intArrayOf(PackageManager.PERMISSION_DENIED),
    )
    return permissionRequest
  }

  private fun waitAndAssertDisplayed(tag: String) {
    waitFor(tag)
    composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
  }

  private fun waitFor(tag: String) {
    composeTestRule.waitUntil {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
  }

  private class FakeNotificationInstallationRepository(
      private val synchronizeFailure: Exception? = null,
      private val removeFailure: Exception? = null,
  ) : NotificationInstallationRepository {
    var synchronizeCalls = 0
    var removeCalls = 0

    override suspend fun synchronizeCurrentInstallation() {
      synchronizeCalls++
      synchronizeFailure?.let { throw it }
    }

    override suspend fun saveInstallationId(installationId: String) = Unit

    override suspend fun removeCurrentInstallation() {
      removeCalls++
      removeFailure?.let { throw it }
    }
  }

  private fun waitForGone(tag: String) {
    composeTestRule.waitUntil {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
    }
  }
}

private const val MAX_PROFILE_ROUNDS = 5
