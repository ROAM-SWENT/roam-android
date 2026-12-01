/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.onboarding

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.onboardingDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "onboarding")

/**
 * Stores the completion state on the device, per user, so it survives app restarts and another
 * account signing in on the same device still sees the onboarding once.
 */
class DataStoreOnboardingRepository
internal constructor(private val dataStore: DataStore<Preferences>) : OnboardingRepository {
  constructor(context: Context) : this(context.applicationContext.onboardingDataStore)

  override fun isCompleted(userId: String): Flow<Boolean> =
      dataStore.data
          .map { preferences -> userId in preferences[COMPLETED_USER_IDS_KEY].orEmpty() }
          .distinctUntilChanged()

  override suspend fun markCompleted(userId: String) {
    dataStore.edit { preferences ->
      preferences[COMPLETED_USER_IDS_KEY] = preferences[COMPLETED_USER_IDS_KEY].orEmpty() + userId
    }
  }

  private companion object {
    val COMPLETED_USER_IDS_KEY = stringSetPreferencesKey("completed_user_ids")
  }
}
