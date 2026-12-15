// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Codex <codex@openai.com>
 */

package com.github.roamswent.roam.ui.explore

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.basemap.BaseMapPolygon
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.components.ProfileBubble
import com.github.roamswent.roam.ui.components.RoamLoadingIndicator
import com.github.roamswent.roam.ui.home.HomeViewModel
import com.github.roamswent.roam.ui.monumentDetail.GuideHistory
import com.github.roamswent.roam.ui.monumentDetail.GuideOverview
import com.github.roamswent.roam.ui.permission.LocationPermissionController
import com.github.roamswent.roam.ui.theme.CollectionPlaceholder
import com.github.roamswent.roam.ui.theme.CollectionPlaceholderIcon
import com.github.roamswent.roam.ui.theme.OnBrand
import com.github.roamswent.roam.ui.theme.ScanTeal
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.guideHeading
import com.github.roamswent.roam.ui.theme.isDark
import com.github.roamswent.roam.ui.theme.offlineMapBorder
import com.github.roamswent.roam.ui.theme.offlineMapLand
import com.github.roamswent.roam.ui.theme.offlineMapWater
import com.github.roamswent.roam.ui.theme.photoButtonContainer
import com.github.roamswent.roam.ui.theme.screenBackground
import com.github.roamswent.roam.ui.theme.secondaryText
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.ComposeMapColorScheme
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polygon
import com.google.maps.android.compose.rememberCameraPositionState

internal fun Coordinates.toLatLng() = LatLng(latitude, longitude)

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

internal fun exploreMapColorScheme(isDark: Boolean): ComposeMapColorScheme =
    if (isDark) ComposeMapColorScheme.DARK else ComposeMapColorScheme.LIGHT

/** The user's coordinates when [state] has them, so the map can draw without a location. */
internal fun exploreUserLocation(state: ExploreUiState): Coordinates? =
    (state as? ExploreUiState.LocationAvailable)?.coordinates

/**
 * The camera can be framed once the user's location is known or the saved monuments (loaded, even
 * if there are none).
 */
internal fun canFrameExploreCamera(userLocation: Coordinates?, monumentsLoaded: Boolean): Boolean =
    userLocation != null || monumentsLoaded

internal fun selectedMonumentForId(
    monuments: List<ExploreMonument>,
    selectedMonumentId: String?,
): ExploreMonument? = monuments.firstOrNull { it.guideId == selectedMonumentId }

/** Mercator maps stop around 85 degrees, so the sea is drawn up to there. */
private const val OFFLINE_SEA_MAX_LATITUDE = 85.0

/** Longitude width of each sea band; under 180 degrees so no band is drawn the short way round. */
private const val OFFLINE_SEA_BAND_WIDTH = 90.0

/**
 * The sea of the offline base map, as rectangles that cover the world together. A single rectangle
 * cannot be used: Google Maps joins two points by the shorter way round the globe.
 */
internal fun offlineSeaBands(): List<List<Coordinates>> =
    generateSequence(-180.0) { it + OFFLINE_SEA_BAND_WIDTH }
        .takeWhile { it < 180.0 }
        .map { west ->
          val east = west + OFFLINE_SEA_BAND_WIDTH
          listOf(
              Coordinates(-OFFLINE_SEA_MAX_LATITUDE, west),
              Coordinates(-OFFLINE_SEA_MAX_LATITUDE, east),
              Coordinates(OFFLINE_SEA_MAX_LATITUDE, east),
              Coordinates(OFFLINE_SEA_MAX_LATITUDE, west),
          )
        }
        .toList()

/** The sea bands as Google Maps points. */
internal fun offlineSeaShapes(): List<List<LatLng>> =
    offlineSeaBands().map { band -> band.map { it.toLatLng() } }

/** A land polygon as Google Maps points: its outline and the holes cut out of it. */
internal data class OfflineLandShape(val outline: List<LatLng>, val holes: List<List<LatLng>>)

/** Converts the bundled countries to the shapes drawn on the map. */
internal fun offlineLandShapes(countries: List<BaseMapPolygon>): List<OfflineLandShape> =
    countries.map { country ->
      OfflineLandShape(
          outline = country.outline.map { it.toLatLng() },
          holes = country.holes.map { hole -> hole.map { it.toLatLng() } },
      )
    }

/** The theme colors of the offline base map. */
internal data class OfflineMapColors(val sea: Color, val land: Color, val border: Color)

/** Reads the offline base map colors of the current theme. */
@Composable
internal fun offlineMapColors(): OfflineMapColors =
    OfflineMapColors(
        sea = MaterialTheme.offlineMapWater,
        land = MaterialTheme.offlineMapLand,
        border = MaterialTheme.offlineMapBorder,
    )

