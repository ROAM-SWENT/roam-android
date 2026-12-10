/*
 * Portions of this code were generated and/or refined with the help of ChatGPT.
 * Portions of this code were generated with the help of GitHub Copilot.
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.authentication

import android.content.Context
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.authentication.AuthException
import com.github.roamswent.roam.model.authentication.AuthFailureReason
import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.authentication.AuthenticatedUser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class SignInViewModelTest {

  private val dispatcher = StandardTestDispatcher()
  private lateinit var repository: AuthRepository
  private lateinit var context: Context
  private lateinit var credentialManager: CredentialManager
  private lateinit var credential: Credential
  private lateinit var response: GetCredentialResponse
  private val user =
      AuthenticatedUser(
          uid = "user-1",
          displayName = "Roam Traveler",
          email = "roam@example.com",
          isEmailVerified = true,
          hasEmailPasswordProvider = false,
      )

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    repository = mock()
    whenever(repository.currentUserFlow()).thenReturn(emptyFlow())
    context = mock()
    credentialManager = mock()
    credential = mock()
    response = GetCredentialResponse(credential)
    whenever(context.getString(R.string.default_web_client_id)).thenReturn("client-id")
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /** Verifies that the ViewModel starts with the default authentication UI state. */
  @Test
  fun initialState_isEmpty() {
    whenever(repository.currentUser()).thenReturn(null)
    val viewModel = SignInViewModel(repository)

    assertEquals(AuthUIState(isRestoringSession = true), viewModel.uiState.value)
  }

  @Test
  fun initialState_restoresPersistedUser() {
    whenever(repository.currentUser()).thenReturn(user)

    val viewModel = SignInViewModel(repository)

    assertEquals(AuthUIState(user = user, isRestoringSession = true), viewModel.uiState.value)
  }

  @Test
  fun currentUserFlow_resolvesRestoredSession() =
      runTest(dispatcher) {
        val authState = MutableStateFlow<AuthenticatedUser?>(null)
        whenever(repository.currentUserFlow()).thenReturn(authState)
        val viewModel = SignInViewModel(repository)

        assertTrue(viewModel.uiState.value.isRestoringSession)
        runCurrent()
        assertFalse(viewModel.uiState.value.isRestoringSession)

        authState.value = user
        runCurrent()

        assertEquals(user, viewModel.uiState.value.user)
      }

  /**
   * Verifies that clearing the error message removes the current error without affecting the other
   * authentication state values.
   */
  @Test
  fun clearErrorMsg_removesErrorOnly() {
    val viewModel = SignInViewModel(repository)
    viewModel.clearErrorMsg()

    assertNull(viewModel.uiState.value.errorMsg)
  }

  @Test
  fun signOut_successClearsAuthenticatedUser() {
    whenever(repository.currentUser()).thenReturn(user)
    whenever(repository.signOut()).thenReturn(Result.success(Unit))
    val viewModel = SignInViewModel(repository)

    val result = viewModel.signOut()

    assertTrue(result.isSuccess)
    assertNull(viewModel.uiState.value.user)
    assertTrue(viewModel.uiState.value.signOutCompleted)
    verify(repository).signOut()
  }

  @Test
  fun signOut_failureKeepsAuthenticatedUser() {
    whenever(repository.currentUser()).thenReturn(user)
    whenever(repository.signOut()).thenReturn(Result.failure(IllegalStateException("failure")))
    val viewModel = SignInViewModel(repository)

    val result = viewModel.signOut()

    assertTrue(result.isFailure)
    assertEquals(user, viewModel.uiState.value.user)
    verify(repository).signOut()
  }

  /**
   * Verifies that a successful sign-in updates the authenticated user, stops the loading state, and
   * leaves the UI without an error or a completed sign-out status.
   */
  @Test
  fun signIn_success_updatesUserAndStopsLoading() =
      runTest(dispatcher) {
        org.mockito.kotlin
            .doReturn(response)
            .whenever(credentialManager)
            .getCredential(any<Context>(), any<GetCredentialRequest>())
        whenever(repository.signInWithGoogle(credential)).thenReturn(Result.success(user))
        val viewModel = SignInViewModel(repository)

        viewModel.signIn(context, credentialManager)
        advanceUntilIdle()

        assertEquals(user, viewModel.uiState.value.user)
        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.errorMsg)
        assertFalse(viewModel.uiState.value.signOutCompleted)
        verify(repository).signInWithGoogle(credential)
      }

  @Test
  fun clearSignedInUser_removesCachedUserAfterSignOut() =
      runTest(dispatcher) {
        org.mockito.kotlin
            .doReturn(response)
            .whenever(credentialManager)
            .getCredential(any<Context>(), any<GetCredentialRequest>())
        whenever(repository.signInWithGoogle(credential)).thenReturn(Result.success(user))
        val viewModel = SignInViewModel(repository)

        viewModel.signIn(context, credentialManager)
        advanceUntilIdle()
        viewModel.clearSignedInUser()

        assertNull(viewModel.uiState.value.user)
        assertTrue(viewModel.uiState.value.signOutCompleted)
      }

  @Test
  fun signIn_succeedsAgainAfterClearingSignedInUser() =
      runTest(dispatcher) {
        org.mockito.kotlin
            .doReturn(response)
            .whenever(credentialManager)
            .getCredential(any<Context>(), any<GetCredentialRequest>())
        whenever(repository.signInWithGoogle(credential)).thenReturn(Result.success(user))
        val viewModel = SignInViewModel(repository)

        viewModel.signIn(context, credentialManager)
        advanceUntilIdle()
        viewModel.clearSignedInUser()

        assertNull(viewModel.uiState.value.user)
        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.errorMsg)
        assertTrue(viewModel.uiState.value.signOutCompleted)

        viewModel.signIn(context, credentialManager)
        advanceUntilIdle()

        assertEquals(user, viewModel.uiState.value.user)
        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.errorMsg)
        assertFalse(viewModel.uiState.value.signOutCompleted)
        verify(repository, org.mockito.kotlin.times(2)).signInWithGoogle(credential)
      }

  /**
   * Verifies that a repository sign-in failure updates the UI with the failure message, leaves the
   * sign-out completion flag clear, and stops loading.
   */
  @Test
  fun signIn_repositoryFailure_updatesErrorWithoutCompletingSignOut() =
      runTest(dispatcher) {
        org.mockito.kotlin
            .doReturn(response)
            .whenever(credentialManager)
            .getCredential(any<Context>(), any<GetCredentialRequest>())
        whenever(repository.signInWithGoogle(credential))
            .thenReturn(
                Result.failure(
                    AuthException(AuthFailureReason.USER_DISABLED, "Login failed: disabled")
                )
            )
        val viewModel = SignInViewModel(repository)

        viewModel.signIn(context, credentialManager)
        advanceUntilIdle()

        assertEquals(
            AuthError(R.string.auth_error_user_disabled),
            viewModel.uiState.value.errorMsg,
        )
        assertFalse(viewModel.uiState.value.signOutCompleted)
        assertNull(viewModel.uiState.value.user)
        assertFalse(viewModel.uiState.value.isLoading)
      }

  /**
   * Verifies that cancelling the credential selection updates the UI with a cancellation error,
   * leaves the sign-out completion flag clear, and does not attempt repository authentication.
   */
  @Test
  fun signIn_cancellation_updatesCancellationError() =
      runTest(dispatcher) {
        org.mockito.kotlin
            .doAnswer { throw GetCredentialCancellationException("cancelled") }
            .whenever(credentialManager)
            .getCredential(any<Context>(), any<GetCredentialRequest>())
        val viewModel = SignInViewModel(repository)

        viewModel.signIn(context, credentialManager)
        advanceUntilIdle()

        assertEquals(
            AuthError(R.string.sign_in_error_cancelled),
            viewModel.uiState.value.errorMsg,
        )
        assertFalse(viewModel.uiState.value.signOutCompleted)
        verify(repository, never()).signInWithGoogle(any())
      }

  /**
   * Verifies that a credential retrieval failure updates the UI with the corresponding credential
   * error message without marking a sign-out as completed.
   */
  @Test
  fun signIn_credentialFailure_updatesCredentialError() =
      runTest(dispatcher) {
        val exception = mock<GetCredentialException>()
        whenever(exception.localizedMessage).thenReturn("credential failure")
        org.mockito.kotlin
            .doAnswer { throw exception }
            .whenever(credentialManager)
            .getCredential(any<Context>(), any<GetCredentialRequest>())
        val viewModel = SignInViewModel(repository)

        viewModel.signIn(context, credentialManager)
        advanceUntilIdle()

        assertEquals(
            AuthError(R.string.sign_in_error_credentials),
            viewModel.uiState.value.errorMsg,
        )
        assertFalse(viewModel.uiState.value.signOutCompleted)
      }

  /**
   * Verifies that an unexpected exception during credential retrieval is converted into an
   * appropriate error message without marking a sign-out as completed.
   */
  @Test
  fun signIn_unexpectedFailure_updatesUnexpectedError() =
      runTest(dispatcher) {
        org.mockito.kotlin
            .doAnswer { throw IllegalStateException("boom") }
            .whenever(credentialManager)
            .getCredential(any<Context>(), any<GetCredentialRequest>())
        val viewModel = SignInViewModel(repository)

        viewModel.signIn(context, credentialManager)
        advanceUntilIdle()

        assertEquals(
            AuthError(R.string.auth_error_generic),
            viewModel.uiState.value.errorMsg,
        )
        assertFalse(viewModel.uiState.value.signOutCompleted)
      }

  /**
   * Verifies that a second sign-in attempt made while an existing sign-in operation is still
   * loading is ignored.
   */
  @Test
  fun signIn_whileLoading_isIgnored() =
      runTest(dispatcher) {
        val result = CompletableDeferred<Result<AuthenticatedUser>>()
        repository =
            object : AuthRepository {
              override suspend fun signInWithGoogle(
                  credential: Credential
              ): Result<AuthenticatedUser> = result.await()

              override fun currentUser(): AuthenticatedUser? = null

              override fun currentUserFlow(): Flow<AuthenticatedUser?> = emptyFlow()

              override fun signOut(): Result<Unit> = Result.success(Unit)
            }
        org.mockito.kotlin
            .doReturn(response)
            .whenever(credentialManager)
            .getCredential(any<Context>(), any<GetCredentialRequest>())
        val viewModel = SignInViewModel(repository)

        viewModel.signIn(context, credentialManager)
        runCurrent()
        viewModel.signIn(context, credentialManager)
        result.complete(Result.success(user))
        advanceUntilIdle()

        verify(credentialManager, org.mockito.kotlin.times(1))
            .getCredential(any<Context>(), any<GetCredentialRequest>())
      }

  @Test
  fun signInWithEmail_successUpdatesUser() =
      runTest(dispatcher) {
        whenever(repository.signInWithEmail("roam@example.com", "password"))
            .thenReturn(Result.success(user))
        val viewModel = SignInViewModel(repository)

        viewModel.signInWithEmail("roam@example.com", "password")
        advanceUntilIdle()

        assertEquals(user, viewModel.uiState.value.user)
        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.errorMsg)
      }

  @Test
  fun signInWithEmail_validatesEmailBeforeRepository() =
      runTest(dispatcher) {
        val viewModel = SignInViewModel(repository)

        viewModel.signInWithEmail("not-an-email", "password")
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.user)
        assertEquals(R.string.auth_validation_email, viewModel.uiState.value.errorMsg?.messageRes)
        verify(repository, never()).signInWithEmail(any(), any())
      }

  @Test
  fun sendPasswordResetEmail_successUpdatesResetState() =
      runTest(dispatcher) {
        whenever(repository.sendPasswordResetEmail("roam@example.com"))
            .thenReturn(Result.success(Unit))
        val viewModel = SignInViewModel(repository)

        viewModel.sendPasswordResetEmail(" roam@example.com ")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.passwordResetEmailSent)
        assertFalse(viewModel.uiState.value.isPasswordResetLoading)
        assertNull(viewModel.uiState.value.passwordResetError)
        verify(repository).sendPasswordResetEmail("roam@example.com")
      }

  @Test
  fun sendPasswordResetEmail_rejectsInvalidEmailBeforeRepository() =
      runTest(dispatcher) {
        val viewModel = SignInViewModel(repository)

        viewModel.sendPasswordResetEmail("not-an-email")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isPasswordResetLoading)
        assertEquals(
            R.string.auth_validation_email,
            viewModel.uiState.value.passwordResetError?.messageRes,
        )
        verify(repository, never()).sendPasswordResetEmail(any())
      }

  @Test
  fun sendPasswordResetEmail_repositoryFailureUsesGenericError() =
      runTest(dispatcher) {
        whenever(repository.sendPasswordResetEmail("roam@example.com"))
            .thenReturn(Result.failure(IllegalStateException("unknown account")))
        val viewModel = SignInViewModel(repository)

        viewModel.sendPasswordResetEmail("roam@example.com")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isPasswordResetLoading)
        assertFalse(viewModel.uiState.value.passwordResetEmailSent)
        assertEquals(
            AuthError(R.string.password_reset_error),
            viewModel.uiState.value.passwordResetError,
        )
      }

  @Test
  fun sendPasswordResetEmail_ignoresDuplicateSubmissionWhileLoading() =
      runTest(dispatcher) {
        val pendingResult = CompletableDeferred<Result<Unit>>()
        var resetCalls = 0
        repository =
            object : AuthRepository {
              override suspend fun signInWithGoogle(
                  credential: Credential
              ): Result<AuthenticatedUser> = Result.failure(UnsupportedOperationException())

              override suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
                resetCalls++
                return pendingResult.await()
              }

              override fun currentUser(): AuthenticatedUser? = null

              override fun currentUserFlow(): Flow<AuthenticatedUser?> = emptyFlow()

              override fun signOut(): Result<Unit> = Result.success(Unit)
            }
        val viewModel = SignInViewModel(repository)

        viewModel.sendPasswordResetEmail("roam@example.com")
        runCurrent()
        viewModel.sendPasswordResetEmail("roam@example.com")
        pendingResult.complete(Result.success(Unit))
        advanceUntilIdle()

        assertEquals(1, resetCalls)
        assertTrue(viewModel.uiState.value.passwordResetEmailSent)
        assertFalse(viewModel.uiState.value.isPasswordResetLoading)
      }

  @Test
  fun clearPasswordResetState_clearsOnlyResetStatus() {
    val viewModel = SignInViewModel(repository)
    viewModel.sendPasswordResetEmail("not-an-email")

    val previousState = viewModel.uiState.value

    viewModel.clearPasswordResetState()

    assertNull(viewModel.uiState.value.passwordResetError)
    assertFalse(viewModel.uiState.value.passwordResetEmailSent)
    assertEquals(previousState.errorMsg, viewModel.uiState.value.errorMsg)
    assertEquals(previousState.isLoading, viewModel.uiState.value.isLoading)
  }

  @Test
  fun signUpWithEmail_sendsVerificationAndUpdatesUser() =
      runTest(dispatcher) {
        whenever(repository.signUpWithEmail("roam@example.com", "password"))
            .thenReturn(Result.success(user))
        whenever(repository.sendEmailVerification()).thenReturn(Result.success(Unit))
        val viewModel = SignInViewModel(repository)

        viewModel.signUpWithEmail("roam@example.com", "password", "password")
        advanceUntilIdle()

        assertEquals(user, viewModel.uiState.value.user)
        assertTrue(viewModel.uiState.value.verificationEmailSent)
        assertFalse(viewModel.uiState.value.isLoading)
        verify(repository).sendEmailVerification()
      }

  @Test
  fun signUpWithEmail_rejectsPasswordMismatch() =
      runTest(dispatcher) {
        val viewModel = SignInViewModel(repository)

        viewModel.signUpWithEmail("roam@example.com", "password", "different")
        advanceUntilIdle()

        assertEquals(
            R.string.auth_validation_password_confirmation,
            viewModel.uiState.value.errorMsg?.messageRes,
        )
        verify(repository, never()).signUpWithEmail(any(), any())
      }

  @Test
  fun resendAndCheckEmailVerification_updateState() =
      runTest(dispatcher) {
        whenever(repository.resendEmailVerification()).thenReturn(Result.success(Unit))
        whenever(repository.reloadEmailVerificationStatus()).thenReturn(Result.success(true))
        var verified = false
        val viewModel = SignInViewModel(repository)

        viewModel.resendEmailVerification()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.verificationEmailSent)
        viewModel.checkEmailVerification { verified = true }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.verificationEmailSent)
        assertTrue(verified)
        verify(repository).resendEmailVerification()
        verify(repository).reloadEmailVerificationStatus()
      }

  @Test
  fun signUpWithEmail_passwordMismatchDoesNotCallRepository() =
      runTest(dispatcher) {
        val viewModel = SignInViewModel(repository)

        viewModel.signUpWithEmail("user@example.com", "Password123!", "Different123!")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.errorMsg != null)
        verify(repository, never()).signUpWithEmail(any(), any())
      }

  @Test
  fun signUpWithEmail_repositoryFailureSetsError() =
      runTest(dispatcher) {
        whenever(repository.signUpWithEmail("user@example.com", "Password123!"))
            .thenReturn(Result.failure(IllegalStateException("Registration failed")))

        val viewModel = SignInViewModel(repository)
        viewModel.signUpWithEmail("user@example.com", "Password123!", "Password123!")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.errorMsg != null)
        assertNull(viewModel.uiState.value.user)
      }

  @Test
  fun signUpWithEmail_verificationFailureSetsError() =
      runTest(dispatcher) {
        whenever(repository.signUpWithEmail("user@example.com", "Password123!"))
            .thenReturn(Result.success(user))
        whenever(repository.sendEmailVerification())
            .thenReturn(Result.failure(IllegalStateException("Email failed")))

        val viewModel = SignInViewModel(repository)
        viewModel.signUpWithEmail("user@example.com", "Password123!", "Password123!")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.errorMsg != null)
        verify(repository).sendEmailVerification()
      }

  @Test
  fun resendEmailVerification_successUpdatesState() =
      runTest(dispatcher) {
        whenever(repository.resendEmailVerification()).thenReturn(Result.success(Unit))

        val viewModel = SignInViewModel(repository)
        viewModel.resendEmailVerification()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.errorMsg)
        assertTrue(viewModel.uiState.value.verificationEmailSent)
      }

  @Test
  fun resendEmailVerification_failureSetsError() =
      runTest(dispatcher) {
        whenever(repository.resendEmailVerification())
            .thenReturn(Result.failure(IllegalStateException("Failed")))

        val viewModel = SignInViewModel(repository)
        viewModel.resendEmailVerification()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.errorMsg != null)
      }

  @Test
  fun checkEmailVerification_refreshesUserSnapshotBeforeOnVerifiedWithoutFlowEmission() =
      runTest(dispatcher) {
        val unverifiedUser =
            AuthenticatedUser(
                uid = "u1",
                displayName = "Old",
                email = "a@b.com",
                isEmailVerified = false,
                hasEmailPasswordProvider = true,
            )
        val reloadedUser =
            AuthenticatedUser(
                uid = "u1",
                displayName = "Fresh",
                email = "a@b.com",
                isEmailVerified = true,
                hasEmailPasswordProvider = true,
            )
        whenever(repository.currentUserFlow()).thenReturn(emptyFlow())
        whenever(repository.currentUser()).thenReturn(unverifiedUser, reloadedUser)
        whenever(repository.reloadEmailVerificationStatus()).thenReturn(Result.success(true))

        val viewModel = SignInViewModel(repository)
        assertTrue(isUnverifiedEmailPasswordUser(viewModel.uiState.value.user))

        var callbackCalled = false
        viewModel.checkEmailVerification {
          callbackCalled = true
          val currentUser = viewModel.uiState.value.user
          assertEquals(true, currentUser?.isEmailVerified)
          assertEquals("Fresh", currentUser?.displayName)
          assertFalse(isUnverifiedEmailPasswordUser(currentUser))
        }
        advanceUntilIdle()

        assertTrue(callbackCalled)
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.verificationEmailSent)
        assertEquals(reloadedUser, viewModel.uiState.value.user)
      }

  @Test
  fun checkEmailVerification_whenCurrentUserIsNull_marksExistingUserVerified() =
      runTest(dispatcher) {
        val unverifiedUser =
            AuthenticatedUser(
                uid = "u1",
                displayName = "Old",
                email = "a@b.com",
                isEmailVerified = false,
                hasEmailPasswordProvider = true,
            )
        whenever(repository.currentUserFlow()).thenReturn(emptyFlow())
        whenever(repository.currentUser()).thenReturn(unverifiedUser, null)
        whenever(repository.reloadEmailVerificationStatus()).thenReturn(Result.success(true))

        val viewModel = SignInViewModel(repository)
        var callbackCalled = false
        viewModel.checkEmailVerification {
          callbackCalled = true
          val currentUser = viewModel.uiState.value.user
          assertEquals("u1", currentUser?.uid)
          assertEquals("Old", currentUser?.displayName)
          assertEquals(true, currentUser?.isEmailVerified)
          assertFalse(isUnverifiedEmailPasswordUser(currentUser))
        }
        advanceUntilIdle()

        assertTrue(callbackCalled)
        assertEquals(unverifiedUser.copy(isEmailVerified = true), viewModel.uiState.value.user)
      }

  @Test
  fun checkEmailVerification_whenCurrentUserHasDifferentUid_keepsExistingUserVerified() =
      runTest(dispatcher) {
        val unverifiedUser =
            AuthenticatedUser(
                uid = "u1",
                displayName = "Old",
                email = "a@b.com",
                isEmailVerified = false,
                hasEmailPasswordProvider = true,
            )
        val otherUser =
            AuthenticatedUser(
                uid = "u2",
                displayName = "Other",
                email = "other@b.com",
                isEmailVerified = true,
                hasEmailPasswordProvider = true,
            )
        whenever(repository.currentUserFlow()).thenReturn(emptyFlow())
        whenever(repository.currentUser()).thenReturn(unverifiedUser, otherUser)
        whenever(repository.reloadEmailVerificationStatus()).thenReturn(Result.success(true))

        val viewModel = SignInViewModel(repository)
        var callbackCalled = false
        viewModel.checkEmailVerification {
          callbackCalled = true
          val currentUser = viewModel.uiState.value.user
          assertEquals("u1", currentUser?.uid)
          assertEquals("Old", currentUser?.displayName)
          assertEquals(true, currentUser?.isEmailVerified)
          assertFalse(isUnverifiedEmailPasswordUser(currentUser))
        }
        advanceUntilIdle()

        assertTrue(callbackCalled)
        assertEquals(unverifiedUser.copy(isEmailVerified = true), viewModel.uiState.value.user)
      }

  @Test
  fun checkEmailVerificationStatus_notVerifiedSetsError() =
      runTest(dispatcher) {
        whenever(repository.reloadEmailVerificationStatus()).thenReturn(Result.success(false))

        val viewModel = SignInViewModel(repository)
        var callbackCalled = false

        viewModel.checkEmailVerification { callbackCalled = true }
        advanceUntilIdle()

        assertFalse(callbackCalled)
        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.errorMsg != null)
      }

  @Test
  fun checkEmailVerificationStatus_failureSetsError() =
      runTest(dispatcher) {
        whenever(repository.reloadEmailVerificationStatus())
            .thenReturn(Result.failure(IllegalStateException("Network error")))

        val viewModel = SignInViewModel(repository)
        var callbackCalled = false

        viewModel.checkEmailVerification { callbackCalled = true }
        advanceUntilIdle()

        assertFalse(callbackCalled)
        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.errorMsg != null)
      }

  @Test
  fun signInWithEmail_repositoryFailureSetsError() =
      runTest(dispatcher) {
        whenever(repository.signInWithEmail("roam@example.com", "password"))
            .thenReturn(
                Result.failure(
                    AuthException(
                        AuthFailureReason.INCORRECT_CREDENTIALS,
                        "Sign-in failed: The email or password is incorrect",
                    )
                )
            )

        val viewModel = SignInViewModel(repository)

        viewModel.signInWithEmail("roam@example.com", "password")
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertFalse(state.isLoading)
        assertNull(state.user)
        assertEquals(AuthError(R.string.auth_error_incorrect_credentials), state.errorMsg)
      }

  @Test
  fun toAuthError_mapsEveryReasonToATranslatedMessage() {
    val expected =
        mapOf(
            AuthFailureReason.INVALID_EMAIL to R.string.auth_validation_email,
            AuthFailureReason.EMAIL_ALREADY_IN_USE to R.string.auth_error_email_in_use,
            AuthFailureReason.WEAK_PASSWORD to R.string.auth_error_weak_password,
            AuthFailureReason.INCORRECT_CREDENTIALS to R.string.auth_error_incorrect_credentials,
            AuthFailureReason.USER_DISABLED to R.string.auth_error_user_disabled,
            AuthFailureReason.TOO_MANY_REQUESTS to R.string.auth_error_too_many_requests,
            AuthFailureReason.NETWORK to R.string.auth_error_network,
            AuthFailureReason.FAILED to R.string.auth_error_generic,
        )

    assertEquals(AuthFailureReason.entries.toSet(), expected.keys)
    expected.forEach { (reason, messageRes) ->
      assertEquals(AuthError(messageRes), AuthException(reason, "technical").toAuthError())
    }
  }

  @Test
  fun toAuthError_usesGenericMessageForOtherFailures() {
    assertEquals(
        AuthError(R.string.auth_error_generic),
        IllegalStateException("Sign-in failed: Could not retrieve user information").toAuthError(),
    )
  }

  @Test
  fun isUnverifiedEmailPasswordUser_evaluatesAllCases() {
    assertFalse(isUnverifiedEmailPasswordUser(null))
    assertFalse(
        isUnverifiedEmailPasswordUser(
            user.copy(isEmailVerified = true, hasEmailPasswordProvider = true)
        )
    )
    assertFalse(
        isUnverifiedEmailPasswordUser(
            user.copy(isEmailVerified = false, hasEmailPasswordProvider = false)
        )
    )
    assertTrue(
        isUnverifiedEmailPasswordUser(
            user.copy(isEmailVerified = false, hasEmailPasswordProvider = true)
        )
    )
  }
}
