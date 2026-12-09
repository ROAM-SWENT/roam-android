// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/**
 * Holds the ViewModels that belong to the signed-in user, such as the data Home loads before it
 * opens.
 *
 * Kept in the activity's ViewModelStore, so these ViewModels survive configuration changes. When
 * the user signs out or another user signs in, [retainOnly] clears the previous user's ViewModels,
 * which stops their work, so no data or listener of one account reaches the next.
 *
 * [ownerFor] only looks up or creates an owner, so it is safe to call during composition; the
 * clearing happens in [retainOnly], which belongs in an effect that runs once composition applied.
 */
class UserSessionViewModelStore : ViewModel() {
  private val owners = mutableMapOf<String, ViewModelStoreOwner>()

  /** Returns the owner of [userId]'s ViewModels, or null when no user is signed in. */
  fun ownerFor(userId: String?): ViewModelStoreOwner? = userId?.let { uid ->
    owners.getOrPut(uid) {
      val store = ViewModelStore()
      object : ViewModelStoreOwner {
        override val viewModelStore: ViewModelStore = store
      }
    }
  }

  /** Clears the ViewModels of every user but [userId], or of every user when it is null. */
  fun retainOnly(userId: String?) {
    val others = owners.keys.filter { it != userId }
    others.forEach { uid -> owners.remove(uid)?.viewModelStore?.clear() }
  }

  override fun onCleared() {
    retainOnly(null)
  }
}