/** A polygon of the offline base map and how it is drawn. */
internal data class OfflineMapPolygon(
    val points: List<LatLng>,
    val holes: List<List<LatLng>>,
    val fillColor: Color,
    val strokeColor: Color,
    val strokeWidth: Float,
    val zIndex: Float,
)

/** Border width in pixels, as Google Maps expects; thin enough for small countries. */
internal const val OFFLINE_BORDER_WIDTH_PX = 2f

/**
 * The polygons of the offline base map, sea first then land. The sea has no visible border; the
 * land is drawn above it with thin country borders.
 */
internal fun offlineBaseMapPolygons(
    countries: List<BaseMapPolygon>,
    colors: OfflineMapColors,
): List<OfflineMapPolygon> {
  val sea =
      offlineSeaShapes().map { band ->
        OfflineMapPolygon(
            points = band,
            holes = emptyList(),
            fillColor = colors.sea,
            strokeColor = colors.sea,
            strokeWidth = 0f,
            zIndex = 0f,
        )
      }
  val land =
      offlineLandShapes(countries).map { shape ->
        OfflineMapPolygon(
            points = shape.outline,
            holes = shape.holes,
            fillColor = colors.land,
            strokeColor = colors.border,
            strokeWidth = OFFLINE_BORDER_WIDTH_PX,
            zIndex = 1f,
        )
      }
  return sea + land
}

/**
 * Map properties for the connection state: offline, the Google tiles are switched off so the
 * bundled base map is the only background, rather than a patchwork of whatever tiles were cached.
 * The blue location dot is shown whenever the location permission is granted.
 */
internal fun exploreMapProperties(isOnline: Boolean, isMyLocationEnabled: Boolean): MapProperties =
    MapProperties(
        isMyLocationEnabled = isMyLocationEnabled,
        mapType = if (isOnline) MapType.NORMAL else MapType.NONE,
    )

