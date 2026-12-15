// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Codex <codex@openai.com>
 */

package com.github.roamswent.roam.ui.explore

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.basemap.BaseMapPolygon
import com.github.roamswent.roam.model.basemap.OfflineBaseMapRepository
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationProvider
import com.github.roamswent.roam.model.nearby.NearbyLandmark
import com.github.roamswent.roam.model.nearby.NearbyLandmarkException
import com.github.roamswent.roam.model.nearby.NearbyLandmarkRepository
import com.github.roamswent.roam.model.permission.LocationPermissionDecision
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.wishlist.ResolvedWishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.model.wishlist.WishlistUnavailableReason
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onEmpty
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Identifies the Explore state for an account within the Home navigation entry. */
internal fun exploreViewModelKey(accountUid: String?): String = "explore:$accountUid"

internal enum class ExploreWishlistStatus {
  LOADING,
  SAVED,
  NOT_SAVED,
  CHECK_FAILED,
  UNAVAILABLE,
}

/** Where an add to the wishlist from Explore stands, for one monument. */
internal enum class ExploreWishlistWriteStatus {
  /** Sent and shown as saved; offline, Firestore keeps it on the device until it is online. */
  PENDING,
  SAVED,
  /** Rejected: shown as not saved, with an error, and can be tried again. */
  FAILED,
}

sealed interface ExploreUiState {
  data class PermissionRequired(val decision: LocationPermissionDecision) : ExploreUiState

  data object Loading : ExploreUiState

  data object LocationUnavailable : ExploreUiState

  data class LocationAvailable(val coordinates: Coordinates) : ExploreUiState
}

/** Shared monuments from one owner, with profile and scan dates for map previews. */
data class ExploreFriendMonuments(
    val ownerUid: String,
    val profile: PublicProfile?,
    val monuments: List<ExploreMonument>,
    val scanDates: Map<String, Long> = emptyMap(),
    /** Explicit recipient selections, distinct from audience-wide friend scans. */
    val directShareIds: Set<String> = emptySet(),
)

/**
 * Loads the user's current coordinates and exposes permission and retrieval state to the UI through
 * [uiState], the saved monuments to pin on the map through [monuments], the world map drawn under
 * them while offline through [offlineBaseMap], and real-world landmarks around the user through
 * [nearbyLandmarks].
 *
 * @param nearbyLandmarkRepository Source of [nearbyLandmarks]; when null, they stay
 *   [NearbyLandmarksState.Idle].
 */
