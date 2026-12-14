// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.monumentDetail

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.roamswent.roam.model.achievement.AchievementEvaluationResult
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.AchievementProgress
import com.github.roamswent.roam.model.ai.GuideMilestone
import com.github.roamswent.roam.model.ai.GuideSection
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.FakeMonumentSharingRepository
import com.github.roamswent.roam.model.guide.FakeSavedGuideRepository
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.MonumentSharingProvider
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.model.guide.SharingEligibility
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.explore.ExploreBitmapDescriptorShadow
import com.github.roamswent.roam.ui.explore.ExploreCameraUpdateShadow
import com.github.roamswent.roam.ui.explore.ExploreMapViewShadow
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.UiSettings
import com.google.android.gms.maps.model.Marker
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class SavedMonumentDetailRouteTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val eiffelTower =
      Guide(
          id = "eiffel",
          photoBytes = ByteArray(0),
          monumentName = "Eiffel Tower",
          confidence = 0.92,
          history = "Built in 1889.",
          facts = listOf("330 meters tall.", "Repainted every seven years."),
          culture = "A symbol of Paris.",
          overview = "An iron landmark.",
          timeline = listOf(GuideMilestone(1889, "Opened.")),
          sections = listOf(GuideSection("Architecture", "An exposed iron framework.")),
      )

  @Test
  fun showsTheSavedGuideContent() {
    setRoute(FakeSavedGuideRepository(listOf(eiffelTower)), guideId = "eiffel")

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_screen_container).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_title).assertTextEquals("Eiffel Tower")
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_confidence).assertTextEquals("92% match")
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_history).assertTextEquals("Built in 1889.")
    composeTestRule.onAllNodesWithTag(C.Tag.monument_detail_fact_item).assertCountEquals(2)
    composeTestRule
        .onNodeWithTag(C.Tag.monument_detail_overview)
        .assertTextEquals("An iron landmark.")
    composeTestRule.onAllNodesWithTag(C.Tag.monument_detail_timeline_item).assertCountEquals(1)
    composeTestRule.onAllNodesWithTag(C.Tag.monument_detail_interest).assertCountEquals(1)
    composeTestRule
        .onNodeWithTag(C.Tag.monument_detail_culture)
        .assertTextEquals("A symbol of Paris.")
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
  fun savedGuideWithAMonumentLocationShowsTheMapAndOpensExploreThere() {
    val map = mock<GoogleMap>()
    whenever(map.uiSettings).thenReturn(mock<UiSettings>())
    whenever(map.addMarker(any())).thenReturn(mock<Marker>())
    ExploreMapViewShadow.map = map
    ExploreBitmapDescriptorShadow.failDescriptorCreation = false
    val landmark = Coordinates(48.85826, 2.29450)
    var opened: Coordinates? = null
    setRoute(
        FakeSavedGuideRepository(listOf(eiffelTower.copy(monumentLocation = landmark))),
        guideId = "eiffel",
        onOpenInExplore = { opened = it },
    )

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_map_probe).performScrollTo()
    val loaded = argumentCaptor<GoogleMap.OnMapLoadedCallback>()
    composeTestRule.runOnIdle {
      verify(map).setOnMapLoadedCallback(loaded.capture())
      loaded.firstValue.onMapLoaded()
    }
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_map).performScrollTo().performClick()

    assertEquals(landmark, opened)
  }

  @Test
  fun savedGuideWithoutAMonumentLocationHasNoMap() {
    setRoute(
        FakeSavedGuideRepository(listOf(eiffelTower.copy(monumentLocation = null))),
        guideId = "eiffel",
        onOpenInExplore = {},
    )

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_title).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_map_probe).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_map).assertDoesNotExist()
  }

  @Test
  fun showsASpinnerWhileTheGuideLoads() {
    val pending = CompletableDeferred<Guide?>()
    setRoute(
        object : SavedGuideRepository by FakeSavedGuideRepository() {
          override suspend fun getGuide(guideId: String): Guide? = pending.await()
        },
        guideId = "eiffel",
    )

    composeTestRule.onNodeWithTag(C.Tag.saved_monument_detail_loading).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.saved_monument_detail_not_found).assertDoesNotExist()

    pending.complete(eiffelTower)

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_title).assertTextEquals("Eiffel Tower")
  }

  @Test
  fun showsNotFoundWhenTheGuideNoLongerExists() {
    setRoute(FakeSavedGuideRepository(listOf(eiffelTower)), guideId = "deleted")

    composeTestRule
        .onNodeWithTag(C.Tag.saved_monument_detail_not_found)
        .assertTextEquals("This monument is no longer in your collection.")
    composeTestRule.onNodeWithTag(C.Tag.saved_monument_detail_retry).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_back_button).assertIsDisplayed()
  }

  @Test
  fun retryAfterALoadFailureShowsTheGuide() {
    val repository =
        FakeSavedGuideRepository(listOf(eiffelTower)).apply {
          loadError = IllegalStateException("offline")
        }
    setRoute(repository, guideId = "eiffel")

    composeTestRule
        .onNodeWithTag(C.Tag.saved_monument_detail_error)
        .assertTextEquals("Couldn’t load this monument. Please try again.")

    repository.loadError = null
    composeTestRule.onNodeWithTag(C.Tag.saved_monument_detail_retry).performClick()

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_title).assertTextEquals("Eiffel Tower")
  }

  @Test
  fun backButtonCallsOnBackClick() {
    var backClicks = 0
    setRoute(
        FakeSavedGuideRepository(listOf(eiffelTower)),
        guideId = "eiffel",
        onBackClick = { backClicks++ },
    )

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_back_button).performClick()

    assertEquals(1, backClicks)
  }

  @Test
  fun tooFarSavedGuideShowsContinueAction() {
    val tooFarGuide = eiffelTower.copy(sharingEligibility = SharingEligibility.TOO_FAR)
    setRoute(FakeSavedGuideRepository(listOf(tooFarGuide)), guideId = "eiffel")

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_share_button).assertIsDisplayed()
    composeTestRule.onNodeWithText("Continue").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.monument_detail_share_unavailable)
        .performScrollTo()
        .assertIsDisplayed()
  }

  @Test
  fun sharedSavedGuideShowsRecipientsContinueAndOpensSharingDialog() {
    val sharedGuide =
        eiffelTower.copy(
            shareSettings =
                MonumentShareSettings(
                    audience = ShareAudience.SELECTED_FRIENDS,
                    sharedWithUids = setOf("alice"),
                )
        )
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    coEvery { friends.getFriends() } returns listOf(Friendship("friendship", "alice"))
    coEvery { profiles.getProfile("alice") } returns PublicProfile("alice", "Alice")

    setRoute(
        repository = FakeSavedGuideRepository(listOf(sharedGuide)),
        guideId = "eiffel",
        friendRepository = friends,
        publicProfileRepository = profiles,
    )

    composeTestRule.waitUntil {
      composeTestRule.onAllNodesWithText("Shared with Alice").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("Shared with Alice").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_continue_button).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_share_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_dialog).assertIsDisplayed()
  }

  @Test
  fun allFollowersGuideShowsRecipients() {
    val sharedGuide =
        eiffelTower.copy(
            shareSettings = MonumentShareSettings(audience = ShareAudience.ALL_FOLLOWERS)
        )
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    coEvery { friends.getFriends() } returns listOf(Friendship("friendship", "alice"))
    coEvery { profiles.getProfile("alice") } returns PublicProfile("alice", "Alice")

    setRoute(
        repository = FakeSavedGuideRepository(listOf(sharedGuide)),
        guideId = "eiffel",
        friendRepository = friends,
        publicProfileRepository = profiles,
    )

    composeTestRule.waitUntil {
      composeTestRule.onAllNodesWithText("Shared with Alice").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("Shared with Alice").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun sharingDependencyOverridesCanChangeAcrossRecomposition() {
    val friendRepository = mutableStateOf<FriendRepository?>(null)
    val profileRepository = mutableStateOf<PublicProfileRepository?>(null)
    val sharingProvider = mutableStateOf<MonumentSharingProvider?>(null)
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()

    composeTestRule.setContent {
      SampleAppTheme {
        SavedMonumentDetailRoute(
            guideId = "eiffel",
            repository = FakeSavedGuideRepository(listOf(eiffelTower)),
            onBackClick = {},
            friendRepository = friendRepository.value,
            publicProfileRepository = profileRepository.value,
            monumentSharingProvider = sharingProvider.value,
            networkStatus = NetworkStatus.AlwaysOnline,
        )
      }
    }
    composeTestRule.onNodeWithTag(C.Tag.monument_detail_title).assertIsDisplayed()

    friendRepository.value = friends
    profileRepository.value = profiles
    sharingProvider.value = { FakeMonumentSharingRepository() }
    composeTestRule.waitForIdle()

    friendRepository.value = null
    profileRepository.value = null
    sharingProvider.value = null
    composeTestRule.waitForIdle()
  }

  @Test
  fun routeUsesDefaultSharingDependenciesWhenOverridesAreOmitted() {
    composeTestRule.setContent {
      SampleAppTheme {
        SavedMonumentDetailRoute(
            guideId = "eiffel",
            repository = FakeSavedGuideRepository(listOf(eiffelTower)),
            onBackClick = {},
            networkStatus = NetworkStatus.AlwaysOnline,
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_title).assertIsDisplayed()
  }

  @Test
  fun sharingFailureShowsErrorSnackbarAfterConfirmingAllFriends() {
    val failure = IllegalStateException("offline")
    val sharing = FakeMonumentSharingRepository().apply { updateError = failure }
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    coEvery { friends.getFriends() } returns listOf(Friendship("friendship", "alice"))
    coEvery { profiles.getProfile("alice") } returns PublicProfile("alice", "Alice")

    setRoute(
        repository = FakeSavedGuideRepository(listOf(eiffelTower)),
        guideId = "eiffel",
        friendRepository = friends,
        publicProfileRepository = profiles,
        monumentSharingProvider = { sharing },
    )

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_share_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_audience_all_friends).performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_confirm).performClick()

    composeTestRule.onNodeWithText("Couldn’t update sharing. Please try again.").assertIsDisplayed()
  }

  @Test
  fun sharingOfflineShowsTheOfflineDialogAndChangesNothing() {
    val sharing = FakeMonumentSharingRepository()
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    coEvery { friends.getFriends() } returns listOf(Friendship("friendship", "alice"))
    coEvery { profiles.getProfile("alice") } returns PublicProfile("alice", "Alice")

    setRoute(
        repository = FakeSavedGuideRepository(listOf(eiffelTower)),
        guideId = "eiffel",
        friendRepository = friends,
        publicProfileRepository = profiles,
        monumentSharingProvider = { sharing },
        networkStatus = { false },
    )

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_share_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_audience_all_friends).performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_confirm).performClick()

    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog).assertIsDisplayed()
    composeTestRule
        .onNodeWithText("Couldn’t update sharing. Please try again.")
        .assertDoesNotExist()
    assertEquals(null, sharing.shareSettings.value["eiffel"])

    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog_dismiss).performClick()
    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog).assertDoesNotExist()
  }

  @Test
  fun sharingAGuideEvaluatesAchievementsWithTheInjectedEvaluator() {
    val sharing = FakeMonumentSharingRepository()
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    coEvery { friends.getFriends() } returns listOf(Friendship("friendship", "alice"))
    coEvery { profiles.getProfile("alice") } returns PublicProfile("alice", "Alice")
    val evaluator = CountingAchievementEvaluator()

    setRoute(
        repository = FakeSavedGuideRepository(listOf(eiffelTower)),
        guideId = "eiffel",
        friendRepository = friends,
        publicProfileRepository = profiles,
        monumentSharingProvider = { sharing },
        achievementEvaluator = evaluator,
    )

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_share_button).performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_audience_all_friends).performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_confirm).performClick()

    composeTestRule.waitUntil { evaluator.evaluations == 1 }
    assertEquals(ShareAudience.ALL_FRIENDS, sharing.shareSettings.value["eiffel"]?.audience)
  }

  @Test
  fun backButtonOnTheErrorMessageCallsOnBackClick() {
    var backClicks = 0
    setRoute(FakeSavedGuideRepository(), guideId = "missing", onBackClick = { backClicks++ })

    composeTestRule.onNodeWithTag(C.Tag.monument_detail_back_button).performClick()

    assertEquals(1, backClicks)
  }

  private fun setRoute(
      repository: SavedGuideRepository,
      guideId: String,
      onBackClick: () -> Unit = {},
      friendRepository: FriendRepository? = null,
      publicProfileRepository: PublicProfileRepository? = null,
      monumentSharingProvider: MonumentSharingProvider? = null,
      achievementEvaluator: AchievementEvaluator? = null,
      onOpenInExplore: ((Coordinates) -> Unit)? = null,
      networkStatus: NetworkStatus = NetworkStatus.AlwaysOnline,
  ) {
    composeTestRule.setContent {
      SampleAppTheme {
        SavedMonumentDetailRoute(
            guideId = guideId,
            repository = repository,
            onBackClick = onBackClick,
            friendRepository = friendRepository,
            publicProfileRepository = publicProfileRepository,
            monumentSharingProvider = monumentSharingProvider,
            achievementEvaluator = achievementEvaluator,
            onOpenInExplore = onOpenInExplore,
            networkStatus = networkStatus,
        )
      }
    }
  }
}

/** Counts the evaluations a route asks for, without reading or unlocking anything. */
private class CountingAchievementEvaluator : AchievementEvaluator {
  @Volatile
  var evaluations = 0
    private set

  override suspend fun getProgress(): List<AchievementProgress> = emptyList()

  override suspend fun evaluateAndUnlock(): AchievementEvaluationResult {
    evaluations++
    return AchievementEvaluationResult(newlyUnlocked = emptyList(), progress = emptyList())
  }
}