/**
 * Hosts Explore's map, filter controls, marker previews, and filter cards. When [monumentLocation]
 * is set, opened from a guide's map, the camera starts on that monument and a pin marks it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    onProfileClicked: () -> Unit = {},
    profileName: String = HomeViewModel.DEFAULT_USER_NAME,
    profileAvatarBytes: ByteArray? = null,
    exploreViewModel: ExploreViewModel,
    locationPermissionController: LocationPermissionController,
    isOnline: Boolean = true,
    onSharedMonumentClick: (ownerUid: String, guideId: String) -> Unit = { _, _ -> },
    onPersonalMonumentClick: (guideId: String) -> Unit = {},
    monumentLocation: Coordinates? = null,
) {
  val uiState by exploreViewModel.uiState.collectAsState()
  val offlineBaseMap by exploreViewModel.offlineBaseMap.collectAsState()
  val nearbyState by exploreViewModel.nearbyLandmarks.collectAsStateWithLifecycle()
  val filtered by
      exploreViewModel.filteredMap.collectAsStateWithLifecycle(
          minActiveState = Lifecycle.State.RESUMED
      )
  val nearbyPosition by exploreViewModel.nearbyLocation.collectAsStateWithLifecycle()
  val refreshing by exploreViewModel.nearbyRefreshing.collectAsStateWithLifecycle()

  LaunchedEffect(isOnline) { if (!isOnline) exploreViewModel.loadOfflineBaseMap() }
  val permissionState by locationPermissionController.state.collectAsState()
  val context = LocalContext.current
  val canShowNearby = permissionState.isGranted && hasLocationPermission(context)

  LaunchedEffect(exploreViewModel) {
    if (permissionState.isGranted && hasLocationPermission(context)) {
      exploreViewModel.refreshLocationOnEntry()
    }
  }
  LaunchedEffect(permissionState) {
    exploreViewModel.onPermissionStateChanged(
        isGranted = permissionState.isGranted,
        decision = permissionState.decision,
    )
  }

  Scaffold(
      containerColor = MaterialTheme.screenBackground,
      contentWindowInsets =
          ScaffoldDefaults.contentWindowInsets.only(
              WindowInsetsSides.Top + WindowInsetsSides.Horizontal
          ),
      topBar = {
        CenterAlignedTopAppBar(
            title = {
              Text(
                  text = stringResource(R.string.explore_title),
                  color = MaterialTheme.colorScheme.onSurface,
                  fontWeight = FontWeight.Bold,
              )
            },
            actions = {
              ProfileBubble(
                  name = profileName,
                  avatarBytes = profileAvatarBytes,
                  onClick = onProfileClicked,
                  testTag = C.Tag.explore_profile_button,
                  modifier = Modifier.padding(end = 12.dp),
              )
            },
        )
      },
  ) { paddingValues ->
    BoxWithConstraints(
        modifier =
            Modifier.fillMaxSize().padding(paddingValues).semantics {
              testTag = C.Tag.explore_screen_container
            }
    ) {
      val monuments by exploreViewModel.monuments.collectAsState()
      val visibleMonuments = filtered.personal
      val nearbySelected = filtered.selection.isSelected(ExploreFilter.NEARBY)
      val friendsSelected = filtered.selection.isSelected(ExploreFilter.FRIENDS)
      val friendsLoaded = filtered.friendsStatus == ExploreFriendsStatus.LOADED
      val overlayHeight = maxHeight * EXPLORE_OVERLAY_HEIGHT_FRACTION
      var friendsCardHidden by rememberSaveable { mutableStateOf(false) }
      var nearbyCardHidden by rememberSaveable { mutableStateOf(false) }
      var nearbyCardExpanded by rememberSaveable { mutableStateOf(false) }
      var topOverlayHeight by remember { mutableIntStateOf(0) }
      val mapTopPadding = with(LocalDensity.current) { topOverlayHeight.toDp() }
      val monumentsLoaded by exploreViewModel.monumentsLoaded.collectAsState()
      val monumentsFailed by exploreViewModel.monumentsFailed.collectAsState()
      val userLocation = exploreUserLocation(uiState)
      val cameraFocus = exploreCameraFocus(userLocation, monuments, monumentLocation)
      val cameraPositionState = rememberCameraPositionState {
        position = exploreCameraTarget(userLocation, monuments, monumentLocation).toCameraPosition()
      }
      // A fresh location can refine user focus without overriding a pan or a guide target.
      var framedFocus by rememberSaveable { mutableStateOf(cameraFocus) }
      var framedLocation by remember { mutableStateOf(userLocation) }
      LaunchedEffect(cameraFocus, monumentsLoaded, userLocation) {
        val refreshedUserFocus =
            cameraFocus == ExploreCameraFocus.USER &&
                framedLocation != userLocation &&
                cameraPositionState.cameraMoveStartedReason != CameraMoveStartedReason.GESTURE
        framedLocation = userLocation
        if (
            (framedFocus != cameraFocus || refreshedUserFocus) &&
                (monumentLocation != null || canFrameExploreCamera(userLocation, monumentsLoaded))
        ) {
          cameraPositionState.position =
              exploreCameraTarget(userLocation, monuments, monumentLocation).toCameraPosition()
          framedFocus = cameraFocus
        }
      }
      var selection by remember { mutableStateOf<ExploreMarkerSelection?>(null) }
      val scanKey = (selection as? ExploreMarkerSelection.Scan)?.key
      val personalId = scanKey?.takeIf { it.first == null }?.second
      val monumentGroups = filtered.monumentGroups
      val selectedGroup =
          remember(monumentGroups, scanKey) {
            scanKey?.let { key ->
              monumentGroups.firstOrNull { group -> group.pins.any { it.key == key } }
            }
          }
      val wishlistId = (selection as? ExploreMarkerSelection.Wishlist)?.key
      val selectedWishlist = filtered.wishlist.firstOrNull { it.item.monumentKey == wishlistId }
      val selectedPersonal = selectedMonumentForId(visibleMonuments, personalId)
      val selectedMonument = selectedPersonal ?: selectedWishlist?.monument
      val nearbyLandmarks = if (canShowNearby) filtered.nearbyMarkers else emptyList()
      val showNearbyMarkers by
          remember(cameraPositionState) {
            derivedStateOf { cameraPositionState.position.zoom >= EXPLORE_NEARBY_MIN_ZOOM }
          }
      val nearbySelection = selection as? ExploreMarkerSelection.Nearby
      val selectedNearby =
          if (showNearbyMarkers || nearbySelection?.awaitingZoom == true) {
            nearbyLandmarks.firstOrNull { it.id == nearbySelection?.id }
          } else null
      val renderedNearby = if (showNearbyMarkers) nearbyLandmarks else listOfNotNull(selectedNearby)
      val hasVisibleSelection =
          selectedGroup != null || selectedMonument != null || selectedNearby != null
      val showNearbyCard = nearbySelected && !nearbyCardHidden
      val isNearbyExpanded = showNearbyCard && nearbyCardExpanded && !hasVisibleSelection
      val showFriendsSummary =
          friendsSelected &&
              !friendsCardHidden &&
              (friendsLoaded || filtered.summaryOwners.isNotEmpty())
      val restoreFriends = friendsSelected && friendsCardHidden
      val restoreNearby = nearbySelected && nearbyCardHidden
      BackHandler(enabled = isNearbyExpanded) { nearbyCardExpanded = false }
      LaunchedEffect(selection, hasVisibleSelection, showNearbyMarkers) {
        if (!hasVisibleSelection) {
          selection = null
        } else if (showNearbyMarkers && nearbySelection?.awaitingZoom == true) {
          selection = nearbySelection.copy(awaitingZoom = false)
        }
      }
      var isExpanded by remember(selection) { mutableStateOf(false) }
      val isPreviewExpanded = isExpanded && (selectedMonument != null || selectedGroup != null)
      val artworkOwners =
          remember(monumentGroups) {
            buildSet { monumentGroups.forEach { addAll(it.visibleOwnerUids) } }
          }
      val artwork = mutableMapOf<String?, MarkerAvatarArtwork>()
      if (null in artworkOwners) {
        artwork[null] = rememberMarkerAvatarArtwork(profileName, profileAvatarBytes)
      }
      val artworkFriends = if (friendsSelected) filtered.friendOptions else filtered.friends
      artworkFriends.forEach { friend ->
        if (friendsSelected || friend.ownerUid in artworkOwners) {
          key(friend.ownerUid) {
            artwork[friend.ownerUid] =
                rememberMarkerAvatarArtwork(friend.profile?.username, friend.profile?.avatarBytes)
          }
        }
      }

      val openGuide: (ExploreMonumentPin) -> Unit = { pin ->
        selection = null
        when (pin) {
          is ExplorePersonalPin -> onPersonalMonumentClick(pin.monument.guideId)
          is ExploreSharedPin -> onSharedMonumentClick(pin.ownerUid, pin.monument.guideId)
        }
      }
      GoogleMap(
          modifier = Modifier.fillMaxSize().semantics { testTag = C.Tag.explore_map },
          cameraPositionState = cameraPositionState,
          contentPadding =
              PaddingValues(
                  top = if (isPreviewExpanded || isNearbyExpanded) 0.dp else mapTopPadding
              ),
          properties =
              exploreMapProperties(
                  isOnline = isOnline,
                  isMyLocationEnabled = permissionState.isGranted && hasLocationPermission(context),
              ),
          uiSettings = MapUiSettings(myLocationButtonEnabled = false),
          mapColorScheme = exploreMapColorScheme(MaterialTheme.isDark),
      ) {
        if (!isOnline) OfflineBaseMap(offlineBaseMap)
        if (monumentLocation != null) GuideMonumentPin(monumentLocation)
        if (renderedNearby.isNotEmpty()) {
          val icon = rememberNearbyMarkerIcon()
          renderedNearby.forEach { landmark ->
            key(landmark.id) {
              val position = landmark.coordinates.toLatLng()
              val state = remember { MarkerState(position = position) }
              SideEffect { state.position = position }
              val selected = selectedNearby?.id == landmark.id
              Marker(
                  state = state,
                  title = landmark.name,
                  icon = if (selected) null else icon,
                  anchor = EXPLORE_PIN_ANCHOR,
                  tag = "${C.Tag.explore_nearby_marker}_${landmark.id}",
                  zIndex = ExploreMarkerPriority.NEARBY.zIndex(selected),
                  onClick = {
                    selection = ExploreMarkerSelection.Nearby(landmark.id)
                    true
                  },
              )
            }
          }
        }
        val placeholderIcon =
            if (visibleMonuments.isNotEmpty() || filtered.wishlist.isNotEmpty()) {
              rememberMonumentPlaceholderIcon()
            } else null
        visibleMonuments.forEach { monument ->
          key(monument.guideId) {
            val position = monument.coordinates.toLatLng()
            ExploreMonumentMarker(
                placeholderIcon = placeholderIcon,
                monument = monument,
                state = remember(position) { MarkerState(position = position) },
                isSelected = selectedPersonal?.guideId == monument.guideId,
                onClick = {
                  selection = ExploreMarkerSelection.Scan(null to monument.guideId)
                  true
                },
            )
          }
        }
        filtered.wishlist.forEach { (item, monument) ->
          key(ExploreFilter.WISHLIST, item.monumentKey) {
            val position = monument.coordinates.toLatLng()
            ExploreMonumentMarker(
                placeholderIcon = placeholderIcon,
                monument = monument,
                state = remember(position) { MarkerState(position = position) },
                isSelected = selectedWishlist?.item?.monumentKey == item.monumentKey,
                priority = ExploreMarkerPriority.WISHLIST,
                onClick = {
                  selection = ExploreMarkerSelection.Wishlist(item.monumentKey)
                  true
                },
            )
          }
        }
        monumentGroups.forEach { group ->
          val first = group.first
          val groupId = first.key
          key(groupId) {
            val position =
                remember(first.monument.coordinates) { first.monument.coordinates.toLatLng() }
            val markerState = remember { MarkerState(position = position) }
            SideEffect { markerState.position = position }
            val selected = group == selectedGroup
            val icon =
                if (group.ownerUids.size == 1) artwork.getValue(first.ownerUid).icon
                else
                    rememberMonumentGroupIcon(
                        group.visibleOwnerUids.map(artwork::getValue),
                        group.additionalOwnerCount,
                    )
            Marker(
                state = markerState,
                title =
                    if (group.pins.size == 1) first.monument.name
                    else
                        stringResource(
                            if (group.hasPersonal) R.string.explore_monument_group_marker
                            else R.string.explore_friend_pin_group_marker,
                            first.monument.name,
                            group.pins.size,
                        ),
                icon = if (selected) null else icon,
                anchor = EXPLORE_PIN_ANCHOR,
                zIndex =
                    (if (group.hasPersonal) ExploreMarkerPriority.PERSONAL
                        else ExploreMarkerPriority.FRIEND)
                        .zIndex(selected),
                onClick = {
                  selection = ExploreMarkerSelection.Scan(groupId)
                  true
                },
            )
          }
        }
      }
      selectedGroup?.let { group ->
        key(selection) {
          ExploreMonumentGroupPreview(
              group = group,
              friends = filtered.friends,
              personalProfileName = profileName,
              personalAvatarBytes = profileAvatarBytes,
              mapArtwork = artwork,
              viewModel = exploreViewModel,
              expanded = isExpanded,
              onExpandedChange = { isExpanded = it },
              onDismiss = { selection = null },
              onGuideClick = openGuide,
              modifier = Modifier.align(Alignment.BottomCenter),
          )
        }
      }
      if (!isPreviewExpanded && !isNearbyExpanded) {
        Column(
            Modifier.align(Alignment.TopStart)
                .heightIn(max = overlayHeight)
                .onSizeChanged { topOverlayHeight = it.height }
                .verticalScroll(rememberScrollState())
        ) {
          ExploreFilterControls(
              filtered.selection,
              filtered.friendOptions,
              artwork,
              exploreViewModel::toggleFilter,
              exploreViewModel::toggleFriend,
          )
          if (!nearbySelected || nearbyCardHidden) {
            ExploreLocationStatus(state = uiState, onRetry = exploreViewModel::retryLocation)
          }
          if (
              (filtered.selection.isSelected(ExploreFilter.ALL) ||
                  nearbySelected && nearbyCardHidden) &&
                  canShowNearby &&
                  uiState is ExploreUiState.LocationAvailable
          ) {
            ExploreNearbyStatus(
                state = nearbyState,
                isOnline = isOnline,
                onRetry = exploreViewModel::retryNearbyLandmarks,
            )
          }
          val friendsLoading = filtered.friendsStatus == ExploreFriendsStatus.LOADING
          val friendsFailed = filtered.friendsStatus == ExploreFriendsStatus.FAILED
          if (
              (friendsSelected && friendsLoading && filtered.summaryOwners.isEmpty()) ||
                  (filtered.selection.includes(ExploreFilter.FRIENDS) && friendsFailed)
          ) {
            val message =
                if (friendsLoading) R.string.explore_friends_loading
                else R.string.explore_friends_load_error
            ExplorePreviewSurface(Modifier.testTag("explore_friends_status"), isExpanded = false) {
              if (friendsLoading) {
                RoamLoadingIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    message = stringResource(message),
                )
              } else {
                Text(
                    stringResource(message),
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
              }
            }
          }
          // An unreadable own collection only matters when the user's own monuments are shown.
          val ownFailed = monumentsFailed && filtered.selection.includes(ExploreFilter.MINE)
          if (ownFailed) {
            ExplorePreviewSurface(
                Modifier.testTag("explore_monuments_status"),
                isExpanded = false,
            ) {
              Text(
                  stringResource(R.string.explore_monuments_load_error),
                  modifier = Modifier.padding(12.dp),
                  style = MaterialTheme.typography.bodyMedium,
              )
            }
          }
          if (
              !nearbySelected &&
                  (!filtered.selection.includes(ExploreFilter.FRIENDS) || friendsLoaded) &&
                  monumentsLoaded &&
                  // An unreadable collection is not an empty one.
                  !ownFailed &&
                  visibleMonuments.isEmpty() &&
                  filtered.monumentGroups.isEmpty() &&
                  filtered.wishlist.isEmpty() &&
                  nearbyLandmarks.isEmpty()
          ) {
            ExplorePreviewSurface(Modifier.testTag("explore_filter_empty"), isExpanded = false) {
              Text(
                  stringResource(R.string.explore_filter_empty),
                  modifier = Modifier.padding(12.dp),
                  style = MaterialTheme.typography.bodyMedium,
              )
            }
          }
        }
      }
      if (
          !hasVisibleSelection &&
              (showNearbyCard || showFriendsSummary || restoreFriends || restoreNearby)
      ) {
        Column(
            Modifier.align(Alignment.BottomCenter)
                .then(
                    if (isNearbyExpanded) Modifier.fillMaxHeight()
                    else
                        Modifier.heightIn(max = overlayHeight)
                            .padding(bottom = EXPLORE_CARD_DOCK_CLEARANCE)
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          if (showNearbyCard) {
            ExploreNearbySheet(
                entries = if (canShowNearby) filtered.nearby else emptyList(),
                state = nearbyState,
                permissionGranted = canShowNearby,
                locationLoading = uiState is ExploreUiState.Loading,
                location = nearbyPosition ?: userLocation,
                isOnline = isOnline,
                refreshing = refreshing,
                onRefresh = exploreViewModel::refreshNearbyLandmarks,
                onSelect = { id ->
                  filtered.nearbyMarkerTarget(id)?.let { target ->
                    val camera = cameraPositionState.position
                    val zoomingToNearby =
                        (target.selection as? ExploreMarkerSelection.Nearby)?.takeIf {
                          camera.zoom < EXPLORE_NEARBY_MIN_ZOOM
                        }
                    selection = zoomingToNearby?.copy(awaitingZoom = true) ?: target.selection
                    cameraPositionState.position =
                        CameraPosition.Builder(camera)
                            .target(target.coordinates.toLatLng())
                            .zoom(
                                if (zoomingToNearby != null) EXPLORE_NEARBY_MIN_ZOOM
                                else camera.zoom
                            )
                            .build()
                  }
                },
                expanded = isNearbyExpanded,
                onToggleExpanded = { nearbyCardExpanded = !nearbyCardExpanded },
                onHide = {
                  nearbyCardHidden = true
                  nearbyCardExpanded = false
                },
                modifier = if (isNearbyExpanded) Modifier else Modifier.weight(1f, fill = false),
            )
          }
          if (!isNearbyExpanded && showFriendsSummary) {
            ExploreFriendSummary(
                monumentCount = filtered.summaryMonumentCount,
                onHide = { friendsCardHidden = true },
                owners = filtered.summaryOwners,
                artwork = artwork,
                modifier =
                    Modifier.heightIn(max = overlayHeight * FRIEND_SUMMARY_HEIGHT_FRACTION)
                        .verticalScroll(rememberScrollState()),
            )
          }
          if (!isNearbyExpanded && (restoreFriends || restoreNearby)) {
            Column(
                Modifier.heightIn(max = overlayHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = EXPLORE_PREVIEW_PADDING),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              if (restoreFriends) {
                ExploreRestoreCardButton(R.string.explore_show_friends_card) {
                  friendsCardHidden = false
                }
              }
              if (restoreNearby) {
                ExploreRestoreCardButton(R.string.explore_show_nearby_card) {
                  nearbyCardHidden = false
                }
              }
            }
          }
        }
      }
      selectedNearby?.let { landmark ->
        ExploreNearbyPreview(
            landmark = landmark,
            distanceMetres =
                remember(landmark, nearbyPosition, exploreViewModel) {
                  exploreViewModel.nearbyDistanceMetres(landmark)
                },
            onDismiss = { selection = null },
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = EXPLORE_CARD_DOCK_CLEARANCE),
        )
      }
      selectedMonument?.let { monument ->
        val wishlistItem = selectedWishlist?.item
        val unavailable by
            key(wishlistItem, exploreViewModel) {
              produceState<Boolean?>(initialValue = null) {
                if (wishlistItem != null) {
                  value = exploreViewModel.isWishlistGuideUnavailable(wishlistItem)
                }
              }
            }
        ExploreMonumentCard(
            monument = monument,
            onDismiss = { selection = null },
            isExpanded = isExpanded,
            onExpand = { isExpanded = true },
            onMinimize = { isExpanded = false },
            guideUnavailable = unavailable == true,
            onViewGuide =
                wishlistItem
                    ?.takeIf { unavailable == false }
                    ?.let { item ->
                      {
                        selection = null
                        onSharedMonumentClick(item.sourceOwnerUid, item.sourceGuideId)
                      }
                    },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
      }
    }
  }
}

internal val EXPLORE_PIN_ANCHOR = Offset(0.5f, 1f)

/** Drawing layers for unselected markers, with an override shared by every selected marker. */
internal enum class ExploreMarkerPriority(private val layer: Float) {
  NEARBY(0f),
  WISHLIST(1f),
  FRIEND(2f),
  PERSONAL(3f);

