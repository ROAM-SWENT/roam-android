// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Codex <codex@openai.com>
 */

package com.github.roamswent.roam.ui.explore

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import coil.Coil
import coil.ImageLoader
import coil.intercept.Interceptor
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.NearbyLandmark
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.permission.LocationPermissionController
import com.github.roamswent.roam.ui.permission.LocationPermissionState
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.accentIcon
import com.google.maps.android.compose.ComposeMapColorScheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class ExploreScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  @After
  fun resetImageLoader() {
    Coil.reset()
  }

  /** Verifies that the explore title and map container are shown when location is available. */
  @Test
  fun displaysExploreTitleAndMapContainerWhenLocationIsAvailable() {
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState)
        .thenReturn(
            MutableStateFlow(ExploreUiState.LocationAvailable(Coordinates(48.85837, 2.29448)))
        )
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    val locationPermissionController = permissionController(granted = true)
    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            onProfileClicked = {},
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = locationPermissionController,
        )
      }
    }

    composeTestRule.onNodeWithText("Explore").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.explore_map).assertCountEquals(1)
  }

  /** Verifies that the offline base map is only requested while the device is offline. */
  @Test
  fun offlineBaseMapIsRequestedOnlyWhenOffline() {
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState).thenReturn(MutableStateFlow(ExploreUiState.Loading))
    var isOnline by mutableStateOf(true)
    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            onProfileClicked = {},
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = permissionController(granted = true),
            isOnline = isOnline,
        )
      }
    }
    composeTestRule.waitForIdle()
    verify(exploreViewModel, never()).loadOfflineBaseMap()

    isOnline = false
    composeTestRule.waitForIdle()

    verify(exploreViewModel).loadOfflineBaseMap()
    composeTestRule.onAllNodesWithTag(C.Tag.explore_map).assertCountEquals(1)
  }

  @Test
  fun locationLoadingShowsAnimatedLoaderWithMessage() {
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState).thenReturn(MutableStateFlow(ExploreUiState.Loading))
    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            onProfileClicked = {},
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = permissionController(granted = true),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.explore_loading_indicator, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  @Test
  fun profileBubbleShowsInitialAndInvokesCallback() {
    var clicked = false
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState).thenReturn(MutableStateFlow(ExploreUiState.Loading))

    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            exploreViewModel = exploreViewModel,
            locationPermissionController = permissionController(granted = true),
            profileName = "Ada Lovelace",
            onProfileClicked = { clicked = true },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.explore_profile_button)
        .assertIsDisplayed()
        .assertTextEquals("A")
        .performClick()

    assertTrue(clicked)
  }

  @Test
  fun mapColorSchemeFollowsTheSelectedAppTheme() {
    assertEquals(ComposeMapColorScheme.LIGHT, exploreMapColorScheme(isDark = false))
    assertEquals(ComposeMapColorScheme.DARK, exploreMapColorScheme(isDark = true))
  }

  /**
   * Verifies that the shown map reads the saved monuments from the view model. Google Maps markers
   * expose no Compose semantics. Their SDK interactions are checked in [ExploreMapIntegrationTest].
   */
  @Test
  fun readsSavedMonumentsWhenMapIsShown() {
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState)
        .thenReturn(
            MutableStateFlow(ExploreUiState.LocationAvailable(Coordinates(48.85837, 2.29448)))
        )
    whenever(exploreViewModel.monuments)
        .thenReturn(
            MutableStateFlow(
                listOf(
                    ExploreMonument("guide-1", "Eiffel Tower", Coordinates(48.85837, 2.29448)),
                    ExploreMonument("guide-2", "Colosseum", Coordinates(41.89021, 12.49223)),
                )
            )
        )
    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            onProfileClicked = {},
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = permissionController(granted = true),
        )
      }
    }

    composeTestRule.onAllNodesWithTag(C.Tag.explore_map).assertCountEquals(1)
    verify(exploreViewModel, atLeastOnce()).monuments
  }

  /** Verifies that the monument card displays its content and invokes dismissal when closed. */
  @Test
  fun monumentCardDisplaysContentAndDismissesWhenCloseIsClicked() {
    var dismissed = false
    val monument =
        ExploreMonument(
            guideId = "guide-1",
            name = "Eiffel Tower",
            coordinates = Coordinates(48.85837, 2.29448),
            description = "Built for the 1889 exposition.",
        )

    composeTestRule.setContent {
      SampleAppTheme { ExploreMonumentCard(monument = monument, onDismiss = { dismissed = true }) }
    }

    composeTestRule.onNodeWithText("Eiffel Tower").assertIsDisplayed()
    composeTestRule.onNodeWithText("Built for the 1889 exposition.").assertIsDisplayed()
    composeTestRule
        .onNodeWithContentDescription("Close monument information")
        .assertIsDisplayed()
        .performClick()

    assertEquals(true, dismissed)
  }

  /** Verifies that the expanded card shows its full content, scrolls, and minimizes. */
  @Test
  fun expandedMonumentCardShowsOverviewBeforeHistoryAndScrollsAtLargeFontScale() {
    var minimized = false
    val overview = "An iron landmark overlooking Paris."
    val description = (1..80).joinToString("\n") { "History detail $it" }
    val monument =
        ExploreMonument(
            guideId = "guide-1",
            name = "Eiffel Tower",
            coordinates = Coordinates(48.85837, 2.29448),
            description = description,
            overview = overview,
        )

    composeTestRule.setContent {
      SampleAppTheme(darkTheme = true, dynamicColor = false) {
        val density = LocalDensity.current.density
        CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.8f)) {
          ExploreMonumentCard(
              monument = monument,
              onDismiss = {},
              isExpanded = true,
              onMinimize = { minimized = true },
          )
        }
      }
    }

    composeTestRule.onNodeWithText("Eiffel Tower").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.explore_monument_photo_placeholder, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule.onNodeWithText(description).assertExists()
    val overviewText = composeTestRule.onNodeWithText(overview)
    val history = composeTestRule.onNodeWithText("History")
    assertTrue(
        overviewText.getUnclippedBoundsInRoot().bottom <= history.getUnclippedBoundsInRoot().top
    )
    val minimize = composeTestRule.onNodeWithContentDescription("Minimize monument information")
    minimize.assertIsDisplayed()
    overviewText.performScrollTo().assertIsDisplayed()
    history.performScrollTo().assertIsDisplayed()
    val scroll = composeTestRule.onNode(hasScrollAction())
    val range = scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
    assertTrue(range.maxValue() > 0f)
    scroll.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, range.maxValue()) }
    composeTestRule.runOnIdle { assertTrue(range.value() > 0f) }
    minimize.performScrollTo().assertIsDisplayed().performClick()

    assertTrue(minimized)
  }

  /** Verifies that clicking a compact monument card requests expansion. */
  @Test
  fun compactMonumentCardRequestsExpansionWhenClicked() {
    var expanded = false
    val monument =
        ExploreMonument(
            guideId = "guide-1",
            name = "Eiffel Tower",
            coordinates = Coordinates(48.85837, 2.29448),
            description = "Built for the 1889 exposition.",
        )

    composeTestRule.setContent {
      SampleAppTheme {
        ExploreMonumentCard(
            monument = monument,
            onDismiss = {},
            onExpand = { expanded = true },
        )
      }
    }

    composeTestRule.onNodeWithText("Eiffel Tower").performClick()

    assertTrue(expanded)
  }

  /** Verifies that a monument without photo bytes shows the image placeholder. */
  @Test
  fun monumentCardShowsPlaceholderWhenPhotoIsMissing() {
    val monument =
        ExploreMonument(
            guideId = "guide-1",
            name = "Eiffel Tower",
            coordinates = Coordinates(48.85837, 2.29448),
            photoBytes = ByteArray(0),
        )

    composeTestRule.setContent {
      SampleAppTheme { ExploreMonumentCard(monument = monument, onDismiss = {}) }
    }

    composeTestRule
        .onNodeWithTag(C.Tag.explore_monument_photo_placeholder, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /** Verifies that a photo decoding failure shows the image placeholder. */
  @Test
  fun monumentCardShowsPlaceholderWhenPhotoCannotBeDecoded() {
    Coil.setImageLoader(
        ImageLoader.Builder(ApplicationProvider.getApplicationContext())
            .components { add(Interceptor { error("forced image failure") }) }
            .build()
    )
    val monument =
        ExploreMonument(
            guideId = "guide-1",
            name = "Eiffel Tower",
            coordinates = Coordinates(48.85837, 2.29448),
            photoBytes = byteArrayOf(1, 2, 3),
        )

    composeTestRule.setContent {
      SampleAppTheme { ExploreMonumentCard(monument = monument, onDismiss = {}) }
    }

    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.explore_monument_photo_error, useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule
        .onNodeWithTag(C.Tag.explore_monument_photo_error, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /**
   * Verifies that the map and the saved monuments are shown even without location permission, with
   * the permission guidance drawn over the map.
   */
  @Test
  fun showsMapAndMonumentsWithoutLocationPermission() {
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState)
        .thenReturn(
            MutableStateFlow(ExploreUiState.PermissionRequired(LocationPermissionDecision.DENIED))
        )
    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            onProfileClicked = {},
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = permissionController(granted = false),
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(C.Tag.explore_map).assertCountEquals(1)
    composeTestRule.onNodeWithTag(C.Tag.explore_location_status).assertIsDisplayed()
    verify(exploreViewModel, atLeastOnce()).monuments
  }

  /** Verifies that the map initializes while location and saved monuments are pending. */
  @Test
  fun mapInitializesWhileMonumentsAndLocationArePending() {
    val loaded = MutableStateFlow(false)
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(loaded)
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState).thenReturn(MutableStateFlow(ExploreUiState.Loading))
    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            onProfileClicked = {},
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = permissionController(granted = true),
        )
      }
    }

    composeTestRule.onAllNodesWithTag(C.Tag.explore_map).assertCountEquals(1)
    composeTestRule.onNodeWithText("Loading your location…").assertIsDisplayed()

    loaded.value = true
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(C.Tag.explore_map).assertCountEquals(1)
  }

  /** Verifies that no location status is drawn over the map once the location is known. */
  @Test
  fun hidesLocationStatusWhenLocationIsAvailable() {
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState)
        .thenReturn(
            MutableStateFlow(ExploreUiState.LocationAvailable(Coordinates(48.85837, 2.29448)))
        )
    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            onProfileClicked = {},
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = permissionController(granted = true),
        )
      }
    }

    composeTestRule.onAllNodesWithTag(C.Tag.explore_map).assertCountEquals(1)
    composeTestRule.onAllNodesWithTag(C.Tag.explore_location_status).assertCountEquals(0)
  }

  @Test
  @Config(qualifiers = "fr-rFR-w480dp-h800dp")
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun nearbyRowReplacesDiscoveryBadgeWithTwoCachedAvatarsAndLocalizedFriendCount() {
    val tower = NearbyLandmark("Q243", "Tour Eiffel", Coordinates(48.85837, 2.29448))
    val friends =
        listOf("Alice", "Bob", "Camille").map { name ->
          ExploreFriendMonuments(
              name,
              PublicProfile(name, name),
              listOf(ExploreMonument(name, tower.name, tower.coordinates, wikidataId = tower.id)),
          )
        }
    val colors = listOf(0xffbb4422.toInt(), 0xff227799.toInt(), 0xff8866bb.toInt())
    val artwork: Map<String?, MarkerAvatarArtwork> =
        friends
            .mapIndexed { index, friend ->
              val photo = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
              photo.eraseColor(colors[index])
              friend.ownerUid to MarkerAvatarArtwork(photo, friend.ownerUid.take(1)) { null }
            }
            .toMap()
    var scanners by mutableStateOf(emptyList<ExploreFriendMonuments>())
    var accent = 0
    composeTestRule.setContent {
      SampleAppTheme(darkTheme = false, dynamicColor = false) {
        accent = MaterialTheme.accentIcon.toArgb()
        NearbyRecommendation(
            ExploreNearbyEntry(tower, false, scanners = scanners),
            distance = null,
            artwork = artwork,
            onClick = {},
        )
      }
    }
    val row = composeTestRule.onNodeWithText(tower.name)
    fun renderedColors(): Set<Int> {
      val image = row.captureToImage().asAndroidBitmap()
      val pixels = IntArray(image.width * image.height)
      image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
      return pixels.toSet()
    }

    composeTestRule.onNodeWithText("À découvrir").assertIsDisplayed()
    assertTrue(accent in renderedColors())
    composeTestRule.runOnIdle { scanners = friends }
    composeTestRule.onNodeWithText("Scanné par Alice et 2 amis").assertIsDisplayed()
    composeTestRule.onNodeWithText("À découvrir").assertDoesNotExist()
    val displayed = renderedColors()
    assertTrue(displayed.containsAll(colors.take(2)))
    assertTrue(colors.last() !in displayed)
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun exploreTitleUsesOnSurfaceColorInDarkTheme() {
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState).thenReturn(MutableStateFlow(ExploreUiState.Loading))
    val locationPermissionController = permissionController(granted = true)
    var onSurfaceColor = 0

    composeTestRule.setContent {
      SampleAppTheme(darkTheme = true, dynamicColor = false) {
        onSurfaceColor = MaterialTheme.colorScheme.onSurface.toArgb()
        ExploreScreen(
            onProfileClicked = {},
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = locationPermissionController,
        )
      }
    }

    val title = composeTestRule.onNodeWithText("Explore")
    title.assertIsDisplayed()
    val titleImage = title.captureToImage().asAndroidBitmap()
    var foundOnSurfaceColor = false
    for (y in 0 until titleImage.height) {
      for (x in 0 until titleImage.width) {
        if (titleImage.getPixel(x, y) == onSurfaceColor) foundOnSurfaceColor = true
      }
    }
    assertTrue(foundOnSurfaceColor)
  }

  /** Verifies that clicking the profile button invokes the provided callback. */
  @Test
  fun profileButtonInvokesCallback() {
    var profileClicks = 0
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState)
        .thenReturn(
            MutableStateFlow(ExploreUiState.PermissionRequired(LocationPermissionDecision.DENIED))
        )
    val locationPermissionController = permissionController(granted = false)
    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            onProfileClicked = { profileClicks++ },
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = locationPermissionController,
        )
      }
    }

    val profileButton = composeTestRule.onNodeWithContentDescription("Open profile")
    profileButton.assertIsDisplayed().performClick()

    assertEquals(1, profileClicks)
  }

  /** Verifies that a loading indicator is shown while the location is being loaded. */
  @Test
  fun displaysLoadingState() {
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState).thenReturn(MutableStateFlow(ExploreUiState.Loading))
    val locationPermissionController = permissionController(granted = true)
    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            onProfileClicked = {},
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = locationPermissionController,
        )
      }
    }

    composeTestRule.onNodeWithText("Loading your location…").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.explore_map).assertCountEquals(1)
  }

  /** Verifies that denied permission displays guidance without an additional request action. */
  @Test
  fun displaysPermissionGuidanceWithoutRequestAction() {
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState)
        .thenReturn(
            MutableStateFlow(ExploreUiState.PermissionRequired(LocationPermissionDecision.DENIED))
        )
    val locationPermissionController = permissionController(granted = false)
    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            onProfileClicked = {},
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = locationPermissionController,
        )
      }
    }

    composeTestRule
        .onNodeWithText("Turn on location permission to see where you are on the map.")
        .assertIsDisplayed()
    // The only actions are the profile bubble and the five map filters.
    composeTestRule.onAllNodes(hasClickAction()).assertCountEquals(6)
  }

  /** Verifies that the unavailable-location message and retry action are shown. */
  @Test
  fun displaysUnavailableState() {
    shadowOf(ApplicationProvider.getApplicationContext<Application>())
        .grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.nearbyLandmarks)
        .thenReturn(MutableStateFlow(NearbyLandmarksState.Failed(NearbyLandmarksFailure.NETWORK)))
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState)
        .thenReturn(MutableStateFlow(ExploreUiState.LocationUnavailable))
    val locationPermissionController = permissionController(granted = true)
    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            onProfileClicked = {},
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = locationPermissionController,
        )
      }
    }

    composeTestRule.onNodeWithText("We could not determine your location.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_retry).assertDoesNotExist()
    composeTestRule.onNodeWithText("Retry").assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.explore_map).assertCountEquals(1)
  }

  /** Verifies that clicking retry asks the view model to retry locating the user. */
  @Test
  fun retryButtonRetriesLocation() {
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState)
        .thenReturn(MutableStateFlow(ExploreUiState.LocationUnavailable))
    val locationPermissionController = permissionController(granted = true)
    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            onProfileClicked = {},
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = locationPermissionController,
        )
      }
    }

    composeTestRule.onNodeWithText("Retry").performClick()

    verify(exploreViewModel).retryLocation()
  }

  /** Verifies that permission state changes are forwarded to the view model. */
  @Test
  fun permissionStateChangesAreForwardedToViewModel() {
    val exploreViewModel = mockExploreViewModel()
    whenever(exploreViewModel.monuments).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(exploreViewModel.monumentsFailed).thenReturn(MutableStateFlow(false))
    whenever(exploreViewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(exploreViewModel.uiState)
        .thenReturn(
            MutableStateFlow(ExploreUiState.PermissionRequired(LocationPermissionDecision.DENIED))
        )
    val permissionState =
        MutableStateFlow(
            LocationPermissionState(
                isGranted = false,
                decision = LocationPermissionDecision.DENIED,
            )
        )
    val locationPermissionController = mock<LocationPermissionController>()
    whenever(locationPermissionController.state).thenReturn(permissionState)

    composeTestRule.setContent {
      SampleAppTheme {
        ExploreScreen(
            onProfileClicked = {},
            profileName = "Alex",
            exploreViewModel = exploreViewModel,
            locationPermissionController = locationPermissionController,
        )
      }
    }
    composeTestRule.waitForIdle()

    verify(exploreViewModel).onPermissionStateChanged(false, LocationPermissionDecision.DENIED)
    permissionState.value =
        LocationPermissionState(
            isGranted = true,
            decision = LocationPermissionDecision.GRANTED,
        )
    composeTestRule.waitForIdle()

    verify(exploreViewModel, times(1))
        .onPermissionStateChanged(true, LocationPermissionDecision.GRANTED)
  }

  private fun mockExploreViewModel(): ExploreViewModel =
      mock<ExploreViewModel>().also { viewModel ->
        whenever(viewModel.nearbyLandmarks).thenReturn(MutableStateFlow(NearbyLandmarksState.Idle))
        whenever(viewModel.nearbyLocation).thenReturn(MutableStateFlow(null))
        whenever(viewModel.nearbyRefreshing).thenReturn(MutableStateFlow(false))
        whenever(viewModel.filteredMap)
            .thenReturn(
                MutableStateFlow(
                    filterExploreMap(
                        ExploreFilterSelection(),
                        emptyList(),
                        emptyList(),
                        NearbyLandmarksState.Idle,
                    )
                )
            )
      }

  private fun permissionController(granted: Boolean): LocationPermissionController {
    val controller = mock<LocationPermissionController>()
    whenever(controller.state)
        .thenReturn(
            MutableStateFlow(
                LocationPermissionState(
                    isGranted = granted,
                    decision =
                        if (granted) LocationPermissionDecision.GRANTED
                        else LocationPermissionDecision.DENIED,
                )
            )
        )
    return controller
  }
}
