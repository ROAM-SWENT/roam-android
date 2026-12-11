// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Gemini 4 Hydrogen <noreply@google.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 */

package com.github.roamswent.roam.ui.settings

import android.annotation.SuppressLint
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.achievement.DefaultAchievementEvaluatorProvider
import com.github.roamswent.roam.model.achievement.LocationNameCityResolver
import com.github.roamswent.roam.model.achievement.SharedPreferencesPendingAchievementEvaluationStore
import com.github.roamswent.roam.model.achievement.asLazyEvaluator
import com.github.roamswent.roam.model.ai.ImagePreparer
import com.github.roamswent.roam.model.authentication.AuthRepositoryFirebase
import com.github.roamswent.roam.model.follow.FirestoreFollowRepository
import com.github.roamswent.roam.model.friend.FirestoreFriendRepository
import com.github.roamswent.roam.model.guide.FirestoreSavedGuideRepository
import com.github.roamswent.roam.model.interests.SharedPreferencesUserInterestsRepository
import com.github.roamswent.roam.model.interests.UserInterestCategories
import com.github.roamswent.roam.model.location.AndroidLocationNameResolver
import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.notification.FirestoreNotificationInstallationRepository
import com.github.roamswent.roam.model.notification.NotificationInstallationRepository
import com.github.roamswent.roam.model.profile.FirestorePublicProfileRepository
import com.github.roamswent.roam.model.profile.ProfileRepositoryFirebase
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.profile.UserProfile
import com.github.roamswent.roam.model.showcase.FirestoreShowcaseRepository
import com.github.roamswent.roam.model.theme.ThemeMode
import com.github.roamswent.roam.model.wishlist.FirestoreWishlistRepository
import com.github.roamswent.roam.model.xp.FirestoreXpRepository
import com.github.roamswent.roam.model.xp.LazyXpRepository
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.components.OfflineActionDialog
import com.github.roamswent.roam.ui.components.ProfilePicture
import com.github.roamswent.roam.ui.home.rememberNetworkStatus
import com.github.roamswent.roam.ui.loading.ContentResolverImageReader
import com.github.roamswent.roam.ui.permission.CameraPermissionController
import com.github.roamswent.roam.ui.permission.LocationPermissionController
import com.github.roamswent.roam.ui.permission.NotificationPermissionController
import com.github.roamswent.roam.ui.permission.rememberNotificationPermissionController
import com.github.roamswent.roam.ui.profile.AchievementsExpandedOverlay
import com.github.roamswent.roam.ui.profile.ProfileOverviewAchievementsSection
import com.github.roamswent.roam.ui.profile.ProfileOverviewActivitySection
import com.github.roamswent.roam.ui.profile.ProfileOverviewContent
import com.github.roamswent.roam.ui.profile.ProfileOverviewHeader
import com.github.roamswent.roam.ui.profile.ProfileOverviewShowcaseSection
import com.github.roamswent.roam.ui.profile.ProfileOverviewStatsSection
import com.github.roamswent.roam.ui.profile.ProfileOverviewUiState
import com.github.roamswent.roam.ui.profile.ProfileOverviewViewModel
import com.github.roamswent.roam.ui.profile.ProfileOverviewXpSection
import com.github.roamswent.roam.ui.profile.ProfileTab
import com.github.roamswent.roam.ui.profile.ProfileTabSelector
import com.github.roamswent.roam.ui.profile.XpUiState
import com.github.roamswent.roam.ui.profile.XpViewModel
import com.github.roamswent.roam.ui.scan.rememberGalleryImagePicker
import com.github.roamswent.roam.ui.theme.GoogleBrandBlue
import com.github.roamswent.roam.ui.theme.ScreenBackground
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.destructiveContainer
import com.github.roamswent.roam.ui.theme.destructiveContent
import com.github.roamswent.roam.ui.theme.isDark
import com.github.roamswent.roam.ui.theme.permissionGranted
import com.github.roamswent.roam.ui.theme.profileTabActiveContainer
import com.github.roamswent.roam.ui.theme.profileTabActiveContent
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ProfileDisplayData(
    val initial: String,
    val username: String,
    val email: String,
    val provider: String,
    val usernameError: String?,
    val isPublicProfileLoading: Boolean,
    val isUsernameSaving: Boolean,
    val avatarBytes: ByteArray?,
    val isAvatarSaving: Boolean,
    val isSigningOut: Boolean = false,
)

/**
 * Displays account settings.
 *
 * @param networkStatus checked by the default ViewModel before an action that needs the server.
 */