  /** Returns the drawing layer for the marker's current selection state. */
  fun zIndex(selected: Boolean): Float = if (selected) SELECTED_MARKER_Z_INDEX else layer
}

private const val SELECTED_MARKER_Z_INDEX = 4f
private const val EXPLORE_OVERLAY_HEIGHT_FRACTION = 0.48f
private const val FRIEND_SUMMARY_HEIGHT_FRACTION = 0.45f

internal val EXPLORE_CARD_DOCK_CLEARANCE = 36.dp

/** Draws the bundled world map, sea then land, with theme colors. Markers stay on top of it. */
@Composable
@GoogleMapComposable
private fun OfflineBaseMap(countries: List<BaseMapPolygon>) {
  val colors = offlineMapColors()
  val polygons = remember(countries, colors) { offlineBaseMapPolygons(countries, colors) }
  polygons.forEach {
    Polygon(
        points = it.points,
        holes = it.holes,
        fillColor = it.fillColor,
        strokeColor = it.strokeColor,
        strokeWidth = it.strokeWidth,
        zIndex = it.zIndex,
    )
  }
}

internal fun ExploreCameraTarget.toCameraPosition(): CameraPosition =
    CameraPosition.fromLatLngZoom(center.toLatLng(), zoom)

/**
 * Explains, over the map, why the user's location is not shown; draws nothing once it is. The map
 * and the saved monuments stay usable in every state.
 */
