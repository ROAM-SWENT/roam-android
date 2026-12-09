/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.profile.FriendProfileData
import com.github.roamswent.roam.model.profile.FriendProfileRepository
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import kotlinx.coroutines.CancellationException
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
    val pendingWishlistEntryIds: Set<String> = emptySet(),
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

  /** Adds or removes a showcase monument from the signed-in user's wishlist. */
  fun toggleWishlist(entryId: String) {
    val state = _uiState.value
    val current = state.profile ?: return
    val entry = current.showcase.firstOrNull { it.id == entryId } ?: return
    val repository = wishlistRepository ?: return
    val matchingIds = current.showcase.filter { it.wishlistKey == entry.wishlistKey }.map { it.id }
    if (matchingIds.any { it in state.pendingWishlistEntryIds }) return
    _uiState.update {
      it.copy(
          wishlistError = null,
          pendingWishlistEntryIds = it.pendingWishlistEntryIds + matchingIds,
      )
    }
    viewModelScope.launch {
      try {
        if (entry.isWishlisted) {
          repository.removeFromWishlist(entry.wishlistKey)
        } else {
          repository.addToWishlist(
              WishlistItem(
                  monumentKey = entry.wishlistKey,
                  sourceOwnerUid = friendUid,
                  sourceGuideId = entry.id,
                  monumentName = entry.title,
                  addedAt = System.currentTimeMillis(),
              )
          )
        }
        _uiState.update { latest ->
          latest.copy(
              profile =
                  latest.profile?.copy(
                      showcase =
                          latest.profile.showcase.map {
                            if (it.wishlistKey == entry.wishlistKey)
                                it.copy(isWishlisted = !entry.isWishlisted)
                            else it
                          }
                  ),
          )
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update { it.copy(wishlistError = exception) }
      } finally {
        _uiState.update {
          it.copy(pendingWishlistEntryIds = it.pendingWishlistEntryIds - matchingIds.toSet())
        }
      }
    }
  }
}