@Composable
fun SettingsScreen(
    cameraPermissionController: CameraPermissionController,
    locationPermissionController: LocationPermissionController,
    notificationPermissionController: NotificationPermissionController =
        rememberNotificationPermissionController(),
    modifier: Modifier = Modifier,
    settingsViewModel: SettingsViewModel? = null,
    publicProfileRepository: PublicProfileRepository? = null,
    notificationInstallationRepository: NotificationInstallationRepository? = null,
    credentialManager: CredentialManager = CredentialManager.create(LocalContext.current),
    onManagePermissionsClick: () -> Unit = {},
    onSignedOut: () -> Unit = {},
    themeMode: ThemeMode = ThemeMode.AUTO,
    onThemeModeSelected: (ThemeMode) -> Unit = {},
    initialTab: ProfileTab = ProfileTab.Overview,
    profileOverviewViewModel: ProfileOverviewViewModel? = null,
    xpViewModel: XpViewModel? = null,
    isOnline: Boolean = true,
    networkStatus: NetworkStatus = rememberNetworkStatus(),
    onSeeAllAchievementsClick: () -> Unit = {},
    onEditShowcaseClick: () -> Unit = {},
    onMonumentClick: (guideId: String) -> Unit = {},
) {

  val context = LocalContext.current
  val userInterestsRepository =
      remember(context.applicationContext) {
        SharedPreferencesUserInterestsRepository(context.applicationContext)
      }
  val resolvedSettingsViewModel =
      settingsViewModel
          ?: viewModel {
            SettingsViewModel(
                authRepository = AuthRepositoryFirebase(),
                profileRepository = ProfileRepositoryFirebase(),
                userInterestsRepository = userInterestsRepository,
                publicProfileRepository =
                    publicProfileRepository ?: FirestorePublicProfileRepository(),
                notificationInstallationRepository =
                    notificationInstallationRepository
                        ?: FirestoreNotificationInstallationRepository(),
                pendingAchievementEvaluationStore =
                    SharedPreferencesPendingAchievementEvaluationStore(context.applicationContext),
                networkStatus = networkStatus,
            )
          }
  val resolvedOverviewViewModel =
      profileOverviewViewModel
          ?: viewModel {
            val savedGuideRepository = FirestoreSavedGuideRepository()
            val friendRepository = FirestoreFriendRepository()
            ProfileOverviewViewModel(
                achievementEvaluator =
                    DefaultAchievementEvaluatorProvider(
                            savedGuideRepository = savedGuideRepository,
                            friendRepository = friendRepository,
                            cityResolver =
                                LocationNameCityResolver(
                                    AndroidLocationNameResolver(context.applicationContext)
                                ),
                        )
                        .asLazyEvaluator(),
                savedGuideRepository = savedGuideRepository,
                friendRepository = friendRepository,
                wishlistRepository = FirestoreWishlistRepository(),
                followRepository = FirestoreFollowRepository(),
                publicProfileRepository =
                    publicProfileRepository ?: FirestorePublicProfileRepository(),
                showcaseRepository =
                    FirestoreShowcaseRepository(
                        savedGuideRepository = savedGuideRepository,
                        locationNameResolver =
                            AndroidLocationNameResolver(context.applicationContext),
                    ),
            )
          }
  val resolvedXpViewModel =
      xpViewModel ?: viewModel { XpViewModel(LazyXpRepository { FirestoreXpRepository() }) }
  val uiState by resolvedSettingsViewModel.uiState.collectAsState()
  val overviewUiState by resolvedOverviewViewModel.uiState.collectAsState()
  val xpUiState by resolvedXpViewModel.uiState.collectAsState()
  // Live balance: the Cloud Function awards XP a moment after a scan or an unlock.
  LaunchedEffect(resolvedXpViewModel) { resolvedXpViewModel.observe() }
  var showChangePasswordDialog by remember { mutableStateOf(false) }
  var showDeleteAccountDialog by remember { mutableStateOf(false) }
  var isSettingPassword by remember { mutableStateOf(false) }
  val notificationPermissionState by notificationPermissionController.state.collectAsState()
  val lifecycleOwner = LocalLifecycleOwner.current
  val logoutSuccessfulMessage = stringResource(R.string.settings_logout_successful)
  val passwordChangeSuccessMessage = stringResource(R.string.settings_password_change_success)
  val passwordSetSuccessMessage = stringResource(R.string.settings_password_set_success)
  val errorMessage = uiState.errorMsg?.let { stringResource(it) }
  val usernameError = uiState.usernameErrorMsg?.let { stringResource(it) }
  val avatarError = uiState.avatarErrorMsg?.let { stringResource(it) }
  val noticeMessage = uiState.noticeMsg?.let { stringResource(it) }
  val avatarScope = rememberCoroutineScope()
  val pickAvatar = rememberGalleryImagePicker { uri ->
    uri?.let { selectedUri ->
      avatarScope.launch {
        try {
          val image = ContentResolverImageReader(context.contentResolver).read(selectedUri)
          val processed =
              withContext(Dispatchers.Default) {
                ImagePreparer().prepareProfilePicture(image.bytes)
              }
          resolvedSettingsViewModel.uploadAvatar(processed)
        } catch (exception: Exception) {
          resolvedSettingsViewModel.setAvatarError(exception)
        }
      }
    }
  }

  LaunchedEffect(uiState.avatarErrorMsg) {
    avatarError?.let { message ->
      Toast.makeText(context, message, Toast.LENGTH_LONG).show()
      // Cleared once shown, so the same failure twice in a row is shown twice and a return to
      // this screen does not show it again.
      resolvedSettingsViewModel.clearAvatarError()
    }
  }

  LaunchedEffect(uiState.noticeMsg) {
    noticeMessage?.let { message ->
      Toast.makeText(context, message, Toast.LENGTH_LONG).show()
      resolvedSettingsViewModel.clearNoticeMsg()
    }
  }

  LaunchedEffect(Unit) { resolvedSettingsViewModel.loadProfile() }

  LaunchedEffect(uiState.signedOut) {
    if (uiState.signedOut) {
      onSignedOut()
      Toast.makeText(context, logoutSuccessfulMessage, Toast.LENGTH_SHORT).show()
    }
  }

  LaunchedEffect(uiState.errorMsg) {
    errorMessage?.let { message ->
      Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
      resolvedSettingsViewModel.clearErrorMsg()
    }
  }

  LaunchedEffect(uiState.passwordChangeSucceeded) {
    if (uiState.passwordChangeSucceeded) {
      val message =
          if (isSettingPassword) passwordSetSuccessMessage else passwordChangeSuccessMessage
      Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
      showChangePasswordDialog = false
      resolvedSettingsViewModel.clearPasswordChangeFeedback()
    }
  }

  DisposableEffect(
      lifecycleOwner,
      cameraPermissionController,
      locationPermissionController,
      notificationPermissionController,
  ) {
    fun refreshPermissionStatus() {
      resolvedSettingsViewModel.setCameraPermissionGranted(
          cameraPermissionController.hasPermission()
      )
      resolvedSettingsViewModel.setLocationPermissionGranted(
          locationPermissionController.hasPermission()
      )
      notificationPermissionController.refreshPermissionState()
    }

    refreshPermissionStatus()
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        refreshPermissionStatus()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // The screen applies its own statusBarsPadding, so this inner scaffold must
  // not add the system bar insets again on top of the route scaffold's padding.
  Scaffold(
      modifier = modifier.fillMaxSize().testTag(C.Tag.settings_screen_container),
      containerColor =
          if (MaterialTheme.isDark) MaterialTheme.colorScheme.background else ScreenBackground,
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
  ) { contentPadding ->
    SettingsContent(
        modifier = Modifier.padding(contentPadding),
        cameraPermissionGranted = uiState.cameraPermissionGranted,
        locationPermissionGranted = uiState.locationPermissionGranted,
        notificationPermissionGranted = notificationPermissionState.isGranted,
        profile =
            ProfileDisplayData(
                initial =
                    uiState.publicProfile?.username?.firstOrNull()?.uppercase()
                        ?: uiState.profile?.displayName?.firstOrNull()?.uppercase()
                        ?: "?",
                username = uiState.publicProfile?.username.orEmpty(),
                email = uiState.profile?.email.orEmpty(),
                provider = uiState.profile?.provider.orEmpty(),
                usernameError = usernameError,
                isPublicProfileLoading = uiState.isPublicProfileLoading,
                isUsernameSaving = uiState.isUsernameSaving,
                avatarBytes = uiState.publicProfile?.avatarBytes,
                isAvatarSaving = uiState.isAvatarSaving,
                isSigningOut = uiState.isSigningOut,
            ),
        onManagePermissionsClick = onManagePermissionsClick,
        onSignOutClick = { resolvedSettingsViewModel.signOut(credentialManager) },
        onDeleteAccountClick = {
          resolvedSettingsViewModel.clearAccountDeletionFeedback()
          showDeleteAccountDialog = true
        },
        onRenameUsername = resolvedSettingsViewModel::renameUsername,
        onAvatarSelected = pickAvatar,
        onRemoveAvatar = resolvedSettingsViewModel::removeAvatar,
        themeMode = themeMode,
        onThemeModeSelected = onThemeModeSelected,
        interests = uiState.interests,
        onAddInterest = resolvedSettingsViewModel::addInterest,
        onRemoveInterest = resolvedSettingsViewModel::removeInterest,
        initialTab = initialTab,
        isOnline = isOnline,
        overviewUiState = overviewUiState,
        onRefreshOverview = { resolvedOverviewViewModel.refresh(isOnline = isOnline) },
        xpUiState = xpUiState,
        onRetryXp = resolvedXpViewModel::observe,
        onSeeAllAchievementsClick = onSeeAllAchievementsClick,
        onEditShowcaseClick = onEditShowcaseClick,
        onMonumentClick = onMonumentClick,
        hasEmailPasswordProvider = uiState.hasEmailPasswordProvider,
        onChangePasswordClick = {
          resolvedSettingsViewModel.clearPasswordChangeFeedback()
          isSettingPassword = !uiState.hasEmailPasswordProvider
          showChangePasswordDialog = true
        },
    )
  }

  if (showChangePasswordDialog) {
    ChangePasswordDialog(
        isLoading = uiState.isPasswordChanging,
        errorMessageRes = uiState.passwordChangeErrorMsg,
        isSettingPassword = isSettingPassword,
        onChangePassword = resolvedSettingsViewModel::changePassword,
        onSetPassword = { newPassword, confirmation ->
          resolvedSettingsViewModel.setPassword(
              context,
              credentialManager,
              newPassword,
              confirmation,
          )
        },
        onDismiss = {
          showChangePasswordDialog = false
          resolvedSettingsViewModel.clearPasswordChangeFeedback()
        },
    )
  }

  if (showDeleteAccountDialog) {
    DeleteAccountDialog(
        hasEmailPasswordProvider = uiState.hasEmailPasswordProvider,
        isLoading = uiState.isAccountDeleting,
        errorMessageRes = uiState.accountDeletionErrorMsg,
        onDeleteAccount = { currentPassword ->
          resolvedSettingsViewModel.deleteAccount(context, credentialManager, currentPassword)
        },
        onDismiss = {
          showDeleteAccountDialog = false
          resolvedSettingsViewModel.clearAccountDeletionFeedback()
        },
    )
  }

  // Last, so it opens above the delete account dialog, which stays open to try again.
  if (uiState.showOfflineDialog) {
    OfflineActionDialog(onDismiss = resolvedSettingsViewModel::dismissOfflineDialog)
  }
}

/**
 * Computes the scroll offset that keeps the viewport at [distanceFromBottom] pixels above the
 * bottom edge after the scrollable content's maximum offset changes to [newMaxValue].
 *
 * @param newMaxValue The updated maximum scroll offset of the container.
 * @param distanceFromBottom The previously recorded distance from the bottom edge in pixels.
 * @return The clamped target scroll offset in `0..newMaxValue`.
 */
internal fun targetScrollForBottomAnchor(newMaxValue: Int, distanceFromBottom: Int): Int {
  val clampedMax = newMaxValue.coerceAtLeast(0)
  return (clampedMax - distanceFromBottom.coerceAtLeast(0)).coerceIn(0, clampedMax)
}

/**
 * Synchronously shifts [scrollState] so it remains [distanceFromBottom] pixels above
 * [scrollState.maxValue]. Intended to be called from a `.layout` modifier immediately before
 * `.verticalScroll` so the adjusted offset is applied before placement and draw.
 *
 * @param scrollState The [ScrollState] to adjust.
 * @param distanceFromBottom The previously recorded distance from the bottom edge in pixels.
 */
internal fun syncScrollToBottomAnchor(scrollState: ScrollState, distanceFromBottom: Int) {
  val target = targetScrollForBottomAnchor(scrollState.maxValue, distanceFromBottom)
  val delta = target - scrollState.value
  if (delta != 0) {
    scrollState.dispatchRawDelta(delta.toFloat())
  }
}

private data class PendingLanguageScrollAnchor(
    val targetLanguageTag: String,
    val distanceFromBottom: Int,
)

@Composable
private fun SettingsContent(
    cameraPermissionGranted: Boolean,
    locationPermissionGranted: Boolean,
    notificationPermissionGranted: Boolean,
    profile: ProfileDisplayData,
    onManagePermissionsClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
    onRenameUsername: (String) -> Unit,
    onAvatarSelected: () -> Unit,
    onRemoveAvatar: () -> Unit,
    themeMode: ThemeMode,
    onThemeModeSelected: (ThemeMode) -> Unit,
    interests: List<String>,
    onAddInterest: (String) -> Unit,
    onRemoveInterest: (String) -> Unit,
    hasEmailPasswordProvider: Boolean,
    onChangePasswordClick: () -> Unit,
    modifier: Modifier = Modifier,
    initialTab: ProfileTab,
    isOnline: Boolean,
    overviewUiState: ProfileOverviewUiState,
    onRefreshOverview: () -> Unit,
    xpUiState: XpUiState,
    onRetryXp: () -> Unit,
    onSeeAllAchievementsClick: () -> Unit,
    onEditShowcaseClick: () -> Unit,
    onMonumentClick: (guideId: String) -> Unit,
) {
  var showAddInterestDialog by remember { mutableStateOf(false) }
  var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
  var isAchievementsExpanded by rememberSaveable { mutableStateOf(false) }
  val scrollState = rememberScrollState()
  val currentLanguage =
      LocalConfiguration.current.locales
          .toLanguageTags()
          .substringBefore(',')
          .substringBefore('-')
          .lowercase(Locale.ROOT)
  var pendingAnchor by remember { mutableStateOf<PendingLanguageScrollAnchor?>(null) }

  LaunchedEffect(scrollState.isScrollInProgress) {
    if (scrollState.isScrollInProgress) pendingAnchor = null
  }

  LaunchedEffect(selectedTab, isOnline) {
    if (selectedTab == ProfileTab.Overview) {
      onRefreshOverview()
    }
  }

  Box(
      modifier =
          Modifier.fillMaxSize()
              .background(
                  if (MaterialTheme.isDark) MaterialTheme.colorScheme.background
                  else ScreenBackground
              )
  ) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .blur(if (isAchievementsExpanded) 8.dp else 0.dp)
                .then(
                    if (isAchievementsExpanded) {
                      Modifier.clearAndSetSemantics { hideFromAccessibility() }
                    } else {
                      Modifier
                    }
                )
                .layout { measurable, constraints ->
                  val placeable = measurable.measure(constraints)
                  val anchor = pendingAnchor
                  if (anchor != null && currentLanguage == anchor.targetLanguageTag) {
                    if (!scrollState.isScrollInProgress) {
                      syncScrollToBottomAnchor(scrollState, anchor.distanceFromBottom)
                    }
                    pendingAnchor = null
                  }
                  layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
                }
                .verticalScroll(scrollState)
                .statusBarsPadding()
                .padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
          text = stringResource(R.string.profile_title),
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.testTag(C.Tag.profile_title),
      )
      ProfileTabSelector(
          selectedTab = selectedTab,
          onTabSelected = {
            pendingAnchor = null
            selectedTab = it
          },
      )
      when (selectedTab) {
        ProfileTab.Overview ->
            ProfileOverviewContent(
                header =
                    ProfileOverviewHeader(
                        initial = profile.initial,
                        displayName = profile.username.ifBlank { profile.email },
                        email = profile.email,
                        provider = profile.provider,
                        avatarBytes = profile.avatarBytes,
                    ),
                xpSection = { ProfileOverviewXpSection(uiState = xpUiState, onRetry = onRetryXp) },
                statsSection = {
                  ProfileOverviewStatsSection(
                      uiState = overviewUiState,
                      onRetry = onRefreshOverview,
                  )
                },
                activitySection = {
                  ProfileOverviewActivitySection(
                      uiState = overviewUiState,
                      onMonumentClick = onMonumentClick,
                  )
                },
                achievementsSection = {
                  ProfileOverviewAchievementsSection(
                      uiState = overviewUiState,
                      onSeeAllClick = {
                        isAchievementsExpanded = true
                        onSeeAllAchievementsClick()
                      },
                  )
                },
                showcaseSection = {
                  ProfileOverviewShowcaseSection(
                      uiState = overviewUiState,
                      onEditClick = onEditShowcaseClick,
                  )
                },
            )
        ProfileTab.Settings ->
            Column(
                modifier = Modifier.fillMaxWidth().testTag(C.Tag.profile_settings_container),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              ProfileCard(
                  profile = profile,
                  onSignOutClick = onSignOutClick,
                  onDeleteAccountClick = onDeleteAccountClick,
                  onRenameUsername = onRenameUsername,
                  onAvatarSelected = onAvatarSelected,
                  onRemoveAvatar = onRemoveAvatar,
                  hasEmailPasswordProvider = hasEmailPasswordProvider,
                  onChangePasswordClick = onChangePasswordClick,
              )
              PermissionsCard(
                  cameraPermissionGranted = cameraPermissionGranted,
                  locationPermissionGranted = locationPermissionGranted,
                  notificationPermissionGranted = notificationPermissionGranted,
                  onManagePermissionsClick = onManagePermissionsClick,
              )
              InterestsCard(
                  interests = interests,
                  onRemoveInterest = onRemoveInterest,
                  onAddInterestClick = { showAddInterestDialog = true },
              )
              ThemeCard(
                  themeMode = themeMode,
                  onThemeSelected = onThemeModeSelected,
              )
              LanguageCard(
                  onBeforeLocaleChange = { targetLanguageTag ->
                    pendingAnchor =
                        PendingLanguageScrollAnchor(
                            targetLanguageTag = targetLanguageTag,
                            distanceFromBottom =
                                (scrollState.maxValue - scrollState.value).coerceAtLeast(0),
                        )
                  }
              )
            }
      }
    }
    if (isAchievementsExpanded) {
      AchievementsExpandedOverlay(
          achievements = overviewUiState.achievements,
          onDismiss = { isAchievementsExpanded = false },
          modifier = modifier,
      )
    }
  }

  if (showAddInterestDialog) {
    AlertDialog(
        onDismissRequest = { showAddInterestDialog = false },
        title = { Text(stringResource(R.string.settings_add_interest)) },
        text = {
          val availableInterests = UserInterestCategories.all.filterNot { it.id in interests }
          if (availableInterests.isEmpty()) {
            Text(stringResource(R.string.settings_all_interests_selected))
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              availableInterests.forEach { category ->
                TextButton(
                    onClick = {
                      onAddInterest(category.id)
                      showAddInterestDialog = false
                    },
                    modifier =
                        Modifier.fillMaxWidth()
                            .testTag(C.Tag.settings_interest_option_prefix + category.id),
                ) {
                  Text(stringResource(category.labelRes), modifier = Modifier.fillMaxWidth())
                }
              }
            }
          }
        },
        confirmButton = {
          TextButton(
              onClick = { showAddInterestDialog = false },
              modifier = Modifier.testTag(C.Tag.settings_add_interest_cancel_button),
          ) {
            Text(stringResource(R.string.settings_cancel))
          }
        },
    )
  }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ThemeCard(
    themeMode: ThemeMode,
    onThemeSelected: (ThemeMode) -> Unit,
) {
  Card(
      modifier = Modifier.fillMaxWidth().testTag(C.Tag.settings_theme_card),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
          text = stringResource(R.string.settings_theme_section_header),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
      )
      val themes =
          listOf(
              Triple(
                  ThemeMode.AUTO,
                  stringResource(R.string.settings_theme_auto),
                  C.Tag.settings_theme_auto,
              ),
              Triple(
                  ThemeMode.LIGHT,
                  stringResource(R.string.settings_theme_light),
                  C.Tag.settings_theme_light,
              ),
              Triple(
                  ThemeMode.DARK,
                  stringResource(R.string.settings_theme_dark),
                  C.Tag.settings_theme_dark,
              ),
          )
      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        themes.forEachIndexed { index, (mode, label, testTag) ->
          SegmentedButton(
              selected = themeMode == mode,
              onClick = { onThemeSelected(mode) },
              shape = SegmentedButtonDefaults.itemShape(index = index, count = themes.size),
              modifier = Modifier.testTag(testTag),
          ) {
            Text(label)
          }
        }
      }
    }
  }
}

