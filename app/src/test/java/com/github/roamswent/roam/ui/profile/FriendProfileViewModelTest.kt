/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.profile

import com.github.roamswent.roam.model.profile.FriendProfileData
import com.github.roamswent.roam.model.profile.FriendProfileRepository
import com.github.roamswent.roam.model.profile.FriendShowcaseEntry
import com.github.roamswent.roam.model.profile.PublicProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FriendProfileViewModelTest {
  private val dispatcher = kotlinx.coroutines.test.StandardTestDispatcher()

  @org.junit.Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @org.junit.After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun loadPublishesProfileAndShowcase() = runTest {
    val data =
        FriendProfileData(
            PublicProfile("friend-1", "Alice", verifiedMonumentCount = 4),
            listOf(FriendShowcaseEntry("guide-1", "Tower", "Geneva, Switzerland")),
        )
    val viewModel = FriendProfileViewModel("friend-1", FakeRepository(data))

    advanceUntilIdle()

    assertEquals(data, viewModel.uiState.value.profile)
    assertTrue(!viewModel.uiState.value.isLoading)
    assertEquals(null, viewModel.uiState.value.error)
  }

  @Test
  fun loadPublishesErrors() = runTest {
    val viewModel =
        FriendProfileViewModel("friend-1", FakeRepository(failure = IllegalStateException()))

    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.error is IllegalStateException)
    assertTrue(!viewModel.uiState.value.isLoading)
  }

  private class FakeRepository(
      private val data: FriendProfileData? = null,
      private val failure: Exception? = null,
  ) : FriendProfileRepository {
    override suspend fun getFriendProfile(friendUid: String): FriendProfileData? {
      failure?.let { throw it }
      return data
    }
  }
}
