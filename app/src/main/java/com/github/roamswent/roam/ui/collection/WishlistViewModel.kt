// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationName
import com.github.roamswent.roam.model.location.LocationNameResolver
import com.github.roamswent.roam.model.wishlist.FriendScannedMonument
import com.github.roamswent.roam.model.wishlist.FriendScannedMonumentsSource
import com.github.roamswent.roam.model.wishlist.FriendWishlistedMonument
import com.github.roamswent.roam.model.wishlist.FriendWishlistedMonumentsSource
import com.github.roamswent.roam.model.wishlist.ResolvedWishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.model.wishlist.WishlistUnavailableReason
import com.github.roamswent.roam.model.wishlist.normalizeSharedMonumentName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WishlistMonument(
    val id: String,
    val name: String,
    val city: String = "",
    val country: String = "",
    val photoUrl: String? = null,
    val scannedBy: List<WishlistFriend> = emptyList(),
    val wishlistedBy: List<WishlistFriend> = emptyList(),
    val isWishlisted: Boolean = true,
    val photoBytes: ByteArray? = null,
    val unavailable: Boolean = false,
    val unavailableReason: WishlistUnavailableReason? = null,
    val location: Coordinates? = null,
    val sourceOwnerUid: String? = null,
    val sourceGuideId: String? = null,
    val wikidataId: String? = null,
)

data class WishlistFriend(
    val name: String,
    val avatarUrl: String? = null,
    val avatarBytes: ByteArray? = null,
)

/** Removed items remain visible until the next explicit load. */
data class WishlistUiState(
    val monuments: List<WishlistMonument> = emptyList(),
    val refreshVersion: Long = 0,
    val isLoading: Boolean = false,
    val error: Exception? = null,
    val mutationError: Exception? = null,
    val wishlistedKeys: Set<String> = emptySet(),
    val guideKeys: Map<Pair<String, String>, String> = emptyMap(),
    val scannedByError: Exception? = null,
    val wishlistedByError: Exception? = null,
    val mutationSuccess: WishlistMutationSuccess? = null,
    val isRefreshingAvailability: Boolean = false,
    val availabilityError: Exception? = null,
) {
  /**
   * Whether the monument of [guide], as shared by [ownerUid], is on the wishlist: saved from this
   * guide, or under its monument key from another friend's guide of the same monument.
   */
  fun isGuideWishlisted(ownerUid: String, guide: Guide): Boolean =
      (ownerUid to guide.id) in guideKeys ||
          WishlistMonumentKey.forSharedGuideOrNull(ownerUid, guide) in wishlistedKeys
}

data class WishlistMutationSuccess(val id: Long, val added: Boolean)