private data class LanguageOption(
    val languageTag: String,
    @param:StringRes val labelRes: Int,
    val testTag: String,
)

private val languageOptions =
    listOf(
        LanguageOption(
            "en",
            R.string.settings_language_english,
            C.Tag.settings_language_option_en,
        ),
        LanguageOption(
            "fr",
            R.string.settings_language_french,
            C.Tag.settings_language_option_fr,
        ),
    )

@SuppressLint("NonObservableLocale")
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun LanguageCard(onBeforeLocaleChange: (String) -> Unit) {
  Card(
      modifier = Modifier.fillMaxWidth().testTag(C.Tag.settings_language_card),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
          text = stringResource(R.string.settings_language_section_header),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
      )
      val currentLocales = AppCompatDelegate.getApplicationLocales()
      val currentTag =
          when {
            !currentLocales.isEmpty -> currentLocales[0]?.language
            Locale.getDefault().language == "fr" -> "fr"
            else -> "en"
          }
      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        languageOptions.forEachIndexed { index, option ->
          SegmentedButton(
              selected = currentTag == option.languageTag,
              onClick = {
                val explicitlySelected =
                    !currentLocales.isEmpty && currentLocales[0]?.language == option.languageTag
                if (!explicitlySelected) {
                  onBeforeLocaleChange(option.languageTag)
                  AppCompatDelegate.setApplicationLocales(
                      LocaleListCompat.forLanguageTags(option.languageTag)
                  )
                }
              },
              shape =
                  SegmentedButtonDefaults.itemShape(index = index, count = languageOptions.size),
              modifier = Modifier.testTag(option.testTag),
          ) {
            Text(stringResource(option.labelRes))
          }
        }
      }
    }
  }
}

