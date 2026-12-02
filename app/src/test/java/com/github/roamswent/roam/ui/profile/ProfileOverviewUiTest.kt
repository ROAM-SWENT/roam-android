// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.achievement.AchievementEvaluationResult
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.AchievementMetric
import com.github.roamswent.roam.model.achievement.AchievementProgress
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.FriendRequest
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.UserProfile
import com.github.roamswent.roam.model.wishlist.ResolvedWishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.permission.CameraPermissionController
import com.github.roamswent.roam.ui.permission.CameraPermissionState
import com.github.roamswent.roam.ui.permission.LocationPermissionController
import com.github.roamswent.roam.ui.permission.LocationPermissionState
import com.github.roamswent.roam.ui.settings.SettingsScreen
import com.github.roamswent.roam.ui.settings.SettingsUIState
import com.github.roamswent.roam.ui.settings.SettingsViewModel
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ProfileOverviewUiTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun profileStatsCard_privateAccountShowsFourPrimaryTilesAndHidesFollowTiles() {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false) {
        ProfileStatsCard(
            stats =
                ProfileOverviewStats(
                    monumentsScanned = 12,
                    citiesVisited = 5,
                    wishlistCount = 7,
                    wishlistVisitedCount = 3,
                    friendsCount = 4,
                    isPublicAccount = false,
                    followersCount = 99,
                    followingCount = 88,
                )
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.profile_stats_card).assertIsDisplayed()
    composeTestRule.onNodeWithText("Your stats").assertIsDisplayed()
    assertTile(C.Tag.profile_stat_monuments, "12", "Monuments scanned")
    assertTile(C.Tag.profile_stat_cities, "5", "Cities visited")
    assertTile(C.Tag.profile_stat_wishlist, "7", "To visit · 3 visited")
    assertTile(C.Tag.profile_stat_friends, "4", "Friends")
    composeTestRule.onAllNodesWithTag(C.Tag.profile_stat_followers).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_stat_following).assertCountEquals(0)
  }

  @Test
  fun profileStatsCard_publicAccountShowsFollowersAndFollowingInDarkTheme() {
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = true) {
        ProfileStatsCard(
            stats =
                ProfileOverviewStats(
                    monumentsScanned = 8,
                    citiesVisited = 3,
                    wishlistCount = 4,
                    wishlistVisitedCount = 1,
                    friendsCount = 6,
                    isPublicAccount = true,
                    followersCount = 15,
                    followingCount = 9,
                ),
            modifier = Modifier.padding(4.dp),
        )
      }
    }

    assertTile(C.Tag.profile_stat_followers, "15", "Followers")
    assertTile(C.Tag.profile_stat_following, "9", "Following")
  }

  @Test
  @Config(qualifiers = "fr")
  fun profileStatsCard_frenchLocaleRendersLocalizedLabels() {
    composeTestRule.setContent {
      SampleAppTheme {
        ProfileStatsCard(
            stats =
                ProfileOverviewStats(
                    monumentsScanned = 2,
                    citiesVisited = 1,
                    wishlistCount = 5,
                    wishlistVisitedCount = 2,
                    friendsCount = 3,
                    isPublicAccount = true,
                    followersCount = 10,
                    followingCount = 4,
                )
        )
      }
    }

    composeTestRule.onNodeWithText("Vos statistiques").assertIsDisplayed()
    assertTile(C.Tag.profile_stat_monuments, "2", "Monuments scannés")
    assertTile(C.Tag.profile_stat_cities, "1", "Villes visitées")
    assertTile(C.Tag.profile_stat_wishlist, "5", "À visiter · 2 visités")
    assertTile(C.Tag.profile_stat_friends, "3", "Amis")
    assertTile(C.Tag.profile_stat_followers, "10", "Abonnés")
    assertTile(C.Tag.profile_stat_following, "4", "Abonnements")
  }

  @Test
  fun profileOverviewSections_initialLoadingShowsSpinnerAndHidesCards() {
    val state = ProfileOverviewUiState(isLoading = true, hasLoaded = false)
    renderSections(state)

    composeTestRule.onNodeWithTag(C.Tag.profile_overview_loading).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.profile_stats_card).assertCountEquals(0)
  }

  @Test
  fun profileOverviewSections_inPlaceRefreshKeepsCardsVisibleWithoutSpinner() {
    val state =
        ProfileOverviewUiState(
            isLoading = true,
            hasLoaded = true,
            stats = ProfileOverviewStats(monumentsScanned = 5),
            achievements = sampleProgress(),
        )
    renderSections(state)

    composeTestRule.onAllNodesWithTag(C.Tag.profile_overview_loading).assertCountEquals(0)
    composeTestRule.onNodeWithTag(C.Tag.profile_stats_card).assertIsDisplayed()
  }

  @Test
  fun profileOverviewSections_errorStateDisplaysErrorCardAndInvokesRetry() {
    var retries = 0
    val state = ProfileOverviewUiState(isLoading = false, hasLoaded = false, hasError = true)
    renderSections(state, onRetry = { retries++ })

    composeTestRule.onNodeWithTag(C.Tag.profile_overview_error).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.profile_stats_card).assertCountEquals(0)

    composeTestRule.onNodeWithTag(C.Tag.profile_overview_retry).performClick()
    assertEquals(1, retries)
  }

  @Test
  fun profileOverviewSections_offlineNoticeIsDisplayedWhenOffline() {
    val state = ProfileOverviewUiState(isOffline = true, hasLoaded = true)
    renderSections(state, modifier = Modifier.padding(4.dp))

    composeTestRule.onNodeWithTag(C.Tag.profile_overview_offline_notice).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.profile_stats_card).assertIsDisplayed()
  }

  @Test
  fun profileOverviewSections_idleUnloadedStateRendersNeitherLoadingNorCards() {
    renderSections(ProfileOverviewUiState())

    composeTestRule.onAllNodesWithTag(C.Tag.profile_overview_loading).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_overview_error).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_overview_offline_notice).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_stats_card).assertCountEquals(0)
  }

  @Test
  fun settingsScreen_overviewLoadsStatsAndRefreshesOnTabReturn() {
    var loadCount = 0
    val savedGuideRepo = FakeSavedGuideRepo {
      loadCount++
      List(loadCount) { idx ->
        Guide(
            id = "g$idx",
            photoBytes = byteArrayOf(1),
            monumentName = "Monument $idx",
            confidence = 0.9,
            history = "History",
            facts = emptyList(),
            culture = "Culture",
        )
      }
    }
    val progress =
        sampleProgress(
            citiesCount = 2,
            unlockedById = mapOf(AchievementCatalog.ID_FIRST_DISCOVERY to 1_700_000_000_000L),
        )
    val overviewViewModel =
        ProfileOverviewViewModel(
            achievementEvaluator = FakeEvaluator(progress),
            savedGuideRepository = savedGuideRepo,
            friendRepository = FakeFriendRepo(listOf(Friendship("f1", "u1"))),
            wishlistRepository = FakeWishlistRepo(),
        )

    renderSettingsScreenWithOverview(overviewViewModel = overviewViewModel)

    composeTestRule.waitUntil(timeoutMillis = 3_000L) {
      overviewViewModel.uiState.value.hasLoaded && loadCount == 1
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.profile_stats_card).assertIsDisplayed()
    assertTile(C.Tag.profile_stat_monuments, "1", "Monuments scanned")

    // Switch Overview -> Settings -> Overview and verify refresh runs again
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_settings).performScrollTo().performClick()
    composeTestRule.onNodeWithTag(C.Tag.profile_settings_container).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.profile_tab_overview).performScrollTo().performClick()
    composeTestRule.onNodeWithTag(C.Tag.profile_overview_container).assertIsDisplayed()

    composeTestRule.waitUntil(timeoutMillis = 3_000L) { loadCount >= 2 }
    composeTestRule.waitForIdle()

    assertEquals(2, loadCount)
    assertEquals(2, overviewViewModel.uiState.value.stats.monumentsScanned)
    assertTile(C.Tag.profile_stat_monuments, "2", "Monuments scanned")
  }

  @Test
  fun settingsScreen_offlineOverviewSkipsEvaluateAndShowsOfflineNotice() {
    val evaluator = FakeEvaluator(sampleProgress(citiesCount = 1))
    val overviewViewModel =
        ProfileOverviewViewModel(
            achievementEvaluator = evaluator,
            savedGuideRepository = FakeSavedGuideRepo { emptyList() },
            friendRepository = FakeFriendRepo(emptyList()),
            wishlistRepository = FakeWishlistRepo(),
        )

    renderSettingsScreenWithOverview(
        overviewViewModel = overviewViewModel,
        isOnlineProvider = { false },
    )

    composeTestRule.waitUntil(timeoutMillis = 3_000L) {
      overviewViewModel.uiState.value.hasLoaded && !overviewViewModel.uiState.value.isLoading
    }
    composeTestRule.waitForIdle()

    assertEquals(0, evaluator.evaluateAndUnlockCalls)
    assertEquals(1, evaluator.getProgressCalls)
    composeTestRule.onNodeWithTag(C.Tag.profile_overview_offline_notice).assertIsDisplayed()
  }

  @Test
  fun settingsScreen_connectivityRecoveryRefreshesOverviewAndClearsOfflineNotice() {
    val evaluator = FakeEvaluator(sampleProgress(citiesCount = 2))
    val overviewViewModel =
        ProfileOverviewViewModel(
            achievementEvaluator = evaluator,
            savedGuideRepository = FakeSavedGuideRepo { emptyList() },
            friendRepository = FakeFriendRepo(emptyList()),
            wishlistRepository = FakeWishlistRepo(),
        )
    var isOnline by mutableStateOf(false)

    renderSettingsScreenWithOverview(
        overviewViewModel = overviewViewModel,
        isOnlineProvider = { isOnline },
    )

    composeTestRule.waitUntil(timeoutMillis = 3_000L) {
      overviewViewModel.uiState.value.hasLoaded && !overviewViewModel.uiState.value.isLoading
    }
    composeTestRule.waitForIdle()

    assertEquals(0, evaluator.evaluateAndUnlockCalls)
    assertEquals(1, evaluator.getProgressCalls)
    composeTestRule.onNodeWithTag(C.Tag.profile_overview_offline_notice).assertIsDisplayed()

    composeTestRule.runOnIdle { isOnline = true }
    composeTestRule.waitForIdle()
    composeTestRule.waitUntil(timeoutMillis = 3_000L) {
      evaluator.evaluateAndUnlockCalls >= 1 && !overviewViewModel.uiState.value.isOffline
    }
    composeTestRule.waitForIdle()

    assertEquals(1, evaluator.evaluateAndUnlockCalls)
    composeTestRule.onAllNodesWithTag(C.Tag.profile_overview_offline_notice).assertCountEquals(0)
  }

  @Test
  fun settingsScreen_retryPreservesOfflineConnectivityState() {
    var attempts = 0
    val savedGuideRepo = FakeSavedGuideRepo {
      attempts++
      if (attempts == 1) {
        throw IllegalStateException("offline load failure")
      }
      emptyList()
    }
    val evaluator = FakeEvaluator(sampleProgress(citiesCount = 1))
    val overviewViewModel =
        ProfileOverviewViewModel(
            achievementEvaluator = evaluator,
            savedGuideRepository = savedGuideRepo,
            friendRepository = FakeFriendRepo(emptyList()),
            wishlistRepository = FakeWishlistRepo(),
        )

    renderSettingsScreenWithOverview(
        overviewViewModel = overviewViewModel,
        isOnlineProvider = { false },
    )

    composeTestRule.waitUntil(timeoutMillis = 3_000L) {
      overviewViewModel.uiState.value.hasError && !overviewViewModel.uiState.value.isLoading
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.profile_overview_error).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.profile_overview_retry).performClick()

    composeTestRule.waitUntil(timeoutMillis = 3_000L) {
      overviewViewModel.uiState.value.hasLoaded && !overviewViewModel.uiState.value.isLoading
    }
    composeTestRule.waitForIdle()

    assertEquals(2, attempts)
    assertEquals(0, evaluator.evaluateAndUnlockCalls)
    assertEquals(1, evaluator.getProgressCalls)
    composeTestRule.onNodeWithTag(C.Tag.profile_overview_offline_notice).assertIsDisplayed()
  }

  private class FakeEvaluator(private val progress: List<AchievementProgress>) :
      AchievementEvaluator {
    var getProgressCalls = 0
      private set

    var evaluateAndUnlockCalls = 0
      private set

    override suspend fun getProgress(): List<AchievementProgress> {
      getProgressCalls++
      return progress
    }

    override suspend fun evaluateAndUnlock(): AchievementEvaluationResult {
      evaluateAndUnlockCalls++
      return AchievementEvaluationResult(emptyList(), progress)
    }
  }

  private class FakeSavedGuideRepo(private val loader: () -> List<Guide>) : SavedGuideRepository {
    override suspend fun addGuide(guide: Guide): Guide = guide

    override suspend fun removeGuide(guideId: String) = Unit

    override suspend fun setFavorite(guideId: String, isFavorite: Boolean) = Unit

    override suspend fun setLocation(guideId: String, location: Coordinates?) = Unit

    override suspend fun getSavedGuides(): List<Guide> = loader()

    override suspend fun getGuide(guideId: String): Guide? = null

    override fun observeSavedGuides(): Flow<List<Guide>> = flowOf(emptyList())
  }

  private class FakeFriendRepo(private val friends: List<Friendship>) : FriendRepository {
    override suspend fun sendFriendRequest(toUid: String): FriendRequest =
        throw UnsupportedOperationException()

    override suspend fun acceptFriendRequest(requestId: String) = Unit

    override suspend fun rejectFriendRequest(requestId: String, blacklist: Boolean) = Unit

    override suspend fun cancelFriendRequest(requestId: String) = Unit

    override suspend fun removeFriend(friendUid: String, blacklist: Boolean) = Unit

    override suspend fun blockUser(blockedUid: String) = Unit

    override suspend fun unblockUser(blockedUid: String) = Unit

    override suspend fun getBlockedUids(): Set<String> = emptySet()

    override suspend fun getFriends(): List<Friendship> = friends

    override suspend fun getIncomingRequests(): List<FriendRequest> = emptyList()

    override suspend fun getOutgoingRequests(): List<FriendRequest> = emptyList()
  }

  private class FakeWishlistRepo : WishlistRepository {
    override suspend fun addToWishlist(item: WishlistItem): WishlistItem = item

    override suspend fun removeFromWishlist(monumentKey: String) = Unit

    override suspend fun isWishlisted(monumentKey: String): Boolean = false

    override suspend fun getWishlist(): List<WishlistItem> = emptyList()

    override fun observeWishlist(): Flow<List<WishlistItem>> = flowOf(emptyList())

    override suspend fun getResolvedWishlist(): List<ResolvedWishlistItem> = emptyList()

    override suspend fun getFriendsWhoWishlisted(monumentKey: String): List<PublicProfile> =
        emptyList()

    override suspend fun getUsersWhoWishlisted(
        monumentKey: String,
        candidateUids: Set<String>,
    ): List<PublicProfile> = emptyList()
  }

  private fun assertTile(tag: String, expectedValue: String, expectedLabel: String) {
    composeTestRule
        .onNodeWithTag(tag, useUnmergedTree = true)
        .assertIsDisplayed()
        .assert(hasAnyDescendant(hasText(expectedValue)))
        .assert(hasAnyDescendant(hasText(expectedLabel)))
  }

  private fun renderSections(
      uiState: ProfileOverviewUiState,
      onRetry: () -> Unit = {},
      modifier: Modifier? = null,
  ) {
    composeTestRule.setContent {
      SampleAppTheme {
        Column {
          if (modifier == null) {
            ProfileOverviewStatsSection(uiState = uiState, onRetry = onRetry)
          } else {
            ProfileOverviewStatsSection(uiState = uiState, onRetry = onRetry, modifier = modifier)
          }
        }
      }
    }
  }

  private fun renderSettingsScreenWithOverview(
      overviewViewModel: ProfileOverviewViewModel,
      isOnlineProvider: () -> Boolean = { true },
  ) {
    val settingsViewModel = mock<SettingsViewModel>()
    whenever(settingsViewModel.uiState)
        .thenReturn(
            MutableStateFlow(
                SettingsUIState(
                    profile = UserProfile("Roamer", "roamer@example.com", "Google"),
                    publicProfile = PublicProfile("uid-1", "roamer"),
                )
            )
        )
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
      SampleAppTheme {
        SettingsScreen(
            settingsViewModel = settingsViewModel,
            cameraPermissionController = cameraController,
            locationPermissionController = locationController,
            profileOverviewViewModel = overviewViewModel,
            isOnline = isOnlineProvider(),
        )
      }
    }
  }

  private fun sampleProgress(
      citiesCount: Int = 0,
      unlockedById: Map<String, Long> = emptyMap(),
  ): List<AchievementProgress> =
      AchievementCatalog.all.map { def ->
        AchievementProgress(
            definition = def,
            currentCount =
                if (def.condition.metric == AchievementMetric.DISTINCT_CITIES) citiesCount else 0,
            unlockedAtMillis = unlockedById[def.id],
        )
      }
}
