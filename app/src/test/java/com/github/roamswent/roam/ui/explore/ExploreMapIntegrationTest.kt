// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Mistral Vibe <vibe@mistral.ai>
package com.github.roamswent.roam.ui.explore

import android.Manifest
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.location.Address
import android.location.Geocoder
import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import coil.Coil
import coil.EventListener
import coil.ImageLoader
import coil.intercept.Interceptor
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.ImageResult
import coil.size.Size
import com.github.roamswent.roam.R
import com.github.roamswent.roam.RoamApp
import com.github.roamswent.roam.RoamAppTestOverrides
import com.github.roamswent.roam.model.firestore.RoamFirestore
import com.github.roamswent.roam.model.friend.FirestoreFriendRepository
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.FakeMonumentSharingRepository
import com.github.roamswent.roam.model.guide.FakeSavedGuideRepository
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentSharingProvider
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.resolveMonumentLocality
import com.github.roamswent.roam.model.nearby.NearbyLandmark
import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.notification.NotificationInstallationRepository
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import com.github.roamswent.roam.model.permission.NotificationPermissionDecision
import com.github.roamswent.roam.model.permission.SharedPreferencesLocationPermissionDecisionRepository
import com.github.roamswent.roam.model.permission.SharedPreferencesNotificationPermissionDecisionRepository
import com.github.roamswent.roam.model.profile.FriendProfileRepository
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.theme.ThemeMode
import com.github.roamswent.roam.model.wishlist.FirestoreWishlistRepository
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.authentication.AuthUIState
import com.github.roamswent.roam.ui.authentication.SignInViewModel
import com.github.roamswent.roam.ui.components.bottomdock.AppBottomDock
import com.github.roamswent.roam.ui.components.bottomdock.DockDestination
import com.github.roamswent.roam.ui.components.bottomdock.dockContentClearance
import com.github.roamswent.roam.ui.home.HomeViewModel
import com.github.roamswent.roam.ui.navigation.AppNavigationDependencies
import com.github.roamswent.roam.ui.navigation.Routes
import com.github.roamswent.roam.ui.navigation.registerExploreDestinations
import com.github.roamswent.roam.ui.permission.CameraPermissionController
import com.github.roamswent.roam.ui.permission.LocationPermissionController
import com.github.roamswent.roam.ui.permission.LocationPermissionState
import com.github.roamswent.roam.ui.permission.NotificationPermissionController
import com.github.roamswent.roam.ui.profile.RegisterProfileViewModel
import com.github.roamswent.roam.ui.theme.LoadingProgressAccent
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.ScanTeal
import com.github.roamswent.roam.ui.theme.WishlistAvatarBrand
import com.google.android.gms.maps.CameraUpdate
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.UiSettings
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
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
import io.mockk.verify as verifyMockk
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowViewGroup

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    shadows =
        [
            ExploreMapViewShadow::class,
            ExploreCameraUpdateShadow::class,
            ExploreBitmapDescriptorShadow::class,
            ExploreGeocoderShadow::class,
        ]
)
class ExploreMapIntegrationTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val coordinates = Coordinates(48.85837, 2.29448)
  private val monument = ExploreMonument("eiffel", "Eiffel Tower", coordinates)
  private val nearbyTower =
      NearbyLandmark("Q243", "Nearby tower", coordinates, "Iron observation tower")
  private val nearbyMuseum = NearbyLandmark("Q19675", "Nearby museum", Coordinates(48.86, 2.30))
  private val grantedLocationPermission =
      LocationPermissionState(true, LocationPermissionDecision.GRANTED)
  private val markers = mutableListOf<RenderedMarker>()
  private lateinit var clickListener: GoogleMap.OnMarkerClickListener
  private val darkTheme = mutableStateOf(false)
  private val density = mutableStateOf(1f)
  private val requestedPhotoSizes = ConcurrentLinkedQueue<Size>()

  @Before
  fun connectMap() {
    ExploreGeocoderShadow.reset()
    val map = mock<GoogleMap>()
    val uiSettings = mock<UiSettings>()
    whenever(map.uiSettings).thenReturn(uiSettings)
    whenever(map.addPolygon(any())).thenAnswer { mock<com.google.android.gms.maps.model.Polygon>() }
    doAnswer {
          clickListener = it.getArgument(0)
          null
        }
        .whenever(map)
        .setOnMarkerClickListener(any())
    whenever(map.addMarker(any())).thenAnswer {
      val options = it.getArgument<MarkerOptions>(0)
      val rendered =
          RenderedMarker(
              options.title.orEmpty(),
              options.position,
              options.icon,
              Offset(options.anchorU, options.anchorV),
              options.zIndex,
          )
      doAnswer { invocation ->
            rendered.icon = invocation.getArgument(0)
            null
          }
          .whenever(rendered.marker)
          .setIcon(anyOrNull())
      doAnswer { invocation ->
            rendered.position = invocation.getArgument(0)
            null
          }
          .whenever(rendered.marker)
          .setPosition(any())
      doAnswer { invocation ->
            rendered.anchor = Offset(invocation.getArgument(0), invocation.getArgument(1))
            null
          }
          .whenever(rendered.marker)
          .setAnchor(any(), any())
      doAnswer { invocation ->
            rendered.title = invocation.getArgument(0)
            null
          }
          .whenever(rendered.marker)
          .setTitle(any())
      doAnswer { invocation ->
            rendered.zIndex = invocation.getArgument(0)
            null
          }
          .whenever(rendered.marker)
          .setZIndex(any())
      doAnswer {
            markers.remove(rendered)
            null
          }
          .whenever(rendered.marker)
          .remove()
      markers += rendered
      rendered.marker
    }
    ExploreMapViewShadow.map = map
    ExploreBitmapDescriptorShadow.bitmaps.clear()
    ExploreBitmapDescriptorShadow.failDescriptorCreation = false
    Coil.setImageLoader(
        ImageLoader.Builder(ApplicationProvider.getApplicationContext())
            .eventListener(
                object : EventListener {
                  override fun resolveSizeEnd(request: ImageRequest, size: Size) {
                    requestedPhotoSizes.add(size)
                  }
                }
            )
            .build()
    )
  }

  @After fun resetImageLoader() = Coil.reset()

  @Test
  fun updatedLocationReframesTheMapWithoutChangingTheFocusType() {
    val location = MutableStateFlow<ExploreUiState>(ExploreUiState.LocationAvailable(coordinates))
    val moved = Coordinates(46.52, 6.63)
    val targets = mutableListOf<LatLng>()
    ExploreCameraUpdateShadow.onPosition = { targets += it.target }
    try {
      showExplore(monument, locationState = location)
      composeTestRule.runOnIdle { location.value = ExploreUiState.LocationAvailable(moved) }
      composeTestRule.runOnIdle {
        assertEquals(LatLng(moved.latitude, moved.longitude), targets.last())
      }
    } finally {
      ExploreCameraUpdateShadow.onPosition = null
    }
  }

  @Test
  fun nearbyMarkersShareArtworkAndAdaptToThemeDensityAndZoom() {
    grantAndroidLocation()
    val viewModel = mock<ExploreViewModel>()
    showExplore(
        monument,
        viewModel = viewModel,
        nearby = MutableStateFlow(NearbyLandmarksState.Loaded(listOf(nearbyTower, nearbyMuseum))),
    )

    fun assertArtwork(scale: Int, accent: Color, surface: Color) {
      composeTestRule.runOnIdle {
        val tower = marker(nearbyTower.name)
        val museum = marker(nearbyMuseum.name)
        assertEquals(Offset(0.5f, 1f), tower.anchor)
        assertEquals(Offset(0.5f, 1f), museum.anchor)
        assertEquals(LatLng(48.86, 2.30), museum.position)
        verify(tower.marker).tag = "${C.Tag.explore_nearby_marker}_${nearbyTower.id}"
        assertEquals(tower.icon, museum.icon)
        assertNotEquals(tower.icon, monumentMarker().icon)
        val image = bitmap(nearbyTower.name)
        assertEquals(40 * scale, image.width)
        assertEquals(image.width, image.height)
        assertCircularArtwork(image, scale, accent, surface)
      }
    }

    assertArtwork(1, ScanTeal, lightColorScheme().surface)
    composeTestRule.runOnIdle {
      darkTheme.value = true
      density.value = 2f
    }
    assertArtwork(2, LoadingProgressAccent, darkColorScheme().surfaceContainerHighest)
    val moveListener = argumentCaptor<GoogleMap.OnCameraMoveListener>()
    val map = ExploreMapViewShadow.map
    verify(map).setOnCameraMoveListener(moveListener.capture())
    fun zoomTo(zoom: Float) {
      composeTestRule.runOnIdle {
        whenever(map.cameraPosition)
            .thenReturn(CameraPosition.fromLatLngZoom(LatLng(48.86, 2.30), zoom))
        moveListener.lastValue.onCameraMove()
      }
    }

    tapMarker(nearbyTower.name)
    val preview = composeTestRule.onNodeWithTag(C.Tag.explore_nearby_preview)
    preview.assertIsDisplayed()

    zoomTo(11.99f)
    preview.assertDoesNotExist()
    composeTestRule.runOnIdle { assertEquals(listOf(monument.name), markers.map { it.title }) }

    zoomTo(12f)
    preview.assertDoesNotExist()
    assertArtwork(2, LoadingProgressAccent, darkColorScheme().surfaceContainerHighest)
    verify(viewModel, never()).refreshNearbyLandmarks()
    verify(viewModel, never()).retryNearbyLandmarks()
  }

  private fun assertCircularArtwork(image: Bitmap, scale: Int, accent: Color, surface: Color) {
    fun colorDistance(first: Color, second: Color): Float {
      val red = first.red - second.red
      val green = first.green - second.green
      val blue = first.blue - second.blue
      return red * red + green * green + blue * blue
    }
    fun isAccent(pixel: Color): Boolean =
        pixel.alpha > 0.9f && colorDistance(pixel, accent) < colorDistance(pixel, surface)

    val corners = listOf(0, image.width - 1)
    assertTrue(corners.all { x -> corners.all { y -> Color(image.getPixel(x, y)).alpha < 0.05f } })
    val interior =
        (12 * scale until 28 * scale).flatMap { x ->
          (13 * scale until 27 * scale).map { y -> Color(image.getPixel(x, y)) }
        }
    assertTrue("The central pin uses the theme accent", interior.any(::isAccent))
    assertTrue(
        "Most of the center uses the neutral surface",
        interior.count { it.alpha > 0.9f && colorDistance(it, surface) < 0.01f } >
            interior.size / 2,
    )

    // Sample around the perimeter and classify antialiased pixels by their nearer theme color.
    val center = image.width / 2.0
    val radius = 14.5 * scale
    val border =
        List(180) { index ->
          val angle = index * 2 * PI / 180
          val x = (center + radius * cos(angle)).toInt()
          val y = (center + radius * sin(angle)).toInt()
          isAccent(Color(image.getPixel(x, y)))
        }
    val dashes = border.indices.count { border[it] && !border[(it + 1) % border.size] }
    assertTrue("The border alternates between many dashes and gaps", dashes >= 12)
    assertTrue(
        "Turquoise dashes are present around the circle",
        border.chunked(45).all { quarter -> quarter.count { it } in 8..37 },
    )
  }

  @Test
  fun nearbyPreviewTracksLiveDistanceAndRestoresArtworkOnDismissal() {
    grantAndroidLocation()
    val position = MutableStateFlow<Coordinates?>(Coordinates(48.85937, 2.29448))
    showExplore(
        monument,
        nearby = MutableStateFlow(NearbyLandmarksState.Loaded(listOf(nearbyTower, nearbyMuseum))),
        nearbyPosition = position,
    )
    val preview = composeTestRule.onNodeWithTag(C.Tag.explore_nearby_preview)
    val originalMarkers = composeTestRule.runOnIdle {
      listOf(nearbyTower, nearbyMuseum).associate { landmark ->
        val rendered = marker(landmark.name)
        assertNotNull(rendered.icon)
        assertEquals(0f, rendered.zIndex)
        assertTrue(rendered.zIndex < monumentMarker().zIndex)
        landmark.name to (rendered.marker to rendered.icon)
      }
    }
    tapMarker(nearbyTower.name)
    preview.assertIsDisplayed()
    composeTestRule.onNodeWithText(nearbyTower.name).assertIsDisplayed()
    composeTestRule.onNodeWithText("Iron observation tower").assertIsDisplayed()
    composeTestRule.onNodeWithText("111 m away").assertIsDisplayed()
    composeTestRule.runOnIdle {
      val selected = marker(nearbyTower.name)
      assertEquals(4f, selected.zIndex)
      assertNull(selected.icon)
      assertEquals(Offset(0.5f, 1f), selected.anchor)
      assertTrue(selected.zIndex > monumentMarker().zIndex)
    }
    composeTestRule.runOnIdle { position.value = Coordinates(48.87837, 2.29448) }
    composeTestRule.onNodeWithText("2.2 km away").assertIsDisplayed()
    composeTestRule.onNodeWithText("111 m away").assertDoesNotExist()
    composeTestRule.runOnIdle { position.value = null }
    composeTestRule.onNodeWithText("2.2 km away").assertDoesNotExist()
    preview.assertIsDisplayed()
    tapMarker(nearbyMuseum.name)
    composeTestRule.onNodeWithText(nearbyMuseum.name).assertIsDisplayed()
    composeTestRule.onNodeWithText("Iron observation tower").assertDoesNotExist()
    composeTestRule.runOnIdle {
      val selected = marker(nearbyMuseum.name)
      assertEquals(4f, selected.zIndex)
      assertNull(selected.icon)
      assertEquals(Offset(0.5f, 1f), selected.anchor)
      assertTrue(selected.zIndex > monumentMarker().zIndex)
    }
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_close).performClick()
    preview.assertDoesNotExist()
    composeTestRule.runOnIdle {
      originalMarkers.forEach { (name, original) ->
        val rendered = marker(name)
        assertSame(original.first, rendered.marker)
        assertSame(original.second, rendered.icon)
        assertEquals(Offset(0.5f, 1f), rendered.anchor)
        assertEquals(0f, rendered.zIndex)
      }
    }
  }

  @Test
  fun nearbyStatusPreservesTheSelectedMarkerDuringFailureAndDisablesRetryOffline() {
    grantAndroidLocation()
    val nearby = MutableStateFlow<NearbyLandmarksState>(NearbyLandmarksState.Loading)
    val online = mutableStateOf(true)
    val viewModel = mock<ExploreViewModel>()
    val retry = composeTestRule.onNodeWithTag(C.Tag.explore_nearby_retry)
    showExplore(monument, viewModel = viewModel, nearby = nearby, isOnline = { online.value })

    composeTestRule.onNodeWithText("Finding nearby monuments…").assertIsDisplayed()
    composeTestRule.runOnIdle { assertEquals(listOf(monument.name), markers.map { it.title }) }
    composeTestRule.runOnIdle { nearby.value = NearbyLandmarksState.Loaded(emptyList()) }
    composeTestRule.onNodeWithText("No nearby monuments found").assertIsDisplayed()
    composeTestRule.runOnIdle { nearby.value = NearbyLandmarksState.Loaded(listOf(nearbyTower)) }
    composeTestRule.onNodeWithText("No nearby monuments found").assertDoesNotExist()
    val nativeMarker = composeTestRule.runOnIdle { marker(nearbyTower.name).marker }
    tapMarker(nearbyTower.name)

    composeTestRule.runOnIdle {
      nearby.value =
          NearbyLandmarksState.Failed(NearbyLandmarksFailure.SERVICE, listOf(nearbyTower))
    }
    composeTestRule.onNodeWithText("Couldn’t load nearby monuments").assertIsDisplayed()
    retry.performClick()
    composeTestRule.runOnIdle { verify(viewModel).retryNearbyLandmarks() }

    composeTestRule.runOnIdle {
      nearby.value =
          NearbyLandmarksState.Failed(NearbyLandmarksFailure.NETWORK, listOf(nearbyTower))
    }
    composeTestRule.onNodeWithText("Couldn’t connect to load nearby monuments").assertIsDisplayed()
    composeTestRule.runOnIdle { online.value = false }
    composeTestRule.onNodeWithText("Nearby monuments can’t refresh offline").assertIsDisplayed()
    retry.assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_preview).assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertSame(nativeMarker, marker(nearbyTower.name).marker)
      online.value = true
    }
    retry.assertIsDisplayed().assertIsEnabled().performClick()
    composeTestRule.runOnIdle {
      verify(viewModel, times(2)).retryNearbyLandmarks()
      assertSame(nativeMarker, marker(nearbyTower.name).marker)
    }
  }

  @Test
  fun offlineNearbyNoticeYieldsToLoadedResults() {
    grantAndroidLocation()
    val nearby = MutableStateFlow<NearbyLandmarksState>(NearbyLandmarksState.Idle)
    showExplore(monument, nearby = nearby, isOnline = { false })
    val offlineNotice = composeTestRule.onNodeWithText("Nearby monuments can’t refresh offline")
    val emptyNotice = composeTestRule.onNodeWithText("No nearby monuments found")

    offlineNotice.assertDoesNotExist()
    composeTestRule.runOnIdle { nearby.value = NearbyLandmarksState.Loading }
    offlineNotice.assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_retry).assertDoesNotExist()
    composeTestRule.runOnIdle { nearby.value = NearbyLandmarksState.Loaded(emptyList()) }
    offlineNotice.assertDoesNotExist()
    emptyNotice.assertIsDisplayed()
    composeTestRule.runOnIdle { nearby.value = NearbyLandmarksState.Loaded(listOf(nearbyTower)) }
    offlineNotice.assertDoesNotExist()
    emptyNotice.assertDoesNotExist()
    composeTestRule.runOnIdle { assertNotNull(marker(nearbyTower.name).icon) }
  }

  @Test
  fun nearbyRefreshUpdatesTheMarkerInPlaceAndDismissesSelectionWhenItsIdDisappears() {
    grantAndroidLocation()
    val nearby =
        MutableStateFlow<NearbyLandmarksState>(NearbyLandmarksState.Loaded(listOf(nearbyTower)))
    showExplore(monument, nearby = nearby)
    val preview = composeTestRule.onNodeWithTag(C.Tag.explore_nearby_preview)
    tapMarker(nearbyTower.name)
    val nativeMarker = composeTestRule.runOnIdle { marker(nearbyTower.name).marker }
    val corrected =
        nearbyTower.copy(
            name = "Corrected tower",
            coordinates = nearbyMuseum.coordinates,
            description = "   ",
        )
    composeTestRule.runOnIdle { nearby.value = NearbyLandmarksState.Loaded(listOf(corrected)) }
    composeTestRule.onNodeWithText(corrected.name).assertIsDisplayed()
    composeTestRule.onNodeWithText("Iron observation tower").assertDoesNotExist()
    composeTestRule.onNodeWithText("   ").assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertSame(nativeMarker, marker(corrected.name).marker)
      assertEquals(LatLng(48.86, 2.30), marker(corrected.name).position)
      nearby.value = NearbyLandmarksState.Loaded(listOf(nearbyMuseum))
    }
    preview.assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(setOf(monument.name, nearbyMuseum.name), markers.map { it.title }.toSet())
      nearby.value = NearbyLandmarksState.Loaded(listOf(nearbyTower))
    }
    preview.assertDoesNotExist()
  }

  @Test
  fun nearbySelectionYieldsToSavedAndFriendPreviewsAndPermissionLoss() {
    grantAndroidLocation()
    val permission = MutableStateFlow(grantedLocationPermission)
    val shared = monument.copy(name = "Shared arch", guideId = "arch")
    val friendPins = MutableStateFlow(listOf(ExploreFriendMonuments("alice", null, listOf(shared))))
    showExplore(
        monument,
        permissionState = permission,
        friendPins = friendPins,
        nearby = MutableStateFlow(NearbyLandmarksState.Loaded(listOf(nearbyTower))),
    )
    val preview = composeTestRule.onNodeWithTag(C.Tag.explore_nearby_preview)
    tapMarker(monument.name)
    composeTestRule.onNodeWithText(monument.name).assertIsDisplayed()
    tapMarker(nearbyTower.name)
    composeTestRule.onNodeWithText(monument.name).assertDoesNotExist()
    preview.assertIsDisplayed()
    tapMarker(shared.name)
    preview.assertDoesNotExist()
    composeTestRule.onNodeWithText(shared.name).assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertNull(marker(shared.name).icon)
      assertEquals(4f, marker(shared.name).zIndex)
      assertEquals(3f, monumentMarker().zIndex)
      assertEquals(0f, marker(nearbyTower.name).zIndex)
    }
    tapMarker(nearbyTower.name)
    composeTestRule.onNodeWithText(shared.name).assertDoesNotExist()
    tapMarker(monument.name)
    preview.assertDoesNotExist()
    composeTestRule.onNodeWithText(monument.name).assertIsDisplayed()
    tapMarker(nearbyTower.name)
    composeTestRule.runOnIdle {
      permission.value = LocationPermissionState(false, LocationPermissionDecision.DENIED)
    }
    preview.assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(setOf(monument.name, shared.name), markers.map { it.title }.toSet())
      permission.value = grantedLocationPermission
    }
    composeTestRule.runOnIdle { assertNotNull(marker(nearbyTower.name).icon) }
    preview.assertDoesNotExist()
  }

  private fun grantAndroidLocation() {
    shadowOf(ApplicationProvider.getApplicationContext<Application>())
        .grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
  }

  @Test
  @Config(qualifiers = "w320dp-h480dp")
  fun mapUsesBlueDotAndShowsMonumentDetailsAboveScan() {
    shadowOf(ApplicationProvider.getApplicationContext<Application>())
        .grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
    showExplore(monument)

    composeTestRule.runOnIdle {
      verify(ExploreMapViewShadow.map).isMyLocationEnabled = true
      assertEquals(listOf(monument.name), markers.map { it.title })
      assertEquals(LatLng(coordinates.latitude, coordinates.longitude), monumentMarker().position)
      assertNotNull(monumentMarker().icon)
      assertTrue(clickListener.onMarkerClick(monumentMarker().marker))
    }
    composeTestRule.onNodeWithText(monument.name).assertIsDisplayed()
    val card = composeTestRule.onNode(hasText(monument.name) and hasClickAction())
    val scan = composeTestRule.onNodeWithTag(C.Tag.dock_scan_button)
    assertTrue(card.getUnclippedBoundsInRoot().bottom <= scan.getUnclippedBoundsInRoot().top)
    composeTestRule.runOnIdle {
      assertNull(monumentMarker().icon)
      assertEquals(4f, monumentMarker().zIndex)
    }

    card.performClick()
    val expandedCard = composeTestRule.onNode(hasScrollAction())
    assertTrue(
        expandedCard.getUnclippedBoundsInRoot().bottom <= scan.getUnclippedBoundsInRoot().top
    )
    composeTestRule.onNodeWithContentDescription("Minimize monument information").performClick()
    composeTestRule.onNodeWithContentDescription("Close monument information").performClick()

    composeTestRule.onNodeWithText(monument.name).assertDoesNotExist()
    composeTestRule.runOnIdle { assertNotNull(monumentMarker().icon) }
  }

  @Test
  fun blueDotStaysDisabledWithoutAndroidLocationPermission() {
    showExplore(
        monument,
        nearby = MutableStateFlow(NearbyLandmarksState.Loaded(listOf(nearbyTower))),
    )

    composeTestRule.runOnIdle {
      val map = ExploreMapViewShadow.map
      verify(map).isMyLocationEnabled = false
      verify(map, never()).isMyLocationEnabled = true
      assertEquals(listOf(monument.name), markers.map { it.title })
    }
  }

  @Test
  fun blueDotTurnsOffWhenExploreReceivesAPermissionDenial() {
    shadowOf(ApplicationProvider.getApplicationContext<Application>())
        .grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    val permissionState = MutableStateFlow(grantedLocationPermission)
    showExplore(monument, permissionState)

    composeTestRule.runOnIdle {
      verify(ExploreMapViewShadow.map).isMyLocationEnabled = true
      permissionState.value = LocationPermissionState(false, LocationPermissionDecision.DENIED)
    }

    composeTestRule.runOnIdle { verify(ExploreMapViewShadow.map).isMyLocationEnabled = false }
  }

  @Test
  fun personalPlaceholderAndPointerFollowThemeChanges() {
    val shared = monument.copy(name = "Shared arch", guideId = "arch")
    showExplore(
        monument,
        friendPins =
            MutableStateFlow(listOf(ExploreFriendMonuments("alice", null, listOf(shared)))),
    )

    fun Bitmap.pointerColor(): Int = getPixel(width / 2, height - 6)
    composeTestRule.runOnIdle {
      val personal = monumentBitmap()
      assertEquals(
          "Light icon tint",
          lightColorScheme().onSurfaceVariant.toArgb(),
          personal.getPixel(32, 28),
      )
      assertEquals("Light border", Color.White.toArgb(), personal.getPixel(9, 28))
      assertEquals(bitmap(shared.name).pointerColor(), personal.pointerColor())
    }

    composeTestRule.runOnIdle { darkTheme.value = true }

    composeTestRule.runOnIdle {
      val personal = monumentBitmap()
      val colors = darkColorScheme()
      assertEquals("Dark icon tint", colors.onSurfaceVariant.toArgb(), personal.getPixel(32, 28))
      assertEquals("Dark border", colors.outline.toArgb(), personal.getPixel(9, 28))
      assertEquals(
          "Dark placeholder fill",
          colors.surfaceVariant.toArgb(),
          personal.getPixel(14, 28),
      )
      assertEquals(bitmap(shared.name).pointerColor(), personal.pointerColor())
    }
  }

  @Test
  fun personalAndWishlistPinsReuseOnePlaceholderAndUpdateTogether() {
    val saved =
        WishlistItem("Q19675", "alice", "museum", "Saved museum", 0L, nearbyMuseum.coordinates)
    showExplore(monument, wishlistItems = listOf(saved))

    val original = composeTestRule.runOnIdle {
      val icon = checkNotNull(monumentMarker().icon)
      assertSame(icon, marker(saved.monumentName).icon)
      icon
    }

    composeTestRule.runOnIdle { darkTheme.value = true }
    composeTestRule.runOnIdle {
      val icon = checkNotNull(monumentMarker().icon)
      assertNotSame(original, icon)
      assertSame(icon, marker(saved.monumentName).icon)
    }
  }

  @Test
  fun decodedPhotoIsRenderedAgainAtTheNewDisplayDensity() {
    val photo = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
    val photoColor = 0xff19886a.toInt()
    photo.eraseColor(photoColor)
    val photoBytes =
        ByteArrayOutputStream()
            .apply { photo.compress(Bitmap.CompressFormat.PNG, 100, this) }
            .toByteArray()
    showExplore(monument.copy(photoBytes = photoBytes))
    waitForPhoto(width = 64, color = photoColor)

    composeTestRule.runOnIdle { density.value = 2f }

    waitForPhoto(width = 128, color = photoColor)
    assertEquals(listOf(Size(48, 48), Size(96, 96)), requestedPhotoSizes.toList())
  }

  @Test
  fun photoLoaderExceptionKeepsTheBuiltInPlaceholder() {
    val failure = IllegalStateException("Photo loader failed")
    val loader = mock<ImageLoader>()
    runBlocking { whenever(loader.execute(any())).thenThrow(failure) }
    Coil.setImageLoader(loader)
    showExplore(monument.copy(photoBytes = byteArrayOf(1, 2, 3)))

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      ShadowLog.getLogsForTag("ExploreMonumentMarker").any { it.throwable === failure }
    }

    composeTestRule.runOnIdle {
      assertNotNull(monumentMarker().icon)
      assertNotEquals(monumentBitmap().getPixel(32, 28), monumentBitmap().getPixel(14, 28))
    }
  }

  @Test
  fun markerRemainsSelectableWhenDescriptorCreationFails() {
    ExploreBitmapDescriptorShadow.failDescriptorCreation = true
    showExplore(monument)

    composeTestRule.runOnIdle {
      assertNull(monumentMarker().icon)
      assertTrue(clickListener.onMarkerClick(monumentMarker().marker))
    }
    composeTestRule.onNodeWithText(monument.name).assertIsDisplayed()
  }

  @Test
  fun sharedPinPreviewOpensItsDetailThroughAppNavigation() {
    val guide =
        sharedExploreGuide(
            id = "shared-guide",
            location = coordinates,
            name = "Shared tower",
            history = "A shared landmark",
        )
    val profile = PublicProfile("viewer", "Viewer")
    val friends = mock<FriendRepository>()
    val profiles = mock<PublicProfileRepository>()
    runBlocking {
      whenever(friends.getFriends()).thenReturn(listOf(Friendship("friendship", "owner")))
      whenever(profiles.getCurrentProfile()).thenReturn(profile)
      whenever(profiles.getProfile("owner")).thenReturn(PublicProfile("owner", "Alice"))
      whenever(profiles.observeProfileChanges()).thenReturn(emptyFlow())
    }
    val auth = mock<SignInViewModel>()
    whenever(auth.uiState).thenReturn(MutableStateFlow(AuthUIState(user = mock())))
    val permission = mock<LocationPermissionController>()
    whenever(permission.state).thenReturn(MutableStateFlow(grantedLocationPermission))
    val overrides =
        RoamAppTestOverrides(
            isOnline = true,
            savedGuideRepository = FakeSavedGuideRepository(),
            friendRepository = friends,
            publicProfileRepository = profiles,
            monumentSharingRepository =
                FakeMonumentSharingRepository(mapOf("owner" to listOf(guide))),
            exploreLocationProvider = mock(),
            exploreLocationPermissionController = permission,
            notificationInstallationRepository = mock(),
        )
    SharedPreferencesLocationPermissionDecisionRepository(
            ApplicationProvider.getApplicationContext()
        )
        .saveDecision(LocationPermissionDecision.DENIED)
    SharedPreferencesNotificationPermissionDecisionRepository(
            ApplicationProvider.getApplicationContext()
        )
        .saveDecision(NotificationPermissionDecision.DENIED)
    composeTestRule.setContent { SampleAppTheme { RoamApp(auth, testOverrides = overrides) } }
    val explore = composeTestRule.onNodeWithTag(C.Tag.dock_tab_explore)
    waitForTag(C.Tag.dock_tab_explore)
    explore.performClick()
    composeTestRule.waitUntil(5_000) {
      composeTestRule.runOnIdle { markers.any { it.title == guide.monumentName } }
    }
    composeTestRule.runOnIdle {
      assertTrue(clickListener.onMarkerClick(marker(guide.monumentName).marker))
    }
    composeTestRule.onNodeWithText("View guide").performClick()
    val title = composeTestRule.onNodeWithTag(C.Tag.monument_detail_title)
    waitForTag(C.Tag.monument_detail_title)
    title.assertTextEquals(guide.monumentName)
  }

  @Test
  fun exploreDestinationLoadsAndSavesAccountFiltersWithDefaultWishlistRepository() {
    val uid = "explore-filter-defaults"
    val preferences =
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("explore_filters", Context.MODE_PRIVATE)
    val locationPermissionDecisionRepository =
        SharedPreferencesLocationPermissionDecisionRepository(
            ApplicationProvider.getApplicationContext()
        )
    val previousLocationPermissionDecision = locationPermissionDecisionRepository.getDecision()
    preferences.edit().putStringSet("categories_$uid", setOf(ExploreFilter.MINE.name)).apply()
    grantAndroidLocation()
    locationPermissionDecisionRepository.saveDecision(LocationPermissionDecision.GRANTED)

    val firestore = mockk<FirebaseFirestore>(relaxed = true)
    val firebaseAuth = mockk<FirebaseAuth>(relaxed = true)
    mockkObject(RoamFirestore)
    mockkStatic(FirebaseAuth::class)
    mockkConstructor(FirestoreFriendRepository::class)
    mockkConstructor(FirestoreWishlistRepository::class)
    try {
      every { RoamFirestore.instance } returns firestore
      every { FirebaseAuth.getInstance() } returns firebaseAuth
      coEvery { anyConstructed<FirestoreFriendRepository>().getFriends() } returns emptyList()
      every { anyConstructed<FirestoreWishlistRepository>().observeWishlist() } returns emptyFlow()

      composeTestRule.setContent {
        val navController = rememberNavController()
        val context = LocalContext.current
        val homeViewModel = remember {
          mock<HomeViewModel>().also {
            whenever(it.userName).thenReturn(MutableStateFlow("Traveler"))
            whenever(it.avatarBytes).thenReturn(MutableStateFlow(null))
          }
        }
        SampleAppTheme {
          val screenBackground = androidx.compose.material3.MaterialTheme.colorScheme.background
          val dependencies =
              remember(navController, screenBackground) {
                val sharingRepository = FakeMonumentSharingRepository(emptyMap())
                AppNavigationDependencies(
                    navController = navController,
                    context = context,
                    authViewModel = mock(),
                    registerProfileViewModel = mock<RegisterProfileViewModel>(),
                    homeViewModel = homeViewModel,
                    exploreAccountUid = mutableStateOf(uid),
                    testOverrides = null,
                    overrides = RoamAppTestOverrides(),
                    savedGuideRepository = lazy { FakeSavedGuideRepository() },
                    friendProfileRepository = lazy { mock<FriendProfileRepository>() },
                    publicProfileRepository = mock(),
                    monumentSharingRepository = sharingRepository,
                    monumentSharingProvider = MonumentSharingProvider { sharingRepository },
                    notificationInstallationRepository = mock<NotificationInstallationRepository>(),
                    locationPermissionController = mock<LocationPermissionController>(),
                    notificationPermissionController = mock<NotificationPermissionController>(),
                    permissionController = mock<CameraPermissionController>(),
                    cameraAvailable = false,
                    isOnline = true,
                    networkStatus = NetworkStatus.AlwaysOnline,
                    themeMode = ThemeMode.AUTO,
                    onThemeModeSelected = {},
                    currentDestination = DockDestination.EXPLORE,
                    dockedScreenBackground = screenBackground,
                    onScanClick = {},
                    onDockDestinationSelected = {},
                    onProfileClicked = {},
                    openMonumentInExplore = {},
                    requestPostSignInPermissions = {},
                    cancelProfileRegistration = {},
                    runOfflineAction = { _, action -> action() },
                )
              }
          NavHost(navController = navController, startDestination = Routes.Explore) {
            registerExploreDestinations(dependencies)
          }
        }
      }

      composeTestRule.waitUntil(5_000) {
        composeTestRule.onAllNodesWithTag("explore_filter_mine").fetchSemanticsNodes().isNotEmpty()
      }
      composeTestRule.onNodeWithTag("explore_filter_mine").assertIsSelected()
      composeTestRule.onNodeWithTag("explore_filter_nearby").performClick().assertIsSelected()
      composeTestRule.runOnIdle {
        assertEquals(
            setOf(ExploreFilter.MINE.name, ExploreFilter.NEARBY.name),
            preferences.getStringSet("categories_$uid", emptySet()),
        )
        assertEquals(
            emptySet<String>(),
            preferences.getStringSet("friends_$uid", emptySet()),
        )
      }
      verifyMockk { anyConstructed<FirestoreWishlistRepository>().observeWishlist() }
    } finally {
      preferences.edit().remove("categories_$uid").remove("friends_$uid").apply()
      locationPermissionDecisionRepository.saveDecision(previousLocationPermissionDecision)
      unmockkConstructor(FirestoreWishlistRepository::class)
      unmockkConstructor(FirestoreFriendRepository::class)
      unmockkStatic(FirebaseAuth::class)
      unmockkObject(RoamFirestore)
    }
  }

  private fun waitForTag(tag: String) {
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
  }

  @Test
  fun sharedPinsUseTheirOwnersAvatarAndOpenTheCorrectGuideEvenWhenIdsOverlap() {
    val photo = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
    val avatarColor = 0xff19886a.toInt()
    photo.eraseColor(avatarColor)
    val avatar =
        ByteArrayOutputStream()
            .apply { photo.compress(Bitmap.CompressFormat.PNG, 100, this) }
            .toByteArray()
    val alice = PublicProfile("alice", "Alice", avatarBytes = avatar)
    val first = monument.copy(name = "Shared Eiffel Tower")
    val second = ExploreMonument("arc", "Arc de Triomphe", Coordinates(48.874, 2.295))
    val otherOwner = first.copy(name = "Another Eiffel Tower")
    val shares =
        MutableStateFlow(
            listOf(
                ExploreFriendMonuments("alice", alice, listOf(first, second)),
                ExploreFriendMonuments("bob", PublicProfile("bob", "Bob"), listOf(otherOwner)),
            )
        )
    val opened = mutableListOf<Pair<String, String>>()
    showExplore(monument, friendPins = shares) { owner, guide -> opened += owner to guide }
    waitForPhoto(64, avatarColor, first.name)

    composeTestRule.runOnIdle {
      assertEquals(
          setOf(monument.name, first.name, second.name, otherOwner.name),
          markers.map { it.title }.toSet(),
      )
      assertEquals(4, markers.size)
      assertEquals(marker(first.name).icon, marker(second.name).icon)
      assertEquals(Offset(0.5f, 1f), marker(first.name).anchor)
      assertHasInitial(bitmap(otherOwner.name))
      assertTrue(clickListener.onMarkerClick(monumentMarker().marker))
    }
    composeTestRule.onNodeWithText(monument.name).assertIsDisplayed()
    composeTestRule.runOnIdle { assertTrue(clickListener.onMarkerClick(marker(first.name).marker)) }
    composeTestRule.onNodeWithText("View guide").performClick()
    composeTestRule.runOnIdle {
      assertTrue(clickListener.onMarkerClick(marker(otherOwner.name).marker))
    }
    composeTestRule.onNodeWithText("View guide").performClick()
    composeTestRule.runOnIdle {
      assertEquals(listOf("alice" to first.guideId, "bob" to first.guideId), opened)
      shares.value =
          listOf(
              ExploreFriendMonuments("alice", alice, listOf(second.copy(coordinates = coordinates)))
          )
    }
    composeTestRule.onNodeWithText(monument.name).assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertNotNull(monumentMarker().icon)
      assertEquals(setOf(monument.name, second.name), markers.map { it.title }.toSet())
      assertEquals(
          LatLng(coordinates.latitude, coordinates.longitude),
          marker(second.name).position,
      )
      assertEquals(avatarColor, bitmap(second.name).getPixel(32, 28))
      assertEquals(listOf(Size(48, 48)), requestedPhotoSizes.toList())
    }
  }

  @Test
  fun addingFourthFriendShowsOverflowAndTheirGuideRemainsSelectable() {
    val colors =
        listOf(0xffbb4422.toInt(), 0xff227799.toInt(), 0xff8866bb.toInt(), 0xff519143.toInt())
    val friends =
        listOf("Alice", "Bob", "Cora", "Dora").mapIndexed { index, name ->
          val photo = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
          photo.eraseColor(colors[index])
          val avatar =
              ByteArrayOutputStream()
                  .apply { photo.compress(Bitmap.CompressFormat.PNG, 100, this) }
                  .toByteArray()
          val shared = monument.copy(name = "Shared tower", wikidataId = "Q243")
          ExploreFriendMonuments(
              name,
              PublicProfile(name, name, avatarBytes = avatar),
              listOf(shared),
              scanDates = mapOf(shared.guideId to 1_700_000_000_000L),
          )
        }
    val shares = MutableStateFlow(friends.take(3))
    val opened = mutableListOf<Pair<String, String>>()
    showExplore(
        monument,
        friendPins = shares,
        wishlistingFriends = friends.mapNotNull { it.profile },
    ) { owner, guide ->
      opened += owner to guide
    }
    val trioTitle = "Shared tower (3 shared guides)"
    val overflowTitle = "Shared tower (4 shared guides)"
    val avatarCenterY = 28
    val avatarCenters = listOf(24, 50, 76)
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.runOnIdle {
        val icon = markers.firstOrNull { it.title == trioTitle }?.icon
        val image = ExploreBitmapDescriptorShadow.bitmaps[icon]
        image != null && avatarCenters.map { image.getPixel(it, avatarCenterY) } == colors.take(3)
      }
    }
    val trioWidth = composeTestRule.runOnIdle {
      assertEquals(setOf(monument.name, trioTitle), markers.map { it.title }.toSet())
      assertEquals(2, markers.size)
      assertEquals(Offset(0.5f, 1f), marker(trioTitle).anchor)
      shares.value = friends
      bitmap(trioTitle).width
    }
    composeTestRule.runOnIdle {
      assertEquals(2, markers.size)
      val overflow = bitmap(overflowTitle)
      assertTrue(overflow.width > trioWidth)
      assertNotEquals(0, overflow.getPixel(overflow.width - 4, avatarCenterY))
      assertEquals(colors.take(3), avatarCenters.map { overflow.getPixel(it, avatarCenterY) })
      assertEquals(List(3) { Size(48, 48) }, requestedPhotoSizes.toList())
      assertEquals(Color.White.toArgb(), overflow.getPixel(1, avatarCenterY))
      darkTheme.value = true
    }
    composeTestRule.runOnIdle {
      assertEquals(
          darkColorScheme().outline.toArgb(),
          bitmap(overflowTitle).getPixel(1, avatarCenterY),
      )
      assertTrue(clickListener.onMarkerClick(marker(overflowTitle).marker))
      assertTrue(opened.isEmpty())
    }
    composeTestRule.onNodeWithText("Scanned by 4 friends").assertIsDisplayed()
    val preview =
        composeTestRule
            .onNode(hasText("Shared tower") and hasClickAction())
            .captureToImage()
            .asAndroidBitmap()
    val previewPixels = IntArray(preview.width * preview.height)
    preview.getPixels(previewPixels, 0, preview.width, 0, 0, preview.width, preview.height)
    val renderedColors = previewPixels.toSet()
    assertTrue(renderedColors.containsAll(colors.take(3)))
    assertTrue(colors.last() !in renderedColors)
    assertTrue(darkColorScheme().onPrimary.toArgb() in renderedColors)
    expandGroupPreview("Shared tower")
    val map = composeTestRule.onNodeWithTag(C.Tag.explore_map).getUnclippedBoundsInRoot()
    val card = composeTestRule.onNode(hasScrollAction()).getUnclippedBoundsInRoot()
    assertEquals((card.top - map.top).value, (map.bottom - card.bottom).value, 1f)
    val wishlist = composeTestRule.onNodeWithText("Wishlisted by Alice, Bob, Cora, Dora")
    fun assertWishlistAvatarPalette() {
      wishlist.performScrollTo().assertIsDisplayed()
      val scrollArea = composeTestRule.onNode(hasScrollAction())
      val cardBounds = scrollArea.getUnclippedBoundsInRoot()
      val labelBounds = wishlist.getUnclippedBoundsInRoot()
      val bitmap = scrollArea.captureToImage().asAndroidBitmap()
      val right = (labelBounds.left - cardBounds.left).value.toInt()
      val top = (labelBounds.top - cardBounds.top).value.toInt().coerceAtLeast(0)
      val bottom = (labelBounds.bottom - cardBounds.top).value.toInt().coerceAtMost(bitmap.height)
      val rowPixels = IntArray(right * (bottom - top))
      bitmap.getPixels(rowPixels, 0, right, 0, top, right, bottom - top)
      val artworkColors = rowPixels.toSet()
      assertTrue(artworkColors.containsAll(colors.take(3)))
      assertTrue(Color.White.toArgb() in artworkColors)
      assertTrue(WishlistAvatarBrand.toArgb() in artworkColors)
    }
    assertWishlistAvatarPalette()
    composeTestRule.runOnIdle { darkTheme.value = false }
    assertWishlistAvatarPalette()
    composeTestRule.onNodeWithText("Dora").performScrollTo().assertIsDisplayed()
    readFriendGuide(3)
    composeTestRule.onNodeWithText("Scanned by 4 friends").assertDoesNotExist()
    composeTestRule.runOnIdle { assertEquals(listOf("Dora" to monument.guideId), opened) }

    composeTestRule.onNodeWithTag("explore_filter_friends").performClick()
    val summary = composeTestRule.onNodeWithTag("explore_friend_summary")
    composeTestRule.onNodeWithText("1 shared monument").assertIsDisplayed()
    composeTestRule.onNodeWithText("4 friends").assertIsDisplayed()
    val summaryImage = summary.captureToImage().asAndroidBitmap()
    val summaryPixels = IntArray(summaryImage.width * summaryImage.height)
    summaryImage.getPixels(
        summaryPixels,
        0,
        summaryImage.width,
        0,
        0,
        summaryImage.width,
        summaryImage.height,
    )
    val summaryColors = summaryPixels.toSet()
    assertTrue(summaryColors.containsAll(colors.take(3)))
    assertTrue(colors.last() !in summaryColors)
  }

  @Test
  fun groupPreviewSurvivesAnchorChangeAndClosesWhenSharesAreRemoved() {
    val first = monument.copy(name = " Shared Tower ", wikidataId = "Q243")
    val second = first.copy(name = "shared tower", coordinates = Coordinates(48.85850, 2.29448))
    val alice = ExploreFriendMonuments("alice", null, listOf(first))
    val bob = ExploreFriendMonuments("bob", PublicProfile("bob", ""), listOf(second))
    val moved = second.copy(coordinates = Coordinates(48.85825, 2.29448))
    val movedBob = bob.copy(monuments = listOf(moved))
    val bridge =
        first.copy(
            name = "Old bridge",
            coordinates = Coordinates(48.85, 2.31),
            wikidataId = "Q183713",
        )
    val otherGroup =
        listOf("cora", "dora").map { owner -> ExploreFriendMonuments(owner, null, listOf(bridge)) }
    val shares = MutableStateFlow(otherGroup + listOf(alice, bob))
    val opened = mutableListOf<Pair<String, String>>()
    showExplore(monument, friendPins = shares) { owner, guide -> opened += owner to guide }
    composeTestRule.runOnIdle {
      assertTrue(clickListener.onMarkerClick(marker(" Shared Tower  (2 shared guides)").marker))
    }
    expandGroupPreview(" Shared Tower ")
    composeTestRule.onNodeWithText("Friend 1").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Friend 2").performScrollTo().assertIsDisplayed()
    composeTestRule
        .onNodeWithContentDescription("Minimize monument information")
        .performScrollTo()
        .performClick()
    composeTestRule.onNodeWithContentDescription("Close monument information").performClick()
    composeTestRule.onNodeWithText("Scanned by 2 friends").assertDoesNotExist()
    val namedAlice = alice.copy(profile = PublicProfile("alice", "Alice"))
    composeTestRule.runOnIdle {
      assertTrue(opened.isEmpty())
      assertTrue(clickListener.onMarkerClick(marker(" Shared Tower  (2 shared guides)").marker))
      shares.value = otherGroup + listOf(bob, namedAlice)
    }
    expandGroupPreview(first.name)
    composeTestRule.onNodeWithText("Alice").performScrollTo().assertIsDisplayed()
    composeTestRule.runOnIdle { shares.value = otherGroup + listOf(movedBob, namedAlice) }
    composeTestRule.runOnIdle {
      assertEquals(
          LatLng(moved.coordinates.latitude, moved.coordinates.longitude),
          marker("shared tower (2 shared guides)").position,
      )
    }
    composeTestRule.onNodeWithText("Alice").performScrollTo().assertIsDisplayed()
    composeTestRule.runOnIdle { shares.value = otherGroup + movedBob }
    composeTestRule.onNodeWithText("Scanned by 2 friends").assertDoesNotExist()
    composeTestRule.onNodeWithText("Alice").assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(
          setOf(monument.name, second.name, "Old bridge (2 shared guides)"),
          markers.map { it.title }.toSet(),
      )
      assertEquals(
          LatLng(moved.coordinates.latitude, moved.coordinates.longitude),
          marker(second.name).position,
      )
      assertTrue(clickListener.onMarkerClick(marker(second.name).marker))
    }
    composeTestRule.onNodeWithText("View guide").performClick()
    composeTestRule.runOnIdle { assertEquals(listOf("bob" to second.guideId), opened) }
  }

  @Test
  fun groupWithoutCustomMarkerStillOpensTheSelectedGuide() {
    ExploreBitmapDescriptorShadow.failDescriptorCreation = true
    val shared = monument.copy(name = "Shared tower", wikidataId = "Q243")
    val friends =
        listOf("Alice", "Bob").map { owner ->
          ExploreFriendMonuments(owner, PublicProfile(owner, owner), listOf(shared))
        }
    val opened = mutableListOf<Pair<String, String>>()
    showExplore(monument, friendPins = MutableStateFlow(friends)) { owner, guide ->
      opened += owner to guide
    }
    composeTestRule.runOnIdle {
      val group = marker("Shared tower (2 shared guides)")
      assertNull(group.icon)
      assertTrue(clickListener.onMarkerClick(group.marker))
    }
    expandGroupPreview(shared.name)
    composeTestRule.onNodeWithText("Bob").performScrollTo().assertIsDisplayed()
    readFriendGuide(1)
    composeTestRule.runOnIdle { assertEquals(listOf("Bob" to shared.guideId), opened) }
  }

  @Test
  fun missingAndUnreadableAvatarsDisplayAnInitialInBothThemes() {
    val imageLoadFailed = AtomicBoolean()
    val loader = mock<ImageLoader>()
    runBlocking {
      whenever(loader.execute(any())).thenAnswer { call ->
        ErrorResult(null, call.getArgument(0), IllegalArgumentException("Unrecognized image"))
            .also { imageLoadFailed.set(true) }
      }
    }
    Coil.setImageLoader(loader)
    val profiles =
        mapOf(
            "none" to PublicProfile("none", "Alice"),
            "empty" to PublicProfile("empty", "Alice", avatarBytes = byteArrayOf()),
            "corrupt" to PublicProfile("corrupt", "Alice", avatarBytes = byteArrayOf(1, 2, 3)),
            "unknown" to null,
        )
    val shares =
        MutableStateFlow(
            profiles.map { (owner, profile) ->
              ExploreFriendMonuments(
                  owner,
                  profile,
                  listOf(monument.copy(guideId = owner, name = owner)),
              )
            }
        )
    showExplore(monument, friendPins = shares)
    composeTestRule.waitUntil(5_000) { imageLoadFailed.get() }
    composeTestRule.runOnIdle {
      val initial = bitmap("none")
      assertHasInitial(initial)
      assertTrue(initial.sameAs(bitmap("empty")))
      assertTrue(initial.sameAs(bitmap("corrupt")))
      assertHasInitial(bitmap("unknown"))
      assertTrue(!initial.sameAs(bitmap("unknown")))
      darkTheme.value = true
    }
    composeTestRule.runOnIdle {
      val dark = bitmap("none")
      assertHasInitial(dark)
      assertEquals(darkColorScheme().outline.toArgb(), dark.getPixel(9, 28))
      assertTrue(dark.sameAs(bitmap("corrupt")))
    }
  }

  @Test
  fun avatarLoaderExceptionKeepsTheInitialAndPinNavigation() {
    val failure = IllegalStateException("Avatar loader unavailable")
    val loader = mock<ImageLoader>()
    runBlocking { whenever(loader.execute(any())).thenThrow(failure) }
    Coil.setImageLoader(loader)
    val profile = PublicProfile("alice", "Alice", avatarBytes = byteArrayOf(1))
    val shared = monument.copy(name = "Shared monument")
    val shares = MutableStateFlow(listOf(ExploreFriendMonuments("alice", profile, listOf(shared))))
    val opened = mutableListOf<Pair<String, String>>()
    showExplore(monument, friendPins = shares) { owner, guide -> opened += owner to guide }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      ShadowLog.getLogsForTag("ExploreMonumentMarker").any { it.throwable === failure }
    }

    composeTestRule.runOnIdle {
      assertHasInitial(bitmap(shared.name))
      assertTrue(clickListener.onMarkerClick(marker(shared.name).marker))
    }
    composeTestRule.onNodeWithText("View guide").performClick()
    composeTestRule.runOnIdle { assertEquals(listOf("alice" to shared.guideId), opened) }
  }

  @Test
  fun sharedPinRetainsNavigationWhenItsDescriptorCannotBeCreated() {
    ExploreBitmapDescriptorShadow.failDescriptorCreation = true
    val shared = monument.copy(name = "Shared monument")
    val shares = MutableStateFlow(listOf(ExploreFriendMonuments("alice", null, listOf(shared))))
    val opened = mutableListOf<Pair<String, String>>()
    showExplore(monument, friendPins = shares) { owner, guide -> opened += owner to guide }

    composeTestRule.runOnIdle {
      assertNull(marker(shared.name).icon)
      assertTrue(clickListener.onMarkerClick(marker(shared.name).marker))
    }
    composeTestRule.onNodeWithText("View guide").performClick()
    composeTestRule.runOnIdle { assertEquals(listOf("alice" to shared.guideId), opened) }
  }

  @Test
  fun removingSharedPinCancelsItsPendingAvatarRequest() {
    val started = CompletableDeferred<Unit>()
    val cancelled = CompletableDeferred<Unit>()
    val loader =
        ImageLoader.Builder(ApplicationProvider.getApplicationContext())
            .components {
              add(
                  object : Interceptor {
                    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                      started.complete(Unit)
                      try {
                        awaitCancellation()
                      } finally {
                        cancelled.complete(Unit)
                      }
                    }
                  }
              )
            }
            .build()
    Coil.setImageLoader(loader)
    val shared = monument.copy(name = "Shared monument")
    val profile = PublicProfile("alice", "Alice", avatarBytes = byteArrayOf(1))
    val shares = MutableStateFlow(listOf(ExploreFriendMonuments("alice", profile, listOf(shared))))
    showExplore(monument, friendPins = shares)
    composeTestRule.waitUntil(5_000) { started.isCompleted }
    composeTestRule.runOnIdle {
      assertHasInitial(bitmap(shared.name))
      shares.value = emptyList()
    }
    composeTestRule.waitUntil(5_000) { cancelled.isCompleted }

    composeTestRule.runOnIdle { assertEquals(listOf(monument.name), markers.map { it.title }) }
  }

  @Test
  fun wishlistAddShowsSavedAtOnceAndAFailureCanBeRetriedFromEitherLayout() {
    val shared = monument.copy(guideId = "alice-guide", name = "Shared tower")
    val alice = PublicProfile("alice", "Alice")
    val shares = MutableStateFlow(listOf(ExploreFriendMonuments(alice.uid, alice, listOf(shared))))
    val key = ExploreSharedPin("alice", shared).wishlistKey()
    val failedKey = WishlistMonumentKey.fromCoordinates(Coordinates(46.0, 7.0))
    val waitingKey = WishlistMonumentKey.fromCoordinates(Coordinates(47.0, 8.0))
    // Another monument's failure is not shown here, and its waiting write does not block this one.
    val write =
        MutableStateFlow(
            mapOf(
                failedKey to ExploreWishlistWriteStatus.FAILED,
                waitingKey to ExploreWishlistWriteStatus.PENDING,
            )
        )
    val viewModel = mock<ExploreViewModel>()
    showExplore(
        monument,
        friendPins = shares,
        wishlistWrites = write,
        wishlistStatus = ExploreWishlistStatus.NOT_SAVED,
        viewModel = viewModel,
    )
    tapMarker(shared.name)

    composeTestRule.onNodeWithText("Scanned by Alice").assertIsDisplayed()
    val error = composeTestRule.onNodeWithText("Could not add to your wishlist. Try again.")
    error.assertDoesNotExist()
    val bookmark = composeTestRule.onNodeWithContentDescription("Add to wishlist")
    bookmark.assertIsEnabled().performClick()
    val pin = ExploreSharedPin(alice.uid, shared)
    verify(viewModel).addToWishlist(pin)

    // While the server has not answered, as offline, the monument already shows as saved.
    composeTestRule.runOnIdle { write.value += key to ExploreWishlistWriteStatus.PENDING }
    composeTestRule.onNodeWithContentDescription("On your wishlist").assertIsNotEnabled()
    error.assertDoesNotExist()
    composeTestRule.runOnIdle { write.value += key to ExploreWishlistWriteStatus.FAILED }
    error.assertIsDisplayed()
    expandGroupPreview(shared.name)
    error.performScrollTo().assertIsDisplayed()
    composeTestRule
        .onNodeWithText("Add to wishlist")
        .performScrollTo()
        .assertIsEnabled()
        .performClick()
    verify(viewModel, times(2)).addToWishlist(pin)

    composeTestRule.runOnIdle { write.value += key to ExploreWishlistWriteStatus.SAVED }
    composeTestRule.onNodeWithText("On your wishlist").performScrollTo().assertIsNotEnabled()
    error.assertDoesNotExist()
    composeTestRule
        .onNodeWithContentDescription("Minimize monument information")
        .performScrollTo()
        .performClick()
    composeTestRule.onNodeWithContentDescription("On your wishlist").assertIsNotEnabled()
  }

  @Test
  fun failedWishlistCheckCanBeRetriedInBothPreviewLayouts() {
    val shared = monument.copy(guideId = "shared", name = "Shared tower")
    val shares = MutableStateFlow(listOf(ExploreFriendMonuments("alice", null, listOf(shared))))
    val viewModel = mock<ExploreViewModel>()
    val key = ExploreSharedPin("alice", shared).wishlistKey()
    showExplore(monument, friendPins = shares, viewModel = viewModel)
    runBlocking {
      whenever(viewModel.checkWishlist(eq(key), any()))
          .thenReturn(
              ExploreWishlistStatus.CHECK_FAILED,
              ExploreWishlistStatus.CHECK_FAILED,
              ExploreWishlistStatus.NOT_SAVED,
          )
    }
    tapMarker(shared.name)

    val lookupError = composeTestRule.onNodeWithText("Could not check your wishlist.")
    val retry = composeTestRule.onNodeWithText("Retry")
    lookupError.assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Add to wishlist").assertIsNotEnabled()
    retry.performClick()
    composeTestRule.runOnIdle {
      runBlocking { verify(viewModel, times(2)).checkWishlist(eq(key), any()) }
    }

    expandGroupPreview(shared.name)
    lookupError.performScrollTo().assertIsDisplayed()
    val add = composeTestRule.onNodeWithText("Add to wishlist")
    add.performScrollTo().assertIsNotEnabled()
    retry.performScrollTo().performClick()

    lookupError.assertDoesNotExist()
    retry.assertDoesNotExist()
    add.performScrollTo().assertIsEnabled()
    composeTestRule.runOnIdle {
      runBlocking { verify(viewModel, times(3)).checkWishlist(eq(key), any()) }
    }
    verify(viewModel, never()).addToWishlist(any())
  }

  @Test
  fun expandedPreviewShowsCoarseCityAndRelativeDatesAndOpensPrimaryGuide() {
    ExploreGeocoderShadow.address =
        Address(Locale.ENGLISH).apply {
          locality = "Paris"
          countryName = "France"
          thoroughfare = "Private street"
        }
    val tower = monument.copy(guideId = "first", name = "Shared tower", wikidataId = "Q243")
    val owners = listOf("Alice", "Bob", "Cora", "Dora", "Eve")
    val today = LocalDate.now()
    val dates =
        listOf(
            today.minusDays(1),
            today.minusWeeks(1),
            today.minusMonths(1),
            today.minusYears(1),
            null,
        )
    val shares =
        MutableStateFlow(
            owners.zip(dates).map { (name, date) ->
              val scan = tower.copy(guideId = name.lowercase(Locale.ROOT))
              val timestamp =
                  date?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
              ExploreFriendMonuments(
                  name,
                  PublicProfile(name, name),
                  listOf(scan),
                  timestamp?.let { mapOf(scan.guideId to it) }.orEmpty(),
              )
            }
        )
    val opened = mutableListOf<Pair<String, String>>()
    showExplore(
        monument,
        friendPins = shares,
        wishlistingFriends = listOf(PublicProfile("zoe", "Zoe")),
        wishlistStatus = ExploreWishlistStatus.SAVED,
    ) { owner, guide ->
      opened += owner to guide
    }
    tapMarker("Shared tower (5 shared guides)")
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithText("Paris, France").fetchSemanticsNodes().isNotEmpty()
    }
    assertEquals(coordinates.coarsened(), ExploreGeocoderShadow.requested)
    composeTestRule.onNodeWithText("Private street", substring = true).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(C.Tag.explore_monument_photo_placeholder, useUnmergedTree = true)
        .assertIsDisplayed()
    expandGroupPreview(tower.name)
    listOf("yesterday", "last week", "last month", "last year", "Eve").forEach { label ->
      composeTestRule.onNodeWithText(label, ignoreCase = true).performScrollTo().assertIsDisplayed()
    }
    composeTestRule.onNodeWithText("Wishlisted by Zoe").performScrollTo().assertIsDisplayed()
    composeTestRule
        .onNodeWithText("A friend's scan can't join your collection.", substring = true)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("On your wishlist").performScrollTo().assertIsNotEnabled()
    composeTestRule.onNodeWithText("View guide").performScrollTo().performClick()
    composeTestRule.runOnIdle { assertEquals(listOf("Alice" to "alice"), opened) }
  }

  @Test
  fun previewWithMissingProfileAndFailedGeocoderKeepsGuideAvailable() {
    ExploreGeocoderShadow.failure = IOException("Reverse geocoder unavailable")
    val shared = monument.copy(guideId = "shared", name = "Shared tower")
    val shares = MutableStateFlow(listOf(ExploreFriendMonuments("alice", null, listOf(shared))))
    val opened = mutableListOf<Pair<String, String>>()
    showExplore(monument, friendPins = shares) { owner, guide -> opened += owner to guide }
    tapMarker(shared.name)
    composeTestRule.onNodeWithText("Scanned by Friend 1").assertIsDisplayed()
    composeTestRule.waitUntil(5_000) { ExploreGeocoderShadow.requested != null }
    composeTestRule.onNodeWithText("Location unavailable").assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Add to wishlist").assertIsNotEnabled()
    composeTestRule.onNodeWithText("View guide").performClick()
    composeTestRule.runOnIdle { assertEquals(listOf("alice" to "shared"), opened) }
  }

  @Test
  fun previewDisplaysCountryWhenGeocoderHasNoCity() {
    ExploreGeocoderShadow.address = Address(Locale.ENGLISH).apply { countryName = "France" }
    val shared = monument.copy(guideId = "shared", name = "Shared tower")
    val shares = MutableStateFlow(listOf(ExploreFriendMonuments("alice", null, listOf(shared))))
    showExplore(monument, friendPins = shares)
    tapMarker(shared.name)
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithText("France").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("France").assertIsDisplayed()
  }

  @Test
  fun groupedPreviewUsesAnAvailablePhotoWithoutChangingGuideOwnership() {
    val primary = monument.copy(guideId = "first", name = "Shared tower", wikidataId = "Q243")
    val photo = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
    photo.eraseColor(0xff238f67.toInt())
    val bytes =
        ByteArrayOutputStream()
            .apply { photo.compress(Bitmap.CompressFormat.PNG, 100, this) }
            .toByteArray()
    val secondary = primary.copy(guideId = "second", photoBytes = bytes)
    val shares =
        MutableStateFlow(
            listOf(
                ExploreFriendMonuments("alice", PublicProfile("alice", "Alice"), listOf(primary)),
                ExploreFriendMonuments("bob", PublicProfile("bob", "Bob"), listOf(secondary)),
            )
        )
    val opened = mutableListOf<Pair<String, String>>()
    showExplore(monument, friendPins = shares) { owner, guide -> opened += owner to guide }

    tapMarker("Shared tower (2 shared guides)")
    val thumbnail =
        composeTestRule.onNodeWithTag(C.Tag.explore_monument_photo, useUnmergedTree = true)
    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(C.Tag.explore_monument_photo_loading, useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isEmpty()
    }
    thumbnail.assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.explore_monument_photo_error, useUnmergedTree = true)
        .assertDoesNotExist()
    composeTestRule.onNodeWithText("View guide").performClick()
    composeTestRule.runOnIdle { assertEquals(listOf("alice" to primary.guideId), opened) }
  }

  @Test
  fun unavailableGeocoderDoesNotRequestAddress() = runBlocking {
    ExploreGeocoderShadow.present = false

    assertNull(resolveMonumentLocality(ApplicationProvider.getApplicationContext(), coordinates))
    assertNull(ExploreGeocoderShadow.requested)
  }

  @Test
  fun geocoderRejectingAValidRequestReturnsNoLocality() = runBlocking {
    ExploreGeocoderShadow.failure = IllegalArgumentException("Unsupported address request")

    assertNull(resolveMonumentLocality(ApplicationProvider.getApplicationContext(), coordinates))
    assertEquals(coordinates.coarsened(), ExploreGeocoderShadow.requested)
  }

  private fun tapMarker(title: String) {
    composeTestRule.runOnIdle { assertTrue(clickListener.onMarkerClick(marker(title).marker)) }
  }

  private fun expandGroupPreview(name: String) {
    composeTestRule.onNode(hasText(name) and hasClickAction()).performClick()
  }

  private fun readFriendGuide(index: Int) {
    composeTestRule.onAllNodesWithText("Read their guide")[index].performScrollTo().performClick()
  }

  @Test
  @Config(qualifiers = "w480dp-h800dp")
  fun filtersSplitMixedStacksAndKeepLocationAndTheSharedSummary() {
    grantAndroidLocation()
    val shared =
        monument.copy(
            guideId = "shared",
            name = "Shared tower",
            coordinates = Coordinates(48.8582, 2.29448),
            wikidataId = "Q243",
        )
    val bridge = shared.copy(guideId = "bridge", name = "Shared bridge", wikidataId = "Q122")
    val alice = ExploreFriendMonuments("alice", PublicProfile("alice", "Alice"), listOf(shared))
    val bob = ExploreFriendMonuments("bob", PublicProfile("bob", "Bob"), listOf(shared, bridge))
    val shares = MutableStateFlow(listOf(alice, bob))
    val yesterday = LocalDate.now().minusDays(1).atStartOfDay(ZoneId.systemDefault())
    val personal =
        monument.copy(
            wikidataId = shared.wikidataId,
            scanDate = yesterday.toInstant().toEpochMilli(),
        )
    val openedPersonal = mutableListOf<String>()
    showExplore(
        personal,
        profileName = "Zoe",
        onPersonalMonumentClick = { openedPersonal += it },
        friendPins = shares,
        wishlistItems =
            listOf(
                WishlistItem(
                    monumentKey = nearbyTower.id,
                    sourceOwnerUid = alice.ownerUid,
                    sourceGuideId = shared.guideId,
                    monumentName = shared.name,
                    addedAt = 0L,
                    location = shared.coordinates,
                )
            ),
        nearby = MutableStateFlow(NearbyLandmarksState.Loaded(listOf(nearbyTower, nearbyMuseum))),
    )
    val summary = composeTestRule.onNodeWithTag("explore_friend_summary")
    val everyone = composeTestRule.onNodeWithTag("explore_friend_everyone")
    summary.assertDoesNotExist()
    val stackTitle = personal.name + " (3 guides)"
    composeTestRule.runOnIdle {
      assertEquals(
          setOf(stackTitle, bridge.name, nearbyMuseum.name),
          markers.map { it.title }.toSet(),
      )
      assertEquals(
          LatLng(personal.coordinates.latitude, personal.coordinates.longitude),
          marker(stackTitle).position,
      )
      assertNotNull(marker(stackTitle).icon)
    }
    composeTestRule
        .onNodeWithTag("explore_filter_wishlist")
        .performScrollTo()
        .performClick()
        .assertIsSelected()
    composeTestRule.runOnIdle {
      val wishedStack = markers.single()
      assertEquals(stackTitle, wishedStack.title)
      assertEquals(
          LatLng(personal.coordinates.latitude, personal.coordinates.longitude),
          wishedStack.position,
      )
      assertNotNull(wishedStack.icon)
      assertEquals(3f, wishedStack.zIndex)
    }
    composeTestRule
        .onNodeWithTag("explore_filter_all")
        .performScrollTo()
        .performClick()
        .assertIsSelected()
    tapMarker(stackTitle)
    composeTestRule.onNodeWithText("Scanned by you and 2 friends").assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertNull(marker(stackTitle).icon)
      assertEquals(4f, marker(stackTitle).zIndex)
    }
    expandGroupPreview(personal.name)
    val expandedStackBounds = composeTestRule.onNode(hasScrollAction()).getUnclippedBoundsInRoot()
    composeTestRule.onNodeWithText("You").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("yesterday").performScrollTo().assertIsDisplayed()
    composeTestRule.onNode(hasText("Z") and hasAnyAncestor(hasScrollAction())).assertIsDisplayed()
    composeTestRule.onNodeWithText("Alice").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("View guide").performScrollTo().performClick()
    composeTestRule.runOnIdle {
      assertEquals(listOf(personal.guideId), openedPersonal)
      assertNotNull(marker(stackTitle).icon)
      assertEquals(3f, marker(stackTitle).zIndex)
    }
    tapMarker(nearbyMuseum.name)
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_preview).assertIsDisplayed()
    composeTestRule.onNodeWithTag("explore_filter_mine").performClick().assertIsSelected()
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_preview).assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(listOf(monument.name), markers.map { it.title })
      verify(ExploreMapViewShadow.map, never()).isMyLocationEnabled = false
    }

    tapMarker(personal.name)
    expandGroupPreview(personal.name)
    assertEquals(
        expandedStackBounds,
        composeTestRule.onNode(hasScrollAction()).getUnclippedBoundsInRoot(),
    )
    composeTestRule.onNodeWithContentDescription("Minimize monument information").performClick()
    composeTestRule.onNodeWithContentDescription("Close monument information").performClick()

    composeTestRule.onNodeWithTag("explore_filter_friends").performClick().assertIsSelected()
    composeTestRule.onNodeWithTag("explore_filter_mine").performClick().assertIsNotSelected()
    everyone.assertIsSelected()
    summary.assertIsDisplayed()
    composeTestRule.onNodeWithText("2 shared monuments").assertIsDisplayed()
    composeTestRule.onNodeWithText("2 friends").assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(
          setOf("Shared tower (2 shared guides)", bridge.name),
          markers.map { it.title }.toSet(),
      )
    }
    val aliceChip = composeTestRule.onNodeWithTag("explore_filter_friend_alice")
    val bobChip = composeTestRule.onNodeWithTag("explore_filter_friend_bob")
    aliceChip.performClick().assertIsSelected()
    composeTestRule.onNodeWithText("1 shared monument").assertIsDisplayed()
    composeTestRule.onNodeWithText("1 friend").assertIsDisplayed()
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule
        .onNodeWithContentDescription(context.getString(R.string.explore_hide_friends_card))
        .performClick()
    summary.assertDoesNotExist()
    aliceChip.assertIsSelected()
    composeTestRule.runOnIdle { assertEquals(listOf(shared.name), markers.map { it.title }) }
    composeTestRule
        .onNodeWithText(context.getString(R.string.explore_show_friends_card))
        .performClick()
    summary.assertIsDisplayed()
    composeTestRule.onNodeWithText("1 friend").assertIsDisplayed()
    bobChip.performClick().assertIsSelected()
    aliceChip.assertIsSelected()
    everyone.assertIsNotSelected()
    composeTestRule.onNodeWithText("2 friends").assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(
          setOf("Shared tower (2 shared guides)", bridge.name),
          markers.map { it.title }.toSet(),
      )
    }
    aliceChip.performClick().assertIsNotSelected()
    bobChip.assertIsSelected()
    composeTestRule.onNodeWithText("1 friend").assertIsDisplayed()
    everyone.performClick().assertIsSelected()
    aliceChip.assertIsNotSelected()
    bobChip.assertIsNotSelected()
    composeTestRule.onNodeWithText("2 friends").assertIsDisplayed()

    bobChip.performClick().assertIsSelected()
    composeTestRule.runOnIdle { shares.value = listOf(alice) }
    everyone.assertIsSelected()
    composeTestRule.onNodeWithTag("explore_filter_friend_bob").assertDoesNotExist()
    composeTestRule.runOnIdle { shares.value = emptyList() }
    composeTestRule.onNodeWithText("0 shared monuments").assertIsDisplayed()
    composeTestRule.onNodeWithTag("explore_filter_empty").assertIsDisplayed()

    composeTestRule.onNodeWithTag("explore_filter_all").performClick().assertIsSelected()
    for (category in listOf("all", "mine", "friends", "nearby", "wishlist")) {
      composeTestRule
          .onNodeWithTag("explore_filter_icon_$category", useUnmergedTree = true)
          .assertExists()
    }
    summary.assertDoesNotExist()
    everyone.assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(setOf(monument.name, nearbyMuseum.name), markers.map { it.title }.toSet())
    }

    composeTestRule
        .onNodeWithTag("explore_filter_wishlist")
        .performScrollTo()
        .performClick()
        .assertIsSelected()
    composeTestRule.runOnIdle {
      val wished = markers.single()
      assertEquals(personal.name, wished.title)
      assertNotNull(wished.icon)
      assertEquals(3f, wished.zIndex)
    }
    tapMarker(personal.name)
    composeTestRule.onNodeWithText(personal.name).assertIsDisplayed()
    composeTestRule.runOnIdle { assertEquals(4f, marker(personal.name).zIndex) }
    composeTestRule.onNodeWithContentDescription("Close monument information").performClick()
    composeTestRule.runOnIdle {
      assertNotNull(marker(personal.name).icon)
      assertEquals(3f, marker(personal.name).zIndex)
    }
  }

  @Test
  @Config(qualifiers = "w480dp-h900dp")
  fun nearbyRowFallsBackToCollectedWhenAnUnnamedScannerDisappears() {
    grantAndroidLocation()
    val tower = monument.copy(wikidataId = nearbyTower.id)
    val scanner = ExploreFriendMonuments("alice", PublicProfile("alice", "   "), listOf(tower))
    val friends = MutableStateFlow(listOf(scanner))
    showExplore(
        tower,
        friendPins = friends,
        nearby = MutableStateFlow(NearbyLandmarksState.Loaded(listOf(nearbyTower))),
    )
    composeTestRule.onNodeWithTag("explore_filter_nearby").performClick()
    val row = hasText(nearbyTower.name) and hasClickAction()
    composeTestRule.onNode(row and hasText("Scanned by Friend")).assertIsDisplayed()

    composeTestRule.runOnIdle { friends.value = emptyList() }
    composeTestRule.onNode(row and hasText("In your collection")).assertIsDisplayed()
    composeTestRule.onNodeWithText("Scanned by Friend").assertDoesNotExist()
  }

  @Test
  @Config(qualifiers = "w480dp-h900dp")
  fun cancelledDragRestoresSingleNearbyRowAndKeepsHeaderClickable() {
    grantAndroidLocation()
    showExplore(
        monument,
        nearby = MutableStateFlow(NearbyLandmarksState.Loaded(listOf(nearbyTower))),
    )
    composeTestRule.onNodeWithTag("explore_filter_nearby").performClick()
    val sheet = composeTestRule.onNodeWithTag(C.Tag.explore_nearby_sheet)
    val original = sheet.getUnclippedBoundsInRoot()
    val header = composeTestRule.onNodeWithText("Near you")
    header.performTouchInput {
      down(center)
      moveBy(Offset(0f, -96.dp.toPx()))
      cancel()
    }
    assertEquals(original, sheet.getUnclippedBoundsInRoot())
    composeTestRule.onNodeWithText(nearbyTower.name).assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Expand Nearby recommendations").performClick()
    composeTestRule
        .onNodeWithContentDescription("Return to compact Nearby recommendations")
        .assertIsDisplayed()
  }

  @Test
  fun idleNearbyShowsLoadingOnlyUntilRowsAreAvailable() {
    fun feedback(empty: Boolean) =
        nearbyFeedback(
            state = NearbyLandmarksState.Idle,
            permissionGranted = true,
            locationLoading = false,
            location = coordinates,
            isOnline = true,
            refreshing = false,
            empty = empty,
        )
    assertEquals(NearbyFeedback.LOADING, feedback(empty = true))
    assertEquals(null, feedback(empty = false))
  }

  @Test
  @Config(qualifiers = "w480dp-h900dp")
  fun nearbyRowsFollowShareUpdatesAndKeepSecondaryPersonalStatuses() {
    grantAndroidLocation()
    val tower = monument.copy(wikidataId = nearbyTower.id)
    val museum =
        ExploreMonument(
            "museum",
            nearbyMuseum.name,
            nearbyMuseum.coordinates,
            wikidataId = nearbyMuseum.id,
        )
    val alice = ExploreFriendMonuments("alice", PublicProfile("alice", "Alice"), listOf(tower))
    val sender =
        ExploreFriendMonuments(
            "bob",
            PublicProfile("bob", "Bob"),
            listOf(museum),
            directShareIds = setOf(museum.guideId),
        )
    val unknown = ExploreFriendMonuments("cora", null, listOf(tower))
    val friends = MutableStateFlow(listOf(alice, sender, unknown))
    val wish = WishlistItem(nearbyMuseum.id, sender.ownerUid, museum.guideId, museum.name, 0)
    showExplore(
        tower,
        friendPins = friends,
        wishlistItems = listOf(wish),
        favorite = true,
        nearby = MutableStateFlow(NearbyLandmarksState.Loaded(listOf(nearbyTower, nearbyMuseum))),
    )
    composeTestRule.onNodeWithTag("explore_filter_nearby").performClick()

    val towerRow = hasText(nearbyTower.name) and hasClickAction()
    val museumRow = hasText(nearbyMuseum.name) and hasClickAction()
    val liked = "Liked · in your collection"
    val saved = "On your wishlist"
    composeTestRule
        .onNode(
            towerRow and hasText("Scanned by Alice and 1 friend") and hasContentDescription(liked)
        )
        .assertIsDisplayed()
    composeTestRule
        .onNode(museumRow and hasText("Shared with you by Bob") and hasContentDescription(saved))
        .assertIsDisplayed()

    composeTestRule.runOnIdle { friends.value = listOf(unknown) }
    composeTestRule.onNode(towerRow and hasText("Scanned by Friend")).assertIsDisplayed()
    composeTestRule.onNode(museumRow and hasText(saved)).assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription(saved).assertDoesNotExist()

    composeTestRule.runOnIdle { friends.value = emptyList() }
    composeTestRule.onNode(towerRow and hasText(liked)).assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription(liked).assertDoesNotExist()
  }

  @Test
  @Config(qualifiers = "w480dp-h800dp")
  fun nearbyRetryRefreshesOnceAndDisappearsWhileLoadingOrOffline() {
    grantAndroidLocation()
    val viewModel = mock<ExploreViewModel>()
    val online = mutableStateOf(true)
    val nearby =
        MutableStateFlow<NearbyLandmarksState>(
            NearbyLandmarksState.Failed(NearbyLandmarksFailure.NETWORK)
        )
    showExplore(monument, viewModel = viewModel, nearby = nearby, isOnline = { online.value })
    composeTestRule.onNodeWithTag("explore_filter_nearby").performClick()
    val retry = composeTestRule.onNodeWithTag(C.Tag.explore_nearby_retry)
    val refresh = composeTestRule.onNodeWithTag(C.Tag.explore_nearby_refresh)
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule
        .onNodeWithText(context.getString(R.string.explore_nearby_network_error))
        .assertIsDisplayed()
    retry.assertTextEquals(context.getString(R.string.explore_nearby_retry)).performClick()
    composeTestRule.runOnIdle { nearby.value = NearbyLandmarksState.Loading }
    retry.assertDoesNotExist()
    refresh.assertIsNotEnabled()
    composeTestRule
        .onNodeWithTag(C.Tag.explore_nearby_loading, useUnmergedTree = true)
        .assertIsDisplayed()

    composeTestRule.runOnIdle {
      nearby.value = NearbyLandmarksState.Failed(NearbyLandmarksFailure.SERVICE)
    }
    retry.assertIsDisplayed()
    composeTestRule.runOnIdle { online.value = false }
    retry.assertDoesNotExist()
    refresh.assertIsNotEnabled()
    composeTestRule
        .onNodeWithText(context.getString(R.string.explore_nearby_offline))
        .assertIsDisplayed()
    composeTestRule.runOnIdle { online.value = true }
    retry.assertIsEnabled()
    verify(viewModel).refreshNearbyLandmarks()
  }

  @Test
  @Config(qualifiers = "w480dp-h800dp")
  fun releasingNearbyHeaderSettlesBothWaysAndExpandedListReachesLastMarker() {
    grantAndroidLocation()
    val landmarks =
        (1..18).map { index ->
          NearbyLandmark(
              "Q$index",
              "Landmark $index",
              coordinates.copy(latitude = coordinates.latitude + index * 0.0005),
          )
        }
    val viewModel = mock<ExploreViewModel>()
    showExplore(
        monument,
        viewModel = viewModel,
        nearby = MutableStateFlow(NearbyLandmarksState.Loaded(landmarks.reversed())),
    )
    val filter = composeTestRule.onNodeWithTag("explore_filter_nearby")
    filter.performClick()
    val sheet = composeTestRule.onNodeWithTag(C.Tag.explore_nearby_sheet)
    val compact = sheet.getUnclippedBoundsInRoot()
    val fourth = composeTestRule.onNodeWithText(landmarks[3].name)
    fourth.assertDoesNotExist()
    fun dragHeader(distance: Int) {
      composeTestRule.onNodeWithText("Near you").performTouchInput {
        down(center)
        moveBy(Offset(0f, distance.dp.toPx()))
        up()
      }
    }
    // Pulling down on the compact card must not toggle it open.
    dragHeader(96)
    assertEquals(compact, sheet.getUnclippedBoundsInRoot())
    fourth.assertDoesNotExist()
    dragHeader(-96)
    fourth.assertIsDisplayed()
    val expanded = sheet.getUnclippedBoundsInRoot()
    assertEquals(compact.bottom, expanded.bottom)
    assertTrue(expanded.top >= filter.getUnclippedBoundsInRoot().bottom)
    dragHeader(96)
    assertEquals(compact, sheet.getUnclippedBoundsInRoot())
    fourth.assertDoesNotExist()
    filter.assertIsSelected()
    verify(viewModel, never()).refreshNearbyLandmarks()

    dragHeader(-96)
    // Item zero is the header. The final recommendation is outside the initial viewport.
    composeTestRule
        .onNode(hasScrollAction() and hasAnyAncestor(hasTestTag(C.Tag.explore_nearby_sheet)))
        .performScrollToIndex(landmarks.size)
    composeTestRule.onNodeWithText(landmarks.last().name).assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_preview).assertIsDisplayed()
    composeTestRule.runOnIdle { assertEquals(4f, marker(landmarks.last().name).zIndex) }
  }

  @Test
  @Config(qualifiers = "w480dp-h900dp")
  fun nearbySheetSortsByDistanceAndKeepsResultsThroughRefreshAndOfflineFailure() {
    grantAndroidLocation()
    val nearby =
        MutableStateFlow<NearbyLandmarksState>(
            NearbyLandmarksState.Loaded(
                listOf(
                    nearbyMuseum,
                    nearbyTower,
                    NearbyLandmark("Q100", "Third", Coordinates(48.87, 2.30)),
                    NearbyLandmark("Q101", "Fourth", Coordinates(48.88, 2.30)),
                )
            )
        )
    val position = MutableStateFlow<Coordinates?>(coordinates)
    val online = mutableStateOf(true)
    val refreshing = MutableStateFlow(false)
    val viewModel = mock<ExploreViewModel>()
    showExplore(
        monument.copy(wikidataId = nearbyTower.id),
        viewModel = viewModel,
        nearby = nearby,
        nearbyPosition = position,
        isOnline = { online.value },
        refreshing = refreshing,
        collectedWikidataIds = setOf(nearbyTower.id),
    )
    composeTestRule.onNodeWithTag("explore_filter_nearby").performClick().assertIsSelected()
    val sheet = composeTestRule.onNodeWithTag(C.Tag.explore_nearby_sheet)
    val refresh = composeTestRule.onNodeWithTag(C.Tag.explore_nearby_refresh)
    val near = composeTestRule.onNodeWithText(nearbyTower.name)
    val far = composeTestRule.onNodeWithText(nearbyMuseum.name)
    sheet.assertIsDisplayed()
    composeTestRule.onNodeWithText("Fourth").assertDoesNotExist()
    val compactBounds = sheet.getUnclippedBoundsInRoot()
    val context = ApplicationProvider.getApplicationContext<Context>()
    val handle =
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.explore_expand_nearby_card)
        )
    handle.performTouchInput {
      down(center)
      moveBy(Offset(0f, -32.dp.toPx()))
    }
    val draggingBounds = sheet.getUnclippedBoundsInRoot()
    assertTrue(draggingBounds.top < compactBounds.top)
    assertEquals(compactBounds.bottom, draggingBounds.bottom)
    handle.performTouchInput { cancel() }
    assertEquals(compactBounds, sheet.getUnclippedBoundsInRoot())
    handle.performClick()
    val expandedBounds = sheet.getUnclippedBoundsInRoot()
    assertTrue(expandedBounds.top < draggingBounds.top)
    assertTrue(expandedBounds.top < compactBounds.top)
    val compactHeight = compactBounds.bottom - compactBounds.top
    val expandedHeight = expandedBounds.bottom - expandedBounds.top
    assertTrue(expandedHeight >= compactHeight + 48.dp)
    assertEquals(compactBounds.bottom, expandedBounds.bottom)
    composeTestRule.onNodeWithText("Fourth").assertIsDisplayed()
    near.assertIsDisplayed()
    far.assertIsDisplayed()
    val map = ExploreMapViewShadow.map
    val moveListener = argumentCaptor<GoogleMap.OnCameraMoveListener>()
    verify(map).setOnCameraMoveListener(moveListener.capture())
    composeTestRule.runOnIdle {
      whenever(map.cameraPosition)
          .thenReturn(
              CameraPosition.fromLatLngZoom(
                  LatLng(coordinates.latitude, coordinates.longitude),
                  EXPLORE_WORLD_ZOOM,
              )
          )
      moveListener.lastValue.onCameraMove()
    }
    composeTestRule.runOnIdle { assertTrue(markers.isEmpty()) }
    far.performClick()
    sheet.assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_preview).assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(4f, marker(nearbyMuseum.name).zIndex)
      whenever(map.cameraPosition)
          .thenReturn(
              CameraPosition.fromLatLngZoom(
                  marker(nearbyMuseum.name).position,
                  EXPLORE_NEARBY_MIN_ZOOM,
              )
          )
      moveListener.lastValue.onCameraMove()
    }
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_close).performClick()
    assertEquals(expandedBounds, sheet.getUnclippedBoundsInRoot())
    val collapse =
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.explore_compact_nearby_card)
        )
    collapse.performTouchInput {
      down(center)
      moveBy(Offset(0f, 32.dp.toPx()))
    }
    val shrinking = sheet.getUnclippedBoundsInRoot()
    assertTrue(shrinking.top > expandedBounds.top && shrinking.top < compactBounds.top)
    assertEquals(expandedBounds.bottom, shrinking.bottom)
    collapse.performTouchInput { cancel() }
    assertEquals(expandedBounds, sheet.getUnclippedBoundsInRoot())
    collapse.performClick()
    assertEquals(compactBounds, sheet.getUnclippedBoundsInRoot())
    composeTestRule.onNodeWithText("4 monuments within 2 km").assertIsDisplayed()
    assertTrue(near.getUnclippedBoundsInRoot().top < far.getUnclippedBoundsInRoot().top)
    val collected = composeTestRule.onNodeWithText("In your collection", useUnmergedTree = true)
    val nearbyName = composeTestRule.onNodeWithText(nearbyTower.name, useUnmergedTree = true)
    assertTrue(
        collected.getUnclippedBoundsInRoot().top >= nearbyName.getUnclippedBoundsInRoot().bottom
    )
    composeTestRule
        .onAllNodesWithText("New to discover")
        .assertCountEquals(2)[0]
        .assertIsDisplayed()
    refresh.assertIsEnabled().performClick()
    composeTestRule.runOnIdle { verify(viewModel).refreshNearbyLandmarks() }
    val nearTopBeforeRefresh = near.getUnclippedBoundsInRoot().top
    composeTestRule.runOnIdle { refreshing.value = true }
    refresh.assertIsNotEnabled()
    near.assertIsDisplayed()
    // A refresh over a visible list keeps the one-line message: no big loader pushes it down.
    composeTestRule
        .onAllNodesWithTag(C.Tag.explore_nearby_loading, useUnmergedTree = true)
        .assertCountEquals(0)
    composeTestRule
        .onNodeWithText(
            ApplicationProvider.getApplicationContext<Context>()
                .getString(R.string.explore_nearby_loading)
        )
        .assertIsDisplayed()
    assertTrue(near.getUnclippedBoundsInRoot().top - nearTopBeforeRefresh < 40.dp)
    composeTestRule.runOnIdle {
      refreshing.value = false
      nearby.value =
          NearbyLandmarksState.Failed(
              NearbyLandmarksFailure.SERVICE,
              listOf(nearbyTower, nearbyMuseum),
          )
    }
    refresh.assertIsEnabled()
    near.assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.explore_nearby_service_error))
        .assertIsDisplayed()
    composeTestRule.runOnIdle {
      nearby.value =
          NearbyLandmarksState.Failed(
              NearbyLandmarksFailure.NETWORK,
              listOf(nearbyTower, nearbyMuseum),
          )
    }
    composeTestRule
        .onNodeWithText(context.getString(R.string.explore_nearby_network_error))
        .assertIsDisplayed()
    composeTestRule.runOnIdle {
      online.value = false
      position.value = nearbyMuseum.coordinates
    }
    refresh.assertIsNotEnabled()
    assertTrue(far.getUnclippedBoundsInRoot().top < near.getUnclippedBoundsInRoot().top)
    near.performClick()
    sheet.assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_preview).assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(4f, marker(nearbyTower.name).zIndex)
      assertEquals(0f, marker(nearbyMuseum.name).zIndex)
    }
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_close).performClick()
    sheet.assertIsDisplayed()
    composeTestRule
        .onNodeWithContentDescription(context.getString(R.string.explore_hide_nearby_card))
        .performClick()
    sheet.assertDoesNotExist()
    val restore =
        composeTestRule.onNodeWithText(context.getString(R.string.explore_show_nearby_card))
    val restoreBottom = restore.getUnclippedBoundsInRoot().bottom
    assertTrue(restoreBottom >= compactBounds.bottom - EXPLORE_PREVIEW_PADDING)
    composeTestRule.runOnIdle { darkTheme.value = true }
    restore.assertIsDisplayed().performClick()
    sheet.assertIsDisplayed()

    composeTestRule.onNodeWithTag("explore_filter_mine").performClick()
    near.performClick()
    sheet.assertDoesNotExist()
    composeTestRule.onNodeWithText(monument.name).assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(4f, marker(monument.name).zIndex)
      assertTrue(markers.none { it.title == nearbyTower.name })
    }
  }

  @Test
  @Config(qualifiers = "w480dp-h800dp")
  fun nearbyKeepsCachedRowsWithoutStaleDistancesUntilPermissionIsRevoked() {
    grantAndroidLocation()
    val permission = MutableStateFlow(grantedLocationPermission)
    val location = MutableStateFlow<ExploreUiState>(ExploreUiState.LocationAvailable(coordinates))
    val fix = MutableStateFlow<Coordinates?>(coordinates)
    showExplore(
        monument,
        permissionState = permission,
        locationState = location,
        nearbyPosition = fix,
        nearby = MutableStateFlow(NearbyLandmarksState.Loaded(listOf(nearbyTower))),
    )
    composeTestRule.onNodeWithTag("explore_filter_nearby").performClick()
    val row = composeTestRule.onNodeWithText(nearbyTower.name)
    val distance = composeTestRule.onNodeWithText("0 m")
    val refresh = composeTestRule.onNodeWithTag(C.Tag.explore_nearby_refresh)
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule.runOnIdle { location.value = ExploreUiState.Loading }
    distance.assertIsDisplayed()
    refresh.assertIsEnabled()

    composeTestRule.runOnIdle {
      fix.value = null
      location.value = ExploreUiState.LocationUnavailable
    }
    row.assertIsDisplayed()
    distance.assertDoesNotExist()
    composeTestRule
        .onNodeWithText(context.getString(R.string.explore_location_unavailable))
        .assertIsDisplayed()
    composeTestRule.runOnIdle { assertEquals(nearbyTower.name, markers.single().title) }

    composeTestRule.runOnIdle {
      permission.value = LocationPermissionState(false, LocationPermissionDecision.DENIED)
    }
    row.assertDoesNotExist()
    refresh.assertIsNotEnabled()
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_retry).assertDoesNotExist()
    composeTestRule
        .onNodeWithText(context.getString(R.string.explore_permission_required))
        .assertIsDisplayed()
    composeTestRule.runOnIdle { assertTrue(markers.isEmpty()) }
  }

  @Test
  fun nearbySheetDistinguishesLocationLoadingUnavailableAndNoLandmarks() {
    grantAndroidLocation()
    val location = MutableStateFlow<ExploreUiState>(ExploreUiState.Loading)
    val nearby = MutableStateFlow<NearbyLandmarksState>(NearbyLandmarksState.Idle)
    showExplore(monument, nearby = nearby, locationState = location)
    val context = ApplicationProvider.getApplicationContext<Context>()
    val refresh = composeTestRule.onNodeWithTag(C.Tag.explore_nearby_refresh)
    composeTestRule.onNodeWithTag("explore_filter_nearby").performClick()
    composeTestRule
        .onNodeWithText(context.getString(R.string.explore_loading_location))
        .assertIsDisplayed()
    refresh.assertIsNotEnabled()
    composeTestRule
        .onNodeWithTag(C.Tag.explore_nearby_loading, useUnmergedTree = true)
        .assertIsDisplayed()

    composeTestRule.runOnIdle { location.value = ExploreUiState.LocationUnavailable }
    composeTestRule
        .onNodeWithText(context.getString(R.string.explore_location_unavailable))
        .assertIsDisplayed()
    refresh.assertIsEnabled()

    composeTestRule.runOnIdle {
      location.value = ExploreUiState.LocationAvailable(coordinates)
      nearby.value = NearbyLandmarksState.Loaded(emptyList())
    }
    composeTestRule
        .onNodeWithText(context.getString(R.string.explore_nearby_empty))
        .assertIsDisplayed()
    composeTestRule.runOnIdle { assertTrue(markers.isEmpty()) }
  }

  @Test
  fun locationDenialLeavesPersonalAndSharedFiltersUsableOffline() {
    val permission =
        MutableStateFlow(LocationPermissionState(false, LocationPermissionDecision.DENIED))
    val personal = monument.copy(guideId = "mine")
    val shared = monument.copy(guideId = "theirs", name = "Shared tower")
    showExplore(
        personal,
        permissionState = permission,
        friendPins =
            MutableStateFlow(listOf(ExploreFriendMonuments("alice", null, listOf(shared)))),
        nearby = MutableStateFlow(NearbyLandmarksState.Loaded(listOf(nearbyTower))),
        isOnline = { false },
    )
    composeTestRule.onNodeWithTag("explore_filter_nearby").performClick()
    composeTestRule.onNodeWithTag(C.Tag.explore_nearby_refresh).assertIsNotEnabled()
    composeTestRule.onNodeWithText(nearbyTower.name).assertDoesNotExist()
    composeTestRule.runOnIdle { assertTrue(markers.isEmpty()) }
    composeTestRule.onNodeWithTag("explore_filter_friends").performClick()
    composeTestRule.onNodeWithTag("explore_friend_everyone").assertIsSelected()
    composeTestRule.runOnIdle { assertEquals(listOf(shared.name), markers.map { it.title }) }
    composeTestRule.onNodeWithTag("explore_filter_mine").performClick()
    composeTestRule.runOnIdle {
      assertEquals(setOf(personal.name, shared.name), markers.map { it.title }.toSet())
    }
  }

  @Test
  fun friendsShowsLoadingAndFailureBeforeShowingAConfirmedEmptyState() {
    val status = MutableStateFlow(ExploreFriendsStatus.LOADING)
    showExplore(monument, friendsStatus = status)
    composeTestRule.onNodeWithTag("explore_filter_friends").performClick()
    val feedback = composeTestRule.onNodeWithTag("explore_friends_status")
    val summary = composeTestRule.onNodeWithTag("explore_friend_summary")
    val empty = composeTestRule.onNodeWithTag("explore_filter_empty")
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule
        .onNodeWithText(context.getString(R.string.explore_friends_loading))
        .assertIsDisplayed()
    summary.assertDoesNotExist()
    empty.assertDoesNotExist()

    composeTestRule.runOnIdle { status.value = ExploreFriendsStatus.FAILED }
    composeTestRule
        .onNodeWithText(context.getString(R.string.explore_friends_load_error))
        .assertIsDisplayed()
    summary.assertDoesNotExist()
    empty.assertDoesNotExist()

    composeTestRule.onNodeWithTag("explore_filter_all").performClick()
    feedback.assertIsDisplayed()
    composeTestRule.onNodeWithTag("explore_filter_friends").performClick()

    composeTestRule.runOnIdle { status.value = ExploreFriendsStatus.LOADED }
    feedback.assertDoesNotExist()
    composeTestRule.onNodeWithText("0 shared monuments").assertIsDisplayed()
    empty.assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "w480dp-h800dp")
  fun standaloneWishlistPinUsesStoredLocationAndOpensItsReferencedGuide() {
    val location = Coordinates(48.86, 2.30)
    val item = WishlistItem("Q19675", "alice", "museum", "Saved museum", 0L, location)
    val opened = mutableListOf<Pair<String, String>>()
    val viewModel = mock<ExploreViewModel>()
    runBlocking { whenever(viewModel.isWishlistGuideUnavailable(item)).thenReturn(false, true) }
    showExplore(
        monument,
        wishlistItems = listOf(item),
        viewModel = viewModel,
        onSharedMonumentClick = { owner, guide -> opened += owner to guide },
    )
    composeTestRule.onNodeWithTag("explore_filter_wishlist").performScrollTo().performClick()
    composeTestRule.runOnIdle {
      val pin = markers.single()
      assertEquals(item.monumentName, pin.title)
      assertEquals(LatLng(location.latitude, location.longitude), pin.position)
      assertNotNull(pin.icon)
      assertEquals(1f, pin.zIndex)
    }
    tapMarker(item.monumentName)
    composeTestRule.runOnIdle { assertEquals(4f, marker(item.monumentName).zIndex) }
    expandGroupPreview(item.monumentName)
    composeTestRule.onNodeWithText("View guide").performScrollTo().performClick()
    composeTestRule.runOnIdle {
      assertEquals(listOf("alice" to "museum"), opened)
      assertEquals(1f, marker(item.monumentName).zIndex)
    }

    tapMarker(item.monumentName)
    val context = ApplicationProvider.getApplicationContext<Context>()
    val message =
        composeTestRule.onNodeWithText(context.getString(R.string.collection_wishlist_unavailable))
    message.assertIsDisplayed()
    composeTestRule.onNodeWithText("View guide").assertDoesNotExist()
    expandGroupPreview(item.monumentName)
    message.assertIsDisplayed()
    composeTestRule.onNodeWithText("View guide").assertDoesNotExist()
  }

  @Test
  fun unreadableCollectionShowsAnErrorInsteadOfAnEmptyMap() {
    grantAndroidLocation()
    val failed = MutableStateFlow(true)
    showExplore(monument, monumentsFailed = failed)

    composeTestRule.onNodeWithTag("explore_monuments_status").assertIsDisplayed()
    composeTestRule.onNodeWithText("Couldn’t load your monuments.").assertIsDisplayed()

    composeTestRule.runOnIdle { failed.value = false }
    composeTestRule.onNodeWithTag("explore_monuments_status").assertDoesNotExist()
  }

  @Test
  fun unreadableCollectionDoesNotHideTheEmptyStateOfTheFriendsOnlyFilter() {
    grantAndroidLocation()
    showExplore(monument, monumentsFailed = MutableStateFlow(true))

    composeTestRule.onNodeWithTag("explore_filter_friends").performClick().assertIsSelected()
    composeTestRule.onNodeWithTag("explore_filter_mine").assertIsNotSelected()

    composeTestRule.onNodeWithTag("explore_monuments_status").assertDoesNotExist()
    composeTestRule.onNodeWithTag("explore_filter_empty").assertIsDisplayed()
  }

  /** Connects real map filtering to the fake repository snapshots used by these UI tests. */
  private fun showExplore(
      monument: ExploreMonument,
      permissionState: MutableStateFlow<LocationPermissionState> =
          MutableStateFlow(grantedLocationPermission),
      friendPins: MutableStateFlow<List<ExploreFriendMonuments>> = MutableStateFlow(emptyList()),
      friendsStatus: MutableStateFlow<ExploreFriendsStatus> =
          MutableStateFlow(ExploreFriendsStatus.LOADED),
      wishlistingFriends: List<PublicProfile> = emptyList(),
      wishlistItems: List<WishlistItem> = emptyList(),
      wishlistWrites: MutableStateFlow<Map<String, ExploreWishlistWriteStatus>> =
          MutableStateFlow(emptyMap()),
      wishlistStatus: ExploreWishlistStatus = ExploreWishlistStatus.UNAVAILABLE,
      viewModel: ExploreViewModel = mock(),
      nearby: MutableStateFlow<NearbyLandmarksState> = MutableStateFlow(NearbyLandmarksState.Idle),
      nearbyPosition: MutableStateFlow<Coordinates?> = MutableStateFlow(null),
      isOnline: () -> Boolean = { true },
      refreshing: MutableStateFlow<Boolean> = MutableStateFlow(false),
      monumentsFailed: MutableStateFlow<Boolean> = MutableStateFlow(false),
      collectedWikidataIds: Set<String> = emptySet(),
      favorite: Boolean = false,
      locationState: MutableStateFlow<ExploreUiState> =
          MutableStateFlow(ExploreUiState.LocationAvailable(coordinates)),
      profileName: String = "Alex",
      onPersonalMonumentClick: (String) -> Unit = {},
      onSharedMonumentClick: (String, String) -> Unit = { _, _ -> },
  ) {
    val selection = MutableStateFlow(ExploreFilterSelection())
    val guides =
        listOf(
            Guide(
                id = monument.guideId,
                photoBytes = monument.photoBytes,
                monumentName = monument.name,
                confidence = 1.0,
                history = monument.description,
                overview = monument.overview,
                discoveryDate = monument.scanDate,
                facts = emptyList(),
                culture = "",
                location = monument.coordinates,
                wikidataId = monument.wikidataId,
                isFavorite = favorite,
            )
        ) +
            collectedWikidataIds.map { id ->
              Guide(
                  id = id,
                  photoBytes = ByteArray(0),
                  monumentName = id,
                  confidence = 1.0,
                  history = "",
                  facts = emptyList(),
                  culture = "",
                  wikidataId = id,
              )
            }
    fun filtered(
        filter: ExploreFilterSelection,
        friends: List<ExploreFriendMonuments>,
        landmarks: NearbyLandmarksState,
        status: ExploreFriendsStatus,
    ) = filterExploreMap(filter, guides, friends, landmarks, status, wishlistItems)
    val filteredMap =
        MutableStateFlow(
            filtered(selection.value, friendPins.value, nearby.value, friendsStatus.value)
        )
    doAnswer {
          selection.value = selection.value.toggle(it.getArgument(0))
          null
        }
        .whenever(viewModel)
        .toggleFilter(any())
    doAnswer {
          selection.value = selection.value.toggleFriend(it.getArgument(0))
          null
        }
        .whenever(viewModel)
        .toggleFriend(anyOrNull())
    whenever(viewModel.filteredMap).thenReturn(filteredMap)
    whenever(viewModel.nearbyRefreshing).thenReturn(refreshing)
    whenever(viewModel.wishlistWrites).thenReturn(wishlistWrites)
    runBlocking {
      whenever(viewModel.checkWishlist(any(), any())).thenReturn(wishlistStatus)
      whenever(viewModel.friendsWhoWishlisted(any(), any())).thenReturn(wishlistingFriends)
    }
    whenever(viewModel.uiState).thenReturn(locationState)
    whenever(viewModel.monuments).thenReturn(MutableStateFlow(listOf(monument)))
    whenever(viewModel.monumentsLoaded).thenReturn(MutableStateFlow(true))
    whenever(viewModel.monumentsFailed).thenReturn(monumentsFailed)
    whenever(viewModel.offlineBaseMap).thenReturn(MutableStateFlow(emptyList()))
    whenever(viewModel.nearbyLandmarks).thenReturn(nearby)
    whenever(viewModel.nearbyLocation).thenReturn(nearbyPosition)
    whenever(viewModel.nearbyDistanceMetres(any())).thenAnswer { call ->
      nearbyPosition.value?.distanceTo(call.getArgument<NearbyLandmark>(0).coordinates)
    }
    val permission = mock<LocationPermissionController>()
    whenever(permission.state).thenReturn(permissionState)
    composeTestRule.setContent {
      LaunchedEffect(selection, friendPins, nearby, friendsStatus) {
        combine(selection, friendPins, nearby, friendsStatus, ::filtered).collect {
          filteredMap.value = it
        }
      }
      SampleAppTheme(darkTheme = darkTheme.value, dynamicColor = false) {
        CompositionLocalProvider(LocalDensity provides Density(density.value)) {
          Box(Modifier.fillMaxSize()) {
            Box(Modifier.padding(bottom = dockContentClearance())) {
              ExploreScreen(
                  onProfileClicked = {},
                  profileName = profileName,
                  exploreViewModel = viewModel,
                  locationPermissionController = permission,
                  isOnline = isOnline(),
                  onSharedMonumentClick = onSharedMonumentClick,
                  onPersonalMonumentClick = onPersonalMonumentClick,
              )
            }
            AppBottomDock(
                selected = DockDestination.EXPLORE,
                onDestinationSelected = {},
                onScanClick = {},
                modifier = Modifier.align(Alignment.BottomCenter),
            )
          }
        }
      }
    }
  }

  private fun marker(name: String): RenderedMarker = markers.single { it.title == name }

  private fun monumentMarker(): RenderedMarker = marker(monument.name)

  private fun bitmap(name: String): Bitmap =
      ExploreBitmapDescriptorShadow.bitmaps.getValue(marker(name).icon)

  private fun monumentBitmap(): Bitmap = bitmap(monument.name)

  private fun assertHasInitial(bitmap: Bitmap) {
    val avatarCenterX = bitmap.width / 2
    val avatarCenterY = bitmap.height * 28 / 63
    val letterHalfSize = bitmap.width / 8
    val backgroundSampleX = bitmap.width * 14 / 64
    val background = bitmap.getPixel(backgroundSampleX, avatarCenterY)
    val letterColumns = (avatarCenterX - letterHalfSize)..(avatarCenterX + letterHalfSize)
    val letterRows = (avatarCenterY - letterHalfSize)..(avatarCenterY + letterHalfSize)
    assertTrue(
        letterColumns.any { x -> letterRows.any { y -> bitmap.getPixel(x, y) != background } }
    )
  }

  private fun waitForPhoto(width: Int, color: Int, name: String = monument.name) {
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.runOnIdle {
        val marker = markers.firstOrNull { it.title == name }
        val bitmap = ExploreBitmapDescriptorShadow.bitmaps[marker?.icon]
        bitmap != null &&
            bitmap.width == width &&
            bitmap.getPixel(width / 2, bitmap.height * 2 / 5) == color
      }
    }
  }

  private class RenderedMarker(
      var title: String,
      var position: LatLng,
      var icon: BitmapDescriptor?,
      var anchor: Offset,
      var zIndex: Float,
  ) {
    val marker = mock<Marker>()
  }
}

