/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.profile.FriendActivity
import com.github.roamswent.roam.model.profile.FriendActivityRepository
import com.github.roamswent.roam.model.profile.FriendProfileRepository
import com.github.roamswent.roam.model.profile.FriendShowcaseEntry
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** State used by the friend profile route. Only [profile] holds back the rest of the screen. */
data class FriendProfileUiState(
    val isLoading: Boolean = false,
    val profile: PublicProfile? = null,
    val error: Exception? = null,
    val wishlistError: Exception? = null,
    /** Number of friends, or null while it is loading or when it could not be loaded. */
    val friendCount: Int? = null,
    val showcase: ProfileSectionState<List<FriendShowcaseEntry>> = ProfileSectionState.Loading,
    val activity: ProfileSectionState<List<FriendActivity>> = ProfileSectionState.Loading,
)

/** Loads and maps the friend profile backend data for the friend profile screen. */
class FriendProfileViewModel(
    private val friendUid: String,
    private val repository: FriendProfileRepository,
    private val activityRepository: FriendActivityRepository,
    private val wishlistRepository: WishlistRepository? = null,
) : ViewModel() {
  private val _uiState = MutableStateFlow(FriendProfileUiState(isLoading = true))
  val uiState: StateFlow<FriendProfileUiState> = _uiState.asStateFlow()
  private var profileJob: Job? = null
  private var friendCountJob: Job? = null
  private var showcaseJob: Job? = null
  private var activityJob: Job? = null
  private val wishlistWrites = mutableMapOf<String, WishlistWrites>()

  /** The wishlist writes of one monument: the latest request and the value last stored. */
  private class WishlistWrites {
    var latestRequest = 0
    var running = 0
    var stored = false
  }

  init {
    load()
  }

  /**
   * Reloads every part of the friend's profile. What was loaded last time is shown at once, and
   * each part is replaced as soon as its fresh version is there.
   */
  fun load() {
    val cached = repository.getCachedProfile(friendUid)
    loadProfile(cached.profile)
    loadFriendCount(cached.acceptedFriendCount)
    loadShowcase(cached.showcase)
    loadActivity()
  }

  /** A failed refresh keeps the [cached] profile, but a profile that is gone replaces it. */
  private fun loadProfile(cached: PublicProfile?) {
    profileJob?.cancel()
    _uiState.update { it.copy(isLoading = cached == null, profile = cached, error = null) }
    profileJob = viewModelScope.launch {
      val fresh =
          try {
            repository.getProfile(friendUid)
          } catch (exception: CancellationException) {
            throw exception
          } catch (exception: Exception) {
            if (cached == null) _uiState.update { it.copy(isLoading = false, error = exception) }
            return@launch
          }
      val error = if (fresh == null) IllegalStateException("Profile not found") else null
      _uiState.update { it.copy(isLoading = false, profile = fresh, error = error) }
    }
  }

  /** The count is secondary: without a [cached] one, a failure just leaves it unknown. */
  private fun loadFriendCount(cached: Int?) {
    friendCountJob?.cancel()
    _uiState.update { it.copy(friendCount = cached) }
    friendCountJob = viewModelScope.launch {
      val count = loadSection { repository.getAcceptedFriendCount(friendUid) }
      if (count is ProfileSectionState.Loaded) {
        _uiState.update { it.copy(friendCount = count.value) }
      }
    }
  }

  /** Reloads only the friend's showcase. */
  fun loadShowcase() = loadShowcase(repository.getCachedProfile(friendUid).showcase)

  /**
   * Shows the [cached] entries, then the fresh ones. Both are shown once their wishlist state is
   * known: until then, a tap on the wishlist button could do the opposite of what the user wants.
   */
  private fun loadShowcase(cached: List<FriendShowcaseEntry>?) {
    showcaseJob?.cancel()
    _uiState.update { it.copy(showcase = ProfileSectionState.Loading, wishlistError = null) }
    showcaseJob = viewModelScope.launch {
      val cachedJob = cached?.let { launch { showShowcase(it) } }
      val fresh = loadSection { repository.getShowcase(friendUid) }
      if (fresh is ProfileSectionState.Loaded) {
        cachedJob?.cancelAndJoin()
        showShowcase(fresh.value)
      } else if (cachedJob == null) {
        _uiState.update { it.copy(showcase = ProfileSectionState.Error) }
      }
    }
  }

  /**
   * Shows [entries] with their wishlist state. A monument the user added or removed while that
   * state was being read keeps what is shown: the value read may be older than the tap.
   */
  private suspend fun showShowcase(entries: List<FriendShowcaseEntry>) {
    val requestsBefore = wishlistWrites.mapValues { it.value.latestRequest }
    val (read, wishlistError) = withWishlistState(entries)
    _uiState.update { state ->
      val shown = (state.showcase as? ProfileSectionState.Loaded)?.value.orEmpty()
      val merged = read.map { entry ->
        val key = entry.wishlistKey
        val tapped = wishlistWrites[key]?.latestRequest != requestsBefore[key]
        val current = if (tapped) shown.firstOrNull { it.wishlistKey == key } else null
        if (current == null) entry else entry.copy(isWishlisted = current.isWishlisted)
      }
      state.copy(
          showcase = ProfileSectionState.Loaded(merged),
          wishlistError = wishlistError ?: state.wishlistError,
      )
    }
  }

  /** Runs [load] and turns its result into the state of a section. */
  private suspend fun <T> loadSection(load: suspend () -> T): ProfileSectionState<T> =
      try {
        ProfileSectionState.Loaded(load())
      } catch (exception: CancellationException) {
        throw exception
      } catch (_: Exception) {
        ProfileSectionState.Error
      }

  /**
   * Reads which [entries] are on the signed-in user's wishlist, all at once. An entry that could
   * not be read is returned unchanged, with the first failure.
   */
  private suspend fun withWishlistState(
      entries: List<FriendShowcaseEntry>
  ): Pair<List<FriendShowcaseEntry>, Exception?> = coroutineScope {
    val wishlist = wishlistRepository ?: return@coroutineScope entries to null
    val results =
        entries
            .map { entry ->
              async {
                try {
                  entry.copy(isWishlisted = wishlist.isWishlisted(entry.wishlistKey)) to null
                } catch (exception: CancellationException) {
                  throw exception
                } catch (exception: Exception) {
                  entry to exception
                }
              }
            }
            .awaitAll()
    results.map { it.first } to results.firstNotNullOfOrNull { it.second }
  }

  /** Reloads only the friend's recent activity. */
  fun loadActivity() {
    activityJob?.cancel()
    _uiState.update { it.copy(activity = ProfileSectionState.Loading) }
    activityJob = viewModelScope.launch {
      val activity = loadSection { activityRepository.getRecentActivity(friendUid) }
      _uiState.update { it.copy(activity = activity) }
    }
  }

  /**
   * Adds or removes a showcase monument from the signed-in user's wishlist, at once in the UI:
   * offline, Firestore keeps the change on the device until it reaches the server. A failure puts
   * back the value last stored and sets [FriendProfileUiState.wishlistError]. Like
   * [com.github.roamswent.roam.ui.loading.LoadingViewModel.toggleFavorite], the write starts
   * undispatched so leaving the screen right after the tap does not drop it.
   */
  fun toggleWishlist(entryId: String) {
    val showcase = _uiState.value.showcase as? ProfileSectionState.Loaded ?: return
    val entry = showcase.value.firstOrNull { it.id == entryId } ?: return
    val repository = wishlistRepository ?: return
    val key = entry.wishlistKey
    val wishlisted = !entry.isWishlisted
    val writes = wishlistWrites.getOrPut(key) { WishlistWrites() }
    if (writes.running == 0) writes.stored = entry.isWishlisted
    val request = ++writes.latestRequest
    writes.running++
    showWishlisted(key, wishlisted)
    _uiState.update { it.copy(wishlistError = null) }
    viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
      try {
        if (wishlisted) {
          repository.addToWishlist(
              WishlistItem(
                  monumentKey = key,
                  sourceOwnerUid = friendUid,
                  sourceGuideId = entry.id,
                  monumentName = entry.title,
                  addedAt = System.currentTimeMillis(),
              )
          )
        } else {
          repository.removeFromWishlist(key)
        }
        // Writes to the same monument are applied in order, so this value is now the stored one.
        writes.stored = wishlisted
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        // A newer request decides the final value, so only the latest one rolls back and reports.
        if (request == writes.latestRequest) {
          showWishlisted(key, writes.stored)
          _uiState.update { it.copy(wishlistError = exception) }
        }
      } finally {
        writes.running--
      }
    }
  }

  /** Shows every showcase entry of the monument [key] as [wishlisted]. */
  private fun showWishlisted(key: String, wishlisted: Boolean) {
    _uiState.update { state ->
      val showcase = state.showcase as? ProfileSectionState.Loaded ?: return@update state
      state.copy(
          showcase =
              ProfileSectionState.Loaded(
                  showcase.value.map {
                    if (it.wishlistKey == key) it.copy(isWishlisted = wishlisted) else it
                  }
              )
      )
    }
  }
}