@Composable
private fun ExploreLocationStatus(
    state: ExploreUiState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
  when (state) {
    is ExploreUiState.LocationAvailable -> Unit
    ExploreUiState.Loading ->
        ExploreStateCard(
            message = stringResource(R.string.explore_loading_location),
            modifier = modifier,
            loading = true,
        )
    is ExploreUiState.PermissionRequired ->
        ExploreStateCard(
            message = stringResource(R.string.explore_permission_required),
            modifier = modifier,
        )
    ExploreUiState.LocationUnavailable ->
        ExploreStateCard(
            message = stringResource(R.string.explore_location_unavailable),
            actionLabel = stringResource(R.string.explore_retry),
            onAction = onRetry,
            showActionIcon = true,
            modifier = modifier,
        )
  }
}

/** Shows the selected monument with the actions available for its source. */
@Composable
internal fun ExploreMonumentCard(
    modifier: Modifier = Modifier,
    monument: ExploreMonument,
    onDismiss: () -> Unit,
    isExpanded: Boolean = false,
    onExpand: () -> Unit = {},
    onMinimize: () -> Unit = {},
    onViewGuide: (() -> Unit)? = null,
    guideUnavailable: Boolean = false,
) {
  ExplorePreviewSurface(modifier, isExpanded, onExpand) {
    if (isExpanded) {
      Column(
          modifier =
              Modifier.fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(EXPLORE_PREVIEW_PADDING),
          verticalArrangement = Arrangement.spacedBy(EXPLORE_PREVIEW_GAP),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
              text = monument.name,
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.guideHeading,
              modifier = Modifier.weight(1f).semantics { heading() },
          )
          ExplorePreviewDismissButton(isExpanded = true, onClick = onMinimize)
        }
        ExploreMonumentPhoto(
            monument,
            Modifier.fillMaxWidth().height(EXPLORE_PREVIEW_PHOTO_HEIGHT),
        )
        GuideOverview(monument.overview)
        if (monument.description.isNotBlank()) {
          GuideHistory(monument.description)
        }
        ExploreWishlistGuideAction(guideUnavailable, onViewGuide)
      }
    } else {
      Row(
          modifier = Modifier.fillMaxWidth().padding(EXPLORE_PREVIEW_PADDING),
          verticalAlignment = Alignment.Top,
      ) {
        ExploreMonumentPhoto(monument, Modifier.size(EXPLORE_PREVIEW_THUMBNAIL_SIZE))
        Column(modifier = Modifier.weight(1f).padding(start = EXPLORE_PREVIEW_GAP)) {
          Text(
              text = monument.name,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
              text = monument.description,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 4,
              overflow = TextOverflow.Ellipsis,
          )
          ExploreWishlistGuideAction(guideUnavailable, onViewGuide)
        }
        ExplorePreviewDismissButton(isExpanded = false, onClick = onDismiss)
      }
    }
  }
}

