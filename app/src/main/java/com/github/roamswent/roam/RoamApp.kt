/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 * Co-authored-by: Codex <codex@openai.com>
 * Co-authored-by: Gemini 3.8 Flash <noreply@google.com>
 * Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.authentication.AuthRepositoryFirebase
import com.github.roamswent.roam.model.guide.DefaultMonumentSharingProvider
import com.github.roamswent.roam.model.guide.FirestoreSavedGuideRepository
import com.github.roamswent.roam.model.guide.MonumentSharingProvider
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.CachingNearbyLandmarkRepository
import com.github.roamswent.roam.model.nearby.WikidataNearbyLandmarkRepository
import com.github.roamswent.roam.model.notification.FirestoreNotificationInstallationRepository
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import com.github.roamswent.roam.model.permission.NotificationPermissionDecision
import com.github.roamswent.roam.model.permission.SharedPreferencesLocationPermissionDecisionRepository
import com.github.roamswent.roam.model.permission.SharedPreferencesNotificationPermissionDecisionRepository
import com.github.roamswent.roam.model.profile.FirestoreFriendProfileRepository
import com.github.roamswent.roam.model.profile.FirestorePublicProfileRepository
import com.github.roamswent.roam.model.profile.ProfileRepositoryFirebase
import com.github.roamswent.roam.model.theme.ThemeMode
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.authentication.SignInViewModel
import com.github.roamswent.roam.ui.authentication.isUnverifiedEmailPasswordUser
import com.github.roamswent.roam.ui.home.HomeViewModel
import com.github.roamswent.roam.ui.home.RefreshProfileOnResume
import com.github.roamswent.roam.ui.home.rememberInternetConnectivity
import com.github.roamswent.roam.ui.home.rememberNetworkStatus
import com.github.roamswent.roam.ui.navigation.AppNavigationDependencies
import com.github.roamswent.roam.ui.navigation.NavigationTransitions
import com.github.roamswent.roam.ui.navigation.OfflineAction
import com.github.roamswent.roam.ui.navigation.Routes
import com.github.roamswent.roam.ui.navigation.dockDestinationClickHandler
import com.github.roamswent.roam.ui.navigation.dockDestinationForRoute
import com.github.roamswent.roam.ui.navigation.registerAuthenticationDestinations
import com.github.roamswent.roam.ui.navigation.registerCollectionDestinations
import com.github.roamswent.roam.ui.navigation.registerExploreDestinations
import com.github.roamswent.roam.ui.navigation.registerFriendsDestinations
import com.github.roamswent.roam.ui.navigation.registerHomeAndScanDestinations
import com.github.roamswent.roam.ui.navigation.registerSettingsDestinations
import com.github.roamswent.roam.ui.navigation.rememberOfflineActionGate
import com.github.roamswent.roam.ui.notifications.NotificationNavigation
import com.github.roamswent.roam.ui.notifications.NotificationNavigationRequest
import com.github.roamswent.roam.ui.permission.CameraPermissionDialog
import com.github.roamswent.roam.ui.permission.CameraPermissionState
import com.github.roamswent.roam.ui.permission.rememberCameraAvailability
import com.github.roamswent.roam.ui.permission.rememberCameraPermissionController
import com.github.roamswent.roam.ui.permission.rememberLocationPermissionController
import com.github.roamswent.roam.ui.permission.rememberNotificationPermissionController
import com.github.roamswent.roam.ui.profile.ProfileRegistrationStatus
import com.github.roamswent.roam.ui.profile.RegisterProfileViewModel
import com.github.roamswent.roam.ui.theme.screenBackground
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

private const val TAG = "RoamMainActivity"

/** The overrides the app runs with outside tests: none. */
private val NO_TEST_OVERRIDES = RoamAppTestOverrides()