@Composable
private fun ProfileCard(
    profile: ProfileDisplayData,
    onSignOutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
    onRenameUsername: (String) -> Unit,
    onAvatarSelected: () -> Unit,
    onRemoveAvatar: () -> Unit,
    hasEmailPasswordProvider: Boolean,
    onChangePasswordClick: () -> Unit,
) {
  var username by remember(profile.username) { mutableStateOf(profile.username) }
  Card(
      modifier = Modifier.fillMaxWidth().testTag(C.Tag.settings_profile_card),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
          ProfilePicture(
              name = profile.initial,
              avatarBytes = profile.avatarBytes,
              modifier = Modifier.fillMaxSize().testTag("settings_avatar_picker"),
              textStyle = MaterialTheme.typography.headlineSmall,
              onClick = onAvatarSelected,
          )
          if (profile.isAvatarSaving) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp))
          } else if (profile.avatarBytes != null) {
            IconButton(
                onClick = onRemoveAvatar,
                modifier = Modifier.align(Alignment.BottomEnd).size(24.dp),
            ) {
              Icon(
                  imageVector = Icons.Default.Delete,
                  contentDescription = stringResource(R.string.settings_avatar_remove),
              )
            }
          }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          OutlinedTextField(
              value = username,
              onValueChange = { username = it },
              modifier = Modifier.fillMaxWidth().testTag(C.Tag.settings_username_field),
              label = { Text(stringResource(R.string.settings_username_label)) },
              singleLine = true,
              enabled = !profile.isPublicProfileLoading && !profile.isUsernameSaving,
              keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
              trailingIcon = {
                if (profile.isPublicProfileLoading || profile.isUsernameSaving) {
                  CircularProgressIndicator(modifier = Modifier.size(20.dp))
                } else {
                  IconButton(
                      onClick = { onRenameUsername(username) },
                      enabled = username != profile.username,
                      modifier = Modifier.testTag(C.Tag.settings_username_save),
                  ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = stringResource(R.string.settings_username_save),
                    )
                  }
                }
              },
          )
          Text(
              text = profile.email,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Surface(
              shape = RoundedCornerShape(50),
              color =
                  if (MaterialTheme.isDark) MaterialTheme.colorScheme.surface else ScreenBackground,
          ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (profile.provider == UserProfile.PROVIDER_GOOGLE) {
                Text("G", color = GoogleBrandBlue, fontWeight = FontWeight.Bold)
              }
              Text(
                  text = profile.provider,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
      profile.usernameError?.let { message ->
        Text(
            text = message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
      }
      Button(
          onClick = onChangePasswordClick,
          modifier =
              Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag(C.Tag.settings_change_password_button),
          colors =
              ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.profileTabActiveContainer,
                  contentColor = MaterialTheme.profileTabActiveContent,
              ),
      ) {
        Text(
            stringResource(
                if (hasEmailPasswordProvider) R.string.settings_change_password
                else R.string.settings_set_password
            )
        )
      }
      AccountActions(
          onSignOutClick = onSignOutClick,
          onDeleteAccountClick = onDeleteAccountClick,
          isSigningOut = profile.isSigningOut,
      )
    }
  }
}

