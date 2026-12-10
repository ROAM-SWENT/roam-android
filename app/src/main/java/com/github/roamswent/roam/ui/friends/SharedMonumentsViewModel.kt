// Co-authored-by: Codex <codex@openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.friends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.MonumentLocality
import com.github.roamswent.roam.model.location.MonumentLocalityResolver
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State of the screen listing the monuments shared with the user.
 *
 * @property cards The cards of the current page, most recently shared first; undated shares last.
 * @property pageIndex Zero-based index of the current page.
 * @property pageCount Number of pages, at least 1 even when there is no card.
 * @property isLoading Whether the shared monuments are being loaded.
 * @property isRefreshing Whether the load in progress was started by
 *   [SharedMonumentsViewModel.refresh], as opposed to the first load.
 * @property error Failure to load the shared monuments, cleared by the next load.
 * @property partialLoadError Whether the last load skipped a friend whose shares could not be read,
 *   until [SharedMonumentsViewModel.clearPartialLoadError] or the next load.
 * @property wishlistError Whether the last wishlist change failed, until [clearWishlistError].
 */
data class SharedMonumentsUiState(
    val cards: List<SharedMonumentCardState> = emptyList(),
    val pageIndex: Int = 0,
    val pageCount: Int = 1,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: Exception? = null,
    val partialLoadError: Boolean = false,
    val wishlistError: Boolean = false,
) {
  val hasPrevious: Boolean
    get() = pageIndex > 0

  val hasNext: Boolean
    get() = pageIndex < pageCount - 1
}

/**
 * Builds the cards of the monuments friends shared with the user and serves them one page at a
 * time, so that the screen only passes cards to a list and forwards the user's actions.
 *
 * The guides of each friend are read in parallel and sorted by their guide-wide share date. Legacy
 * shares without a date come last in repository order. A friend whose guides cannot be read is
 * skipped and reported as a partial load; loading only fails when no friend could be read at all.
 * The city and country of the visible cards are resolved lazily, and the wishlist state follows the
 * wishlist repository.
 */
