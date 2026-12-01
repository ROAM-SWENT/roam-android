/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.onboarding

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreOnboardingRepositoryTest {
  @get:Rule val temporaryFolder = TemporaryFolder()

  private val file by lazy { File(temporaryFolder.root, "onboarding.preferences_pb") }

  /** Runs [block] against a repository over [file], closing the DataStore afterwards. */
  private fun withRepository(block: suspend (DataStoreOnboardingRepository) -> Unit) = runBlocking {
    val job = SupervisorJob()
    try {
      val dataStore =
          PreferenceDataStoreFactory.create(
              scope = CoroutineScope(job + Dispatchers.IO),
              produceFile = { file },
          )
      block(DataStoreOnboardingRepository(dataStore))
    } finally {
      job.cancelAndJoin()
    }
  }

  @Test
  fun newUser_hasNotCompletedOnboarding() = withRepository { repository ->
    assertFalse(repository.isCompleted("alice").first())
  }

  @Test
  fun completion_isRecordedPerUser() = withRepository { repository ->
    repository.markCompleted("alice")

    assertTrue(repository.isCompleted("alice").first())
    assertFalse(repository.isCompleted("bob").first())
  }

  @Test
  fun completion_keepsEarlierUsers() = withRepository { repository ->
    repository.markCompleted("alice")
    repository.markCompleted("bob")
    repository.markCompleted("alice")

    assertTrue(repository.isCompleted("alice").first())
    assertTrue(repository.isCompleted("bob").first())
  }

  @Test
  fun completion_survivesRestart() {
    withRepository { repository -> repository.markCompleted("alice") }

    withRepository { restored -> assertTrue(restored.isCompleted("alice").first()) }
  }
}
