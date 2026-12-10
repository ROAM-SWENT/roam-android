/*
 * Portions of this code were generated and/or refined with the help of ChatGPT.
 * Portions of this code were generated with the help of GitHub Copilot.
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.authentication

import android.os.Bundle
import androidx.credentials.Credential
import androidx.credentials.CustomCredential
import com.google.android.gms.tasks.Tasks
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GetTokenResult
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserInfo
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.HttpsCallableReference
import com.google.firebase.functions.HttpsCallableResult
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.CALLS_REAL_METHODS
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class AuthRepositoryFirebaseTest {

  private lateinit var auth: FirebaseAuth
  private lateinit var helper: GoogleSignInHelper
  private lateinit var repository: AuthRepositoryFirebase
  private lateinit var credential: CustomCredential
  private lateinit var user: FirebaseUser
  private lateinit var expectedUser: AuthenticatedUser
  private lateinit var functions: FirebaseFunctions
  private lateinit var callable: HttpsCallableReference

  @Before
  fun setUp() {
    auth = mock()
    helper = mock()
    functions = mock()
    callable = mock()
    whenever(functions.getHttpsCallable("deleteAccount")).thenReturn(callable)
    whenever(callable.withTimeout(550, TimeUnit.SECONDS)).thenReturn(callable)
    repository = AuthRepositoryFirebase(auth, helper, functions)
    credential = CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())
    user = mock()
    whenever(user.uid).thenReturn("user-uid")
    whenever(user.displayName).thenReturn("Roam Traveler")
    whenever(user.email).thenReturn("roam@example.com")
    whenever(user.isEmailVerified).thenReturn(true)
    whenever(user.providerData).thenReturn(emptyList())
    expectedUser =
        AuthenticatedUser(
            uid = "user-uid",
            displayName = "Roam Traveler",
            email = "roam@example.com",
            isEmailVerified = true,
            hasEmailPasswordProvider = false,
        )
  }

  /**
   * Verifies that a valid Google credential is successfully used to sign in through Firebase and
   * that the authenticated user is returned.
   */
  @Test
  fun signInWithGoogle_returnsUserAndUsesFirebaseCredential() = runTest {
    val tokenCredential = mock<GoogleIdTokenCredential>()
    val firebaseCredential = mock<com.google.firebase.auth.AuthCredential>()
    val authResult = mock<AuthResult>()
    whenever(tokenCredential.idToken).thenReturn("token")
    whenever(helper.extractIdTokenCredential(any())).thenReturn(tokenCredential)
    whenever(helper.toFirebaseCredential("token")).thenReturn(firebaseCredential)
    whenever(authResult.user).thenReturn(user)
    whenever(auth.signInWithCredential(firebaseCredential)).thenReturn(Tasks.forResult(authResult))

    val result = repository.signInWithGoogle(credential)

    assertTrue(result.isSuccess)
    assertEquals(expectedUser, result.getOrNull())
    verify(helper).extractIdTokenCredential(credential.data)
    verify(helper).toFirebaseCredential("token")
    verify(auth).signInWithCredential(firebaseCredential)
  }

  /**
   * Verifies that sign-in fails when the provided credential is not a Google custom credential and
   * that Firebase authentication is not attempted.
   */
  @Test
  fun signInWithGoogle_failsWhenCredentialIsNotGoogleCustomCredential() = runTest {
    val result = repository.signInWithGoogle(mock<Credential>())

    assertFalse(result.isSuccess)
    assertEquals(
        "Login failed: Credential is not of type Google ID",
        result.exceptionOrNull()?.message,
    )
    verify(auth, never()).signInWithCredential(any())
  }

  /**
   * Verifies that sign-in fails when a custom credential has an unsupported credential type and
   * that Firebase authentication is not attempted.
   */
  @Test
  fun signInWithGoogle_failsWhenCustomCredentialHasWrongType() = runTest {
    val wrongCredential = CustomCredential("wrong.type", Bundle())

    val result = repository.signInWithGoogle(wrongCredential)

    assertFalse(result.isSuccess)
    assertEquals(
        "Login failed: Credential is not of type Google ID",
        result.exceptionOrNull()?.message,
    )
    verify(auth, never()).signInWithCredential(any())
  }

  /**
   * Verifies that sign-in fails when Firebase successfully authenticates but does not return a
   * user.
   */
  @Test
  fun signInWithGoogle_failsWhenFirebaseReturnsNoUser() = runTest {
    val tokenCredential = mock<GoogleIdTokenCredential>()
    val firebaseCredential = mock<com.google.firebase.auth.AuthCredential>()
    val authResult = mock<AuthResult>()
    whenever(tokenCredential.idToken).thenReturn("token")
    whenever(helper.extractIdTokenCredential(any())).thenReturn(tokenCredential)
    whenever(helper.toFirebaseCredential("token")).thenReturn(firebaseCredential)
    whenever(authResult.user).thenReturn(null)
    whenever(auth.signInWithCredential(firebaseCredential)).thenReturn(Tasks.forResult(authResult))

    val result = repository.signInWithGoogle(credential)

    assertFalse(result.isSuccess)
    assertEquals(
        "Login failed : Could not retrieve user information",
        result.exceptionOrNull()?.message,
    )
  }

  /**
   * Verifies that an exception thrown while processing the Google credential is converted into a
   * failed sign-in result with the original error message.
   */
  @Test
  fun signInWithGoogle_mapsDependencyExceptionToFailure() = runTest {
    whenever(helper.extractIdTokenCredential(any()))
        .thenThrow(IllegalArgumentException("bad token"))

    val result = repository.signInWithGoogle(credential)

    assertFalse(result.isSuccess)
    assertEquals("Login failed: bad token", result.exceptionOrNull()?.message)
  }

  /**
   * Verifies that a Firebase authentication failure is converted into a failed sign-in result
   * containing the Firebase error message.
   */
  @Test
  fun signInWithGoogle_mapsFirebaseFailureToFailure() = runTest {
    val tokenCredential = mock<GoogleIdTokenCredential>()
    val firebaseCredential = mock<com.google.firebase.auth.AuthCredential>()
    whenever(tokenCredential.idToken).thenReturn("token")
    whenever(helper.extractIdTokenCredential(any())).thenReturn(tokenCredential)
    whenever(helper.toFirebaseCredential("token")).thenReturn(firebaseCredential)
    whenever(auth.signInWithCredential(firebaseCredential))
        .thenReturn(Tasks.forException(IllegalStateException("firebase unavailable")))

    val result = repository.signInWithGoogle(credential)

    assertFalse(result.isSuccess)
    assertEquals("Login failed: firebase unavailable", result.exceptionOrNull()?.message)
  }

  @Test
  fun signInWithGoogle_keepsTheFailureReasonForTheUi() = runTest {
    val tokenCredential = mock<GoogleIdTokenCredential>()
    val firebaseCredential = mock<com.google.firebase.auth.AuthCredential>()
    whenever(tokenCredential.idToken).thenReturn("token")
    whenever(helper.extractIdTokenCredential(any())).thenReturn(tokenCredential)
    whenever(helper.toFirebaseCredential("token")).thenReturn(firebaseCredential)
    whenever(auth.signInWithCredential(firebaseCredential))
        .thenReturn(Tasks.forException(FirebaseNetworkException("offline")))

    val result = repository.signInWithGoogle(credential)

    assertEquals(
        AuthFailureReason.NETWORK,
        (result.exceptionOrNull() as AuthException).reason,
    )
  }

  @Test
  fun signUpWithEmail_returnsUser() = runTest {
    val authResult = mock<AuthResult>()
    whenever(authResult.user).thenReturn(user)
    whenever(auth.createUserWithEmailAndPassword("roam@example.com", "password"))
        .thenReturn(Tasks.forResult(authResult))

    val result = repository.signUpWithEmail("roam@example.com", "password")

    assertTrue(result.isSuccess)
    assertEquals(expectedUser, result.getOrNull())
  }

  @Test
  fun signUpWithEmail_failsWhenFirebaseReturnsNoUser() = runTest {
    val authResult = mock<AuthResult>()
    whenever(authResult.user).thenReturn(null)
    whenever(auth.createUserWithEmailAndPassword("roam@example.com", "password"))
        .thenReturn(Tasks.forResult(authResult))

    val result = repository.signUpWithEmail("roam@example.com", "password")

    assertFalse(result.isSuccess)
    assertEquals(
        "Sign-up failed: Could not retrieve user information",
        result.exceptionOrNull()?.message,
    )
  }

  @Test
  fun signUpWithEmail_mapsFirebaseFailure() = runTest {
    whenever(auth.createUserWithEmailAndPassword("roam@example.com", "password"))
        .thenReturn(Tasks.forException(IllegalStateException("email already in use")))

    val result = repository.signUpWithEmail("roam@example.com", "password")

    assertFalse(result.isSuccess)
    assertEquals("Sign-up failed: email already in use", result.exceptionOrNull()?.message)
  }

  @Test
  fun signInWithEmail_returnsUser() = runTest {
    val authResult = mock<AuthResult>()
    whenever(authResult.user).thenReturn(user)
    whenever(auth.signInWithEmailAndPassword("roam@example.com", "password"))
        .thenReturn(Tasks.forResult(authResult))

    val result = repository.signInWithEmail("roam@example.com", "password")

    assertTrue(result.isSuccess)
    assertEquals(expectedUser, result.getOrNull())
  }

  @Test
  fun signInWithEmail_failsWhenFirebaseReturnsNoUser() = runTest {
    val authResult = mock<AuthResult>()
    whenever(authResult.user).thenReturn(null)
    whenever(auth.signInWithEmailAndPassword("roam@example.com", "password"))
        .thenReturn(Tasks.forResult(authResult))

    val result = repository.signInWithEmail("roam@example.com", "password")

    assertFalse(result.isSuccess)
    assertEquals(
        "Sign-in failed: Could not retrieve user information",
        result.exceptionOrNull()?.message,
    )
  }

  @Test
  fun signInWithEmail_mapsFirebaseFailure() = runTest {
    whenever(auth.signInWithEmailAndPassword("roam@example.com", "wrong"))
        .thenReturn(Tasks.forException(IllegalStateException("invalid credential")))

    val result = repository.signInWithEmail("roam@example.com", "wrong")

    assertFalse(result.isSuccess)
    assertEquals("Sign-in failed: invalid credential", result.exceptionOrNull()?.message)
  }

  @Test
  fun sendEmailVerification_sendsToCurrentUser() = runTest {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.sendEmailVerification()).thenReturn(Tasks.forResult(null))

    val result = repository.sendEmailVerification()

    assertTrue(result.isSuccess)
    verify(user).sendEmailVerification()
  }

  @Test
  fun sendEmailVerification_failsWhenNoUserIsSignedIn() = runTest {
    whenever(auth.currentUser).thenReturn(null)

    val result = repository.sendEmailVerification()

    assertFalse(result.isSuccess)
    assertEquals(
        "Email verification failed: No user is signed in",
        result.exceptionOrNull()?.message,
    )
  }

  @Test
  fun sendEmailVerification_mapsFirebaseFailure() = runTest {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.sendEmailVerification())
        .thenReturn(Tasks.forException(IllegalStateException("too many requests")))

    val result = repository.sendEmailVerification()

    assertFalse(result.isSuccess)
    assertEquals(
        "Email verification failed: too many requests",
        result.exceptionOrNull()?.message,
    )
  }

  @Test
  fun sendPasswordResetEmail_sendsToProvidedEmail() = runTest {
    whenever(auth.sendPasswordResetEmail("roam@example.com")).thenReturn(Tasks.forResult(null))

    val result = repository.sendPasswordResetEmail("roam@example.com")

    assertTrue(result.isSuccess)
    verify(auth).sendPasswordResetEmail("roam@example.com")
  }

  @Test
  fun sendPasswordResetEmail_mapsFirebaseFailure() = runTest {
    whenever(auth.sendPasswordResetEmail("roam@example.com"))
        .thenReturn(Tasks.forException(IllegalStateException("too many requests")))

    val result = repository.sendPasswordResetEmail("roam@example.com")

    assertFalse(result.isSuccess)
    assertEquals(
        "Password reset failed: too many requests",
        result.exceptionOrNull()?.message,
    )
  }

  @Test
  fun changePassword_reauthenticatesAndUpdatesExistingUser() = runTest {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.email).thenReturn("roam@example.com")
    whenever(user.reauthenticate(any())).thenReturn(Tasks.forResult(null))
    whenever(user.updatePassword("new-password")).thenReturn(Tasks.forResult(null))

    val result = repository.changePassword("current-password", "new-password")

    assertTrue(result.isSuccess)
    assertEquals(expectedUser, repository.currentUser())
    verify(user).reauthenticate(any())
    verify(user).updatePassword("new-password")
    verify(auth, never()).signInWithCredential(any())
    verify(auth, never()).createUserWithEmailAndPassword(any(), any())
  }

  @Test
  fun changePassword_doesNotUpdateWhenReauthenticationFails() = runTest {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.email).thenReturn("roam@example.com")
    whenever(user.reauthenticate(any()))
        .thenReturn(Tasks.forException(FirebaseAuthException("ERROR_WRONG_PASSWORD", "invalid")))

    val result = repository.changePassword("incorrect-password", "new-password")

    assertFalse(result.isSuccess)
    assertEquals(
        PasswordChangeFailureReason.INCORRECT_CURRENT_PASSWORD,
        (result.exceptionOrNull() as PasswordChangeException).reason,
    )
    verify(user, never()).updatePassword(any())
  }

  @Test
  fun changePassword_mapsFirebaseUpdateFailure() = runTest {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.email).thenReturn("roam@example.com")
    whenever(user.reauthenticate(any())).thenReturn(Tasks.forResult(null))
    whenever(user.updatePassword("new-password"))
        .thenReturn(Tasks.forException(FirebaseAuthException("ERROR_WEAK_PASSWORD", "weak")))

    val result = repository.changePassword("current-password", "new-password")

    assertFalse(result.isSuccess)
    assertEquals(
        PasswordChangeFailureReason.WEAK_PASSWORD,
        (result.exceptionOrNull() as PasswordChangeException).reason,
    )
  }

  @Test
  fun changePassword_mapsKnownFirebaseFailures() {
    val cases =
        mapOf(
            "ERROR_WRONG_PASSWORD" to PasswordChangeFailureReason.INCORRECT_CURRENT_PASSWORD,
            "ERROR_INVALID_CREDENTIAL" to PasswordChangeFailureReason.INCORRECT_CURRENT_PASSWORD,
            "ERROR_WEAK_PASSWORD" to PasswordChangeFailureReason.WEAK_PASSWORD,
            "ERROR_TOO_MANY_REQUESTS" to PasswordChangeFailureReason.TOO_MANY_REQUESTS,
            "ERROR_NETWORK_REQUEST_FAILED" to PasswordChangeFailureReason.NETWORK,
            "ERROR_REQUIRES_RECENT_LOGIN" to PasswordChangeFailureReason.RECENT_LOGIN_REQUIRED,
        )

    cases.forEach { (code, expectedReason) ->
      val result = mapPasswordChangeError(FirebaseAuthException(code, "Firebase error"))

      assertEquals(expectedReason, (result as PasswordChangeException).reason)
    }
  }

  @Test
  fun hasPasswordProvider_checksLinkedProviders() {
    val googleProvider = mock<UserInfo>()
    val passwordProvider = mock<UserInfo>()
    whenever(googleProvider.providerId).thenReturn("google.com")
    whenever(passwordProvider.providerId).thenReturn(EmailAuthProvider.PROVIDER_ID)
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.providerData).thenReturn(listOf(googleProvider, passwordProvider))

    assertTrue(repository.hasPasswordProvider())

    whenever(user.providerData).thenReturn(listOf(googleProvider))
    assertFalse(repository.hasPasswordProvider())
  }

  @Test
  fun resendEmailVerification_failsWhenNoUserIsSignedIn() = runTest {
    whenever(auth.currentUser).thenReturn(null)

    val result = repository.resendEmailVerification()

    assertFalse(result.isSuccess)
    assertEquals(
        "Email verification failed: No user is signed in",
        result.exceptionOrNull()?.message,
    )
  }

  @Test
  fun reloadEmailVerificationStatus_reloadsAndReturnsStatus() = runTest {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.reload()).thenReturn(Tasks.forResult(null))
    whenever(user.isEmailVerified).thenReturn(true)

    val result = repository.reloadEmailVerificationStatus()

    assertTrue(result.isSuccess)
    assertEquals(true, result.getOrNull())
    verify(user).reload()
  }

  @Test
  fun reloadEmailVerificationStatus_failsWhenNoUserIsSignedIn() = runTest {
    whenever(auth.currentUser).thenReturn(null)

    val result = repository.reloadEmailVerificationStatus()

    assertFalse(result.isSuccess)
    assertEquals(
        "Email verification check failed: No user is signed in",
        result.exceptionOrNull()?.message,
    )
  }

  @Test
  fun reloadEmailVerificationStatus_mapsFirebaseFailure() = runTest {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.reload())
        .thenReturn(Tasks.forException(IllegalStateException("network unavailable")))

    val result = repository.reloadEmailVerificationStatus()

    assertFalse(result.isSuccess)
    assertEquals(
        "Email verification check failed: network unavailable",
        result.exceptionOrNull()?.message,
    )
  }

  @Test
  fun isEmailVerified_returnsCachedStatus() {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.isEmailVerified).thenReturn(true)

    assertTrue(repository.isEmailVerified())
  }

  @Test
  fun isEmailVerified_returnsFalseWithoutUser() {
    whenever(auth.currentUser).thenReturn(null)

    assertFalse(repository.isEmailVerified())
  }

  /**
   * Verifies that signing out successfully calls Firebase's sign-out method and returns a
   * successful result.
   */
  @Test
  fun signOut_returnsSuccessAndSignsOut() {
    val result = repository.signOut()

    assertTrue(result.isSuccess)
    verify(auth).signOut()
  }

  /**
   * Verifies that an exception thrown by Firebase during sign-out is converted into a failed result
   * containing the original error message.
   */
  @Test
  fun signOut_mapsExceptionToFailure() {
    doThrow(IllegalStateException("cannot logout")).whenever(auth).signOut()

    val result = repository.signOut()

    assertFalse(result.isSuccess)
    assertEquals("Logout failed: cannot logout", result.exceptionOrNull()?.message)
  }

  /**
   * Verifies that the currently signed-in Firebase user is returned by
   * [AuthRepositoryFirebase.currentUser].
   */
  @Test
  fun currentUserReturnsSignedInUser() {
    whenever(auth.currentUser).thenReturn(user)

    assertEquals(expectedUser, repository.currentUser())
  }

  @Test
  fun currentUser_mapsNullableFieldsAndProviderTypes() {
    val googleProvider = mock<UserInfo>()
    whenever(googleProvider.providerId).thenReturn(GoogleAuthProvider.PROVIDER_ID)
    val passwordProvider = mock<UserInfo>()
    whenever(passwordProvider.providerId).thenReturn(EmailAuthProvider.PROVIDER_ID)

    val emailPasswordUser = mock<FirebaseUser>()
    whenever(emailPasswordUser.uid).thenReturn("uid-email")
    whenever(emailPasswordUser.displayName).thenReturn("Ada Lovelace")
    whenever(emailPasswordUser.email).thenReturn("ada@example.com")
    whenever(emailPasswordUser.isEmailVerified).thenReturn(false)
    whenever(emailPasswordUser.providerData).thenReturn(listOf(googleProvider, passwordProvider))
    whenever(auth.currentUser).thenReturn(emailPasswordUser)

    assertEquals(
        AuthenticatedUser(
            uid = "uid-email",
            displayName = "Ada Lovelace",
            email = "ada@example.com",
            isEmailVerified = false,
            hasEmailPasswordProvider = true,
        ),
        repository.currentUser(),
    )

    val googleOnlyUser = mock<FirebaseUser>()
    whenever(googleOnlyUser.uid).thenReturn("uid-google")
    whenever(googleOnlyUser.displayName).thenReturn(null)
    whenever(googleOnlyUser.email).thenReturn(null)
    whenever(googleOnlyUser.isEmailVerified).thenReturn(true)
    whenever(googleOnlyUser.providerData).thenReturn(listOf(googleProvider))
    whenever(auth.currentUser).thenReturn(googleOnlyUser)

    assertEquals(
        AuthenticatedUser(
            uid = "uid-google",
            displayName = null,
            email = null,
            isEmailVerified = true,
            hasEmailPasswordProvider = false,
        ),
        repository.currentUser(),
    )

    val emptyProviderUser = mock<FirebaseUser>()
    whenever(emptyProviderUser.uid).thenReturn("uid-empty")
    whenever(emptyProviderUser.displayName).thenReturn(null)
    whenever(emptyProviderUser.email).thenReturn("empty@example.com")
    whenever(emptyProviderUser.isEmailVerified).thenReturn(false)
    whenever(emptyProviderUser.providerData).thenReturn(emptyList())
    whenever(auth.currentUser).thenReturn(emptyProviderUser)

    assertEquals(
        AuthenticatedUser(
            uid = "uid-empty",
            displayName = null,
            email = "empty@example.com",
            isEmailVerified = false,
            hasEmailPasswordProvider = false,
        ),
        repository.currentUser(),
    )
  }

  /** Verifies that null is returned when no user is currently signed in with Firebase. */
  @Test
  fun currentUserReturnsNullWhenSignedOut() {
    whenever(auth.currentUser).thenReturn(null)

    assertNull(repository.currentUser())
  }

  /**
   * Verifies that the auth-state listener registered when collecting the flow emits the currently
   * signed-in user as soon as it is fired and emits null when signed out.
   */
  @Test
  fun currentUserFlowEmitsOnListenerRegistration() = runTest {
    whenever(auth.currentUser).thenReturn(user)
    val listenerCaptor = argumentCaptor<FirebaseAuth.AuthStateListener>()
    val emissions = mutableListOf<AuthenticatedUser?>()
    val collector = launch { repository.currentUserFlow().collect { emissions.add(it) } }

    runCurrent()
    verify(auth).addAuthStateListener(listenerCaptor.capture())

    listenerCaptor.firstValue.onAuthStateChanged(auth)
    runCurrent()

    whenever(auth.currentUser).thenReturn(null)
    listenerCaptor.firstValue.onAuthStateChanged(auth)
    runCurrent()

    assertEquals(listOf(expectedUser, null), emissions)
    collector.cancel()
    advanceUntilIdle()
  }

  /**
   * Verifies that cancelling the flow collection removes the registered auth-state listener from
   * Firebase.
   */
  @Test
  fun currentUserFlowRemovesListenerOnCancel() = runTest {
    val listenerCaptor = argumentCaptor<FirebaseAuth.AuthStateListener>()
    val collector = launch { repository.currentUserFlow().collect {} }

    runCurrent()
    verify(auth).addAuthStateListener(listenerCaptor.capture())

    collector.cancel()
    advanceUntilIdle()

    verify(auth).removeAuthStateListener(listenerCaptor.firstValue)
  }

  @Test
  fun deleteAccount_emailReauthenticatesRefreshesTokenAndCallsFunction() = runTest {
    stubEmailDeletion()

    val result = repository.deleteAccount("current-password")

    assertTrue(result.isSuccess)
    verify(user).reauthenticate(any())
    verify(user).getIdToken(true)
    verify(callable).withTimeout(550, TimeUnit.SECONDS)
    verify(callable).call(mapOf("expectedUid" to "account-uid"))
    verify(auth).signOut()
  }

  @Test
  fun deleteAccount_emailRejectsMissingUserAndEmail() = runTest {
    val missingUserAuth = mock<FirebaseAuth>()
    val missingUserRepository = AuthRepositoryFirebase(missingUserAuth, helper)
    whenever(missingUserAuth.currentUser).thenReturn(null)
    val missingUser = missingUserRepository.deleteAccount("password")

    assertTrue(missingUser.exceptionOrNull() is IllegalStateException)
    val userWithoutEmail = mock<FirebaseUser>()
    val missingEmailAuth = mock<FirebaseAuth>()
    whenever(missingEmailAuth.currentUser).thenReturn(userWithoutEmail)
    whenever(userWithoutEmail.uid).thenReturn("account-uid")
    doAnswer { null }.whenever(userWithoutEmail).email
    val missingEmailRepository = AuthRepositoryFirebase(missingEmailAuth, helper, functions)

    val missingEmail = missingEmailRepository.deleteAccount("password")

    assertEquals(
        "Account deletion failed: User email is unavailable",
        missingEmail.exceptionOrNull()?.message,
    )
    verify(userWithoutEmail, never()).reauthenticate(any())
    verify(functions, never()).getHttpsCallable(any())
  }

  @Test
  fun deleteAccount_emailMapsReauthenticationFailures() = runTest {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.uid).thenReturn("account-uid")
    whenever(user.email).thenReturn("roam@example.com")
    val failures =
        listOf(
            FirebaseAuthException("ERROR_WRONG_PASSWORD", "bad password") to
                AccountDeletionFailureReason.INCORRECT_CREDENTIAL,
            FirebaseAuthException("ERROR_INVALID_CREDENTIAL", "bad credential") to
                AccountDeletionFailureReason.INCORRECT_CREDENTIAL,
            FirebaseAuthException("ERROR_USER_MISMATCH", "wrong user") to
                AccountDeletionFailureReason.INCORRECT_CREDENTIAL,
            FirebaseAuthException("ERROR_REQUIRES_RECENT_LOGIN", "reauthenticate") to
                AccountDeletionFailureReason.RECENT_LOGIN_REQUIRED,
            FirebaseAuthException("ERROR_NETWORK_REQUEST_FAILED", "offline") to
                AccountDeletionFailureReason.NETWORK,
            FirebaseNetworkException("offline") to AccountDeletionFailureReason.NETWORK,
            IllegalStateException("unknown") to AccountDeletionFailureReason.FAILED,
        )

    failures.forEach { (failure, reason) ->
      whenever(user.reauthenticate(any())).thenReturn(Tasks.forException(failure))

      val result = repository.deleteAccount("password")

      assertEquals(reason, (result.exceptionOrNull() as AccountDeletionException).reason)
    }
    verify(functions, never()).getHttpsCallable(any())
  }

  @Test
  fun deleteAccount_rejectsChangedAuthenticatedUserBeforeAndAfterTokenRefresh() = runTest {
    stubEmailDeletion()
    val otherUser = mock<FirebaseUser>()
    whenever(otherUser.uid).thenReturn("other-uid")
    whenever(auth.currentUser).thenReturn(user, otherUser)

    val changedBeforeRefresh = repository.deleteAccount("password")

    assertEquals(
        AccountDeletionFailureReason.FAILED,
        (changedBeforeRefresh.exceptionOrNull() as AccountDeletionException).reason,
    )
    verify(user, never()).getIdToken(true)

    whenever(auth.currentUser).thenReturn(user, user, otherUser)
    val changedAfterRefresh = repository.deleteAccount("password")

    assertEquals(
        AccountDeletionFailureReason.FAILED,
        (changedAfterRefresh.exceptionOrNull() as AccountDeletionException).reason,
    )
    verify(user).getIdToken(true)
    verify(functions, never()).getHttpsCallable(any())

    whenever(auth.currentUser).thenReturn(user, null)
    val signedOutBeforeRefresh = repository.deleteAccount("password")
    assertEquals(
        AccountDeletionFailureReason.FAILED,
        (signedOutBeforeRefresh.exceptionOrNull() as AccountDeletionException).reason,
    )

    whenever(auth.currentUser).thenReturn(user, user, null)
    val signedOutAfterRefresh = repository.deleteAccount("password")
    assertEquals(
        AccountDeletionFailureReason.FAILED,
        (signedOutAfterRefresh.exceptionOrNull() as AccountDeletionException).reason,
    )
  }

  @Test
  fun deleteAccount_googleReauthenticatesAndCallsFunction() = runTest {
    stubGoogleDeletion()
    val firebaseCredential = stubGoogleCredential()

    val result = repository.deleteAccount(credential)

    assertTrue(result.isSuccess)
    verify(user).reauthenticate(firebaseCredential)
    verify(user).getIdToken(true)
    verify(callable).call(mapOf("expectedUid" to "account-uid"))
    verify(auth).signOut()
  }

  @Test
  fun deleteAccount_googleRejectsUnlinkedProviderAndInvalidCredentials() = runTest {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.uid).thenReturn("account-uid")
    whenever(user.providerData).thenReturn(emptyList())

    assertTrue(repository.deleteAccount(credential).isFailure)

    val googleProvider = mock<UserInfo>()
    whenever(googleProvider.providerId).thenReturn(GoogleAuthProvider.PROVIDER_ID)
    whenever(user.providerData).thenReturn(listOf(googleProvider))
    assertTrue(repository.deleteAccount(mock<Credential>()).isFailure)
    assertTrue(repository.deleteAccount(CustomCredential("wrong.type", Bundle())).isFailure)

    verify(user, never()).reauthenticate(any())
    verify(functions, never()).getHttpsCallable(any())
  }

  @Test
  fun deleteAccount_googleRejectsSignedOutUserAndMapsCredentialFailure() = runTest {
    val signedOutAuth = mock<FirebaseAuth>()
    whenever(signedOutAuth.currentUser).thenReturn(null)

    assertTrue(
        AuthRepositoryFirebase(signedOutAuth, helper, functions).deleteAccount(credential).isFailure
    )

    val provider = googleProvider()
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.uid).thenReturn("account-uid")
    whenever(user.providerData).thenReturn(listOf(provider))
    whenever(helper.extractIdTokenCredential(credential.data))
        .thenThrow(IllegalStateException("invalid Google token"))

    val result = repository.deleteAccount(credential)

    assertEquals(
        AccountDeletionFailureReason.FAILED,
        (result.exceptionOrNull() as AccountDeletionException).reason,
    )
    verify(user, never()).reauthenticate(any())
    verify(functions, never()).getHttpsCallable(any())
  }

  @Test
  fun deleteAccount_mapsCallableFailures() = runTest {
    stubEmailDeletion()
    FirebaseFunctionsException.Code.values().forEach { code ->
      val failure = mock<FirebaseFunctionsException>()
      whenever(failure.code).thenReturn(code)
      whenever(callable.call(mapOf("expectedUid" to "account-uid")))
          .thenReturn(Tasks.forException(failure))

      val result = repository.deleteAccount("password")

      val reason =
          when (code) {
            FirebaseFunctionsException.Code.FAILED_PRECONDITION,
            FirebaseFunctionsException.Code.UNAUTHENTICATED ->
                AccountDeletionFailureReason.RECENT_LOGIN_REQUIRED
            FirebaseFunctionsException.Code.UNAVAILABLE,
            FirebaseFunctionsException.Code.DEADLINE_EXCEEDED ->
                AccountDeletionFailureReason.NETWORK
            else -> AccountDeletionFailureReason.FAILED
          }
      assertEquals(reason, (result.exceptionOrNull() as AccountDeletionException).reason)
    }
    verify(auth, never()).signOut()
  }

  @Test
  fun deleteAccount_emailRethrowsCancellation() = runTest {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.uid).thenReturn("account-uid")
    whenever(user.email).thenReturn("roam@example.com")
    whenever(user.reauthenticate(any()))
        .thenReturn(Tasks.forException(CancellationException("cancelled")))

    var cancelled = false
    try {
      repository.deleteAccount("password")
    } catch (_: CancellationException) {
      cancelled = true
    }
    assertTrue(cancelled)
    verify(functions, never()).getHttpsCallable(any())
  }

  @Test
  fun deleteAccount_googleRethrowsCancellation() = runTest {
    val googleCredential = stubGoogleCredential()
    val provider = googleProvider()
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.uid).thenReturn("account-uid")
    whenever(user.providerData).thenReturn(listOf(provider))
    whenever(user.reauthenticate(any()))
        .thenReturn(Tasks.forException(CancellationException("cancelled")))

    var cancelled = false
    try {
      repository.deleteAccount(credential)
    } catch (_: CancellationException) {
      cancelled = true
    }
    assertTrue(cancelled)
    verify(user).reauthenticate(googleCredential)
    verify(functions, never()).getHttpsCallable(any())
  }

  private fun stubEmailDeletion() {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.uid).thenReturn("account-uid")
    whenever(user.email).thenReturn("roam@example.com")
    whenever(user.reauthenticate(any())).thenReturn(Tasks.forResult(null))
    whenever(user.getIdToken(true)).thenReturn(Tasks.forResult(mock<GetTokenResult>()))
    whenever(callable.call(mapOf("expectedUid" to "account-uid")))
        .thenReturn(Tasks.forResult(mock<HttpsCallableResult>()))
  }

  private fun stubGoogleDeletion() {
    val provider = googleProvider()
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.uid).thenReturn("account-uid")
    whenever(user.providerData).thenReturn(listOf(provider))
    whenever(user.reauthenticate(any())).thenReturn(Tasks.forResult(null))
    whenever(user.getIdToken(true)).thenReturn(Tasks.forResult(mock<GetTokenResult>()))
    whenever(callable.call(mapOf("expectedUid" to "account-uid")))
        .thenReturn(Tasks.forResult(mock<HttpsCallableResult>()))
  }

  private fun stubGoogleCredential(): AuthCredential {
    val tokenCredential = mock<GoogleIdTokenCredential>()
    val firebaseCredential = mock<AuthCredential>()
    whenever(tokenCredential.idToken).thenReturn("google-token")
    whenever(helper.extractIdTokenCredential(credential.data)).thenReturn(tokenCredential)
    whenever(helper.toFirebaseCredential("google-token")).thenReturn(firebaseCredential)
    return firebaseCredential
  }

  private fun googleProvider(): UserInfo =
      mock<UserInfo>().also { whenever(it.providerId).thenReturn(GoogleAuthProvider.PROVIDER_ID) }

  private fun mapError(
      operation: String,
      error: Exception,
  ): IllegalStateException {
    val repository = mock(AuthRepositoryFirebase::class.java, CALLS_REAL_METHODS)
    val method =
        AuthRepositoryFirebase::class
            .java
            .getDeclaredMethod(
                "mapEmailAuthError",
                String::class.java,
                Exception::class.java,
            )
    method.isAccessible = true
    return method.invoke(repository, operation, error) as IllegalStateException
  }

  private fun mapPasswordChangeError(error: Exception): Exception {
    val repository = mock(AuthRepositoryFirebase::class.java, CALLS_REAL_METHODS)
    val method =
        AuthRepositoryFirebase::class
            .java
            .getDeclaredMethod("mapPasswordChangeError", Exception::class.java)
    method.isAccessible = true
    return method.invoke(repository, error) as Exception
  }

  @Test
  fun sendPasswordResetEmail_returnsSuccessWhenUserNotFound() = runTest {
    whenever(auth.sendPasswordResetEmail("unknown@example.com"))
        .thenReturn(
            Tasks.forException(
                FirebaseAuthInvalidUserException(
                    "ERROR_USER_NOT_FOUND",
                    "User not found",
                )
            )
        )

    val result = repository.sendPasswordResetEmail("unknown@example.com")

    assertTrue(result.isSuccess)
    verify(auth).sendPasswordResetEmail("unknown@example.com")
  }

  @Test
  fun sendPasswordResetEmail_failsWhenUserIsDisabled() = runTest {
    whenever(auth.sendPasswordResetEmail("roam@example.com"))
        .thenReturn(
            Tasks.forException(
                FirebaseAuthInvalidUserException(
                    "ERROR_USER_DISABLED",
                    "User disabled",
                )
            )
        )

    val result = repository.sendPasswordResetEmail("roam@example.com")

    assertFalse(result.isSuccess)
  }

  @Test
  fun mapEmailAuthError_mapsKnownFirebaseErrors() {
    val cases =
        mapOf(
            "ERROR_INVALID_EMAIL" to "The email address is invalid",
            "ERROR_EMAIL_ALREADY_IN_USE" to "An account already exists with this email",
            "ERROR_WEAK_PASSWORD" to "The password is too weak",
            "ERROR_INVALID_CREDENTIAL" to "The email or password is incorrect",
            "ERROR_USER_NOT_FOUND" to "The email or password is incorrect",
            "ERROR_WRONG_PASSWORD" to "The email or password is incorrect",
            "ERROR_USER_DISABLED" to "This account has been disabled",
            "ERROR_TOO_MANY_REQUESTS" to "Too many attempts; try again later",
            "ERROR_OPERATION_NOT_ALLOWED" to "Email/password authentication is not enabled",
        )

    cases.forEach { (code, expectedMessage) ->
      val error = FirebaseAuthException(code, "Firebase error")

      val result = mapError("Sign-in", error)

      assertEquals("Sign-in failed: $expectedMessage", result.message)
    }
  }

  @Test
  fun mapEmailAuthError_unknownFirebaseCodeUsesOriginalMessage() {
    val error = FirebaseAuthException("ERROR_UNKNOWN", "Unknown Firebase error")

    val result = mapError("Sign-in", error)

    assertEquals("Sign-in failed: Unknown Firebase error", result.message)
  }

  @Test
  fun mapEmailAuthError_nonFirebaseExceptionUsesOriginalMessage() {
    val result = mapError("Sign-up", IllegalArgumentException("Network error"))

    assertEquals("Sign-up failed: Network error", result.message)
  }

  @Test
  fun mapEmailAuthError_nullMessageUsesFallback() {
    val result = mapError("Sign-in", Exception())

    assertEquals("Sign-in failed: Unexpected error", result.message)
  }

  @Test
  fun mapEmailAuthError_keepsTheFailureReasonForTheUi() {
    val cases =
        mapOf(
            "ERROR_INVALID_EMAIL" to AuthFailureReason.INVALID_EMAIL,
            "ERROR_EMAIL_ALREADY_IN_USE" to AuthFailureReason.EMAIL_ALREADY_IN_USE,
            "ERROR_WEAK_PASSWORD" to AuthFailureReason.WEAK_PASSWORD,
            "ERROR_INVALID_CREDENTIAL" to AuthFailureReason.INCORRECT_CREDENTIALS,
            "ERROR_USER_NOT_FOUND" to AuthFailureReason.INCORRECT_CREDENTIALS,
            "ERROR_WRONG_PASSWORD" to AuthFailureReason.INCORRECT_CREDENTIALS,
            "ERROR_USER_DISABLED" to AuthFailureReason.USER_DISABLED,
            "ERROR_TOO_MANY_REQUESTS" to AuthFailureReason.TOO_MANY_REQUESTS,
            "ERROR_NETWORK_REQUEST_FAILED" to AuthFailureReason.NETWORK,
            "ERROR_OPERATION_NOT_ALLOWED" to AuthFailureReason.FAILED,
        )

    cases.forEach { (code, reason) ->
      val error = FirebaseAuthException(code, "Firebase error")

      val result = mapError("Sign-in", error)

      assertEquals(code, reason, (result as AuthException).reason)
      assertEquals(error, result.cause)
    }
  }

  @Test
  fun mapEmailAuthError_reportsNetworkFailures() {
    val result = mapError("Sign-in", FirebaseNetworkException("offline"))

    assertEquals(AuthFailureReason.NETWORK, (result as AuthException).reason)
  }

  @Test
  fun mapEmailAuthError_reportsOtherFailuresAsFailed() {
    val result = mapError("Sign-up", IllegalArgumentException("Network error"))

    assertEquals(AuthFailureReason.FAILED, (result as AuthException).reason)
  }

  @Test
  fun addPasswordWithGoogle_success() = runTest {
    mockGooglePasswordSetup()
    val google = mock<UserInfo>()
    val password = mock<UserInfo>()
    whenever(google.providerId).thenReturn(GoogleAuthProvider.PROVIDER_ID)
    whenever(password.providerId).thenReturn(EmailAuthProvider.PROVIDER_ID)
    whenever(user.providerData)
        .thenReturn(
            listOf(google),
            listOf(google),
            listOf(google, password),
        )

    assertTrue(repository.addPasswordWithGoogle(credential, "password123").isSuccess)

    verify(user).updatePassword("password123")
    verify(user).reload()
    verify(user).getIdToken(true)
  }

  @Test
  fun addPasswordWithGoogle_rejectsInvalidUserStates() = runTest {
    mockGooglePasswordSetup()
    val providers = user.providerData

    whenever(auth.currentUser).thenReturn(null)
    assertEquals(
        "Password setup failed: No user is signed in",
        repository.addPasswordWithGoogle(credential, "password123").exceptionOrNull()?.message,
    )

    whenever(auth.currentUser).thenReturn(user)
    whenever(user.providerData).thenReturn(emptyList())
    assertEquals(
        "Password setup failed: Google provider is not linked",
        repository.addPasswordWithGoogle(credential, "password123").exceptionOrNull()?.message,
    )

    val password = mock<UserInfo>()
    whenever(password.providerId).thenReturn(EmailAuthProvider.PROVIDER_ID)
    whenever(user.providerData).thenReturn(providers + password)
    assertEquals(
        "Password setup failed: Password provider is already linked",
        repository.addPasswordWithGoogle(credential, "password123").exceptionOrNull()?.message,
    )

    whenever(user.providerData).thenReturn(providers)
    whenever(user.email).thenReturn(null)
    assertEquals(
        "Password setup failed: User email is unavailable",
        repository.addPasswordWithGoogle(credential, "password123").exceptionOrNull()?.message,
    )

    verify(user, never()).updatePassword(any())
  }

  @Test
  fun addPasswordWithGoogle_rejectsInvalidCredentials() = runTest {
    mockGooglePasswordSetup()

    listOf(mock<Credential>(), CustomCredential("invalid", Bundle())).forEach {
      val result = repository.addPasswordWithGoogle(it, "password123")
      assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    verify(user, never()).reauthenticate(any())
  }

  @Test
  fun addPasswordWithGoogle_rejectsUserChanges() = runTest {
    mockGooglePasswordSetup()
    val otherUser = mock<FirebaseUser>()
    whenever(otherUser.uid).thenReturn("other-uid")

    val cases =
        listOf(
            listOf(user, user, otherUser) to "Authenticated user changed",
            listOf(user, user, user, null) to "User signed out after linking",
            listOf(user, user, user, otherUser) to "Password provider was not linked",
            listOf(user, user, user, user) to "Password provider was not linked",
        )

    cases.forEach { (users, message) ->
      whenever(auth.currentUser).thenReturn(users.first(), *users.drop(1).toTypedArray())
      val result = repository.addPasswordWithGoogle(credential, "password123")
      assertEquals("Password setup failed: $message", result.exceptionOrNull()?.message)
    }

    verify(user, never()).getIdToken(any())
  }

  @Test
  fun addPasswordWithGoogle_mapsErrors() = runTest {
    val firebaseCredential = mockGooglePasswordSetup()

    val cases =
        mapOf(
                "ERROR_USER_MISMATCH" to PasswordSetupFailureReason.GOOGLE_REAUTHENTICATION_FAILED,
                "ERROR_INVALID_CREDENTIAL" to
                    PasswordSetupFailureReason.GOOGLE_REAUTHENTICATION_FAILED,
                "ERROR_CREDENTIAL_ALREADY_IN_USE" to
                    PasswordSetupFailureReason.GOOGLE_REAUTHENTICATION_FAILED,
                "ERROR_REQUIRES_RECENT_LOGIN" to
                    PasswordSetupFailureReason.GOOGLE_REAUTHENTICATION_FAILED,
                "ERROR_WEAK_PASSWORD" to PasswordSetupFailureReason.WEAK_PASSWORD,
                "ERROR_TOO_MANY_REQUESTS" to PasswordSetupFailureReason.TOO_MANY_REQUESTS,
                "ERROR_NETWORK_REQUEST_FAILED" to PasswordSetupFailureReason.NETWORK,
            )
            .mapKeys { FirebaseAuthException(it.key, "Error") } +
            (FirebaseNetworkException("Network") to PasswordSetupFailureReason.NETWORK)

    cases.forEach { (error, reason) ->
      whenever(user.reauthenticate(firebaseCredential)).thenReturn(Tasks.forException(error))
      val result = repository.addPasswordWithGoogle(credential, "password123")
      assertEquals(reason, (result.exceptionOrNull() as PasswordSetupException).reason)
    }

    verify(user, never()).updatePassword(any())
  }

  @Test
  fun addPasswordWithGoogle_mapsUnknownError() = runTest {
    val firebaseCredential = mockGooglePasswordSetup()
    whenever(user.reauthenticate(firebaseCredential))
        .thenReturn(Tasks.forException(IllegalStateException("Unexpected")))

    assertTrue(repository.addPasswordWithGoogle(credential, "password123").isFailure)
  }

  @Test
  fun changePassword_mapsUnknownError() = runTest {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.email).thenReturn("test@example.com")
    whenever(user.reauthenticate(any())).thenReturn(Tasks.forResult(null))
    whenever(user.updatePassword(any()))
        .thenReturn(Tasks.forException(IllegalStateException("Unexpected")))

    assertTrue(repository.changePassword("oldPassword", "newPassword").isFailure)
  }

  @Test
  fun changePassword_failsWhenNoUserIsSignedIn() = runTest {
    whenever(auth.currentUser).thenReturn(null)

    val result = repository.changePassword("current-password", "new-password")

    assertFalse(result.isSuccess)
    assertEquals(
        "Password change failed: No user is signed in",
        result.exceptionOrNull()?.message,
    )
  }

  @Test
  fun changePassword_failsWhenUserEmailIsUnavailable() = runTest {
    whenever(auth.currentUser).thenReturn(user)
    whenever(user.email).thenReturn(null)

    val result = repository.changePassword("current-password", "new-password")

    assertFalse(result.isSuccess)
    assertEquals(
        "Password change failed: User email is unavailable",
        result.exceptionOrNull()?.message,
    )
    verify(user, never()).reauthenticate(any())
    verify(user, never()).updatePassword(any())
  }

  private fun mockGooglePasswordSetup(): AuthCredential {
    val provider = mock<UserInfo>()
    val token = mock<GoogleIdTokenCredential>()
    val firebaseCredential = mock<AuthCredential>()

    whenever(auth.currentUser).thenReturn(user)
    whenever(user.uid).thenReturn("uid")
    whenever(user.email).thenReturn("test@example.com")
    whenever(provider.providerId).thenReturn(GoogleAuthProvider.PROVIDER_ID)
    whenever(user.providerData).thenReturn(listOf(provider))
    whenever(token.idToken).thenReturn("token")
    whenever(helper.extractIdTokenCredential(any())).thenReturn(token)
    whenever(helper.toFirebaseCredential("token")).thenReturn(firebaseCredential)
    whenever(user.reauthenticate(firebaseCredential)).thenReturn(Tasks.forResult(null))
    whenever(user.updatePassword(any())).thenReturn(Tasks.forResult(null))
    whenever(user.reload()).thenReturn(Tasks.forResult(null))
    whenever(user.getIdToken(true)).thenReturn(Tasks.forResult(mock<GetTokenResult>()))

    return firebaseCredential
  }
}