/** Displays the shared guide action or the existing Wishlist unavailability message. */
@Composable
private fun ExploreWishlistGuideAction(unavailable: Boolean, onViewGuide: (() -> Unit)?) {
  if (unavailable) {
    Text(
        stringResource(R.string.collection_wishlist_unavailable),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.secondaryText,
    )
  } else {
    onViewGuide?.let {
      TextButton(onClick = it) { Text(stringResource(R.string.explore_view_guide)) }
    }
  }
}

/** Closes a compact monument preview or minimizes an expanded one. */
@Composable
internal fun ExplorePreviewDismissButton(
    isExpanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  IconButton(onClick = onClick, modifier = modifier) {
    Icon(
        imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.Close,
        contentDescription =
            stringResource(
                if (isExpanded) R.string.explore_minimize_monument_description
                else R.string.explore_close_monument_description
            ),
        tint = MaterialTheme.accentIcon,
    )
  }
}

/**
 * Styles cards floating on the Explore map. Expandable previews clear the Scan halo and fill the
 * available map height with matching top and bottom margins when expanded.
 */
@Composable
internal fun ExplorePreviewSurface(
    modifier: Modifier,
    isExpanded: Boolean,
    onExpand: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
  Card(
      modifier =
          modifier
              .fillMaxWidth()
              .then(
                  if (isExpanded || onExpand != null) {
                    Modifier.padding(
                        top = if (isExpanded) EXPLORE_CARD_DOCK_CLEARANCE else 0.dp,
                        bottom = EXPLORE_CARD_DOCK_CLEARANCE,
                    )
                  } else Modifier
              )
              .then(if (isExpanded) Modifier.fillMaxHeight() else Modifier)
              .padding(EXPLORE_PREVIEW_PADDING)
              .then(
                  if (!isExpanded && onExpand != null) Modifier.clickable(onClick = onExpand)
                  else Modifier
              ),
      shape = RoundedCornerShape(EXPLORE_PREVIEW_RADIUS),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    content()
  }
}