/**
 * Sign out and Delete account side by side when both labels fit their half of the row, each on at
 * most two lines without splitting a word. Otherwise (narrow phone, long translation, large font
 * scale) the buttons stack at full width so no label is ever cut off.
 */
@Composable
private fun AccountActions(
    onSignOutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
    isSigningOut: Boolean = false,
) {
  val signOut = stringResource(R.string.settings_sign_out)
  val deleteAccount = stringResource(R.string.settings_delete_account)
  val measurer = rememberTextMeasurer()
  val style = MaterialTheme.typography.labelLarge
  val density = LocalDensity.current
  BoxWithConstraints(Modifier.fillMaxWidth().testTag(C.Tag.settings_account_actions_row)) {
    val textRoom = (maxWidth - AccountActionsGap) / 2 - AccountButtonChrome
    val sideBySide =
        textRoom > 0.dp &&
            listOf(signOut, deleteAccount).all { label ->
              labelFits(label, with(density) { textRoom.roundToPx() }, style, measurer)
            }
    val signOutButton: @Composable (Modifier) -> Unit = { modifier ->
      DestructiveAccountButton(
          label = signOut,
          icon = Icons.AutoMirrored.Filled.Logout,
          onClick = onSignOutClick,
          testTag = C.Tag.settings_sign_out_button,
          modifier = modifier,
          isLoading = isSigningOut,
          progressTestTag = C.Tag.settings_sign_out_progress,
      )
    }
    val deleteButton: @Composable (Modifier) -> Unit = { modifier ->
      DestructiveAccountButton(
          label = deleteAccount,
          icon = Icons.Default.Delete,
          onClick = onDeleteAccountClick,
          testTag = C.Tag.settings_delete_account_button,
          modifier = modifier,
      )
    }
    if (sideBySide) {
      Row(horizontalArrangement = Arrangement.spacedBy(AccountActionsGap)) {
        signOutButton(Modifier.weight(1f))
        deleteButton(Modifier.weight(1f))
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(AccountActionsGap)) {
        signOutButton(Modifier.fillMaxWidth())
        deleteButton(Modifier.fillMaxWidth())
      }
    }
  }
}