// The Maps renderer requires Play Services. Supply its SDK boundary so Maps Compose still creates
// and updates its real marker nodes and dispatches its real marker-click listener.
@Implements(MapView::class)
class ExploreMapViewShadow : ShadowViewGroup() {
  @Implementation fun getMapAsync(callback: OnMapReadyCallback) = callback.onMapReady(map)

  @Implementation fun onCreate(savedInstanceState: Bundle?) {}

  @Implementation fun onStart() {}

  @Implementation fun onResume() {}

  @Implementation fun onPause() {}

  @Implementation fun onStop() {}

  @Implementation fun onDestroy() {}

  companion object {
    lateinit var map: GoogleMap
  }
}

@Implements(CameraUpdateFactory::class)
class ExploreCameraUpdateShadow {
  companion object {
    var onPosition: ((CameraPosition) -> Unit)? = null

    @JvmStatic
    @Implementation
    fun newCameraPosition(position: CameraPosition): CameraUpdate {
      onPosition?.invoke(position)
      return mock()
    }
  }
}

@Implements(BitmapDescriptorFactory::class)
class ExploreBitmapDescriptorShadow {
  companion object {
    val bitmaps = mutableMapOf<BitmapDescriptor?, Bitmap>()
    var failDescriptorCreation = false

    @JvmStatic
    @Implementation
    fun fromBitmap(bitmap: Bitmap): BitmapDescriptor {
      check(!failDescriptorCreation)
      return mock<BitmapDescriptor>().also { bitmaps[it] = bitmap }
    }
  }
}

@Implements(Geocoder::class)
class ExploreGeocoderShadow {
  @Implementation
  fun getFromLocation(latitude: Double, longitude: Double, maxResults: Int): List<Address> {
    requested = Coordinates(latitude, longitude)
    failure?.let { throw it }
    return listOfNotNull(address).take(maxResults)
  }

  companion object {
    var present = true
    var address: Address? = null
    var failure: Exception? = null
    @Volatile var requested: Coordinates? = null

    @JvmStatic @Implementation fun isPresent(): Boolean = present

    fun reset() {
      present = true
      address = null
      failure = null
      requested = null
    }
  }
}