class WishlistViewModel(
    private val repository: WishlistRepository,
    private val friendScansSource: FriendScannedMonumentsSource? = null,
    private val friendWishlistsSource: FriendWishlistedMonumentsSource? = null,
    private val locationNameResolver: LocationNameResolver = LocationNameResolver { null },
) : ViewModel() {
  /**
   * A wishlist change shown before the repository confirms it. Firestore writes only complete once
   * the server answers, so the state must not wait for them.
   */
  private class Mutation(
      val item: WishlistItem,
      val isWishlisted: Boolean,
      val id: Long,
      val rollback: Boolean = false,
  ) {
    var written = false
  }

  private val _uiState = MutableStateFlow(WishlistUiState(isLoading = true))
  val uiState: StateFlow<WishlistUiState> = _uiState.asStateFlow()
  private val items = mutableMapOf<String, WishlistItem>()
  private val confirmed = mutableMapOf<String, WishlistItem>()
  private val mutations = mutableMapOf<String, Mutation>()
  private val inFlight = mutableSetOf<Mutation>()
  private val confirmedVersions = mutableMapOf<String, Long>()
  private var latestSnapshot = emptyMap<String, WishlistItem>()
  private var hasSnapshot = false
  private var mutationId = 0L
  private val resolutions = mutableMapOf<String, ResolvedWishlistItem>()
  private var guideAccess: Set<Pair<String, String>>? = null
  private val locationNames = mutableMapOf<Coordinates, LocationName>()
  private val resolvingLocations = mutableSetOf<Coordinates>()
  private var resolvesGuides = true
  private var loadJob: Job? = null
  private var scansJob: Job? = null
  private var wishlistsJob: Job? = null
  private var availabilityJob: Job? = null
  private var friendScans = emptyMap<String, FriendScannedMonument>()
  private var friendWishlists = emptyMap<String, FriendWishlistedMonument>()

  /** Observes the wishlist and resolves its guides, photos and place names for display. */
  fun loadWishlist() = observe(resolveGuides = true)

  /**
   * Only observes which monuments and guides are saved, for screens that just need a bookmark
   * state. It resolves and geocodes nothing, and ignores snapshots that changed no entry.
   */
  fun loadWishlistEntries() = observe(resolveGuides = false)

  private fun observe(resolveGuides: Boolean) {
    resolvesGuides = resolveGuides
    // A new load reads every guide again, so the result reflects the current access.
    resolutions.clear()
    loadJob?.cancel()
    _uiState.update { it.copy(isLoading = true, error = null) }
    loadJob = viewModelScope.launch {
      var first = true
      try {
        val snapshots =
            if (resolveGuides) repository.observeWishlist()
            else repository.observeWishlist().distinctUntilChanged()
        snapshots.collectLatest { current ->
          // Only entries not resolved yet are read, so a snapshot that changes one entry does not
          // read every guide again.
          val unresolved =
              if (resolveGuides) current.filter { resolutions[it.monumentKey]?.item != it }
              else emptyList()
          if (unresolved.isNotEmpty()) {
            repository.resolveWishlistItems(unresolved).forEach {
              resolutions[it.item.monumentKey] = it
            }
          }
          latestSnapshot = current.associateBy { it.monumentKey }
          hasSnapshot = true
          current.forEach { items[it.monumentKey] = it }
          reconcile()
          resolutions.keys.retainAll(latestSnapshot.keys + mutations.keys)
          val resolvedByKey = resolutions.toMap()
          _uiState.update { state ->
            val effective = effectiveItems()
            val keys = effective.mapTo(mutableSetOf()) { it.monumentKey }
            if (!resolveGuides) {
              return@update state.copy(
                  wishlistedKeys = keys,
                  guideKeys = guideKeysOf(effective),
                  isLoading = false,
                  error = null,
              )
            }
            val known = state.monuments.associateBy { it.id }
            val previous = if (first) emptyMap() else known
            val monuments =
                effective.map { item ->
                  val result = resolvedByKey[item.monumentKey]?.takeIf { it.item == item }
                  val existing = known[item.monumentKey]
                  val monument =
                      if (result == null && item.monumentKey in mutations && existing != null) {
                        existing.copy(isWishlisted = true)
                      } else {
                        resolve(WishlistMonument(item.monumentKey, item.monumentName), item, result)
                      }
                  decorate(monument)
                } + previous.values.filter { it.id !in keys }.map { it.copy(isWishlisted = false) }
            state.copy(
                monuments = monuments.sortedBy { it.name.lowercase() },
                wishlistedKeys = keys,
                guideKeys = guideKeysOf(effective),
                refreshVersion = if (first) state.refreshVersion + 1 else state.refreshVersion,
                isLoading = false,
                error = null,
            )
          }
          first = false
          if (resolveGuides) resolveLocationNames()
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update { it.copy(isLoading = false, error = exception) }
      }
    }
  }

  fun retryLoadingWishlist() = observe(resolvesGuides)

  /**
   * Resolves the referenced guides again, so a guide that was deleted or is no longer shared stops
   * looking available. It runs when the guides shared by friends change; a failure is ignored.
   */
  fun refreshAvailability() = refreshGuides(manual = false)

  /** Same as [refreshAvailability] for the Retry button: it reports its progress and failure. */
  fun retryAvailability() = refreshGuides(manual = true)

  fun clearAvailabilityError() {
    _uiState.update { it.copy(availabilityError = null) }
  }

  private fun refreshGuides(manual: Boolean) {
    if (_uiState.value.isRefreshingAvailability) return
    availabilityJob?.cancel()
    if (manual)
        _uiState.update { it.copy(isRefreshingAvailability = true, availabilityError = null) }
    availabilityJob = viewModelScope.launch {
      try {
        val targets =
            _uiState.value.monuments.filter { it.isWishlisted }.mapNotNull { items[it.id] }
        if (targets.isEmpty()) return@launch
        val resolved = repository.resolveWishlistItems(targets)
        resolved.forEach { resolutions[it.item.monumentKey] = it }
        val resolvedByKey = resolved.associateBy { it.item.monumentKey }
        _uiState.update { state ->
          state.copy(
              monuments =
                  state.monuments.map { monument ->
                    val item = items[monument.id]
                    val result = resolvedByKey[monument.id]
                    if (
                        item == null ||
                            result == null ||
                            result.item != item ||
                            !monument.isWishlisted
                    )
                        monument
                    else decorate(resolve(monument, item, result))
                  }
          )
        }
        resolveLocationNames()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        if (manual) _uiState.update { it.copy(availabilityError = exception) }
      } finally {
        if (manual) _uiState.update { it.copy(isRefreshingAvailability = false) }
      }
    }
  }

  fun retryLoadingScannedFriends() {
    val source = friendScansSource ?: return
    scansJob?.cancel()
    guideAccess = null
    _uiState.update { it.copy(scannedByError = null) }
    scansJob = viewModelScope.launch {
      try {
        source.observe().collect { scans ->
          friendScans = byQidAndName(scans, { it.key }, { it.wikidataId }, { it.displayName })
          _uiState.update { state ->
            state.copy(
                monuments =
                    state.monuments.map { monument ->
                      monument.copy(scannedBy = friendsFor(monument))
                    },
                scannedByError = null,
            )
          }
          val access =
              scans
                  .flatMap { scan -> scan.friends.flatMap { f -> f.guideIds.map { f.uid to it } } }
                  .toSet()
          val changed = guideAccess != null && access != guideAccess
          guideAccess = access
          if (changed) refreshAvailability()
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        friendScans = emptyMap()
        _uiState.update {
          it.copy(
              monuments = it.monuments.map { monument -> monument.copy(scannedBy = emptyList()) },
              scannedByError = exception,
          )
        }
      }
    }
  }

  fun retryLoadingWishlistFriends() {
    val source = friendWishlistsSource ?: return
    wishlistsJob?.cancel()
    _uiState.update { it.copy(wishlistedByError = null) }
    wishlistsJob = viewModelScope.launch {
      try {
        source.observe().collect { wishlists ->
          friendWishlists =
              byQidAndName(wishlists, { it.key }, { it.wikidataId }, { it.displayName })
          _uiState.update { state ->
            state.copy(
                monuments =
                    state.monuments.map { monument ->
                      monument.copy(wishlistedBy = wishlistingFriendsFor(monument))
                    },
                wishlistedByError = null,
            )
          }
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        friendWishlists = emptyMap()
        _uiState.update {
          it.copy(
              monuments =
                  it.monuments.map { monument -> monument.copy(wishlistedBy = emptyList()) },
              wishlistedByError = exception,
          )
        }
      }
    }
  }

  /** Loads the wishlist and starts the friend observations when the Wishlist tab is shown. */
  fun onWishlistShown() {
    loadWishlist()
    startFriendObservation()
  }

  /** Starts the friend observations unless they already run. */
  fun startFriendObservation() {
    if (scansJob?.isActive != true) retryLoadingScannedFriends()
    if (wishlistsJob?.isActive != true) retryLoadingWishlistFriends()
  }

  /** Closes the friends' listeners while the wishlist is not shown. */
  fun stopFriendObservation() {
    scansJob?.cancel()
    wishlistsJob?.cancel()
    availabilityJob?.cancel()
    _uiState.update { it.copy(isRefreshingAvailability = false) }
  }

  fun retryLoadingFriends() {
    retryLoadingScannedFriends()
    retryLoadingWishlistFriends()
  }

  private fun resolve(
      base: WishlistMonument,
      item: WishlistItem,
      result: ResolvedWishlistItem?,
  ): WishlistMonument =
      when (result) {
        is ResolvedWishlistItem.Available ->
            base.copy(
                name = result.guide.monumentName,
                photoBytes = result.guide.photoBytes,
                unavailable = false,
                unavailableReason = null,
                location = result.guide.location ?: item.location,
                sourceOwnerUid = item.sourceOwnerUid,
                sourceGuideId = item.sourceGuideId,
                wikidataId =
                    result.guide.wikidataId ?: WishlistMonumentKey.wikidataIdOf(item.monumentKey),
            )
        // A guide that cannot be read must not keep showing what it used to share.
        else ->
            base.copy(
                name = item.monumentName,
                photoBytes = null,
                unavailable = true,
                unavailableReason =
                    (result as? ResolvedWishlistItem.Unavailable)?.reason
                        ?: WishlistUnavailableReason.UNKNOWN,
                location = item.location,
                sourceOwnerUid = item.sourceOwnerUid,
                sourceGuideId = null,
                wikidataId = WishlistMonumentKey.wikidataIdOf(item.monumentKey),
            )
      }

  private fun decorate(monument: WishlistMonument): WishlistMonument {
    val name = monument.location?.let(locationNames::get)
    return monument.copy(
        city = name?.city.orEmpty(),
        country = name?.country.orEmpty(),
        scannedBy = friendsFor(monument),
        wishlistedBy = wishlistingFriendsFor(monument),
    )
  }

  /**
   * Looks the place names up outside the wishlist collector: a slow or failing lookup must neither
   * delay nor stop wishlist updates. Without a name, the coordinates stay shown.
   */
  private fun resolveLocationNames() {
    _uiState.value.monuments
        .filter { it.isWishlisted }
        .mapNotNull { it.location }
        .distinct()
        .filter { it !in locationNames && resolvingLocations.add(it) }
        .forEach { coordinates ->
          viewModelScope.launch {
            try {
              val name = locationNameResolver.resolve(coordinates)
              if (name != null) {
                locationNames[coordinates] = name
                _uiState.update { state ->
                  state.copy(
                      monuments =
                          state.monuments.map {
                            if (it.location == coordinates)
                                it.copy(city = name.city, country = name.country)
                            else it
                          }
                  )
                }
              }
            } catch (exception: CancellationException) {
              throw exception
            } catch (_: Exception) {
              // Treated as "no name".
            } finally {
              resolvingLocations.remove(coordinates)
            }
          }
        }
  }

  /**
   * Indexes monuments by key, and also by name for those matched by QID, so a monument without QID
   * still finds the friends who have it under a QID. A QID key always wins over a name.
   */
  private fun <T> byQidAndName(
      monuments: List<T>,
      key: (T) -> String,
      wikidataId: (T) -> String?,
      displayName: (T) -> String,
  ): Map<String, T> {
    val index = linkedMapOf<String, T>()
    monuments.forEach { index[key(it)] = it }
    monuments
        .filter { wikidataId(it) != null }
        .forEach { index.putIfAbsent(normalizeSharedMonumentName(displayName(it)), it) }
    return index
  }

  /** Matches by QID, then by name for monuments or friends' entries without one. */
  private fun <T> Map<String, T>.lookup(qid: String?, name: String): T? =
      qid?.let(::get) ?: get(normalizeSharedMonumentName(name))

  private fun wishlistingFriendsFor(monument: WishlistMonument): List<WishlistFriend> =
      friendWishlists.lookup(monument.wikidataId, monument.name)?.friends.orEmpty().map {
        WishlistFriend(name = it.profile?.username.orEmpty(), avatarBytes = it.profile?.avatarBytes)
      }

  private fun friendsFor(monument: WishlistMonument): List<WishlistFriend> =
      friendScans
          .lookup(monument.wikidataId, monument.name)
          ?.friends
          .orEmpty()
          .sortedBy { it.uid != monument.sourceOwnerUid }
          .map {
            WishlistFriend(
                name = it.profile?.username.orEmpty(),
                avatarBytes = it.profile?.avatarBytes,
            )
          }

  fun setWishlisted(monumentId: String, isWishlisted: Boolean) {
    if (!canMutate()) return
    val item = items[monumentId]
    if (item == null) {
      _uiState.update { it.copy(mutationError = IllegalStateException("Wishlist item is missing")) }
      return
    }
    updateWishlist(listOf(item), isWishlisted)
  }

  fun toggleGuide(ownerUid: String, guide: Guide) {
    if (!canMutate()) return
    try {
      val key = WishlistMonumentKey.forSharedGuide(ownerUid, guide)
      val existing =
          WishlistMonumentKey.savedForSharedGuide(
              _uiState.value.wishlistedKeys.mapNotNull { items[it] },
              ownerUid,
              guide,
          )
      if (existing.isNotEmpty()) {
        updateWishlist(existing, false)
      } else {
        val item =
            WishlistItem(
                monumentKey = key,
                sourceOwnerUid = ownerUid,
                sourceGuideId = guide.id,
                monumentName = guide.monumentName,
                addedAt = System.currentTimeMillis(),
                location = guide.location,
            )
        updateWishlist(listOf(item), true)
      }
    } catch (exception: IllegalArgumentException) {
      _uiState.update { it.copy(mutationError = exception) }
    }
  }

  fun clearMutationError() {
    _uiState.update { it.copy(mutationError = null) }
  }

  fun clearMutationSuccess(id: Long) {
    _uiState.update { if (it.mutationSuccess?.id == id) it.copy(mutationSuccess = null) else it }
  }

  private fun canMutate() = hasSnapshot && !_uiState.value.isLoading && _uiState.value.error == null

  private fun setConfirmed(key: String, item: WishlistItem?) {
    if (item == null) confirmed.remove(key) else confirmed[key] = item
  }

  private fun effectiveItems(): List<WishlistItem> {
    val effective = confirmed.toMutableMap()
    mutations.forEach { (key, mutation) ->
      if (mutation.isWishlisted) effective[key] = mutation.item else effective.remove(key)
    }
    return effective.values.toList()
  }

  private fun guideKeysOf(effective: List<WishlistItem>) = effective.associate {
    (it.sourceOwnerUid to it.sourceGuideId) to it.monumentKey
  }

  private fun publishMembership() {
    val effective = effectiveItems()
    val keys = effective.mapTo(mutableSetOf()) { it.monumentKey }
    _uiState.update { state ->
      state.copy(
          wishlistedKeys = keys,
          guideKeys = guideKeysOf(effective),
          monuments = state.monuments.map { it.copy(isWishlisted = it.id in keys) },
      )
    }
  }

  /** Takes the snapshot as the confirmed state of every entry without a pending write. */
  private fun reconcile() {
    (confirmed.keys + latestSnapshot.keys + mutations.keys).forEach { key ->
      val mutation = mutations[key]
      if (
          inFlight.none { it.item.monumentKey == key } &&
              (mutation == null ||
                  (mutation.written && (key in latestSnapshot) == mutation.isWishlisted))
      ) {
        mutations.remove(key)
        setConfirmed(key, latestSnapshot[key])
      }
    }
  }

  /**
   * Shows the change at once and writes it in the background. The button is never locked while the
   * write is pending, as offline it only completes once the server answers. A failure restores the
   * last confirmed state, unless a newer change of the same monument has replaced this one.
   */
  private fun updateWishlist(changedItems: List<WishlistItem>, isWishlisted: Boolean) {
    val id = ++mutationId
    val changes = changedItems.map { item ->
      Mutation(item, isWishlisted, id).also {
        mutations[item.monumentKey] = it
        items[item.monumentKey] = item
        inFlight.add(it)
      }
    }
    publishMembership()
    _uiState.update {
      it.copy(mutationError = null, mutationSuccess = WishlistMutationSuccess(id, isWishlisted))
    }
    changes.forEach { mutation -> viewModelScope.launch { writeMutation(mutation) } }
  }

  private suspend fun writeMutation(mutation: Mutation) {
    val item = mutation.item
    val key = item.monumentKey
    try {
      if (mutation.isWishlisted) repository.addToWishlist(item)
      else repository.removeFromWishlist(key)
      inFlight.remove(mutation)
      if (mutation.id > (confirmedVersions[key] ?: 0L)) {
        confirmedVersions[key] = mutation.id
        setConfirmed(key, item.takeIf { mutation.isWishlisted })
        if (mutations[key] == null || mutations[key]?.rollback == true) mutations[key] = mutation
      }
      mutation.written = true
      settleMutation(key)
      publishMembership()
    } catch (exception: CancellationException) {
      if (rollbackMutation(mutation)) {
        _uiState.update {
          it.copy(
              mutationSuccess =
                  it.mutationSuccess?.takeUnless { success -> success.id == mutation.id }
          )
        }
      }
      throw exception
    } catch (exception: Exception) {
      if (rollbackMutation(mutation)) {
        _uiState.update {
          it.copy(
              mutationError = exception,
              mutationSuccess =
                  it.mutationSuccess?.takeUnless { success -> success.id == mutation.id },
          )
        }
      }
    }
  }

  private fun rollbackMutation(mutation: Mutation): Boolean {
    inFlight.remove(mutation)
    val key = mutation.item.monumentKey
    if (mutations[key] === mutation) {
      mutations.remove(key)
      if ((key in latestSnapshot) != (key in confirmed)) {
        mutations[key] =
            Mutation(
                    confirmed[key] ?: mutation.item,
                    key in confirmed,
                    mutation.id,
                    rollback = true,
                )
                .also { it.written = true }
      }
      publishMembership()
      return true
    }
    settleMutation(key)
    publishMembership()
    return false
  }

  private fun settleMutation(key: String) {
    val current = mutations[key]
    if (
        current != null &&
            current.written &&
            inFlight.none { it.item.monumentKey == key } &&
            (key in latestSnapshot) == current.isWishlisted
    ) {
      mutations.remove(key)
      setConfirmed(key, latestSnapshot[key])
    }
  }
}