/** True when [label] fits [widthPx] in at most two lines, with every word on a single line. */
private fun labelFits(
    label: String,
    widthPx: Int,
    style: TextStyle,
    measurer: TextMeasurer,
): Boolean {
  val wordsFit =
      label
          .split(' ')
          .filter { it.isNotEmpty() }
          .all { word -> measurer.measure(word, style, maxLines = 1).size.width <= widthPx }
  if (!wordsFit) return false
  val layout =
      measurer.measure(
          label,
          style,
          maxLines = 2,
          constraints = Constraints(maxWidth = widthPx),
      )
  return !layout.hasVisualOverflow
}

private val AccountActionsGap = 12.dp
private val AccountButtonHorizontalPadding = 12.dp
private val AccountButtonIconSize = 20.dp
private val AccountButtonIconGap = 6.dp
private val AccountButtonBorder = 1.5.dp

/** Width a [DestructiveAccountButton] spends on everything but its label. */
private val AccountButtonChrome =
    AccountButtonHorizontalPadding * 2 +
        AccountButtonIconSize +
        AccountButtonIconGap +
        AccountButtonBorder * 2

@Composable
private fun DeleteAccountDialog(
    hasEmailPasswordProvider: Boolean,
    isLoading: Boolean,
    errorMessageRes: Int?,
    onDeleteAccount: (String) -> Unit,
    onDismiss: () -> Unit,
) {
  var currentPassword by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }

  AlertDialog(
      onDismissRequest = { if (!isLoading) onDismiss() },
      modifier = Modifier.testTag(C.Tag.settings_delete_account_dialog),
      title = { Text(stringResource(R.string.settings_delete_account_title)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(stringResource(R.string.settings_delete_account_message))
          if (hasEmailPasswordProvider) {
            SettingsPasswordField(
                value = currentPassword,
                onValueChange = { currentPassword = it },
                labelRes = R.string.settings_delete_account_password,
                fieldTag = C.Tag.settings_delete_account_password_field,
                isVisible = showPassword,
                onVisibilityChange = { showPassword = !showPassword },
                visibilityTag = C.Tag.settings_delete_account_password_visibility,
                enabled = !isLoading,
            )
          }
          errorMessageRes?.let { messageRes ->
            Text(
                text = stringResource(messageRes),
                color = MaterialTheme.colorScheme.error,
            )
          }
        }
      },
      confirmButton = {
        TextButton(
            onClick = {
              val password = currentPassword
              currentPassword = ""
              onDeleteAccount(password)
            },
            enabled = !isLoading,
            modifier = Modifier.testTag(C.Tag.settings_delete_account_confirm),
        ) {
          if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp))
          } else {
            Text(stringResource(R.string.settings_delete_account_confirm))
          }
        }
      },
      dismissButton = {
        TextButton(
            onClick = onDismiss,
            enabled = !isLoading,
            modifier = Modifier.testTag(C.Tag.settings_delete_account_cancel),
        ) {
          Text(stringResource(R.string.settings_cancel))
        }
      },
  )
}

