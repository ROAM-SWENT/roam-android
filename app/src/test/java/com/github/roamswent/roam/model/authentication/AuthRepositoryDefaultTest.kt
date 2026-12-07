/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.model.authentication

import androidx.credentials.Credential
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.mock

class AuthRepositoryDefaultTest {

  private val testUser =
      AuthenticatedUser(
          uid = "user-1",
          displayName = "Test User",
          email = "user@example.com",
          isEmailVerified = true,
          hasEmailPasswordProvider = true,
      )

  private class UnsupportedAuthRepository(private val user: AuthenticatedUser) : AuthRepository {
    override suspend fun signInWithGoogle(credential: Credential): Result<AuthenticatedUser> =
        Result.success(user)

    override fun currentUser(): AuthenticatedUser? = null

    override fun currentUserFlow(): Flow<AuthenticatedUser?> = emptyFlow()

    override fun signOut(): Result<Unit> = Result.success(Unit)
  }

  @Test
  fun emailAuth_defaultsReportUnsupportedOperations() = runTest {
    val repository = UnsupportedAuthRepository(testUser)

    assertTrue(repository.signUpWithEmail("user@example.com", "password").isFailure)
    assertTrue(repository.signInWithEmail("user@example.com", "password").isFailure)
    assertTrue(repository.sendEmailVerification().isFailure)
    assertTrue(repository.sendPasswordResetEmail("user@example.com").isFailure)
    assertTrue(repository.changePassword("current", "newpass").isFailure)
    assertTrue(repository.resendEmailVerification().isFailure)
    assertTrue(repository.reloadEmailVerificationStatus().isFailure)
    assertFalse(repository.isEmailVerified())
    assertFalse(repository.hasPasswordProvider())
  }

  @Test
  fun accountDeletion_defaultsReportUnsupportedOperations() = runTest {
    val repository: AuthRepository = UnsupportedAuthRepository(testUser)

    assertEquals(
        "Account deletion is not supported",
        repository.deleteAccount("password").exceptionOrNull()?.message,
    )
    assertEquals(
        "Account deletion is not supported",
        repository.deleteAccount(mock<Credential>()).exceptionOrNull()?.message,
    )
  }

  @Test
  fun emailAuth_aliasesDelegateToPrimaryMethods() = runTest {
    var signedUp = false
    var signedIn = false
    val repository =
        object : AuthRepository {
          override suspend fun signInWithGoogle(credential: Credential): Result<AuthenticatedUser> =
              Result.success(testUser)

          override fun currentUser(): AuthenticatedUser? = null

          override fun currentUserFlow(): Flow<AuthenticatedUser?> = emptyFlow()

          override fun signOut(): Result<Unit> = Result.success(Unit)

          override suspend fun signUpWithEmail(
              email: String,
              password: String,
          ): Result<AuthenticatedUser> {
            signedUp = true
            return Result.success(testUser)
          }

          override suspend fun signInWithEmail(
              email: String,
              password: String,
          ): Result<AuthenticatedUser> {
            signedIn = true
            return Result.success(testUser)
          }
        }

    assertTrue(repository.signUpWithEmailAndPassword("user@example.com", "password").isSuccess)
    assertTrue(repository.signInWithEmailAndPassword("user@example.com", "password").isSuccess)
    assertTrue(signedUp)
    assertTrue(signedIn)
  }

  @Test
  fun emailAuth_aliasesReportUnsupportedByDefault() = runTest {
    val repository: AuthRepository = UnsupportedAuthRepository(testUser)

    val signUp = repository.signUpWithEmailAndPassword("user@example.com", "password")
    val signIn = repository.signInWithEmailAndPassword("user@example.com", "password")

    assertTrue(signUp.exceptionOrNull() is UnsupportedOperationException)
    assertTrue(signIn.exceptionOrNull() is UnsupportedOperationException)

    assertEquals(
        "Email/password sign-up is not supported",
        signUp.exceptionOrNull()?.message,
    )
    assertEquals(
        "Email/password sign-in is not supported",
        signIn.exceptionOrNull()?.message,
    )
  }

  @Test
  fun emailAuth_defaultFailuresContainExpectedMessages() = runTest {
    val repository: AuthRepository = UnsupportedAuthRepository(testUser)

    assertEquals(
        "Email/password sign-up is not supported",
        repository.signUpWithEmail("user@example.com", "password").exceptionOrNull()?.message,
    )
    assertEquals(
        "Email/password sign-in is not supported",
        repository.signInWithEmail("user@example.com", "password").exceptionOrNull()?.message,
    )
    assertEquals(
        "Email verification is not supported",
        repository.sendEmailVerification().exceptionOrNull()?.message,
    )
    assertEquals(
        "Password reset is not supported",
        repository.sendPasswordResetEmail("user@example.com").exceptionOrNull()?.message,
    )
    assertEquals(
        "Password changes are not supported",
        repository.changePassword("current", "newpass").exceptionOrNull()?.message,
    )
    assertEquals(
        "Email verification status is not supported",
        repository.reloadEmailVerificationStatus().exceptionOrNull()?.message,
    )
  }

  @Test
  fun resendEmailVerification_delegatesToSendEmailVerification() = runTest {
    var sendCalls = 0

    val repository =
        object : AuthRepository {
          override suspend fun signInWithGoogle(
              credential: Credential,
          ): Result<AuthenticatedUser> = Result.success(testUser)

          override fun currentUser(): AuthenticatedUser? = null

          override fun currentUserFlow(): Flow<AuthenticatedUser?> = emptyFlow()

          override fun signOut(): Result<Unit> = Result.success(Unit)

          override suspend fun sendEmailVerification(): Result<Unit> {
            sendCalls++
            return Result.success(Unit)
          }
        }

    val result = repository.resendEmailVerification()

    assertTrue(result.isSuccess)
    assertEquals(1, sendCalls)
  }
}