@Composable
internal fun RoamApp(
    authViewModel: SignInViewModel,
    navController: NavHostController = rememberNavController(),
    themeMode: ThemeMode = ThemeMode.AUTO,
    onThemeModeSelected: (ThemeMode) -> Unit = {},
    testOverrides: RoamAppTestOverrides? = null,
    notificationNavigationOnLaunch: NotificationNavigationRequest? = null,
    notificationNavigationEvents: Flow<NotificationNavigationRequest> = emptyFlow(),
) {
  val context = LocalContext.current
  // Without overrides, every field is null and each destination builds its own dependency.
  val overrides = testOverrides ?: NO_TEST_OVERRIDES
  val profileCheckErrorMessage = stringResource(R.string.register_profile_check_error)
  val signOutErrorMessage = stringResource(R.string.settings_error_sign_out)
  // Configure the shared Firestore instance before profile lookups can start it.
  val monumentSharingRepository = remember {
    testOverrides?.monumentSharingRepository
        ?: (testOverrides?.monumentSharingProvider ?: DefaultMonumentSharingProvider()).repository()
  }
  val monumentSharingProvider =
      remember(monumentSharingRepository) { MonumentSharingProvider { monumentSharingRepository } }
  val publicProfileRepository = remember {
    testOverrides?.publicProfileRepository ?: FirestorePublicProfileRepository()
  }
  // Shared by the friend profile and the showcased guide it opens; built on first use only.
  val friendProfileRepository = remember {
    lazy {
      testOverrides?.friendProfileRepository
          ?: FirestoreFriendProfileRepository(publicProfileRepository = publicProfileRepository)
    }
  }
  val authRepository: AuthRepository =
      remember(testOverrides) { testOverrides?.authRepository ?: AuthRepositoryFirebase() }
  val registerProfileViewModel: RegisterProfileViewModel = viewModel {
    RegisterProfileViewModel(
        publicProfileRepository,
        testOverrides?.let { it.privateProfileRepository }
            ?: if (testOverrides == null) ProfileRepositoryFirebase() else null,
    )
  }
  val profileUiState by registerProfileViewModel.uiState.collectAsStateWithLifecycle()
  val authUiState by authViewModel.uiState.collectAsStateWithLifecycle()
  val homeViewModel: HomeViewModel = viewModel {
    HomeViewModel(
        repository = authRepository,
        publicProfileRepository = publicProfileRepository,
        initialProfile = profileUiState.profile,
    )
  }
  LaunchedEffect(profileUiState.profile) {
    profileUiState.profile?.let(homeViewModel::seedInitialProfile)
  }
  RefreshProfileOnResume(homeViewModel)
  var pendingNotificationNavigation by remember { mutableStateOf(notificationNavigationOnLaunch) }
  LaunchedEffect(notificationNavigationEvents) {
    notificationNavigationEvents.collect { pendingNotificationNavigation = it }
  }
  LaunchedEffect(authUiState.user) {
    if (authUiState.user == null) registerProfileViewModel.reset()
  }
  val isOnline = testOverrides?.isOnline ?: rememberInternetConnectivity()
  val networkStatus = rememberNetworkStatus(testOverrides?.isOnline)
  val runOfflineAction = rememberOfflineActionGate(isOnline)
  // One instance shared by the collection, scan flow and Explore, so they see the same data.
  // It is created lazily, when the first of those screens needs it.
  val savedGuideRepository =
      remember(testOverrides?.savedGuideRepository) {
        lazy { testOverrides?.savedGuideRepository ?: FirestoreSavedGuideRepository() }
      }
  val locationPermissionDecisionRepository =
      remember(context.applicationContext) {
        SharedPreferencesLocationPermissionDecisionRepository(context.applicationContext)
      }
  val notificationPermissionDecisionRepository =
      remember(context.applicationContext) {
        SharedPreferencesNotificationPermissionDecisionRepository(context.applicationContext)
      }
  // Home becomes the navigation root, whether the user arrives from sign-in or from onboarding.
  val navigateToHome = {
    navController.navigate(Routes.Home) { popUpTo(navController.graph.id) { inclusive = true } }
  }
  val notificationPermissionController =
      rememberNotificationPermissionController(notificationPermissionDecisionRepository) {
        navigateToHome()
      }
  val notificationPermissionState by notificationPermissionController.state.collectAsState()
  val notificationInstallationRepository =
      remember(testOverrides?.notificationInstallationRepository) {
        testOverrides?.notificationInstallationRepository
            ?: FirestoreNotificationInstallationRepository()
      }
  // One cache for the whole app session, so reopening Explore does not search again. Test runs
  // never reach the network unless they provide a repository.
  val nearbyLandmarkRepository =
      remember(testOverrides) {
        if (testOverrides != null) testOverrides.nearbyLandmarkRepository
        else
            CachingNearbyLandmarkRepository(
                WikidataNearbyLandmarkRepository(
                    WikidataNearbyLandmarkRepository.userAgent(appVersionName(context))
                )
            )
      }
  LaunchedEffect(
      profileUiState.status,
      notificationPermissionState.isGranted,
      authUiState.user?.uid,
      notificationInstallationRepository,
  ) {
    if (profileUiState.status == ProfileRegistrationStatus.REGISTERED) {
      try {
        if (notificationPermissionState.isGranted) {
          notificationInstallationRepository.synchronizeCurrentInstallation()
        } else {
          notificationInstallationRepository.removeCurrentInstallation()
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Log.e(TAG, "Could not register the notification installation.", exception)
      }
    }
  }
  val requestNotificationPermission = {
    if (
        notificationPermissionController.state.value.decision ==
            NotificationPermissionDecision.NOT_ASKED
    ) {
      notificationPermissionController.requestPermission()
    } else {
      navigateToHome()
    }
  }
  val locationPermissionController =
      rememberLocationPermissionController(locationPermissionDecisionRepository) {
        requestNotificationPermission()
      }
  // Asked once the user is signed in and has seen onboarding, then Home opens.
  val requestPostSignInPermissions = {
    if (locationPermissionController.state.value.decision == LocationPermissionDecision.NOT_ASKED) {
      locationPermissionController.requestPermission()
    } else {
      requestNotificationPermission()
    }
  }
  val cameraAvailable = rememberCameraAvailability()
  var showPermissionDialog by remember { mutableStateOf(false) }
  val permissionController = rememberCameraPermissionController { granted ->
    if (granted) {
      runOfflineAction(OfflineAction.OPEN_SCAN) { navController.navigate(Routes.Scan) }
    } else {
      showPermissionDialog = true
    }
  }
  val permissionState by permissionController.state.collectAsState()
  val currentBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = currentBackStackEntry?.destination?.route
  val cancelProfileRegistration: () -> Unit = {
    if (authViewModel.signOut().isSuccess) {
      registerProfileViewModel.reset()
      navController.navigate(Routes.SignIn) { popUpTo(navController.graph.id) { inclusive = true } }
    } else {
      Toast.makeText(context, signOutErrorMessage, Toast.LENGTH_LONG).show()
    }
  }
  // Shown in its own effect, once per failed check: the navigation effect below runs again on
  // every route change while the status stays ERROR.
  LaunchedEffect(profileUiState.showCheckError) {
    if (profileUiState.showCheckError) {
      Toast.makeText(context, profileCheckErrorMessage, Toast.LENGTH_LONG).show()
      registerProfileViewModel.onCheckErrorShown()
    }
  }
  LaunchedEffect(
      profileUiState.status,
      currentRoute,
      authUiState.user,
  ) {
    if (isUnverifiedEmailPasswordUser(authUiState.user)) {
      if (currentRoute != Routes.EmailVerification) {
        navController.navigate(Routes.EmailVerification)
      }
      return@LaunchedEffect
    }
    when (profileUiState.status) {
      ProfileRegistrationStatus.REGISTRATION_REQUIRED -> {
        if (currentRoute != Routes.RegisterProfile) {
          navController.navigate(Routes.RegisterProfile)
        }
      }
      ProfileRegistrationStatus.REGISTERED -> {
        if (
            currentRoute != null &&
                currentRoute in
                    setOf(
                        Routes.SignIn,
                        Routes.SignUp,
                        Routes.EmailVerification,
                        Routes.RegisterProfile,
                    )
        ) {
          // Only a new account passes through profile registration, so returning users who sign
          // in, on any device, skip onboarding.
          if (currentRoute == Routes.RegisterProfile) {
            navController.navigate(Routes.Onboarding) {
              popUpTo(navController.graph.id) { inclusive = true }
            }
          } else {
            requestPostSignInPermissions()
          }
        }
      }
      else -> Unit
    }
  }
  LaunchedEffect(
      profileUiState.status,
      pendingNotificationNavigation,
      currentRoute,
  ) {
    if (
        profileUiState.status == ProfileRegistrationStatus.REGISTERED &&
            currentRoute != null &&
            currentRoute !in
                setOf(
                    Routes.SignIn,
                    Routes.SignUp,
                    Routes.EmailVerification,
                    Routes.RegisterProfile,
                    Routes.Onboarding,
                    Routes.OnboardingReplay,
                ) &&
            pendingNotificationNavigation != null
    ) {
      val notification = checkNotNull(pendingNotificationNavigation)
      when (val navigation = notification.navigation) {
        NotificationNavigation.Friends -> {
          if (currentRoute != Routes.Friends) {
            navController.navigate(Routes.Friends) {
              if (!notification.preserveBackStack) {
                popUpTo(Routes.Home) { inclusive = false }
              }
              launchSingleTop = true
              restoreState = true
            }
          }
        }
        is NotificationNavigation.SharedMonument -> {
          navController.navigate(
              Routes.sharedMonumentDetail(navigation.ownerUid, navigation.guideId)
          ) {
            if (!notification.preserveBackStack) {
              popUpTo(Routes.Home) { inclusive = false }
            }
            launchSingleTop = true
          }
        }
      }
      pendingNotificationNavigation = null
    }
  }
  val currentDestination = dockDestinationForRoute(currentRoute)
  val dockedScreenBackground = MaterialTheme.screenBackground
  val onScanClick = {
    if (cameraAvailable) {
      runOfflineAction(OfflineAction.OPEN_SCAN) { permissionController.requestPermission() }
    }
  }
  val onDockDestinationSelected = dockDestinationClickHandler(navController, runOfflineAction)
  val onProfileClicked = { navController.navigate(Routes.Settings) { launchSingleTop = true } }
  val openMonumentInExplore: (Coordinates) -> Unit = { location ->
    navController.navigate(Routes.Explore) { launchSingleTop = true }
    navController.currentBackStackEntry
        ?.savedStateHandle
        ?.set(
            Routes.ExploreMonumentLocation,
            doubleArrayOf(location.latitude, location.longitude),
        )
  }

  // Screens apply their own status bar inset, so the top inset stays 0 and
  // containerColor covers the status bar strip.
  val navigationDependencies =
      AppNavigationDependencies(
          navController = navController,
          context = context,
          authViewModel = authViewModel,
          registerProfileViewModel = registerProfileViewModel,
          homeViewModel = homeViewModel,
          authUiState = authUiState,
          testOverrides = testOverrides,
          overrides = overrides,
          savedGuideRepository = savedGuideRepository,
          friendProfileRepository = friendProfileRepository,
          publicProfileRepository = publicProfileRepository,
          monumentSharingRepository = monumentSharingRepository,
          monumentSharingProvider = monumentSharingProvider,
          nearbyLandmarkRepository = nearbyLandmarkRepository,
          notificationInstallationRepository = notificationInstallationRepository,
          locationPermissionController = locationPermissionController,
          notificationPermissionController = notificationPermissionController,
          permissionController = permissionController,
          cameraAvailable = cameraAvailable,
          isOnline = isOnline,
          networkStatus = networkStatus,
          themeMode = themeMode,
          onThemeModeSelected = onThemeModeSelected,
          currentDestination = currentDestination,
          dockedScreenBackground = dockedScreenBackground,
          onScanClick = onScanClick,
          onDockDestinationSelected = onDockDestinationSelected,
          onProfileClicked = onProfileClicked,
          openMonumentInExplore = openMonumentInExplore,
          requestPostSignInPermissions = requestPostSignInPermissions,
          cancelProfileRegistration = cancelProfileRegistration,
          runOfflineAction = runOfflineAction,
      )
  Surface(
      modifier = Modifier.fillMaxSize().semantics { testTag = C.Tag.main_screen_container },
      color = MaterialTheme.colorScheme.background,
  ) {
    NavHost(
        navController = navController,
        startDestination = Routes.SignIn,
        enterTransition = NavigationTransitions.enter,
        exitTransition = NavigationTransitions.exit,
        popEnterTransition = NavigationTransitions.enter,
        popExitTransition = NavigationTransitions.exit,
        predictivePopEnterTransition = NavigationTransitions.predictivePopEnter,
        predictivePopExitTransition = NavigationTransitions.predictivePopExit,
    ) {
      registerAuthenticationDestinations(navigationDependencies)
      registerHomeAndScanDestinations(navigationDependencies)
      registerSettingsDestinations(navigationDependencies)
      registerCollectionDestinations(navigationDependencies)
      registerFriendsDestinations(navigationDependencies)
      registerExploreDestinations(navigationDependencies)
    }
    if (showPermissionDialog && permissionState == CameraPermissionState.Denied) {
      CameraPermissionDialog(
          onOpenSettings = {
            showPermissionDialog = false
            permissionController.openAppSettings()
          },
          onDismiss = { showPermissionDialog = false },
      )
    }
  }
}
