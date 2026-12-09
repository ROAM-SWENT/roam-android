// Co-authored-by: Codex <codex@openai.com>
/*
 * This code was adapted from the bootcamp solution provided for SWENT.
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.authentication

import androidx.credentials.Credential
import androidx.credentials.CustomCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * A Firebase implementation of [AuthRepository].
 *
 * Retrieves a Google ID token via Credential Manager and authenticates the user with Firebase. Also
 * handles sign-out.
 *
 * @param auth The [FirebaseAuth] instance for Firebase authentication.
 * @param helper A [GoogleSignInHelper] to extract Google ID token credentials and convert them to
 *   Firebase credentials.
 */
class AuthRepositoryFirebase(
    private val auth: FirebaseAuth = Firebase.auth,
    private val helper: GoogleSignInHelper = DefaultGoogleSignInHelper(),
    functions: FirebaseFunctions? = null,
) : AuthRepository {

  private val functionsInstance by lazy {
    functions ?: FirebaseFunctions.getInstance(auth.app, "europe-west1")
  }

  private fun FirebaseUser.toAuthenticatedUser(): AuthenticatedUser =
      AuthenticatedUser(
          uid = uid,
          displayName = displayName,
          email = email,
          isEmailVerified = isEmailVerified,
          hasEmailPasswordProvider =
              providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID },
      )

  override suspend fun signUpWithEmail(email: String, password: String): Result<AuthenticatedUser> =
      try {
        val user =
            auth.createUserWithEmailAndPassword(email, password).await().user
                ?: return Result.failure(
                    IllegalStateException("Sign-up failed: Could not retrieve user information")
                )
        Result.success(user.toAuthenticatedUser())
      } catch (e: Exception) {
        Result.failure(mapEmailAuthError("Sign-up", e))
      }

  override suspend fun signInWithEmail(email: String, password: String): Result<AuthenticatedUser> =
      try {
        val user =
            auth.signInWithEmailAndPassword(email, password).await().user
                ?: return Result.failure(
                    IllegalStateException("Sign-in failed: Could not retrieve user information")
                )
        Result.success(user.toAuthenticatedUser())
      } catch (e: Exception) {
        Result.failure(mapEmailAuthError("Sign-in", e))
      }

  override suspend fun sendEmailVerification(): Result<Unit> =
      try {
        val user =
            auth.currentUser
                ?: return Result.failure(
                    IllegalStateException("Email verification failed: No user is signed in")
                )
        user.sendEmailVerification().await()
        Result.success(Unit)
      } catch (e: Exception) {
        Result.failure(mapEmailAuthError("Email verification", e))
      }

  override suspend fun sendPasswordResetEmail(email: String): Result<Unit> =
      try {
        auth.sendPasswordResetEmail(email).await()
        Result.success(Unit)
      } catch (e: Exception) {
        if (e is FirebaseAuthInvalidUserException && e.errorCode == "ERROR_USER_NOT_FOUND") {
          Result.success(Unit)
        } else {
          Result.failure(mapEmailAuthError("Password reset", e))
        }
      }

  override suspend fun changePassword(currentPassword: String, newPassword: String): Result<Unit> =
      try {
        val user =
            auth.currentUser
                ?: return Result.failure(
                    IllegalStateException("Password change failed: No user is signed in")
                )
        val email =
            user.email
                ?: return Result.failure(
                    IllegalStateException("Password change failed: User email is unavailable")
                )
        val credential = EmailAuthProvider.getCredential(email, currentPassword)
        user.reauthenticate(credential).await()
        user.updatePassword(newPassword).await()
        Result.success(Unit)
      } catch (e: Exception) {
        Result.failure(mapPasswordChangeError(e))
      }

  private fun mapPasswordChangeError(error: Exception): Exception {
    val reason =
        when ((error as? FirebaseAuthException)?.errorCode) {
          "ERROR_WRONG_PASSWORD",
          "ERROR_INVALID_CREDENTIAL" -> PasswordChangeFailureReason.INCORRECT_CURRENT_PASSWORD
          "ERROR_WEAK_PASSWORD" -> PasswordChangeFailureReason.WEAK_PASSWORD
          "ERROR_TOO_MANY_REQUESTS" -> PasswordChangeFailureReason.TOO_MANY_REQUESTS
          "ERROR_NETWORK_REQUEST_FAILED" -> PasswordChangeFailureReason.NETWORK
          "ERROR_REQUIRES_RECENT_LOGIN" -> PasswordChangeFailureReason.RECENT_LOGIN_REQUIRED
          else -> null
        } ?: if (error is FirebaseNetworkException) PasswordChangeFailureReason.NETWORK else null
    return if (reason != null) {
      PasswordChangeException(reason, error)
    } else {
      mapEmailAuthError("Password change", error)
    }
  }

  override suspend fun addPasswordWithGoogle(
      credential: Credential,
      password: String,
  ): Result<Unit> =
      try {
        val user =
            auth.currentUser
                ?: return Result.failure(
                    IllegalStateException("Password setup failed: No user is signed in")
                )
        val uid = user.uid
        if (user.providerData.none { it.providerId == GoogleAuthProvider.PROVIDER_ID }) {
          return Result.failure(
              IllegalStateException("Password setup failed: Google provider is not linked")
          )
        }
        if (hasPasswordProvider()) {
          return Result.failure(
              IllegalStateException("Password setup failed: Password provider is already linked")
          )
        }
        if (user.email == null) {
          return Result.failure(
              IllegalStateException("Password setup failed: User email is unavailable")
          )
        }
        if (credential !is CustomCredential || credential.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          return Result.failure(
              IllegalArgumentException("Password setup failed: Credential is not a Google ID")
          )
        }
        val idTokenCredential = helper.extractIdTokenCredential(credential.data)
        val googleCredential = helper.toFirebaseCredential(idTokenCredential.idToken)
        user.reauthenticate(googleCredential).await()
        if (auth.currentUser?.uid != uid) {
          return Result.failure(
              IllegalStateException("Password setup failed: Authenticated user changed")
          )
        }
        user.updatePassword(password).await()
        user.reload().await()
        val refreshedUser =
            auth.currentUser
                ?: return Result.failure(
                    IllegalStateException("Password setup failed: User signed out after linking")
                )
        if (refreshedUser.uid != uid || !hasPasswordProvider()) {
          return Result.failure(
              IllegalStateException("Password setup failed: Password provider was not linked")
          )
        }
        refreshedUser.getIdToken(true).await()
        Result.success(Unit)
      } catch (error: Exception) {
        Result.failure(mapPasswordSetupError(error))
      }

  override suspend fun deleteAccount(currentPassword: String): Result<Unit> =
      try {
        val user =
            auth.currentUser
                ?: return Result.failure(
                    IllegalStateException("Account deletion failed: No user is signed in")
                )
        val uid = user.uid
        val email =
            user.email
                ?: return Result.failure(
                    IllegalStateException("Account deletion failed: User email is unavailable")
                )
        user.reauthenticate(EmailAuthProvider.getCredential(email, currentPassword)).await()
        requestAccountDeletion(user, uid)
      } catch (error: CancellationException) {
        throw error
      } catch (error: Exception) {
        Result.failure(mapAccountDeletionError(error))
      }

  override suspend fun deleteAccount(credential: Credential): Result<Unit> =
      try {
        val user =
            auth.currentUser
                ?: return Result.failure(
                    IllegalStateException("Account deletion failed: No user is signed in")
                )
        val uid = user.uid
        if (user.providerData.none { it.providerId == GoogleAuthProvider.PROVIDER_ID }) {
          return Result.failure(
              IllegalStateException("Account deletion failed: Google provider is not linked")
          )
        }
        if (credential !is CustomCredential || credential.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          return Result.failure(
              IllegalArgumentException("Account deletion failed: Credential is not a Google ID")
          )
        }

        val idTokenCredential = helper.extractIdTokenCredential(credential.data)
        user.reauthenticate(helper.toFirebaseCredential(idTokenCredential.idToken)).await()
        requestAccountDeletion(user, uid)
      } catch (error: CancellationException) {
        throw error
      } catch (error: Exception) {
        Result.failure(mapAccountDeletionError(error))
      }

  private suspend fun requestAccountDeletion(user: FirebaseUser, uid: String): Result<Unit> {
    if (auth.currentUser?.uid != uid) {
      return Result.failure(
          AccountDeletionException(
              AccountDeletionFailureReason.FAILED,
              IllegalStateException("Authenticated user changed"),
          )
      )
    }
    user.getIdToken(true).await()
    if (auth.currentUser?.uid != uid) {
      return Result.failure(
          AccountDeletionException(
              AccountDeletionFailureReason.FAILED,
              IllegalStateException("Authenticated user changed"),
          )
      )
    }
    functionsInstance
        .getHttpsCallable("deleteAccount")
        .withTimeout(550, TimeUnit.SECONDS)
        .call(mapOf("expectedUid" to uid))
        .await()
    auth.signOut()
    return Result.success(Unit)
  }

  private fun mapAccountDeletionError(error: Exception): Exception {
    val reason =
        when ((error as? FirebaseAuthException)?.errorCode) {
          "ERROR_WRONG_PASSWORD",
          "ERROR_INVALID_CREDENTIAL",
          "ERROR_USER_MISMATCH" -> AccountDeletionFailureReason.INCORRECT_CREDENTIAL
          "ERROR_REQUIRES_RECENT_LOGIN" -> AccountDeletionFailureReason.RECENT_LOGIN_REQUIRED
          "ERROR_NETWORK_REQUEST_FAILED" -> AccountDeletionFailureReason.NETWORK
          else -> null
        }
            ?: when ((error as? FirebaseFunctionsException)?.code) {
              FirebaseFunctionsException.Code.FAILED_PRECONDITION,
              FirebaseFunctionsException.Code.UNAUTHENTICATED ->
                  AccountDeletionFailureReason.RECENT_LOGIN_REQUIRED
              FirebaseFunctionsException.Code.UNAVAILABLE,
              FirebaseFunctionsException.Code.DEADLINE_EXCEEDED ->
                  AccountDeletionFailureReason.NETWORK
              else -> null
            }
            ?: if (error is FirebaseNetworkException) AccountDeletionFailureReason.NETWORK else null

    return AccountDeletionException(reason ?: AccountDeletionFailureReason.FAILED, error)
  }

  private fun mapPasswordSetupError(error: Exception): Exception {
    val reason =
        when ((error as? FirebaseAuthException)?.errorCode) {
          "ERROR_USER_MISMATCH",
          "ERROR_INVALID_CREDENTIAL",
          "ERROR_CREDENTIAL_ALREADY_IN_USE",
          "ERROR_REQUIRES_RECENT_LOGIN" -> PasswordSetupFailureReason.GOOGLE_REAUTHENTICATION_FAILED
          "ERROR_WEAK_PASSWORD" -> PasswordSetupFailureReason.WEAK_PASSWORD
          "ERROR_TOO_MANY_REQUESTS" -> PasswordSetupFailureReason.TOO_MANY_REQUESTS
          "ERROR_NETWORK_REQUEST_FAILED" -> PasswordSetupFailureReason.NETWORK
          else -> null
        } ?: if (error is FirebaseNetworkException) PasswordSetupFailureReason.NETWORK else null

    return if (reason != null) {
      PasswordSetupException(reason, error)
    } else {
      mapEmailAuthError("Password setup", error)
    }
  }

  override suspend fun resendEmailVerification(): Result<Unit> = sendEmailVerification()

  /**
   * Refreshes the signed-in user from Firebase before reading the verification flag. A missing
   * session or a reload exception is returned as a failed [Result].
   */
  override suspend fun reloadEmailVerificationStatus(): Result<Boolean> =
      try {
        val user =
            auth.currentUser
                ?: return Result.failure(
                    IllegalStateException("Email verification check failed: No user is signed in")
                )
        user.reload().await()
        Result.success(user.isEmailVerified)
      } catch (e: Exception) {
        Result.failure(mapEmailAuthError("Email verification check", e))
      }

  override fun isEmailVerified(): Boolean = auth.currentUser?.isEmailVerified ?: false

  private fun mapEmailAuthError(operation: String, error: Exception): IllegalStateException {
    val message =
        if (error is FirebaseAuthException) {
          when (error.errorCode) {
            "ERROR_INVALID_EMAIL" -> "The email address is invalid"
            "ERROR_EMAIL_ALREADY_IN_USE" -> "An account already exists with this email"
            "ERROR_WEAK_PASSWORD" -> "The password is too weak"
            "ERROR_INVALID_CREDENTIAL",
            "ERROR_USER_NOT_FOUND",
            "ERROR_WRONG_PASSWORD" -> "The email or password is incorrect"
            "ERROR_USER_DISABLED" -> "This account has been disabled"
            "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts; try again later"
            "ERROR_OPERATION_NOT_ALLOWED" -> "Email/password authentication is not enabled"
            else -> error.localizedMessage ?: "Unexpected error"
          }
        } else {
          error.localizedMessage ?: "Unexpected error"
        }
    return AuthException(authFailureReason(error), "$operation failed: $message", error)
  }

  private fun authFailureReason(error: Exception): AuthFailureReason =
      when ((error as? FirebaseAuthException)?.errorCode) {
        "ERROR_INVALID_EMAIL" -> AuthFailureReason.INVALID_EMAIL
        "ERROR_EMAIL_ALREADY_IN_USE" -> AuthFailureReason.EMAIL_ALREADY_IN_USE
        "ERROR_WEAK_PASSWORD" -> AuthFailureReason.WEAK_PASSWORD
        "ERROR_INVALID_CREDENTIAL",
        "ERROR_USER_NOT_FOUND",
        "ERROR_WRONG_PASSWORD" -> AuthFailureReason.INCORRECT_CREDENTIALS
        "ERROR_USER_DISABLED" -> AuthFailureReason.USER_DISABLED
        "ERROR_TOO_MANY_REQUESTS" -> AuthFailureReason.TOO_MANY_REQUESTS
        "ERROR_NETWORK_REQUEST_FAILED" -> AuthFailureReason.NETWORK
        else ->
            if (error is FirebaseNetworkException) AuthFailureReason.NETWORK
            else AuthFailureReason.FAILED
      }

  override suspend fun signInWithGoogle(credential: Credential): Result<AuthenticatedUser> {
    return try {
      if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val idToken = helper.extractIdTokenCredential(credential.data).idToken
        val firebaseCred = helper.toFirebaseCredential(idToken)

        // Sign in with Firebase
        val user =
            auth.signInWithCredential(firebaseCred).await().user
                ?: return Result.failure(
                    IllegalStateException("Login failed : Could not retrieve user information")
                )

        return Result.success(user.toAuthenticatedUser())
      } else {
        return Result.failure(
            IllegalStateException("Login failed: Credential is not of type Google ID")
        )
      }
    } catch (e: Exception) {
      Result.failure(
          AuthException(
              authFailureReason(e),
              "Login failed: ${e.localizedMessage ?: "Unexpected error."}",
              e,
          )
      )
    }
  }

  /** Returns the currently signed-in user, or null when signed out. */
  override fun currentUser(): AuthenticatedUser? {
    return auth.currentUser?.toAuthenticatedUser()
  }

  override fun hasPasswordProvider(): Boolean =
      auth.currentUser?.providerData?.any { it.providerId == EmailAuthProvider.PROVIDER_ID } == true

  /** Emits the currently signed-in user (or null when signed out) on every auth state change. */
  /**
   * Wraps Firebase's auth-state listener in a cold flow. Each collector receives the current user
   * and subsequent auth-state callbacks, with null for signed-out state. Closing the flow removes
   * the listener.
   */
  override fun currentUserFlow(): Flow<AuthenticatedUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
      trySend(auth.currentUser?.toAuthenticatedUser())
    }
    auth.addAuthStateListener(listener)
    awaitClose { auth.removeAuthStateListener(listener) }
  }

  override fun signOut(): Result<Unit> {
    return try {
      // Firebase sign out
      auth.signOut()

      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(
          IllegalStateException("Logout failed: ${e.localizedMessage ?: "Unexpected error."}")
      )
    }
  }
}
