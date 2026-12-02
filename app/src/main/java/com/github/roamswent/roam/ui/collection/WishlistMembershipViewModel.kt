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
    val isLoading: Boolean = true,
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
      val id: Long,
      val rollback: Boolean = false,
  ) {
    var written = false
  }

  private val _uiState = MutableStateFlow(WishlistMembershipState())
  val uiState: StateFlow<WishlistMembershipState> = _uiState.asStateFlow()
  private val items = mutableMapOf<String, WishlistItem>()
  private val confirmed = mutableMapOf<String, WishlistItem>()
  private val mutations = mutableMapOf<String, Mutation>()
  private val inFlight = mutableSetOf<Mutation>()
  private val confirmedVersions = mutableMapOf<String, Long>()
  private var latestSnapshot = emptyMap<String, WishlistItem>()
  private var hasSnapshot = false
  private var mutationId = 0L
  private var loadJob: Job? = null

  fun loadWishlistEntries() {
    loadJob?.cancel()
    _uiState.update { it.copy(isLoading = true, error = null) }
    loadJob = viewModelScope.launch {
      try {
        repository.observeWishlist().distinctUntilChanged().collect { current ->
          latestSnapshot = current.associateBy { it.monumentKey }
          hasSnapshot = true
          current.forEach { items[it.monumentKey] = it }
          val keys = confirmed.keys + latestSnapshot.keys + mutations.keys
          keys.forEach { key ->
            val mutation = mutations[key]
            if (inFlight.none { it.item.monumentKey == key }) {
              if (
                  mutation == null ||
                      (mutation.written && (key in latestSnapshot) == mutation.isWishlisted)
              ) {
                mutations.remove(key)
                setConfirmed(key, latestSnapshot[key])
              }
            }
          }
          publishMembership()
          _uiState.update { state ->
            state.copy(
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
    if (!canMutate()) return
    val item = items[monumentId]
    if (item == null) {
      _uiState.update { it.copy(mutationError = IllegalStateException("Wishlist item is missing")) }
      return
    }
    updateWishlist(item, isWishlisted)
  }

  fun toggleGuide(ownerUid: String, guide: Guide) {
    if (!canMutate()) return
    try {
      val guideKey = ownerUid to guide.id
      val existing =
          _uiState.value.wishlistedKeys
              .mapNotNull { items[it] }
              .filter { (it.sourceOwnerUid to it.sourceGuideId) == guideKey }
      if (existing.isNotEmpty()) {
        updateWishlist(existing, false)
      } else {
        val key = WishlistMonumentKey.forSharedGuide(ownerUid, guide.id)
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

  private fun publishMembership() {
    val effective = confirmed.toMutableMap()
    mutations.forEach { (key, mutation) ->
      if (mutation.isWishlisted) effective[key] = mutation.item else effective.remove(key)
    }
    _uiState.update { state ->
      state.copy(
          wishlistedKeys = effective.keys.toSet(),
          guideKeys =
              effective.values.associate {
                (it.sourceOwnerUid to it.sourceGuideId) to it.monumentKey
              },
      )
    }
  }

  private fun updateWishlist(item: WishlistItem, isWishlisted: Boolean) =
      updateWishlist(listOf(item), isWishlisted)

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
      it.copy(
          mutationError = null,
          mutationSuccess = WishlistMutationSuccess(id, isWishlisted),
      )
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
