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

  /** Reloads every part of the friend's profile. Each one is shown as soon as it is there. */
  fun load() {
    loadProfile()
    loadFriendCount()
    loadShowcase()
    loadActivity()
  }

  private fun loadProfile() {
    profileJob?.cancel()
    _uiState.update { it.copy(isLoading = true, error = null) }
    profileJob = viewModelScope.launch {
      try {
        val profile = checkNotNull(repository.getProfile(friendUid)) { "Profile not found" }
        _uiState.update { it.copy(isLoading = false, profile = profile) }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update { it.copy(isLoading = false, profile = null, error = exception) }
      }
    }
  }

  /** The count is secondary: a failure leaves it unknown instead of failing the profile. */
  private fun loadFriendCount() {
    friendCountJob?.cancel()
    friendCountJob = viewModelScope.launch {
      val count = loadSection { repository.getAcceptedFriendCount(friendUid) }
      _uiState.update { it.copy(friendCount = (count as? ProfileSectionState.Loaded)?.value) }
    }
  }

  /**
   * Reloads only the friend's showcase. Entries are shown once their wishlist state is known: until
   * then, a tap on the wishlist button could do the opposite of what the user wants.
   */
  fun loadShowcase() {
    showcaseJob?.cancel()
    _uiState.update { it.copy(showcase = ProfileSectionState.Loading, wishlistError = null) }
    showcaseJob = viewModelScope.launch {
      val showcase = loadSection { withWishlistState(repository.getShowcase(friendUid)) }
      _uiState.update {
        when (showcase) {
          is ProfileSectionState.Loaded -> {
            val (entries, wishlistError) = showcase.value
            it.copy(
                showcase = ProfileSectionState.Loaded(entries),
                wishlistError = wishlistError,
            )
          }
          else -> it.copy(showcase = ProfileSectionState.Error)
        }
      }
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