/** Restores a hidden Explore card from the dock-side controls. */
@Composable
private fun ExploreRestoreCardButton(label: Int, onClick: () -> Unit) {
  Button(
      onClick = onClick,
      colors =
          ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.photoButtonContainer,
              contentColor = MaterialTheme.accentIcon,
          ),
  ) {
    Text(stringResource(label), fontWeight = FontWeight.SemiBold)
  }
}

internal val EXPLORE_PREVIEW_PADDING = 16.dp
internal val EXPLORE_PREVIEW_GAP = 12.dp
internal val EXPLORE_PREVIEW_PHOTO_HEIGHT = 220.dp
internal val EXPLORE_PREVIEW_THUMBNAIL_SIZE = 96.dp
private val EXPLORE_PREVIEW_RADIUS = 20.dp

/** Displays the monument photo and handles loading or missing images. */
@Composable
internal fun ExploreMonumentPhoto(
    monument: ExploreMonument,
    modifier: Modifier = Modifier,
) {
  val photoModifier = modifier.clip(RoundedCornerShape(12.dp))
  if (monument.photoBytes.isEmpty()) {
    ExplorePhotoPlaceholder(photoModifier, C.Tag.explore_monument_photo_placeholder)
    return
  }

  var photoState by
      remember(monument.photoBytes) {
        mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
      }
  Box(contentAlignment = Alignment.Center, modifier = photoModifier) {
    AsyncImage(
        model =
            ImageRequest.Builder(LocalContext.current)
                .data(monument.photoBytes)
                .crossfade(true)
                .build(),
        contentDescription =
            stringResource(R.string.explore_monument_photo_description, monument.name),
        contentScale = ContentScale.Crop,
        onState = { photoState = it },
        modifier =
            Modifier.matchParentSize()
                .background(
                    if (MaterialTheme.isDark) MaterialTheme.colorScheme.surface
                    else CollectionPlaceholder
                )
                .semantics { testTag = C.Tag.explore_monument_photo },
    )
    when (photoState) {
      is AsyncImagePainter.State.Empty,
      is AsyncImagePainter.State.Loading ->
          CircularProgressIndicator(
              modifier =
                  Modifier.size(24.dp).semantics { testTag = C.Tag.explore_monument_photo_loading }
          )
      is AsyncImagePainter.State.Error ->
          ExplorePhotoPlaceholder(
              Modifier.matchParentSize(),
              C.Tag.explore_monument_photo_error,
          )
      is AsyncImagePainter.State.Success -> Unit
    }
  }
}