@Composable
private fun ChangePasswordDialog(
    isLoading: Boolean,
    errorMessageRes: Int?,
    isSettingPassword: Boolean,
    onChangePassword: (String, String, String) -> Unit,
    onSetPassword: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
  var currentPassword by remember { mutableStateOf("") }
  var newPassword by remember { mutableStateOf("") }
  var confirmation by remember { mutableStateOf("") }
  var showCurrentPassword by remember { mutableStateOf(false) }
  var showNewPassword by remember { mutableStateOf(false) }
  var showConfirmation by remember { mutableStateOf(false) }

  AlertDialog(
      onDismissRequest = { if (!isLoading) onDismiss() },
      modifier = Modifier.testTag(C.Tag.settings_change_password_dialog),
      title = {
        Text(
            stringResource(
                if (isSettingPassword) R.string.settings_set_password_title
                else R.string.settings_change_password_title
            )
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (!isSettingPassword) {
            SettingsPasswordField(
                value = currentPassword,
                onValueChange = { currentPassword = it },
                labelRes = R.string.settings_password_current_label,
                fieldTag = C.Tag.settings_password_current_field,
                isVisible = showCurrentPassword,
                onVisibilityChange = { showCurrentPassword = !showCurrentPassword },
                visibilityTag = C.Tag.settings_password_current_visibility,
                enabled = !isLoading,
            )
          }
          SettingsPasswordField(
              value = newPassword,
              onValueChange = { newPassword = it },
              labelRes = R.string.settings_password_new_label,
              fieldTag = C.Tag.settings_password_new_field,
              isVisible = showNewPassword,
              onVisibilityChange = { showNewPassword = !showNewPassword },
              visibilityTag = C.Tag.settings_password_new_visibility,
              enabled = !isLoading,
          )
          SettingsPasswordField(
              value = confirmation,
              onValueChange = { confirmation = it },
              labelRes = R.string.sign_up_password_confirmation_label,
              fieldTag = C.Tag.settings_password_confirmation_field,
              isVisible = showConfirmation,
              onVisibilityChange = { showConfirmation = !showConfirmation },
              visibilityTag = C.Tag.settings_password_confirmation_visibility,
              enabled = !isLoading,
          )
          errorMessageRes?.let { messageRes ->
            Text(
                text = stringResource(messageRes),
                color = MaterialTheme.colorScheme.error,
            )
          }
        }
      },
      confirmButton = {
        TextButton(
            onClick = {
              if (isSettingPassword) {
                onSetPassword(newPassword, confirmation)
              } else {
                onChangePassword(currentPassword, newPassword, confirmation)
              }
            },
            enabled = !isLoading,
            modifier = Modifier.testTag(C.Tag.settings_password_submit),
        ) {
          if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp))
          } else {
            Text(
                stringResource(
                    if (isSettingPassword) R.string.settings_password_set_submit
                    else R.string.settings_password_change_submit
                )
            )
          }
        }
      },
      dismissButton = {
        TextButton(
            onClick = onDismiss,
            enabled = !isLoading,
            modifier = Modifier.testTag(C.Tag.settings_password_cancel),
        ) {
          Text(stringResource(R.string.settings_cancel))
        }
      },
  )
}

@Composable
private fun SettingsPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    labelRes: Int,
    fieldTag: String,
    isVisible: Boolean,
    onVisibilityChange: () -> Unit,
    visibilityTag: String,
    enabled: Boolean,
) {
  OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      modifier = Modifier.fillMaxWidth().testTag(fieldTag),
      label = { Text(stringResource(labelRes)) },
      singleLine = true,
      enabled = enabled,
      visualTransformation =
          if (isVisible) VisualTransformation.None else PasswordVisualTransformation(),
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
      trailingIcon = {
        IconButton(
            onClick = onVisibilityChange,
            enabled = enabled,
            modifier = Modifier.testTag(visibilityTag),
        ) {
          Icon(
              imageVector =
                  if (isVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
              contentDescription =
                  stringResource(
                      if (isVisible) R.string.settings_password_hide
                      else R.string.settings_password_show
                  ),
          )
        }
      },
  )
}

/**
 * A bordered red action (sign out, delete account); see [AccountActions] for its layout. While
 * [isLoading], it is disabled and a spinner tagged [progressTestTag] replaces its icon, so the
 * label and width stay the same.
 */
