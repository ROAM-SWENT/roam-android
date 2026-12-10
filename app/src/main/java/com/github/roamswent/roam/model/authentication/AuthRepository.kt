/*
 * This code was adapted from the bootcamp solution provided for SWENT.
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.authentication

import androidx.credentials.Credential
import kotlinx.coroutines.flow.Flow

enum class PasswordChangeFailureReason {
  INCORRECT_CURRENT_PASSWORD,
  WEAK_PASSWORD,
  TOO_MANY_REQUESTS,
  NETWORK,
  RECENT_LOGIN_REQUIRED,
}

class PasswordChangeException(
    val reason: PasswordChangeFailureReason,
    cause: Throwable,
) : Exception(cause)

enum class PasswordSetupFailureReason {
  GOOGLE_REAUTHENTICATION_FAILED,
  WEAK_PASSWORD,
  TOO_MANY_REQUESTS,
  NETWORK,
}

class PasswordSetupException(
    val reason: PasswordSetupFailureReason,
    cause: Throwable,
) : Exception(cause)

enum class AccountDeletionFailureReason {
  INCORRECT_CREDENTIAL,
  RECENT_LOGIN_REQUIRED,
  NETWORK,
  FAILED,
}

class AccountDeletionException(
    val reason: AccountDeletionFailureReason,
    cause: Throwable,
) : Exception(cause)

/** Why a sign-in, sign-up or email verification request failed, so the UI can explain it. */
enum class AuthFailureReason {
  INVALID_EMAIL,
  EMAIL_ALREADY_IN_USE,
  WEAK_PASSWORD,
  INCORRECT_CREDENTIALS,
  USER_DISABLED,
  TOO_MANY_REQUESTS,
  NETWORK,
  FAILED,
}

/**
 * A failed sign-in, sign-up or email verification request. [message] is technical and meant for
 * logs; the UI shows a translated text chosen from [reason].
 */
class AuthException(
    val reason: AuthFailureReason,
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)

/** Handles authentication operations such as signing in with Google and signing out. */
interface AuthRepository {

  /**
   * Signs in the user using a Google account through the Credential Manager API.
   *
   * @return A [Result] containing an [AuthenticatedUser] on success, or an exception on failure.
   */
  suspend fun signInWithGoogle(credential: Credential): Result<AuthenticatedUser>

  /** Creates a user with an email and password. */
  suspend fun signUpWithEmail(email: String, password: String): Result<AuthenticatedUser> =
      Result.failure(UnsupportedOperationException("Email/password sign-up is not supported"))

  /** Signs in a user with an email and password. */
  suspend fun signInWithEmail(email: String, password: String): Result<AuthenticatedUser> =
      Result.failure(UnsupportedOperationException("Email/password sign-in is not supported"))

  /** Sends a verification email to the currently signed-in user. */
  suspend fun sendEmailVerification(): Result<Unit> =
      Result.failure(UnsupportedOperationException("Email verification is not supported"))

  /** Sends a password reset email to the given address. */
  suspend fun sendPasswordResetEmail(email: String): Result<Unit> =
      Result.failure(UnsupportedOperationException("Password reset is not supported"))

  /** Reauthenticates the current user with their current password, then updates it. */
  suspend fun changePassword(currentPassword: String, newPassword: String): Result<Unit> =
      Result.failure(UnsupportedOperationException("Password changes are not supported"))

  /** Reauthenticates with Google and sets a password on the current account. */
  suspend fun addPasswordWithGoogle(credential: Credential, password: String): Result<Unit> =
      Result.failure(UnsupportedOperationException("Adding a password is not supported"))

  /** Reauthenticates the current account and requests permanent account deletion. */
  suspend fun deleteAccount(currentPassword: String): Result<Unit> =
      Result.failure(UnsupportedOperationException("Account deletion is not supported"))

  /** Reauthenticates the current account with Google and requests permanent account deletion. */
  suspend fun deleteAccount(credential: Credential): Result<Unit> =
      Result.failure(UnsupportedOperationException("Account deletion is not supported"))

  /** Resends a verification email to the currently signed-in user. */
  suspend fun resendEmailVerification(): Result<Unit> = sendEmailVerification()

  /** Reloads the current user and reports whether their email has been verified. */
  suspend fun reloadEmailVerificationStatus(): Result<Boolean> =
      Result.failure(UnsupportedOperationException("Email verification status is not supported"))

  /** Returns the locally cached email verification status. */
  fun isEmailVerified(): Boolean = false

  /** Firebase-named aliases for email/password authentication. */
  suspend fun signUpWithEmailAndPassword(
      email: String,
      password: String,
  ): Result<AuthenticatedUser> = signUpWithEmail(email, password)

  suspend fun signInWithEmailAndPassword(
      email: String,
      password: String,
  ): Result<AuthenticatedUser> = signInWithEmail(email, password)

  /** Returns the currently signed-in user, or null when signed out. */
  fun currentUser(): AuthenticatedUser?

  /** Returns whether the current user has an email/password provider linked. */
  fun hasPasswordProvider(): Boolean = false

  /** Emits the currently signed-in user (or null when signed out) on every auth state change. */
  fun currentUserFlow(): Flow<AuthenticatedUser?>

  /**
   * Signs out the currently authenticated user and clears the credential state.
   *
   * @return A [Result] indicating success or failure.
   */
  fun signOut(): Result<Unit>
}
