/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Codex <codex@openai.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.endtoend.support

import com.github.roamswent.roam.model.achievement.PendingAchievementEvaluationStore
import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.authentication.AuthenticatedUser
import com.github.roamswent.roam.model.notification.NotificationInstallationRepository
import com.github.roamswent.roam.model.profile.ProfileRepository
import com.github.roamswent.roam.model.profile.UserProfile

/*
 * Fakes for the signed-in account: Google sign-in, the account profile, and the settings
 * dependencies that would otherwise write to Firestore or the device's preferences.
 */

/** Counts taps on the sign-in button without opening Google's sign-in screen. */
class FakeFirebaseSignIn {
  var signInCalls = 0
    private set

  fun signIn() {
    signInCalls++
  }
}

/** Makes the test fail if sign-in unexpectedly calls the authentication repository. */
class FakeAuthRepository : AuthRepository {
  override suspend fun signInWithGoogle(
      credential: androidx.credentials.Credential
  ): Result<AuthenticatedUser> =
      Result.failure(AssertionError("The fake sign-in override should handle this interaction"))

  override fun currentUser(): AuthenticatedUser? = null

  override fun currentUserFlow(): kotlinx.coroutines.flow.Flow<AuthenticatedUser?> =
      kotlinx.coroutines.flow.flowOf(null)

  override fun signOut(): Result<Unit> = Result.success(Unit)
}

class FakeProfileRepository : ProfileRepository {
  override suspend fun loadProfile(): Result<UserProfile> =
      Result.success(UserProfile("Roam User", "roam@example.com", "Google"))
}

/** Notification registration that does nothing, so no installation is written to Firestore. */
class NoOpNotificationInstallationRepository : NotificationInstallationRepository {
  override suspend fun synchronizeCurrentInstallation() = Unit

  override suspend fun saveInstallationId(installationId: String) = Unit

  override suspend fun removeCurrentInstallation() = Unit
}

/** Achievement retry store that never has a pending evaluation, so no preferences are written. */
class NoOpPendingAchievementEvaluationStore : PendingAchievementEvaluationStore {
  override fun isPending(): Boolean = false

  override fun markPending() = Unit

  override fun clearPending() = Unit
}