@Composable
private fun ExplorePhotoPlaceholder(modifier: Modifier, tag: String) {
  Box(
      contentAlignment = Alignment.Center,
      modifier =
          modifier
              .background(
                  if (MaterialTheme.isDark) MaterialTheme.colorScheme.surface
                  else CollectionPlaceholder
              )
              .semantics { testTag = tag },
  ) {
    Icon(
        imageVector = Icons.Filled.AccountBalance,
        contentDescription = null,
        tint =
            if (MaterialTheme.isDark) MaterialTheme.colorScheme.onSurfaceVariant
            else CollectionPlaceholderIcon,
        modifier = Modifier.size(32.dp),
    )
  }
}

@Composable
private fun ExploreStateCard(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    showActionIcon: Boolean = false,
    loading: Boolean = false,
) {
  Card(
      modifier =
          modifier.fillMaxWidth().padding(20.dp).semantics {
            testTag = C.Tag.explore_location_status
          },
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      if (loading) {
        RoamLoadingIndicator(message = message, testTag = C.Tag.explore_loading_indicator)
      } else {
        Text(text = message, color = MaterialTheme.secondaryText)
      }
      if (actionLabel != null && onAction != null) {
        Spacer(Modifier.size(12.dp))
        Button(
            onClick = onAction,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = ScanTeal,
                    contentColor = OnBrand,
                ),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (showActionIcon) {
              Icon(imageVector = Icons.Default.Refresh, contentDescription = null)
              Spacer(Modifier.size(8.dp))
            }
            Text(actionLabel, fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }
  }
}
