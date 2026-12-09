// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class UserSessionViewModelStoreTest {
  private class TrackedViewModel : ViewModel() {
    var cleared = false
      private set

    override fun onCleared() {
      cleared = true
    }
  }

  private fun tracked(owner: ViewModelStoreOwner): TrackedViewModel =
      ViewModelProvider(
          owner,
          object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = TrackedViewModel() as T
          },
      )[TrackedViewModel::class.java]

  /** Creates the holder in a store, as the activity does, so it can be cleared like one. */
  private fun sessionStore(activityStore: ViewModelStore): UserSessionViewModelStore =
      ViewModelProvider(
          object : ViewModelStoreOwner {
            override val viewModelStore = activityStore
          },
          object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                UserSessionViewModelStore() as T
          },
      )[UserSessionViewModelStore::class.java]

  @Test
  fun noSignedInUserHasNoOwner() {
    assertNull(UserSessionViewModelStore().ownerFor(null))
  }

  @Test
  fun sameUserKeepsTheSameViewModels() {
    val sessions = UserSessionViewModelStore()
    val first = tracked(checkNotNull(sessions.ownerFor("uid-a")))
    sessions.retainOnly("uid-a")

    val again = tracked(checkNotNull(sessions.ownerFor("uid-a")))

    assertSame(first, again)
    assertFalse(first.cleared)
  }

  @Test
  fun lookingUpAnotherUserDoesNotClearThePreviousOne() {
    val sessions = UserSessionViewModelStore()
    val userA = tracked(checkNotNull(sessions.ownerFor("uid-a")))

    val userB = tracked(checkNotNull(sessions.ownerFor("uid-b")))

    assertFalse(userA.cleared)
    assertNotSame(userA, userB)
  }

  @Test
  fun retainingAnotherUserClearsThePreviousUsersViewModels() {
    val sessions = UserSessionViewModelStore()
    val userA = tracked(checkNotNull(sessions.ownerFor("uid-a")))
    val userB = tracked(checkNotNull(sessions.ownerFor("uid-b")))

    sessions.retainOnly("uid-b")

    assertTrue(userA.cleared)
    assertFalse(userB.cleared)
    assertSame(userB, tracked(checkNotNull(sessions.ownerFor("uid-b"))))
    assertNotSame(userA, tracked(checkNotNull(sessions.ownerFor("uid-a"))))
  }

  @Test
  fun signingOutClearsTheUsersViewModels() {
    val sessions = UserSessionViewModelStore()
    val userA = tracked(checkNotNull(sessions.ownerFor("uid-a")))

    sessions.retainOnly(null)

    assertTrue(userA.cleared)
    assertNotSame(userA, tracked(checkNotNull(sessions.ownerFor("uid-a"))))
  }

  @Test
  fun clearingTheActivityClearsTheUsersViewModels() {
    val activityStore = ViewModelStore()
    val userA = tracked(checkNotNull(sessionStore(activityStore).ownerFor("uid-a")))

    activityStore.clear()

    assertTrue(userA.cleared)
  }
}
