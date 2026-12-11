/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.profile.FriendProfileData
import com.github.roamswent.roam.model.profile.FriendProfileRepository
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** State used by the friend profile route. */
data class FriendProfileUiState(
    val isLoading: Boolean = false,
    val profile: FriendProfileData? = null,
    val error: Exception? = null,
    val wishlistError: Exception? = null,
)

/** Loads and maps the friend profile backend data for the friend profile screen. */
class FriendProfileViewModel(
    private val friendUid: String,
    private val repository: FriendProfileRepository,
    private val wishlistRepository: WishlistRepository? = null,
) : ViewModel() {
  private val _uiState = MutableStateFlow(FriendProfileUiState(isLoading = true))
  val uiState: StateFlow<FriendProfileUiState> = _uiState.asStateFlow()
  private var loadJob: Job? = null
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

  /** Reloads the friend's profile and accessible showcase. */
  fun load() {
    loadJob?.cancel()
    loadJob = viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isLoading = true, error = null)
      try {
        val profile = checkNotNull(repository.getFriendProfile(friendUid)) { "Profile not found" }
        var wishlistError: Exception? = null
        val showcase =
            profile.showcase.map { entry ->
              if (wishlistRepository == null) {
                entry
              } else {
                try {
                  entry.copy(isWishlisted = wishlistRepository.isWishlisted(entry.wishlistKey))
                } catch (exception: CancellationException) {
                  throw exception
                } catch (exception: Exception) {
                  wishlistError = wishlistError ?: exception
                  entry
                }
              }
            }
        _uiState.value =
            FriendProfileUiState(
                profile = profile.copy(showcase = showcase),
                wishlistError = wishlistError,
            )
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.value = FriendProfileUiState(error = exception)
      }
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
    val entry = _uiState.value.profile?.showcase?.firstOrNull { it.id == entryId } ?: return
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
      val profile = state.profile ?: return@update state
      state.copy(
          profile =
              profile.copy(
                  showcase =
                      profile.showcase.map {
                        if (it.wishlistKey == key) it.copy(isWishlisted = wishlisted) else it
                      }
              )
      )
    }
  }
}
