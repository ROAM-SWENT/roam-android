/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.model.interests

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UserInterestsRepositoryTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val preferences = context.getSharedPreferences("user_interests", Context.MODE_PRIVATE)

  @Before
  fun clearPreferences() {
    preferences.edit().clear().commit()
  }

  @After
  fun clearPreferencesAfterTest() {
    preferences.edit().clear().commit()
  }

  @Test
  fun getUserInterests_returnsNotAskedWithNoInterestsByDefault() {
    val repository = SharedPreferencesUserInterestsRepository(context)

    assertEquals(
        UserInterestsState(hasBeenAsked = false, interests = emptyList()),
        repository.getUserInterests(),
    )
  }

  @Test
  fun saveInterests_recordsAskedStateAndInterests() {
    val repository = SharedPreferencesUserInterestsRepository(context)

    repository.saveInterests(listOf("art", "history"))

    assertEquals(
        UserInterestsState(hasBeenAsked = true, interests = listOf("art", "history")),
        repository.getUserInterests(),
    )
  }

  @Test
  fun skipInterests_recordsAskedStateWithoutInterests() {
    val repository = SharedPreferencesUserInterestsRepository(context)

    repository.skipInterests()

    assertEquals(
        UserInterestsState(hasBeenAsked = true, interests = emptyList()),
        repository.getUserInterests(),
    )
  }

  @Test
  fun savedInterests_persistForANewRepositoryInstance() {
    SharedPreferencesUserInterestsRepository(context).saveInterests(listOf("architecture", "food"))

    assertEquals(
        UserInterestsState(hasBeenAsked = true, interests = listOf("architecture", "food")),
        SharedPreferencesUserInterestsRepository(context).getUserInterests(),
    )
  }

  @Test
  fun getUserInterests_returnsEmptyListForMalformedStoredDataAndPreservesAskedState() {
    preferences
        .edit()
        .putBoolean("has_been_asked", true)
        .putString("interests", "not json")
        .commit()

    assertEquals(
        UserInterestsState(hasBeenAsked = true, interests = emptyList()),
        SharedPreferencesUserInterestsRepository(context).getUserInterests(),
    )
  }

  @Test
  fun saveInterests_replacesPreviouslySavedInterests() {
    val repository = SharedPreferencesUserInterestsRepository(context)
    repository.saveInterests(listOf("art", "history"))

    repository.saveInterests(listOf("nature"))

    assertEquals(
        UserInterestsState(hasBeenAsked = true, interests = listOf("nature")),
        repository.getUserInterests(),
    )
  }

  @Test
  fun updateInterests_persistsInterestsWithoutMarkingPromptAsked() {
    val repository = SharedPreferencesUserInterestsRepository(context)

    repository.updateInterests(listOf("Architecture", "History"))

    assertEquals(
        UserInterestsState(hasBeenAsked = false, interests = listOf("Architecture", "History")),
        repository.getUserInterests(),
    )
  }

  @Test
  fun updateInterests_preservesAlreadyAskedState() {
    val repository = SharedPreferencesUserInterestsRepository(context)
    repository.skipInterests()

    repository.updateInterests(listOf("Nature"))

    assertEquals(
        UserInterestsState(hasBeenAsked = true, interests = listOf("Nature")),
        repository.getUserInterests(),
    )
  }

  @Test
  fun clear_removesSavedInterestsAndAskedState() {
    val repository = SharedPreferencesUserInterestsRepository(context)
    repository.saveInterests(listOf("art", "history"))

    repository.clear()

    assertEquals(
        UserInterestsState(hasBeenAsked = false, interests = emptyList()),
        repository.getUserInterests(),
    )
  }

  @Test
  fun clear_defaultIsNoOpForExistingImplementations() {
    val state = UserInterestsState(hasBeenAsked = true, interests = listOf("art"))
    val repository =
        object : UserInterestsRepository {
          override fun getUserInterests() = state

          override fun updateInterests(interests: List<String>) {}

          override fun saveInterests(interests: List<String>) {}

          override fun skipInterests() {}
        }

    repository.clear()

    assertEquals(state, repository.getUserInterests())
  }
}
