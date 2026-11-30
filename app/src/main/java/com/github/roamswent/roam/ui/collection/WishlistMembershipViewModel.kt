// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.github.roamswent.roam.ui.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WishlistMembershipState(
    val isLoading: Boolean = false,
    val error: Exception? = null,
    val mutationError: Exception? = null,
    val wishlistedKeys: Set<String> = emptySet(),
    val guideKeys: Map<Pair<String, String>, String> = emptyMap(),
    val mutationSuccess: WishlistMutationSuccess? = null,
)

data class WishlistMutationSuccess(val id: Long, val added: Boolean)

class WishlistMembershipViewModel(private val repository: WishlistRepository) : ViewModel() {
  /**
   * A wishlist change shown before the repository confirms it. Firestore writes only complete once
   * the server answers, so the state must not wait for them.
   */
  private class Mutation(
      val item: WishlistItem,
      val isWishlisted: Boolean,
      val previouslyWishlisted: Boolean,
  ) {
    var written = false
  }

  private val _uiState = MutableStateFlow(WishlistMembershipState())
  val uiState: StateFlow<WishlistMembershipState> = _uiState.asStateFlow()
  private val items = mutableMapOf<String, WishlistItem>()
  private val mutations = mutableMapOf<String, Mutation>()
  private var latestSnapshotKeys = emptySet<String>()
  private var mutationId = 0L
  private var loadJob: Job? = null

  fun loadWishlistEntries() {
    loadJob?.cancel()
    _uiState.update { it.copy(isLoading = true, error = null) }
    loadJob = viewModelScope.launch {
      try {
        repository.observeWishlist().distinctUntilChanged().collect { current ->
          latestSnapshotKeys = current.mapTo(mutableSetOf()) { it.monumentKey }
          current.forEach { items[it.monumentKey] = it }
          mutations.entries.removeAll { (key, mutation) ->
            mutation.written && (key in latestSnapshotKeys) == mutation.isWishlisted
          }
          val effective =
              current.filterNot { it.monumentKey in mutations } +
                  mutations.values.filter { it.isWishlisted }.map { it.item }
          _uiState.update { state ->
            state.copy(
                wishlistedKeys = effective.mapTo(mutableSetOf()) { it.monumentKey },
                guideKeys =
                    effective.associate {
                      (it.sourceOwnerUid to it.sourceGuideId) to it.monumentKey
                    },
                isLoading = false,
                error = null,
            )
          }
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update { it.copy(isLoading = false, error = exception) }
      }
    }
  }

  fun retryLoadingWishlist() = loadWishlistEntries()

  fun setWishlisted(monumentId: String, isWishlisted: Boolean) {
    val item = items[monumentId]
    if (item == null) {
      _uiState.update { it.copy(mutationError = IllegalStateException("Wishlist item is missing")) }
      return
    }
    updateWishlist(item, isWishlisted)
  }

  fun toggleGuide(ownerUid: String, guide: Guide) {
    try {
      val guideKey = ownerUid to guide.id
      val existingKey = _uiState.value.guideKeys[guideKey]
      val key = existingKey ?: WishlistMonumentKey.forSharedGuide(ownerUid, guide.id)
      val isWishlisted = existingKey != null
      val item =
          items[key]?.takeIf { isWishlisted }
              ?: WishlistItem(
                  monumentKey = key,
                  sourceOwnerUid = ownerUid,
                  sourceGuideId = guide.id,
                  monumentName = guide.monumentName,
                  addedAt = System.currentTimeMillis(),
                  location = guide.location,
              )
      updateWishlist(item, !isWishlisted)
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

  private fun applyMembership(item: WishlistItem, isWishlisted: Boolean) {
    val key = item.monumentKey
    val guideKey = item.sourceOwnerUid to item.sourceGuideId
    _uiState.update { state ->
      state.copy(
          wishlistedKeys =
              if (isWishlisted) state.wishlistedKeys + key else state.wishlistedKeys - key,
          guideKeys =
              if (isWishlisted) state.guideKeys + (guideKey to key) else state.guideKeys - guideKey,
      )
    }
  }

  /**
   * Shows the change at once and writes it in the background. The button is never locked while the
   * write is pending, as offline it only completes once the server answers. A failure restores the
   * previous state, unless a newer change of the same monument has replaced this one.
   */
  private fun updateWishlist(item: WishlistItem, isWishlisted: Boolean) {
    val key = item.monumentKey
    if (_uiState.value.isLoading || _uiState.value.error != null) return
    val mutation =
        Mutation(item, isWishlisted, previouslyWishlisted = key in _uiState.value.wishlistedKeys)
    mutations[key] = mutation
    items[key] = item
    applyMembership(item, isWishlisted)
    _uiState.update {
      it.copy(
          mutationError = null,
          mutationSuccess = WishlistMutationSuccess(++mutationId, isWishlisted),
      )
    }
    viewModelScope.launch {
      try {
        if (isWishlisted) repository.addToWishlist(item) else repository.removeFromWishlist(key)
        if (mutations[key] === mutation) {
          if ((key in latestSnapshotKeys) == isWishlisted) mutations.remove(key)
          else mutation.written = true
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        if (mutations[key] === mutation) {
          mutations.remove(key)
          applyMembership(item, mutation.previouslyWishlisted)
          _uiState.update { it.copy(mutationError = exception, mutationSuccess = null) }
        }
      }
    }
  }
}