internal class SharedMonumentsViewModel(
    private val friendRepository: FriendRepository,
    private val publicProfileRepository: PublicProfileRepository,
    private val monumentSharingRepository: MonumentSharingRepository,
    private val wishlistRepository: WishlistRepository,
    private val localityResolver: MonumentLocalityResolver,
    private val pageSize: Int = DEFAULT_PAGE_SIZE,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {
  private class SharedEntry(
      val ownerUid: String,
      val friendName: String?,
      val friendAvatarBytes: ByteArray?,
      val guide: Guide,
  ) {
    val id = "$ownerUid/${guide.id}"
  }

  private class LoadedEntries(val entries: List<SharedEntry>, val hasSkippedFriends: Boolean)

  private val _uiState = MutableStateFlow(SharedMonumentsUiState())
  val uiState: StateFlow<SharedMonumentsUiState> = _uiState.asStateFlow()

  private var entries: List<SharedEntry> = emptyList()
  private var wishlistByGuide: Map<Pair<String, String>, List<WishlistItem>> = emptyMap()
  private val localities = mutableMapOf<Pair<String, Coordinates>, MonumentLocality>()
  private var pageIndex = 0
  private var error: Exception? = null
  private var partialLoadError = false
  private var isLoading = true
  private var isRefreshing = false
  private var wishlistError = false
  private var loadJob: Job? = null
  private var localityJob: Job? = null

  init {
    require(pageSize > 0) { "pageSize must be positive" }
    viewModelScope.launch {
      wishlistRepository
          .observeWishlist()
          // Without the wishlist, cards simply show no monument as saved.
          .catch {}
          .collect { items ->
            wishlistByGuide = items.groupBy { it.sourceOwnerUid to it.sourceGuideId }
            publish()
          }
    }
    load(isRefresh = false)
  }

  /**
   * Reloads shares on the user's request, unless a load is already running (an active load absorbs
   * duplicate requests). Only such a load is exposed as [SharedMonumentsUiState.isRefreshing]. A
   * failed refresh preserves the previous entries and exposes the error.
   */
  fun refresh() = load(isRefresh = true)

  private fun load(isRefresh: Boolean) {
    if (loadJob?.isActive == true) return
    isLoading = true
    isRefreshing = isRefresh
    error = null
    partialLoadError = false
    publish()
    loadJob = viewModelScope.launch {
      try {
        val loaded = loadEntries()
        entries = loaded.entries.sortedByDescending { it.guide.shareSettings.sharedAtMillis }
        partialLoadError = loaded.hasSkippedFriends
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        error = exception
      }
      isLoading = false
      isRefreshing = false
      publish()
    }
  }

  fun nextPage() = goToPage(pageIndex + 1)

  fun previousPage() = goToPage(pageIndex - 1)

  /** Shows the page at [index], ignoring an index outside the available pages. */
  fun goToPage(index: Int) {
    if (index !in 0 until pageCount() || index == pageIndex) return
    pageIndex = index
    publish()
  }

  /** Adds the monument of [card] to the wishlist, or removes it when already there. */
  fun toggleWishlist(card: SharedMonumentCardState) {
    val entry = entries.firstOrNull { it.id == card.id } ?: return
    viewModelScope.launch {
      try {
        val saved = wishlistByGuide[entry.ownerUid to entry.guide.id].orEmpty()
        if (saved.isNotEmpty()) {
          saved.forEach { wishlistRepository.removeFromWishlist(it.monumentKey) }
        } else {
          val key = WishlistMonumentKey.forSharedGuide(entry.ownerUid, entry.guide)
          wishlistRepository.addToWishlist(
              WishlistItem(
                  monumentKey = key,
                  sourceOwnerUid = entry.ownerUid,
                  sourceGuideId = entry.guide.id,
                  monumentName = entry.guide.monumentName,
                  addedAt = clockMillis(),
                  location = entry.guide.location,
              )
          )
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (_: Exception) {
        wishlistError = true
        publish()
      }
    }
  }

  fun clearWishlistError() {
    wishlistError = false
    publish()
  }

  /** Clears [SharedMonumentsUiState.partialLoadError] once the UI has shown it. */
  fun clearPartialLoadError() {
    partialLoadError = false
    publish()
  }

  /**
   * Loads each distinct friend's shares concurrently. Returns successful results when some friend
   * loads fail, flagging the skipped friends, or propagates the first failure when every friend
   * load fails.
   */
  private suspend fun loadEntries(): LoadedEntries {
    val friendUids = friendRepository.getFriends().map { it.friendUid }.distinct()
    val results = coroutineScope {
      friendUids.map { uid -> async { runCatchingNonCancellation { loadFriend(uid) } } }.awaitAll()
    }
    if (results.isNotEmpty() && results.all { it.isFailure }) {
      throw checkNotNull(results.first().exceptionOrNull())
    }
    return LoadedEntries(
        entries = results.flatMap { it.getOrDefault(emptyList()) },
        hasSkippedFriends = results.any { it.isFailure },
    )
  }

  private suspend fun loadFriend(uid: String): List<SharedEntry> {
    val guides = monumentSharingRepository.getSharedGuidesFrom(uid)
    if (guides.isEmpty()) return emptyList()
    val profile = runCatchingNonCancellation { publicProfileRepository.getProfile(uid) }.getOrNull()
    return guides.map {
      SharedEntry(uid, profile?.username?.takeIf(String::isNotBlank), profile?.avatarBytes, it)
    }
  }

  private fun pageCount() = maxOf(1, (entries.size + pageSize - 1) / pageSize)

  private fun publish() {
    resolveLocalities(render())
  }

  /** Publishes the state and returns the entries of the current page. */
  private fun render(): List<SharedEntry> {
    pageIndex = pageIndex.coerceIn(0, pageCount() - 1)
    val pageEntries = entries.drop(pageIndex * pageSize).take(pageSize)
    _uiState.update {
      SharedMonumentsUiState(
          cards = pageEntries.map(::toCard),
          pageIndex = pageIndex,
          pageCount = pageCount(),
          isLoading = isLoading,
          isRefreshing = isRefreshing,
          error = error,
          partialLoadError = partialLoadError,
          wishlistError = wishlistError,
      )
    }
    return pageEntries
  }

  private fun toCard(entry: SharedEntry): SharedMonumentCardState {
    val locality = entry.guide.location?.let { localities[entry.id to it] }
    return SharedMonumentCardState(
        ownerUid = entry.ownerUid,
        guideId = entry.guide.id,
        friendName = entry.friendName,
        friendAvatarBytes = entry.friendAvatarBytes,
        sharedAtMillis = entry.guide.shareSettings.sharedAtMillis,
        monumentName = entry.guide.monumentName,
        city = locality?.city,
        country = locality?.country,
        photoBytes = entry.guide.photoBytes,
        isWishlisted = wishlistByGuide[entry.ownerUid to entry.guide.id]?.isNotEmpty() == true,
    )
  }

  /** Resolves the places of the visible cards not resolved yet, replacing any pending lookup. */
  private fun resolveLocalities(pageEntries: List<SharedEntry>) {
    localityJob?.cancel()
    val missing = pageEntries.filter { entry ->
      entry.guide.location?.let { entry.id to it !in localities } == true
    }
    if (missing.isEmpty()) return
    localityJob = viewModelScope.launch {
      for (entry in missing) {
        val location = checkNotNull(entry.guide.location)
        val locality =
            try {
              localityResolver.resolve(location)
            } catch (exception: CancellationException) {
              throw exception
            } catch (_: Exception) {
              null
            }
        coroutineContext.ensureActive()
        val city = locality?.city?.trim()?.takeIf(String::isNotEmpty)
        val country = locality?.country?.trim()?.takeIf(String::isNotEmpty)
        if (city != null || country != null) {
          localities[entry.id to location] = MonumentLocality(city, country)
        }
        render()
      }
    }
  }

  private suspend fun <T> runCatchingNonCancellation(block: suspend () -> T): Result<T> =
      try {
        Result.success(block())
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Result.failure(exception)
      }

  private companion object {
    const val DEFAULT_PAGE_SIZE = 10
  }
}
