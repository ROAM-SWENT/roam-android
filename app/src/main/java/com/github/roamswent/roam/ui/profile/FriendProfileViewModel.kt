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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** State used by the friend profile route. */
data class FriendProfileUiState(
    val isLoading: Boolean = false,
    val profile: FriendProfileData? = null,
    val error: Exception? = null,
)

/** Loads and maps the friend profile backend data for the friend profile screen. */
class FriendProfileViewModel(
    private val friendUid: String,
    private val repository: FriendProfileRepository,
    private val wishlistRepository: WishlistRepository? = null,
) : ViewModel() {
  private val _uiState = MutableStateFlow(FriendProfileUiState(isLoading = true))
  val uiState: StateFlow<FriendProfileUiState> = _uiState.asStateFlow()

  init {
    load()
  }

  /** Reloads the friend's profile and accessible showcase. */
  fun load() {
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isLoading = true, error = null)
      try {
        val profile = repository.getFriendProfile(friendUid)
        val showcase =
            profile?.showcase?.map { entry ->
              entry.copy(
                  isWishlisted =
                      wishlistRepository?.isWishlisted(entry.wishlistKey) ?: entry.isWishlisted
              )
            }
        _uiState.value =
            FriendProfileUiState(profile = profile?.copy(showcase = showcase.orEmpty()))
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.value = FriendProfileUiState(error = exception)
      }
    }
  }

  /** Adds or removes a showcase monument from the signed-in user's wishlist. */
  fun toggleWishlist(entryId: String) {
    val current = _uiState.value.profile ?: return
    val entry = current.showcase.firstOrNull { it.id == entryId } ?: return
    val repository = wishlistRepository ?: return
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
        _uiState.value =
            _uiState.value.copy(
                profile =
                    current.copy(
                        showcase =
                            current.showcase.map {
                              if (it.id == entryId) it.copy(isWishlisted = !entry.isWishlisted)
                              else it
                            }
                    ),
                error = null,
            )
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.value = _uiState.value.copy(error = exception)
      }
    }
  }
}