class ExploreViewModel(
    private val locationProvider: LocationProvider,
    savedGuideRepository: SavedGuideRepository,
    private val offlineBaseMapRepository: OfflineBaseMapRepository,
    friendRepository: FriendRepository,
    private val publicProfileRepository: PublicProfileRepository,
    private val monumentSharingRepository: MonumentSharingRepository,
    private val wishlistRepository: WishlistRepository? = null,
    private val nearbyLandmarkRepository: NearbyLandmarkRepository? = null,
    initialFilterSelection: ExploreFilterSelection = ExploreFilterSelection(),
    private val saveFilterSelection: (ExploreFilterSelection) -> Unit = {},
    private val mapComputationDispatcher: CoroutineContext = EmptyCoroutineContext,
) : ViewModel() {
  private val _uiState =
      MutableStateFlow<ExploreUiState>(
          ExploreUiState.PermissionRequired(LocationPermissionDecision.NOT_ASKED)
      )
  val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

  private val _monumentsLoaded = MutableStateFlow(false)

  /**
   * True once the saved monuments have been read (from the local cache when offline), or once
   * reading ended or failed. The map can initialize while this snapshot is pending.
   */
  val monumentsLoaded: StateFlow<Boolean> = _monumentsLoaded.asStateFlow()

  private val _monumentsFailed = MutableStateFlow(false)

  /**
   * True when the saved monuments could not be read, so the map tells the user instead of looking
   * as if they had no monument.
   */
  val monumentsFailed: StateFlow<Boolean> = _monumentsFailed.asStateFlow()

  /** Shares one collection subscription between map framing and filter derivation. */
  private val savedGuides: StateFlow<List<Guide>?> =
      savedGuideRepository
          .observeSavedGuides()
          .distinctUntilChanged()
          .onEmpty { emit(emptyList()) }
          .onEach { _monumentsFailed.value = false }
          .catch { exception ->
            if (exception is CancellationException) throw exception
            Log.e(TAG, "Failed to observe saved monuments", exception)
            _monumentsFailed.value = true
            _monumentsLoaded.value = true
          }
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

  /** Unfiltered personal map pins, also used to frame the camera. */
  val monuments: StateFlow<List<ExploreMonument>> =
      savedGuides
          .filterNotNull()
          .map { withContext(mapComputationDispatcher) { it.toExploreMonuments() } }
          .onEach { _monumentsLoaded.value = true }
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  /** Warms the existing personal snapshot after Home finishes loading. */
  internal suspend fun prefetchPersonalMonuments() {
    if (monumentsLoaded.value) return
    withTimeoutOrNull(PREFETCH_TIMEOUT_MILLIS) {
      combine(monuments, monumentsLoaded) { _, loaded -> loaded }.first { it }
    }
  }

  /** Reloads when observation resumes and keeps previous pins until a new snapshot arrives. */
  internal val friendMonuments: StateFlow<ExploreFriendsState> =
      observeFriends(friendRepository)
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), ExploreFriendsState())

  /** Combines live shares for the current friends and reports partial load failures. */
  private fun observeFriends(friendRepository: FriendRepository): Flow<ExploreFriendsState> = flow {
    emit(friendMonuments.value.copy(status = ExploreFriendsStatus.LOADING))
    val friendUids = friendRepository.getFriends().map { it.friendUid }.distinct()
    if (friendUids.isNotEmpty()) {
      emitAll(
          combine(friendUids.map(::observeFriendMonuments)) { friends ->
            ExploreFriendsState(
                friends =
                    friends.mapNotNull { it.getOrNull() }.filter { it.monuments.isNotEmpty() },
                status =
                    if (friends.any { it.isFailure }) ExploreFriendsStatus.FAILED
                    else ExploreFriendsStatus.LOADED,
            )
          }
      )
    } else emit(ExploreFriendsState(status = ExploreFriendsStatus.LOADED))
  }
      .catch { exception ->
        if (exception is CancellationException) throw exception
        Log.w(TAG, "Failed to load friends for Explore", exception)
        emit(friendMonuments.value.copy(status = ExploreFriendsStatus.FAILED))
      }

  /** Observes one owner's guides and loads their profile after the first mappable share. */
  private fun observeFriendMonuments(ownerUid: String): Flow<Result<ExploreFriendMonuments>> =
      flow {
        var profile: PublicProfile? = null
        var profileLoaded = false
        monumentSharingRepository.observeSharedGuidesFrom(ownerUid).collect { guides ->
          val monuments = withContext(mapComputationDispatcher) { guides.toExploreMonuments() }
          val directShareIds = mutableSetOf<String>()
          val scanDates = buildMap {
            for (guide in guides) {
              if (guide.location == null) continue
              guide.discoveryDate?.let { put(guide.id, it) }
              if (guide.shareSettings.audience == ShareAudience.SELECTED_FRIENDS)
                  directShareIds.add(guide.id)
            }
          }
          val snapshot =
              ExploreFriendMonuments(ownerUid, profile, monuments, scanDates, directShareIds)
          emit(Result.success(snapshot))
          if (!profileLoaded && monuments.isNotEmpty()) {
            profileLoaded = true
            profile = loadFriendProfile(ownerUid)
            emit(Result.success(snapshot.copy(profile = profile)))
          }
        }
      }
      .onEmpty { error("Shared guides completed without a snapshot") }
      .catch { exception ->
        if (exception is CancellationException) throw exception
        Log.w(TAG, "Failed to observe shared monuments from $ownerUid", exception)
        emit(Result.failure(exception))
      }

  /** Saved if [key] or any of the [alternateKeys] (e.g. legacy coordinate keys) is wishlisted. */
  internal suspend fun checkWishlist(
      key: String,
      alternateKeys: Set<String> = emptySet(),
  ): ExploreWishlistStatus {
    val repository = wishlistRepository ?: return ExploreWishlistStatus.UNAVAILABLE
    val wasSaved = _wishlistWrites.value[key] == ExploreWishlistWriteStatus.SAVED
    return try {
      if ((setOf(key) + alternateKeys).any { repository.isWishlisted(it) }) {
        ExploreWishlistStatus.SAVED
      } else {
        if (wasSaved) {
          _wishlistWrites.update { writes ->
            if (writes[key] == ExploreWishlistWriteStatus.SAVED) writes - key else writes
          }
        }
        ExploreWishlistStatus.NOT_SAVED
      }
    } catch (exception: CancellationException) {
      throw exception
    } catch (exception: Exception) {
      Log.w(TAG, "Failed to check Explore wishlist", exception)
      ExploreWishlistStatus.CHECK_FAILED
    }
  }

  private val _wishlistWrites =
      MutableStateFlow<Map<String, ExploreWishlistWriteStatus>>(emptyMap())

  /** The status of each add to the wishlist made from Explore, by monument wishlist key. */
  internal val wishlistWrites = _wishlistWrites.asStateFlow()

  /**
   * Adds the monument of [pin] to the wishlist, shown as saved at once. Each monument has its own
   * write, so a write that waits for the connection does not block the others; a second tap on the
   * same monument is ignored unless its write failed.
   */
  internal fun addToWishlist(pin: ExploreSharedPin) {
    val repository = wishlistRepository ?: return
    val key = pin.wishlistKey()
    val savedKeys = setOf(key, pin.guideWishlistKey(), pin.legacyWishlistKey())
    if (_wishlistWrites.value[key].let { it != null && it != ExploreWishlistWriteStatus.FAILED }) {
      return
    }
    setWishlistWrite(key, ExploreWishlistWriteStatus.PENDING)
    viewModelScope.launch {
      try {
        if (savedKeys.any { repository.isWishlisted(it) }) {
          setWishlistWrite(key, ExploreWishlistWriteStatus.SAVED)
          return@launch
        }
        repository.addToWishlist(
            WishlistItem(
                monumentKey = key,
                sourceOwnerUid = pin.ownerUid,
                sourceGuideId = pin.monument.guideId,
                monumentName = pin.monument.name,
                addedAt = System.currentTimeMillis(),
                location = pin.monument.coordinates,
            )
        )
        setWishlistWrite(key, ExploreWishlistWriteStatus.SAVED)
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Log.w(TAG, "Failed to add Explore monument to wishlist", exception)
        setWishlistWrite(key, ExploreWishlistWriteStatus.FAILED)
      }
    }
  }

  private fun setWishlistWrite(key: String, status: ExploreWishlistWriteStatus) {
    _wishlistWrites.update { it + (key to status) }
  }

  /** Looks up the friends who saved this monument to their wishlists. */
  internal suspend fun friendsWhoWishlisted(
      key: String,
      alternateKeys: Set<String> = emptySet(),
  ): List<PublicProfile> =
      try {
        wishlistRepository?.getFriendsWhoWishlisted(key, alternateKeys).orEmpty()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Log.w(TAG, "Failed to load friend wishlist information", exception)
        emptyList()
      }

  private suspend fun loadFriendProfile(ownerUid: String): PublicProfile? =
      try {
        publicProfileRepository.getProfile(ownerUid)
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Log.w(TAG, "Failed to load Explore avatar for $ownerUid", exception)
        null
      }

  private val _offlineBaseMap = MutableStateFlow<List<BaseMapPolygon>>(emptyList())

  /**
   * Country outlines drawn instead of the map tiles while offline. Empty until [loadOfflineBaseMap]
   * has been called and has finished, or if the bundled map cannot be read.
   */
  val offlineBaseMap: StateFlow<List<BaseMapPolygon>> = _offlineBaseMap.asStateFlow()

  private var offlineBaseMapRequest: Job? = null

  /**
   * Loads the offline base map once; later calls do nothing unless the previous load failed. Called
   * when Explore goes offline, so users who stay online never parse it.
   */
  fun loadOfflineBaseMap() {
    if (offlineBaseMapRequest?.isActive == true || _offlineBaseMap.value.isNotEmpty()) return
    offlineBaseMapRequest = viewModelScope.launch {
      try {
        _offlineBaseMap.value = offlineBaseMapRepository.countries()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        // The pins stay usable on an empty map, so the failure is only logged.
        Log.e(TAG, "Failed to load the offline base map", exception)
      }
    }
  }

  private val locationPermissionGranted = MutableStateFlow(false)
  private val nearbyLandmarkRetries = MutableStateFlow(0)
  private var handledNearbyRefresh = 0
  private val _nearbyRefreshing = MutableStateFlow(false)

  /** Whether an explicit refresh is pending while the previous results stay visible. */
  internal val nearbyRefreshing = _nearbyRefreshing.asStateFlow()
  private val _nearbyLocation = MutableStateFlow<Coordinates?>(null)

  /** Latest position from the existing Nearby search stream, independent of camera framing. */
  internal val nearbyLocation = _nearbyLocation.asStateFlow()

  /** Returns the distance in metres from the latest Nearby location to the landmark. */
  internal fun nearbyDistanceMetres(landmark: NearbyLandmark): Double? =
      nearbyLocation.value?.distanceTo(landmark.coordinates)

  /**
   * The last successfully loaded nearby landmarks, or null if none were loaded since location
   * permission was last granted. Kept here, not in the search flow, so that they survive when the
   * UI stops collecting [nearbyLandmarks] and collects it again; forgotten when permission is
   * revoked.
   */
  private var lastNearbyLandmarks: List<NearbyLandmark>? = null

  /**
   * Real-world landmarks around the user, recommended as places to visit, independent of ROAM user
   * data.
   *
   * While collected and while location permission is granted, follows the user's position through
   * [LocationProvider.locationUpdates] and searches the [nearbyLandmarkRepository] at each new
   * position. That repository decides when a new request is really needed. Nothing runs, and no
   * position is shared, until the UI collects this flow; updates stop shortly after it stops
   * collecting, and immediately when permission is revoked.
   *
   * Once landmarks are loaded, they stay in the state while later searches run, so markers do not
   * flicker as the user moves; a later failure keeps them in [NearbyLandmarksState.Failed]. They
   * also stay when the UI collects this flow again after it stopped, until permission is revoked.
   */
  @OptIn(ExperimentalCoroutinesApi::class)
  val nearbyLandmarks: StateFlow<NearbyLandmarksState> =
      locationPermissionGranted
          .flatMapLatest { granted ->
            val repository = nearbyLandmarkRepository
            if (granted && repository != null) nearbyLandmarkStates(repository)
            else flowOf(NearbyLandmarksState.Idle)
          }
          .stateIn(
              viewModelScope,
              SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
              NearbyLandmarksState.Idle,
          )

  private val filterSelection = MutableStateFlow(initialFilterSelection)

  /** Checks only the selected guide and reports confirmed deletion or revoked access. */
  internal suspend fun isWishlistGuideUnavailable(item: WishlistItem): Boolean {
    return try {
      val resolved = wishlistRepository?.resolveWishlistItems(listOf(item))?.singleOrNull()
      resolved is ResolvedWishlistItem.Unavailable &&
          resolved.reason != WishlistUnavailableReason.UNKNOWN
    } catch (exception: CancellationException) {
      throw exception
    } catch (exception: Exception) {
      Log.w(TAG, "Failed to check Wishlist guide availability", exception)
      false
    }
  }

  /** Retains the last Wishlist snapshot while Explore is paused or the listener reconnects. */
  private val wishlistItems: StateFlow<List<WishlistItem>> = flow {
    wishlistRepository?.observeWishlist()?.let { emitAll(it) }
  }
      .retryWhen { exception, attempt ->
        if (exception !is Exception || exception is CancellationException) throw exception
        Log.w(TAG, "Failed to observe Explore wishlist", exception)
        delay(WISHLIST_RETRY_BASE_MILLIS shl attempt.coerceAtMost(WISHLIST_RETRY_MAX_SHIFT).toInt())
        true
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  /** Map and summary state; selecting a filter only recomputes from existing snapshots. */
  internal val filteredMap: StateFlow<ExploreFilteredMap> =
      combine(
              filterSelection,
              savedGuides,
              friendMonuments,
              nearbyLandmarks,
              wishlistItems,
          ) { selection, guides, friends, nearby, wishlist ->
            val filtered =
                withContext(mapComputationDispatcher) {
                  filterExploreMap(
                      selection,
                      guides.orEmpty(),
                      friends.friends,
                      nearby,
                      friends.status,
                      wishlist,
                  )
                }
            // Prune unavailable friends only after receiving a complete snapshot.
            if (filtered.selection != selection && filterSelection.value == selection) {
              updateFilters(filtered.selection)
            }
            filtered
          }
          .stateIn(
              viewModelScope,
              SharingStarted.WhileSubscribed(),
              filterExploreMap(
                  initialFilterSelection,
                  emptyList(),
                  emptyList(),
                  NearbyLandmarksState.Idle,
                  ExploreFriendsStatus.LOADING,
              ),
          )

  /** Toggles a category or resets the selection with All. */
  internal fun toggleFilter(category: ExploreFilter) {
    updateFilters(filterSelection.value.toggle(category))
  }

  /** Toggles a friend or restores Everyone. */
  internal fun toggleFriend(uid: String?) {
    updateFilters(filterSelection.value.toggleFriend(uid))
  }

  private fun updateFilters(selection: ExploreFilterSelection) {
    if (filterSelection.value == selection) return
    filterSelection.value = selection
    saveFilterSelection(selection)
  }

  /** Searches the nearby landmarks again after [NearbyLandmarksState.Failed]; otherwise no-op. */
  fun retryNearbyLandmarks() {
    if (nearbyLandmarks.value is NearbyLandmarksState.Failed)
        nearbyLandmarkRetries.update { it + 1 }
  }

  /** Refreshes Nearby through the search stream, retrying the position lookup when needed. */
  internal fun refreshNearbyLandmarks() {
    if (
        nearbyLandmarkRepository == null ||
            !locationPermissionGranted.value ||
            _nearbyRefreshing.value
    )
        return
    _nearbyRefreshing.value = true
    nearbyLandmarkRetries.update { it + 1 }
  }

  /** Refreshes Nearby results as the search center moves and retains results on failure. */
  private fun nearbyLandmarkStates(
      repository: NearbyLandmarkRepository
  ): Flow<NearbyLandmarksState> = flow {
    // Landmarks loaded before permission was revoked must not be shown again.
    if (lastNearbyLandmarks == null) emit(NearbyLandmarksState.Idle)
    val positions =
        locationProvider
            .locationUpdates()
            .onEmpty { emit(null) }
            .onEach { _nearbyLocation.value = it }
    combine(positions, nearbyLandmarkRetries) { center, request -> center to request }
        // A search in progress is never interrupted; only the latest position is searched next.
        .conflate()
        .collect { (position, request) ->
          val shown = lastNearbyLandmarks
          val refreshing = request != handledNearbyRefresh && _nearbyRefreshing.value
          handledNearbyRefresh = request
          try {
            val center = position ?: if (refreshing) locationProvider.currentCoordinates() else null
            if (center == null) {
              // Keep what is shown when the position is temporarily lost.
              if (shown == null) emit(NearbyLandmarksState.Idle)
              return@collect
            }
            if (refreshing && _nearbyLocation.value == null) _nearbyLocation.value = center
            if (shown == null) emit(NearbyLandmarksState.Loading)
            val landmarks =
                if (refreshing) repository.refreshAround(center)
                else repository.landmarksAround(center)
            lastNearbyLandmarks = landmarks
            emit(NearbyLandmarksState.Loaded(landmarks))
          } catch (exception: CancellationException) {
            throw exception
          } catch (exception: Exception) {
            Log.w(TAG, "Failed to load nearby landmarks", exception)
            emit(NearbyLandmarksState.Failed(exception.toNearbyFailure(), shown.orEmpty()))
          } finally {
            if (refreshing) _nearbyRefreshing.value = false
          }
        }
  }

  private fun Exception.toNearbyFailure(): NearbyLandmarksFailure =
      if (this is NearbyLandmarkException.Network) NearbyLandmarksFailure.NETWORK
      else NearbyLandmarksFailure.SERVICE

  private var permissionGranted = false
  private var locationRequest: Job? = null
  private var requestGeneration = 0

  /** Receives the latest permission snapshot from the UI permission controller. */
  fun onPermissionStateChanged(
      isGranted: Boolean,
      decision: LocationPermissionDecision,
  ) {
    if (!isGranted) {
      lastNearbyLandmarks = null
      _nearbyLocation.value = null
      _nearbyRefreshing.value = false
    }
    locationPermissionGranted.value = isGranted
    if (!isGranted) {
      permissionGranted = false
      requestGeneration++
      locationRequest?.cancel()
      locationRequest = null
      _uiState.value = ExploreUiState.PermissionRequired(decision)
      return
    }

    if (!permissionGranted) {
      permissionGranted = true
      loadLocation()
    }
  }

  /** Retries the location lookup when permission is currently granted. */
  fun retryLocation() {
    if (permissionGranted) loadLocation()
  }

  /** Refreshes a retained location on entry while keeping the last usable fix visible. */
  internal fun refreshLocationOnEntry() {
    if (permissionGranted && locationRequest?.isActive != true) {
      loadLocation(keepPreviousFix = true)
    }
  }

  private fun loadLocation(keepPreviousFix: Boolean = false) {
    val generation = ++requestGeneration
    locationRequest?.cancel()
    val previousFix =
        (_uiState.value as? ExploreUiState.LocationAvailable).takeIf { keepPreviousFix }
    if (previousFix == null) _uiState.value = ExploreUiState.Loading
    locationRequest = viewModelScope.launch {
      val coordinates =
          try {
            locationProvider.currentCoordinates()
          } catch (exception: CancellationException) {
            throw exception
          } catch (exception: Exception) {
            Log.w(TAG, "Failed to load Explore location", exception)
            null
          }
      if (permissionGranted && generation == requestGeneration) {
        _uiState.value =
            coordinates?.let { ExploreUiState.LocationAvailable(it) }
                ?: previousFix
                ?: ExploreUiState.LocationUnavailable
      }
    }
  }

  private companion object {
    const val TAG = "ExploreViewModel"

    const val PREFETCH_TIMEOUT_MILLIS = 3_000L

    /** Keeps observing across short interruptions such as configuration changes. */
    const val STOP_TIMEOUT_MILLIS = 5_000L
    const val WISHLIST_RETRY_BASE_MILLIS = 1_000L
    const val WISHLIST_RETRY_MAX_SHIFT = 3L
  }
}