@Composable
private fun DestructiveAccountButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    progressTestTag: String? = null,
) {
  OutlinedButton(
      onClick = onClick,
      enabled = !isLoading,
      modifier = modifier.heightIn(min = 48.dp).testTag(testTag),
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(AccountButtonBorder, MaterialTheme.destructiveContent),
      // Disabled only while loading, so it keeps its colors next to the spinner.
      colors =
          ButtonDefaults.outlinedButtonColors(
              containerColor = MaterialTheme.destructiveContainer,
              contentColor = MaterialTheme.destructiveContent,
              disabledContainerColor = MaterialTheme.destructiveContainer,
              disabledContentColor = MaterialTheme.destructiveContent,
          ),
      contentPadding = PaddingValues(horizontal = AccountButtonHorizontalPadding, vertical = 8.dp),
  ) {
    if (isLoading) {
      CircularProgressIndicator(
          modifier =
              Modifier.size(AccountButtonIconSize).let { progress ->
                progressTestTag?.let { progress.testTag(it) } ?: progress
              },
          color = MaterialTheme.destructiveContent,
          strokeWidth = 2.dp,
      )
    } else {
      Icon(icon, contentDescription = null, modifier = Modifier.size(AccountButtonIconSize))
    }
    Spacer(Modifier.size(AccountButtonIconGap))
    Text(label, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
private fun PermissionsCard(
    cameraPermissionGranted: Boolean,
    locationPermissionGranted: Boolean,
    notificationPermissionGranted: Boolean,
    onManagePermissionsClick: () -> Unit,
) {
  Card(
      modifier = Modifier.fillMaxWidth().testTag(C.Tag.settings_permissions_card),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
          text = stringResource(R.string.settings_permissions_section_header),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
      )
      Column {
        PermissionTableHeader()
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        PermissionStatus(
            name = stringResource(R.string.settings_notification_permission),
            icon = Icons.Outlined.Notifications,
            isGranted = notificationPermissionGranted,
            testTag = C.Tag.settings_notification_permission,
        )
        PermissionStatus(
            name = stringResource(R.string.settings_camera_permission),
            icon = Icons.Outlined.PhotoCamera,
            isGranted = cameraPermissionGranted,
            testTag = C.Tag.settings_camera_permission_tag,
        )
        PermissionStatus(
            name = stringResource(R.string.settings_location_permission),
            icon = Icons.Outlined.LocationOn,
            isGranted = locationPermissionGranted,
            testTag = C.Tag.settings_location_permission_tag,
        )
      }
      OutlinedButton(
          onClick = onManagePermissionsClick,
          modifier = Modifier.fillMaxWidth().testTag(C.Tag.settings_manage_permissions_button),
      ) {
        Text(text = stringResource(R.string.settings_manage_permissions))
      }
    }
  }
}

@Composable
private fun InterestsCard(
    interests: List<String>,
    onRemoveInterest: (String) -> Unit,
    onAddInterestClick: () -> Unit,
) {
  Card(
      modifier = Modifier.fillMaxWidth().testTag(C.Tag.settings_interests_card),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
          text = stringResource(R.string.settings_interests_title),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
      )
      Text(
          text = stringResource(R.string.settings_interests_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (interests.isEmpty()) {
        Text(
            text = stringResource(R.string.settings_interests_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = onAddInterestClick,
            modifier = Modifier.testTag(C.Tag.settings_add_interest_button),
            shape = RoundedCornerShape(50),
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.size(4.dp))
          Text(stringResource(R.string.settings_add_interest))
        }
      } else {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          interests.forEach { interest ->
            InterestChip(
                interest = interest,
                onRemove = { onRemoveInterest(interest) },
            )
          }
          OutlinedButton(
              onClick = onAddInterestClick,
              modifier = Modifier.testTag(C.Tag.settings_add_interest_button),
              shape = RoundedCornerShape(50),
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(4.dp))
            Text(stringResource(R.string.settings_add_interest))
          }
        }
      }
    }
  }
}

@Composable
private fun InterestChip(interest: String, onRemove: () -> Unit) {
  val category = UserInterestCategories.all.firstOrNull { it.id == interest }
  val label = category?.let { stringResource(it.labelRes) } ?: interest
  Surface(
      shape = RoundedCornerShape(50),
      color = if (MaterialTheme.isDark) MaterialTheme.colorScheme.surface else ScreenBackground,
  ) {
    Row(
        modifier = Modifier.padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
          text = label,
          modifier = Modifier.padding(vertical = 10.dp),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
      )
      IconButton(
          onClick = onRemove,
          modifier = Modifier.size(32.dp).testTag(C.Tag.settings_interest_remove_prefix + interest),
      ) {
        Icon(
            Icons.Default.Close,
            contentDescription = stringResource(R.string.settings_remove_interest, label),
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun PermissionTableHeader() {
  Row(
      modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
        text = stringResource(R.string.settings_permissions_column_permission),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(1f).padding(start = PermissionIconSize + PermissionIconGap),
    )
    Text(
        text = stringResource(R.string.settings_permissions_column_status),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

private val PermissionIconSize = 22.dp
private val PermissionIconGap = 12.dp

/**
 * One table row: the permission on the left and a granted/denied status icon on the right. The row
 * is one accessibility node, so a screen reader says "Camera, Granted" in a single stop.
 */
@Composable
private fun PermissionStatus(
    name: String,
    icon: ImageVector,
    isGranted: Boolean,
    testTag: String = name,
) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .semantics(mergeDescendants = true) {}
              .testTag(testTag),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PermissionIconGap),
  ) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.accentIcon,
        modifier = Modifier.size(PermissionIconSize),
    )
    Text(
        text = name,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
    )
    Icon(
        imageVector = if (isGranted) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
        contentDescription =
            stringResource(
                if (isGranted) R.string.settings_permission_granted
                else R.string.settings_permission_denied
            ),
        tint = if (isGranted) MaterialTheme.permissionGranted else MaterialTheme.colorScheme.error,
        modifier = Modifier.size(24.dp),
    )
  }
}
