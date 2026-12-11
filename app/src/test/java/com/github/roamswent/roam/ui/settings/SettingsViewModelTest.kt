/*
 * Portions of this code were generated with the help of GitHub Copilot.
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 */

package com.github.roamswent.roam.ui.settings

import android.content.Context
import android.os.Bundle
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.achievement.PendingAchievementEvaluationStore
import com.github.roamswent.roam.model.authentication.AccountDeletionException
import com.github.roamswent.roam.model.authentication.AccountDeletionFailureReason
import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.authentication.AuthenticatedUser
import com.github.roamswent.roam.model.authentication.PasswordChangeException
import com.github.roamswent.roam.model.authentication.PasswordChangeFailureReason
import com.github.roamswent.roam.model.authentication.PasswordSetupException
import com.github.roamswent.roam.model.authentication.PasswordSetupFailureReason
import com.github.roamswent.roam.model.interests.UserInterestsRepository
import com.github.roamswent.roam.model.interests.UserInterestsState
import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.network.WriteNotConfirmedException
import com.github.roamswent.roam.model.notification.NotificationInstallationRepository
import com.github.roamswent.roam.model.profile.ProfileRepository
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileException
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.profile.UserProfile
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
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
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private lateinit var repository: AuthRepository
  private lateinit var profileRepository: ProfileRepository
  private lateinit var publicProfileRepository: PublicProfileRepository
  private lateinit var credentialManager: CredentialManager
  private lateinit var userInterestsRepository: FakeUserInterestsRepository
  private lateinit var notificationInstallationRepository: NotificationInstallationRepository
  private lateinit var pendingAchievementEvaluationStore: FakePendingAchievementEvaluationStore

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    repository = mock()
    profileRepository = mock()
    publicProfileRepository = mock()
    userInterestsRepository = FakeUserInterestsRepository()
    notificationInstallationRepository = mock()
    pendingAchievementEvaluationStore = FakePendingAchievementEvaluationStore()
    credentialManager = mock()
    runBlocking {
      whenever(notificationInstallationRepository.removeCurrentInstallation()).thenReturn(Unit)
      doReturn(Unit)
          .whenever(credentialManager)
          .clearCredentialState(any<ClearCredentialStateRequest>())
    }
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /** Verifies that the ViewModel starts with the default settings UI state. */
  @Test
  fun initialState_isEmpty() {
    assertEquals(
        SettingsUIState(),
        newViewModel().uiState.value,
    )
  }

  @Test
  fun initialState_showsPasswordChangeForLinkedEmailProvider() {
    whenever(repository.hasPasswordProvider()).thenReturn(true)

    assertTrue(newViewModel().uiState.value.hasEmailPasswordProvider)
  }

  @Test
  fun initialState_hidesPasswordChangeForGoogleOnlyProvider() {
    whenever(repository.hasPasswordProvider()).thenReturn(false)

    assertFalse(newViewModel().uiState.value.hasEmailPasswordProvider)
  }

  @Test
  fun deleteAccount_emptyPasswordIsRejectedWithoutCallingRepository() =
      runTest(dispatcher) {
        whenever(repository.hasPasswordProvider()).thenReturn(true)
        val viewModel = newViewModel()

        viewModel.deleteAccount(mock(), credentialManager, "")

        assertEquals(
            R.string.settings_delete_account_password_required,
            viewModel.uiState.value.accountDeletionErrorMsg,
        )
        assertFalse(viewModel.uiState.value.isAccountDeleting)
        verify(repository, org.mockito.kotlin.never()).deleteAccount(any<String>())
      }

  @Test
  fun deleteAccount_offlineStartsNothingAndShowsTheOfflineDialog() =
      runTest(dispatcher) {
        val offline = NetworkStatus { false }
        whenever(repository.hasPasswordProvider()).thenReturn(true)
        val passwordUser = newViewModel(networkStatus = offline)

        passwordUser.deleteAccount(mock(), credentialManager, "current-password")
        advanceUntilIdle()

        assertTrue(passwordUser.uiState.value.showOfflineDialog)
        assertFalse(passwordUser.uiState.value.isAccountDeleting)
        assertNull(passwordUser.uiState.value.accountDeletionErrorMsg)
        assertFalse(passwordUser.uiState.value.signedOut)
        verify(repository, never()).deleteAccount(any<String>())

        // A Google user is not even asked to confirm with Google.
        whenever(repository.hasPasswordProvider()).thenReturn(false)
        val googleUser = newViewModel(networkStatus = offline)

        googleUser.deleteAccount(mock(), credentialManager, "")
        advanceUntilIdle()

        assertTrue(googleUser.uiState.value.showOfflineDialog)
        assertFalse(googleUser.uiState.value.signedOut)
        verifyNoInteractions(credentialManager)
      }

  @Test
  fun deleteAccount_emailSuccessClearsAccountStateAndSignsOut() =
      runTest(dispatcher) {
        whenever(repository.hasPasswordProvider()).thenReturn(true)
        whenever(repository.deleteAccount("current-password")).thenReturn(Result.success(Unit))
        userInterestsRepository.saveInterests(listOf("architecture"))
        pendingAchievementEvaluationStore.markPending()
        doAnswer { throw mock<ClearCredentialException>() }
            .whenever(credentialManager)
            .clearCredentialState(any<ClearCredentialStateRequest>())
        val viewModel = newViewModel()

        viewModel.deleteAccount(mock(), credentialManager, "current-password")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.signedOut)
        assertFalse(viewModel.uiState.value.isAccountDeleting)
        assertNull(viewModel.uiState.value.accountDeletionErrorMsg)
        assertEquals(
            UserInterestsState(false, emptyList()),
            userInterestsRepository.getUserInterests(),
        )
        assertFalse(pendingAchievementEvaluationStore.isPending())
        assertEquals(1, pendingAchievementEvaluationStore.clearCalls)
        verify(repository).deleteAccount("current-password")
        verify(credentialManager).clearCredentialState(any<ClearCredentialStateRequest>())
      }

  @Test
  fun deleteAccount_failureDoesNotClearLocalInterestsOrPendingAchievements() =
      runTest(dispatcher) {
        whenever(repository.hasPasswordProvider()).thenReturn(true)
        whenever(repository.deleteAccount("wrong-password"))
            .thenReturn(
                Result.failure(
                    AccountDeletionException(
                        AccountDeletionFailureReason.INCORRECT_CREDENTIAL,
                        IllegalStateException("wrong password"),
                    )
                )
            )
        userInterestsRepository.saveInterests(listOf("architecture"))
        pendingAchievementEvaluationStore.markPending()
        val viewModel = newViewModel()

        viewModel.deleteAccount(mock(), credentialManager, "wrong-password")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.signedOut)
        assertTrue(pendingAchievementEvaluationStore.isPending())
        assertEquals(0, pendingAchievementEvaluationStore.clearCalls)
        assertEquals(
            UserInterestsState(true, listOf("architecture")),
            userInterestsRepository.getUserInterests(),
        )
      }

  @Test
  fun deleteAccount_mapsRepositoryFailuresAndCanClearFeedback() =
      runTest(dispatcher) {
        whenever(repository.hasPasswordProvider()).thenReturn(true)
        val cases =
            mapOf(
                AccountDeletionFailureReason.INCORRECT_CREDENTIAL to
                    R.string.settings_delete_account_reauthentication_failed,
                AccountDeletionFailureReason.RECENT_LOGIN_REQUIRED to
                    R.string.settings_delete_account_recent_login,
                AccountDeletionFailureReason.NETWORK to R.string.settings_delete_account_network,
                AccountDeletionFailureReason.FAILED to R.string.settings_delete_account_error,
            )

        cases.forEach { (reason, message) ->
          whenever(repository.deleteAccount("password"))
              .thenReturn(Result.failure(AccountDeletionException(reason, IllegalStateException())))
          val viewModel = newViewModel()

          viewModel.deleteAccount(mock(), credentialManager, "password")
          advanceUntilIdle()

          assertEquals(message, viewModel.uiState.value.accountDeletionErrorMsg)
          assertFalse(viewModel.uiState.value.isAccountDeleting)
          viewModel.clearAccountDeletionFeedback()
          assertNull(viewModel.uiState.value.accountDeletionErrorMsg)
        }

        doAnswer { throw IllegalStateException("unexpected failure") }
            .whenever(repository)
            .deleteAccount("password")
        val viewModel = newViewModel()
        viewModel.deleteAccount(mock(), credentialManager, "password")
        advanceUntilIdle()
        assertEquals(
            R.string.settings_delete_account_error,
            viewModel.uiState.value.accountDeletionErrorMsg,
        )
      }

  @Test
  fun deleteAccount_googleSuccessUsesCredentialAndCleansUpLocalState() =
      runTest(dispatcher) {
        val credential = CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())
        whenever(credentialManager.getCredential(any<Context>(), any<GetCredentialRequest>()))
            .thenReturn(GetCredentialResponse(credential))
        whenever(repository.deleteAccount(credential)).thenReturn(Result.success(Unit))
        userInterestsRepository.saveInterests(listOf("history"))
        pendingAchievementEvaluationStore.markPending()
        val deletionContext = mock<Context>()
        whenever(deletionContext.getString(R.string.default_web_client_id)).thenReturn("client-id")
        val viewModel = newViewModel()

        viewModel.deleteAccount(deletionContext, credentialManager, "")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.signedOut)
        assertEquals(
            UserInterestsState(false, emptyList()),
            userInterestsRepository.getUserInterests(),
        )
        assertFalse(pendingAchievementEvaluationStore.isPending())
        assertEquals(1, pendingAchievementEvaluationStore.clearCalls)
        verify(repository).deleteAccount(credential)
      }

  @Test
  fun deleteAccount_googleCredentialCancellationAndFailureSetLocalizedErrors() =
      runTest(dispatcher) {
        val context = mock<Context>()
        whenever(context.getString(R.string.default_web_client_id)).thenReturn("client-id")
        val viewModel = newViewModel()
        doAnswer { throw GetCredentialCancellationException("cancelled") }
            .whenever(credentialManager)
            .getCredential(any<Context>(), any<GetCredentialRequest>())

        viewModel.deleteAccount(context, credentialManager, "")
        advanceUntilIdle()

        assertEquals(
            R.string.settings_delete_account_google_cancelled,
            viewModel.uiState.value.accountDeletionErrorMsg,
        )
        assertFalse(viewModel.uiState.value.isAccountDeleting)

        doAnswer { throw GetCredentialUnknownException("failed") }
            .whenever(credentialManager)
            .getCredential(any<Context>(), any<GetCredentialRequest>())
        viewModel.deleteAccount(context, credentialManager, "")
        advanceUntilIdle()

        assertEquals(
            R.string.settings_delete_account_google_error,
            viewModel.uiState.value.accountDeletionErrorMsg,
        )
        verify(repository, org.mockito.kotlin.never()).deleteAccount(any<Credential>())
      }

  @Test
  fun deleteAccount_ignoresDuplicateSubmissionAndResetsLoadingOnCancellation() =
      runTest(dispatcher) {
        whenever(repository.hasPasswordProvider()).thenReturn(true)
        val result = CompletableDeferred<Result<Unit>>()
        var deleteCalls = 0
        val blockingRepository =
            object : AuthRepository by repository {
              override suspend fun deleteAccount(currentPassword: String): Result<Unit> {
                deleteCalls++
                return result.await()
              }
            }
        val viewModel = newViewModel(authRepository = blockingRepository)
        val context = mock<Context>()

        viewModel.deleteAccount(context, credentialManager, "password")
        runCurrent()
        viewModel.deleteAccount(context, credentialManager, "password")
        runCurrent()

        assertTrue(viewModel.uiState.value.isAccountDeleting)
        assertEquals(1, deleteCalls)
        result.complete(Result.failure(IllegalStateException("failed")))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isAccountDeleting)

        doAnswer { throw CancellationException("cancelled") }
            .whenever(repository)
            .deleteAccount("password")
        val cancelledViewModel = newViewModel()
        cancelledViewModel.deleteAccount(context, credentialManager, "password")
        advanceUntilIdle()

        assertFalse(cancelledViewModel.uiState.value.isAccountDeleting)
        assertNull(cancelledViewModel.uiState.value.accountDeletionErrorMsg)
      }

  @Test
  fun changePassword_successUpdatesState() =
      runTest(dispatcher) {
        whenever(repository.changePassword("current-pass", "new-pass"))
            .thenReturn(Result.success(Unit))
        val viewModel = newViewModel()

        viewModel.changePassword("current-pass", "new-pass", "new-pass")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.passwordChangeSucceeded)
        assertFalse(viewModel.uiState.value.isPasswordChanging)
        assertNull(viewModel.uiState.value.passwordChangeErrorMsg)
        verify(repository).changePassword("current-pass", "new-pass")
      }

  @Test
  fun changePassword_rejectsNewPasswordShorterThanSixCharacters() =
      runTest(dispatcher) {
        val viewModel = newViewModel()

        viewModel.changePassword("current-pass", "short", "short")
        advanceUntilIdle()

        assertEquals(
            R.string.auth_validation_password,
            viewModel.uiState.value.passwordChangeErrorMsg,
        )
        verify(repository, org.mockito.kotlin.never()).changePassword(any(), any())
      }

  @Test
  fun changePassword_rejectsMismatchedConfirmation() =
      runTest(dispatcher) {
        val viewModel = newViewModel()

        viewModel.changePassword("current-pass", "new-pass", "different")
        advanceUntilIdle()

        assertEquals(
            R.string.auth_validation_password_confirmation,
            viewModel.uiState.value.passwordChangeErrorMsg,
        )
        verify(repository, org.mockito.kotlin.never()).changePassword(any(), any())
      }

  @Test
  fun changePassword_repositoryFailureSetsLocalizedError() =
      runTest(dispatcher) {
        whenever(repository.changePassword("incorrect", "new-pass"))
            .thenReturn(Result.failure(IllegalStateException("wrong password")))
        val viewModel = newViewModel()

        viewModel.changePassword("incorrect", "new-pass", "new-pass")
        advanceUntilIdle()

        assertEquals(
            R.string.settings_password_change_error,
            viewModel.uiState.value.passwordChangeErrorMsg,
        )
        assertFalse(viewModel.uiState.value.isPasswordChanging)
        assertFalse(viewModel.uiState.value.passwordChangeSucceeded)
      }

  @Test
  fun changePassword_mapsKnownFailuresToLocalizedMessages() =
      runTest(dispatcher) {
        val cases =
            mapOf(
                PasswordChangeFailureReason.INCORRECT_CURRENT_PASSWORD to
                    R.string.settings_password_change_incorrect,
                PasswordChangeFailureReason.WEAK_PASSWORD to R.string.settings_password_change_weak,
                PasswordChangeFailureReason.TOO_MANY_REQUESTS to
                    R.string.settings_password_change_rate_limited,
                PasswordChangeFailureReason.NETWORK to R.string.settings_password_change_network,
                PasswordChangeFailureReason.RECENT_LOGIN_REQUIRED to
                    R.string.settings_password_change_recent_login,
            )

        cases.forEach { (reason, expectedMessage) ->
          whenever(repository.changePassword(any(), any()))
              .thenReturn(Result.failure(PasswordChangeException(reason, IllegalStateException())))
          val viewModel = newViewModel()

          viewModel.changePassword("current-pass", "new-pass", "new-pass")
          advanceUntilIdle()

          assertEquals(expectedMessage, viewModel.uiState.value.passwordChangeErrorMsg)
        }
      }

  @Test
  fun changePassword_ignoresDuplicateSubmissionWhileLoading() =
      runTest(dispatcher) {
        val result = CompletableDeferred<Result<Unit>>()
        var changeCalls = 0
        val blockingAuthRepository =
            object : AuthRepository {
              override suspend fun signInWithGoogle(
                  credential: androidx.credentials.Credential
              ): Result<AuthenticatedUser> = Result.failure(UnsupportedOperationException())

              override suspend fun changePassword(
                  currentPassword: String,
                  newPassword: String,
              ): Result<Unit> {
                changeCalls++
                return result.await()
              }

              override fun currentUser(): AuthenticatedUser? = null

              override fun currentUserFlow(): Flow<AuthenticatedUser?> = emptyFlow()

              override fun signOut(): Result<Unit> = Result.success(Unit)
            }
        val viewModel = newViewModel(authRepository = blockingAuthRepository)

        viewModel.changePassword("current-pass", "new-pass", "new-pass")
        runCurrent()
        viewModel.changePassword("current-pass", "new-pass", "new-pass")

        assertEquals(1, changeCalls)
        result.complete(Result.success(Unit))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.passwordChangeSucceeded)
      }

  @Test
  fun setPassword_rejectsNewPasswordShorterThanSixCharacters() =
      runTest(dispatcher) {
        val viewModel = newViewModel()

        viewModel.setPassword(mock(), credentialManager, "short", "short")
        advanceUntilIdle()

        assertEquals(
            R.string.auth_validation_password,
            viewModel.uiState.value.passwordChangeErrorMsg,
        )
        verifyNoInteractions(credentialManager)
      }

  @Test
  fun setPassword_rejectsMismatchedConfirmation() =
      runTest(dispatcher) {
        val viewModel = newViewModel()

        viewModel.setPassword(mock(), credentialManager, "new-pass", "different")
        advanceUntilIdle()

        assertEquals(
            R.string.auth_validation_password_confirmation,
            viewModel.uiState.value.passwordChangeErrorMsg,
        )
        verifyNoInteractions(credentialManager)
      }

  @Test
  fun setPassword_successRefreshesPasswordProviderState() =
      runTest(dispatcher) {
        whenever(repository.hasPasswordProvider()).thenReturn(false, true)
        val credential = CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())
        val context = mock<Context>()
        whenever(context.getString(R.string.default_web_client_id)).thenReturn("client-id")
        whenever(
                credentialManager.getCredential(
                    any<Context>(),
                    any<GetCredentialRequest>(),
                )
            )
            .thenReturn(GetCredentialResponse(credential))
        whenever(repository.addPasswordWithGoogle(credential, "new-pass"))
            .thenReturn(Result.success(Unit))
        val viewModel = newViewModel()

        viewModel.setPassword(context, credentialManager, "new-pass", "new-pass")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.passwordChangeSucceeded)
        assertTrue(viewModel.uiState.value.hasEmailPasswordProvider)
        assertFalse(viewModel.uiState.value.isPasswordChanging)
        verify(repository).addPasswordWithGoogle(credential, "new-pass")
      }

  @Test
  fun setPassword_mapsGoogleReauthenticationFailure() =
      runTest(dispatcher) {
        val credential = CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())
        val context = mock<Context>()
        whenever(context.getString(R.string.default_web_client_id)).thenReturn("client-id")
        whenever(
                credentialManager.getCredential(
                    any<Context>(),
                    any<GetCredentialRequest>(),
                )
            )
            .thenReturn(GetCredentialResponse(credential))
        whenever(repository.addPasswordWithGoogle(credential, "new-pass"))
            .thenReturn(
                Result.failure(
                    PasswordSetupException(
                        PasswordSetupFailureReason.GOOGLE_REAUTHENTICATION_FAILED,
                        IllegalStateException(),
                    )
                )
            )
        val viewModel = newViewModel()

        viewModel.setPassword(context, credentialManager, "new-pass", "new-pass")
        advanceUntilIdle()

        assertEquals(
            R.string.settings_password_google_error,
            viewModel.uiState.value.passwordChangeErrorMsg,
        )
        assertFalse(viewModel.uiState.value.isPasswordChanging)
      }

  @Test
  fun setPassword_googleReauthenticationCancellationShowsMessage() =
      runTest(dispatcher) {
        val context = mock<Context>()
        whenever(context.getString(R.string.default_web_client_id)).thenReturn("client-id")
        org.mockito.kotlin
            .doAnswer { throw GetCredentialCancellationException("cancelled") }
            .whenever(credentialManager)
            .getCredential(any<Context>(), any<GetCredentialRequest>())
        val viewModel = newViewModel()

        viewModel.setPassword(context, credentialManager, "new-pass", "new-pass")
        advanceUntilIdle()

        assertEquals(
            R.string.settings_password_google_cancelled,
            viewModel.uiState.value.passwordChangeErrorMsg,
        )
        assertFalse(viewModel.uiState.value.isPasswordChanging)
        verify(repository, org.mockito.kotlin.never()).addPasswordWithGoogle(any(), any())
      }

  @Test
  fun setPassword_ignoresDuplicateSubmissionWhileLoading() =
      runTest(dispatcher) {
        val result = CompletableDeferred<Result<Unit>>()
        var setupCalls = 0
        val blockingRepository =
            object : AuthRepository by repository {
              override suspend fun addPasswordWithGoogle(
                  credential: androidx.credentials.Credential,
                  password: String,
              ): Result<Unit> {
                setupCalls++
                return result.await()
              }
            }
        val context = mock<Context>()
        whenever(context.getString(R.string.default_web_client_id)).thenReturn("client-id")
        val credential = CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())
        whenever(
                credentialManager.getCredential(
                    any<Context>(),
                    any<GetCredentialRequest>(),
                )
            )
            .thenReturn(GetCredentialResponse(credential))
        val viewModel = newViewModel(authRepository = blockingRepository)

        viewModel.setPassword(context, credentialManager, "new-pass", "new-pass")
        runCurrent()
        viewModel.setPassword(context, credentialManager, "new-pass", "new-pass")

        assertTrue(viewModel.uiState.value.isPasswordChanging)
        assertEquals(1, setupCalls)
        result.complete(Result.success(Unit))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.passwordChangeSucceeded)
      }

  /** Verifies that persisted interests are loaded into the initial UI state. */
  @Test
  fun initialState_loadsPersistedInterests() {
    userInterestsRepository.updateInterests(listOf("Architecture", "History"))

    val viewModel = newViewModel()

    assertEquals(listOf("Architecture", "History"), viewModel.uiState.value.interests)
  }

  /** Verifies that adding an interest updates state without answering the first-scan prompt. */
  @Test
  fun addInterest_persistsAndPreservesFirstScanPromptState() {
    val viewModel = newViewModel()

    viewModel.addInterest("Architecture")

    assertEquals(listOf("Architecture"), userInterestsRepository.getUserInterests().interests)
    assertEquals(listOf("Architecture"), viewModel.uiState.value.interests)
    assertEquals(false, userInterestsRepository.getUserInterests().hasBeenAsked)
  }

  /** Verifies that removing an interest updates both persisted data and UI state. */
  @Test
  fun removeInterest_persistsAndUpdatesState() {
    userInterestsRepository.updateInterests(listOf("Architecture", "History"))
    val viewModel = newViewModel()

    viewModel.removeInterest("Architecture")

    assertEquals(listOf("History"), userInterestsRepository.getUserInterests().interests)
    assertEquals(listOf("History"), viewModel.uiState.value.interests)
  }

  @Test
  fun addExistingInterest_doesNotPersistOrDuplicate() {
    userInterestsRepository.updateInterests(listOf("Architecture"))
    val viewModel = newViewModel()

    viewModel.addInterest("Architecture")

    assertEquals(listOf("Architecture"), viewModel.uiState.value.interests)
  }

  @Test
  fun removeMissingInterest_doesNotChangeState() {
    val viewModel = newViewModel()

    viewModel.removeInterest("Architecture")

    assertTrue(viewModel.uiState.value.interests.isEmpty())
  }

  /** Verifies that clearing an error removes it from the observable UI state. */
  @Test
  fun clearErrorMsg_removesCurrentError() =
      runTest(dispatcher) {
        whenever(profileRepository.loadProfile())
            .thenReturn(Result.failure(IllegalStateException("Profile unavailable")))
        val viewModel = newViewModel()

        viewModel.loadProfile()
        advanceUntilIdle()

        assertEquals(R.string.settings_error_profile_load, viewModel.uiState.value.errorMsg)

        viewModel.clearErrorMsg()

        assertNull(viewModel.uiState.value.errorMsg)
      }

  /** Verifies that camera and location permission updates support granting and revoking access. */
  @Test
  fun permissionUpdates_updateBothStatuses() {
    val viewModel = newViewModel()

    viewModel.setCameraPermissionGranted(true)
    viewModel.setLocationPermissionGranted(true)

    assertTrue(viewModel.uiState.value.cameraPermissionGranted)
    assertTrue(viewModel.uiState.value.locationPermissionGranted)
    assertFalse(viewModel.uiState.value.signedOut)
    assertNull(viewModel.uiState.value.errorMsg)

    viewModel.setCameraPermissionGranted(false)
    viewModel.setLocationPermissionGranted(false)

    assertFalse(viewModel.uiState.value.cameraPermissionGranted)
    assertFalse(viewModel.uiState.value.locationPermissionGranted)
  }

  /**
   * Verifies that successful sign-out marks the user signed out and clears the credential state.
   */
  @Test
  fun signOut_success_marksSignedOutAndClearsCredentials() =
      runTest(dispatcher) {
        whenever(repository.signOut()).thenReturn(Result.success(Unit))
        val viewModel = newViewModel()

        viewModel.signOut(credentialManager)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.signedOut)
        assertNull(viewModel.uiState.value.errorMsg)
        verify(notificationInstallationRepository).removeCurrentInstallation()
        verify(repository).signOut()
        verify(credentialManager).clearCredentialState(any<ClearCredentialStateRequest>())
      }

  /** Notification cleanup failure is logged but does not prevent an explicit sign-out. */
  @Test
  fun signOut_notificationCleanupFailure_stillSignsOut() =
      runTest(dispatcher) {
        runBlocking {
          whenever(notificationInstallationRepository.removeCurrentInstallation())
              .thenThrow(IllegalStateException("Unable to remove notification installation"))
        }
        whenever(repository.signOut()).thenReturn(Result.success(Unit))
        val viewModel = newViewModel()

        viewModel.signOut(credentialManager)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.signedOut)
        verify(notificationInstallationRepository).removeCurrentInstallation()
        verify(repository).signOut()
      }

  @Test
  fun signOut_notificationCleanupCancellation_isRethrown() =
      runTest(dispatcher) {
        runBlocking {
          whenever(notificationInstallationRepository.removeCurrentInstallation())
              .thenThrow(CancellationException("cancelled"))
        }
        val viewModel = newViewModel()

        viewModel.signOut(credentialManager)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.signedOut)
        verify(notificationInstallationRepository).removeCurrentInstallation()
        verify(repository).hasPasswordProvider()
        verify(repository, org.mockito.kotlin.never()).signOut()
        verifyNoInteractions(credentialManager)
      }

  @Test
  fun signOut_offline_staysSignedInAndShowsTheOfflineDialog() =
      runTest(dispatcher) {
        var isOnline = false
        whenever(repository.signOut()).thenReturn(Result.success(Unit))
        val viewModel = newViewModel(networkStatus = NetworkStatus { isOnline })

        viewModel.signOut(credentialManager)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.signedOut)
        assertTrue(viewModel.uiState.value.showOfflineDialog)
        assertNull(viewModel.uiState.value.errorMsg)
        verify(notificationInstallationRepository, never()).removeCurrentInstallation()
        verify(repository, never()).signOut()
        verifyNoInteractions(credentialManager)

        // Once back online, the next tap signs out.
        viewModel.dismissOfflineDialog()
        isOnline = true
        viewModel.signOut(credentialManager)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.signedOut)
        verify(repository).signOut()
      }

  @Test
  fun signOut_notificationRemovalNotConfirmed_staysSignedInWithTheSignOutError() =
      runTest(dispatcher) {
        runBlocking {
          whenever(notificationInstallationRepository.removeCurrentInstallation()).thenAnswer {
            throw WriteNotConfirmedException()
          }
        }
        val viewModel = newViewModel()

        viewModel.signOut(credentialManager)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.signedOut)
        assertEquals(R.string.settings_error_sign_out, viewModel.uiState.value.errorMsg)
        assertFalse(viewModel.uiState.value.showOfflineDialog)
        verify(repository, never()).signOut()
        verifyNoInteractions(credentialManager)
      }

  @Test
  fun signOut_secondTapWhileSigningOutIsIgnored() =
      runTest(dispatcher) {
        val removal = CompletableDeferred<Unit>()
        var removals = 0
        val slowRepository =
            object : NotificationInstallationRepository by notificationInstallationRepository {
              override suspend fun removeCurrentInstallation() {
                removals++
                removal.await()
              }
            }
        whenever(repository.signOut()).thenReturn(Result.success(Unit))
        val viewModel = newViewModel(notificationInstallationRepository = slowRepository)

        viewModel.signOut(credentialManager)
        runCurrent()
        assertTrue(viewModel.uiState.value.isSigningOut)
        viewModel.signOut(credentialManager)
        runCurrent()
        assertEquals(1, removals)

        removal.complete(Unit)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.signedOut)
        assertFalse(viewModel.uiState.value.isSigningOut)
        verify(repository).signOut()
      }

  /** Verifies that failed sign-out exposes the error without clearing the credential state. */
  @Test
  fun signOut_failure_setsErrorWithoutClearingCredentials() =
      runTest(dispatcher) {
        whenever(repository.signOut())
            .thenReturn(Result.failure(IllegalStateException("Unable to log out")))
        val viewModel = newViewModel()

        viewModel.signOut(credentialManager)
        advanceUntilIdle()

        assertEquals(R.string.settings_error_sign_out, viewModel.uiState.value.errorMsg)
        assertFalse(viewModel.uiState.value.signedOut)
        verify(repository).signOut()
        verifyNoInteractions(credentialManager)
      }

  /** Verifies that a successful profile load is exposed as a single profile value. */
  @Test
  fun loadProfile_success_updatesProfileAndStopsLoading() =
      runTest(dispatcher) {
        val profile = UserProfile("Victor", "victor@epfl.ch", "Google")
        whenever(profileRepository.loadProfile()).thenReturn(Result.success(profile))
        val viewModel = newViewModel()

        viewModel.loadProfile()
        assertTrue(viewModel.uiState.value.profileLoading.not())
        advanceUntilIdle()

        assertEquals(profile, viewModel.uiState.value.profile)
        assertFalse(viewModel.uiState.value.profileLoading)
        assertNull(viewModel.uiState.value.errorMsg)
        verify(profileRepository).loadProfile()
      }

  /** Verifies that a failed profile load exposes the error and clears the loading state. */
  @Test
  fun loadProfile_failure_setsErrorAndStopsLoading() =
      runTest(dispatcher) {
        whenever(profileRepository.loadProfile())
            .thenReturn(Result.failure(IllegalStateException("Profile unavailable")))
        val viewModel = newViewModel()

        viewModel.loadProfile()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.profile)
        assertFalse(viewModel.uiState.value.profileLoading)
        assertEquals(R.string.settings_error_profile_load, viewModel.uiState.value.errorMsg)
        verify(profileRepository).loadProfile()
      }

  @Test
  fun loadPublicProfile_failureSetsUsernameLoadError() =
      runTest(dispatcher) {
        whenever(profileRepository.loadProfile())
            .thenReturn(Result.success(UserProfile("Name", "user@example.com", "Google")))
        whenever(publicProfileRepository.getCurrentProfile()).thenAnswer {
          throw IllegalStateException("Public profile unavailable")
        }
        val viewModel = newViewModel()

        viewModel.loadProfile()
        advanceUntilIdle()

        assertEquals(
            R.string.settings_username_error_load,
            viewModel.uiState.value.usernameErrorMsg,
        )
      }

  @Test
  fun loadPublicProfile_cancellationIsRethrownWithoutSettingAnError() =
      runTest(dispatcher) {
        val currentProfile = PublicProfile("uid", "traveler")
        whenever(profileRepository.loadProfile())
            .thenReturn(Result.success(UserProfile("Name", "user@example.com", "Google")))
        whenever(publicProfileRepository.getCurrentProfile())
            .thenReturn(currentProfile)
            .thenAnswer { throw CancellationException("Profile lookup cancelled") }
        val viewModel = newViewModel()

        viewModel.loadProfile()
        advanceUntilIdle()
        viewModel.loadProfile()
        advanceUntilIdle()

        assertEquals(currentProfile, viewModel.uiState.value.publicProfile)
        assertNull(viewModel.uiState.value.usernameErrorMsg)
        verify(publicProfileRepository, org.mockito.kotlin.times(2)).getCurrentProfile()
      }

  @Test
  fun renameUsername_successUpdatesDisplayedPublicProfile() =
      runTest(dispatcher) {
        val originalProfile = PublicProfile("uid", "old_name")
        val updatedProfile = PublicProfile("uid", "new_name")
        whenever(publicProfileRepository.getCurrentProfile()).thenReturn(originalProfile)
        whenever(profileRepository.loadProfile())
            .thenReturn(Result.success(UserProfile("Name", "user@example.com", "Google")))
        whenever(publicProfileRepository.renameUsername("new_name")).thenReturn(updatedProfile)
        val viewModel = newViewModel()

        viewModel.loadProfile()
        advanceUntilIdle()
        viewModel.renameUsername(" new_name ")
        advanceUntilIdle()

        assertEquals(updatedProfile, viewModel.uiState.value.publicProfile)
        assertFalse(viewModel.uiState.value.isUsernameSaving)
        assertNull(viewModel.uiState.value.usernameErrorMsg)
        verify(publicProfileRepository).renameUsername("new_name")
      }

  @Test
  fun renameUsername_withoutPublicProfileRepositorySetsUpdateError() {
    val viewModel = newViewModel(publicProfileRepository = null)

    viewModel.renameUsername("new_name")

    assertEquals(
        R.string.settings_username_error_update,
        viewModel.uiState.value.usernameErrorMsg,
    )
    assertFalse(viewModel.uiState.value.isUsernameSaving)
  }

  @Test
  fun renameUsername_ignoresSecondModificationWhileSaving() =
      runTest(dispatcher) {
        val result = CompletableDeferred<PublicProfile>()
        val blockingRepository = BlockingRenamePublicProfileRepository(result)
        val viewModel = newViewModel(publicProfileRepository = blockingRepository)

        viewModel.renameUsername("first_name")
        runCurrent()
        viewModel.renameUsername("second_name")
        runCurrent()

        assertTrue(viewModel.uiState.value.isUsernameSaving)
        assertEquals(1, blockingRepository.renameCalls)

        result.complete(PublicProfile("uid", "first_name"))
        advanceUntilIdle()

        assertEquals(PublicProfile("uid", "first_name"), viewModel.uiState.value.publicProfile)
        assertFalse(viewModel.uiState.value.isUsernameSaving)
      }

  @Test
  fun renameUsername_cancellationIsRethrownWithoutSettingAnError() =
      runTest(dispatcher) {
        whenever(publicProfileRepository.renameUsername("cancel_name")).thenAnswer {
          throw CancellationException("Username update cancelled")
        }
        val viewModel = newViewModel()

        viewModel.renameUsername("cancel_name")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isUsernameSaving)
        assertNull(viewModel.uiState.value.usernameErrorMsg)
      }

  @Test
  fun uploadAvatar_successUpdatesPublicProfileAndStopsLoading() =
      runTest(dispatcher) {
        val updated = PublicProfile("uid", "traveler", avatarBytes = byteArrayOf(1, 2, 3))
        whenever(publicProfileRepository.uploadAvatar(byteArrayOf(1, 2, 3))).thenReturn(updated)
        val viewModel = newViewModel()

        viewModel.uploadAvatar(byteArrayOf(1, 2, 3))
        advanceUntilIdle()

        assertEquals(updated, viewModel.uiState.value.publicProfile)
        assertFalse(viewModel.uiState.value.isAvatarSaving)
        assertNull(viewModel.uiState.value.avatarErrorMsg)
      }

  @Test
  fun uploadAvatar_failureSetsAvatarUpdateError() =
      runTest(dispatcher) {
        whenever(publicProfileRepository.uploadAvatar(byteArrayOf(1))).thenAnswer {
          throw IllegalStateException("Upload failed")
        }
        val viewModel = newViewModel()

        viewModel.uploadAvatar(byteArrayOf(1))
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isAvatarSaving)
        assertEquals(R.string.settings_avatar_error_update, viewModel.uiState.value.avatarErrorMsg)
      }

  @Test
  fun removeAvatar_successClearsAvatarAndStopsLoading() =
      runTest(dispatcher) {
        whenever(publicProfileRepository.removeAvatar())
            .thenReturn(PublicProfile("uid", "traveler"))
        val viewModel = newViewModel()

        viewModel.removeAvatar()
        advanceUntilIdle()

        assertEquals(PublicProfile("uid", "traveler"), viewModel.uiState.value.publicProfile)
        assertFalse(viewModel.uiState.value.isAvatarSaving)
        assertNull(viewModel.uiState.value.avatarErrorMsg)
      }

  @Test
  fun removeAvatar_failureSetsAvatarRemoveError() =
      runTest(dispatcher) {
        whenever(publicProfileRepository.removeAvatar()).thenAnswer {
          throw IllegalStateException("Remove failed")
        }
        val viewModel = newViewModel()

        viewModel.removeAvatar()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isAvatarSaving)
        assertEquals(R.string.settings_avatar_error_remove, viewModel.uiState.value.avatarErrorMsg)
      }

  @Test
  fun clearAvatarError_removesTheShownError() =
      runTest(dispatcher) {
        whenever(publicProfileRepository.removeAvatar()).thenAnswer {
          throw IllegalStateException("Remove failed")
        }
        val viewModel = newViewModel()
        viewModel.removeAvatar()
        advanceUntilIdle()

        viewModel.clearAvatarError()

        assertNull(viewModel.uiState.value.avatarErrorMsg)
      }

  @Test
  fun changeAvatar_offlineWritesNothingAndShowsTheOfflineDialog() =
      runTest(dispatcher) {
        val viewModel = newViewModel(networkStatus = NetworkStatus { false })

        viewModel.uploadAvatar(byteArrayOf(1))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.showOfflineDialog)
        assertFalse(viewModel.uiState.value.isAvatarSaving)
        assertNull(viewModel.uiState.value.avatarErrorMsg)
        verify(publicProfileRepository, never()).uploadAvatar(any())

        viewModel.dismissOfflineDialog()
        assertFalse(viewModel.uiState.value.showOfflineDialog)

        viewModel.removeAvatar()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.showOfflineDialog)
        assertFalse(viewModel.uiState.value.isAvatarSaving)
        verify(publicProfileRepository, never()).removeAvatar()
      }

  @Test
  fun uploadAvatar_notConfirmedShowsTheNewPictureWithANotice() =
      runTest(dispatcher) {
        val newPhoto = byteArrayOf(4, 5, 6)
        loadProfileOf(PublicProfile("uid", "traveler"))
        whenever(publicProfileRepository.uploadAvatar(newPhoto)).thenAnswer {
          throw PublicProfileException.AvatarFailure(WriteNotConfirmedException())
        }
        val viewModel = newViewModel()
        viewModel.loadProfile()
        advanceUntilIdle()

        viewModel.uploadAvatar(newPhoto)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.publicProfile?.avatarBytes?.contentEquals(newPhoto) == true)
        assertEquals(R.string.offline_change_pending, state.noticeMsg)
        assertNull(state.avatarErrorMsg)
        assertFalse(state.isAvatarSaving)
        assertFalse(state.showOfflineDialog)

        viewModel.clearNoticeMsg()
        assertNull(viewModel.uiState.value.noticeMsg)
      }

  @Test
  fun removeAvatar_notConfirmedHidesThePictureWithANotice() =
      runTest(dispatcher) {
        loadProfileOf(PublicProfile("uid", "traveler", avatarBytes = byteArrayOf(1)))
        whenever(publicProfileRepository.removeAvatar()).thenAnswer {
          throw PublicProfileException.AvatarFailure(WriteNotConfirmedException())
        }
        val viewModel = newViewModel()
        viewModel.loadProfile()
        advanceUntilIdle()

        viewModel.removeAvatar()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.publicProfile?.avatarBytes)
        assertEquals(R.string.offline_change_pending, viewModel.uiState.value.noticeMsg)
        assertNull(viewModel.uiState.value.avatarErrorMsg)
      }

  @Test
  fun uploadAvatar_ignoresSecondModificationWhileSaving() =
      runTest(dispatcher) {
        val result = CompletableDeferred<PublicProfile>()
        val blockingRepository =
            object : PublicProfileRepository by publicProfileRepository {
              override suspend fun uploadAvatar(imageBytes: ByteArray): PublicProfile =
                  result.await()
            }
        val viewModel = newViewModel(publicProfileRepository = blockingRepository)

        viewModel.uploadAvatar(byteArrayOf(1))
        runCurrent()
        viewModel.uploadAvatar(byteArrayOf(2))

        assertTrue(viewModel.uiState.value.isAvatarSaving)
        result.complete(PublicProfile("uid", "traveler", avatarBytes = byteArrayOf(1)))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isAvatarSaving)
      }

  /**
   * A username rename committed while an avatar upload is still in flight must survive the upload
   * finishing with a stale snapshot: only the avatar is merged into the UI state.
   */
  @Test
  fun uploadAvatar_finishingAfterRenameKeepsTheRenamedUsername() =
      runTest(dispatcher) {
        val newPhoto = byteArrayOf(1, 2, 3)
        val uploadResult = CompletableDeferred<PublicProfile>()
        val blockingRepository =
            object : PublicProfileRepository by publicProfileRepository {
              override suspend fun uploadAvatar(imageBytes: ByteArray): PublicProfile =
                  uploadResult.await()
            }
        loadProfileOf(PublicProfile("uid", "ada_old"))
        val viewModel = newViewModel(publicProfileRepository = blockingRepository)
        viewModel.loadProfile()
        advanceUntilIdle()
        assertEquals("ada_old", viewModel.uiState.value.publicProfile?.username)

        viewModel.uploadAvatar(newPhoto)
        runCurrent()
        assertTrue(viewModel.uiState.value.isAvatarSaving)

        // The rename commits while the upload is still in flight.
        whenever(publicProfileRepository.renameUsername("ada_new"))
            .thenReturn(PublicProfile("uid", "ada_new"))
        viewModel.renameUsername("ada_new")
        advanceUntilIdle()
        assertEquals("ada_new", viewModel.uiState.value.publicProfile?.username)

        // The upload finishes with a stale snapshot carrying the old username.
        uploadResult.complete(PublicProfile("uid", "ada_old", avatarBytes = newPhoto))
        advanceUntilIdle()

        val profile = viewModel.uiState.value.publicProfile
        assertEquals("ada_new", profile?.username)
        assertTrue(profile?.avatarBytes?.contentEquals(newPhoto) == true)
        assertFalse(viewModel.uiState.value.isAvatarSaving)
      }

  /** Same as above for an avatar removal: the committed rename survives the removal landing. */
  @Test
  fun removeAvatar_finishingAfterRenameKeepsTheRenamedUsername() =
      runTest(dispatcher) {
        val removeResult = CompletableDeferred<PublicProfile>()
        val blockingRepository =
            object : PublicProfileRepository by publicProfileRepository {
              override suspend fun removeAvatar(): PublicProfile = removeResult.await()
            }
        loadProfileOf(PublicProfile("uid", "ada_old", avatarBytes = byteArrayOf(1)))
        val viewModel = newViewModel(publicProfileRepository = blockingRepository)
        viewModel.loadProfile()
        advanceUntilIdle()
        assertEquals(true, viewModel.uiState.value.publicProfile?.avatarBytes?.isNotEmpty())

        viewModel.removeAvatar()
        runCurrent()
        assertTrue(viewModel.uiState.value.isAvatarSaving)

        whenever(publicProfileRepository.renameUsername("ada_new"))
            .thenReturn(PublicProfile("uid", "ada_new"))
        viewModel.renameUsername("ada_new")
        advanceUntilIdle()
        assertEquals("ada_new", viewModel.uiState.value.publicProfile?.username)

        // The removal finishes with a stale snapshot carrying the old username and photo.
        removeResult.complete(
            PublicProfile("uid", "ada_old", avatarBytes = byteArrayOf(1)),
        )
        advanceUntilIdle()

        val profile = viewModel.uiState.value.publicProfile
        assertEquals("ada_new", profile?.username)
        assertNull(profile?.avatarBytes)
        assertFalse(viewModel.uiState.value.isAvatarSaving)
      }

  /**
   * An avatar uploaded before a rename commits must survive the rename finishing with a stale
   * snapshot: only the username is merged into the UI state.
   */
  @Test
  fun renameUsername_finishingAfterUploadKeepsTheCommittedAvatar() =
      runTest(dispatcher) {
        val newPhoto = byteArrayOf(1, 2, 3)
        val renameResult = CompletableDeferred<PublicProfile>()
        val blockingRepository =
            object : PublicProfileRepository by publicProfileRepository {
              override suspend fun renameUsername(username: String): PublicProfile =
                  renameResult.await()
            }
        loadProfileOf(PublicProfile("uid", "ada_old"))
        val viewModel = newViewModel(publicProfileRepository = blockingRepository)
        viewModel.loadProfile()
        advanceUntilIdle()

        whenever(publicProfileRepository.uploadAvatar(newPhoto))
            .thenReturn(PublicProfile("uid", "ada_old", avatarBytes = newPhoto))
        viewModel.uploadAvatar(newPhoto)
        advanceUntilIdle()
        assertTrue(
            viewModel.uiState.value.publicProfile?.avatarBytes?.contentEquals(newPhoto) == true
        )

        // The rename hangs while its transaction is in flight.
        viewModel.renameUsername("ada_new")
        runCurrent()
        assertTrue(viewModel.uiState.value.isUsernameSaving)

        // The rename finishes with a stale snapshot that does not carry the uploaded photo.
        renameResult.complete(PublicProfile("uid", "ada_new"))
        advanceUntilIdle()

        val profile = viewModel.uiState.value.publicProfile
        assertEquals("ada_new", profile?.username)
        assertTrue(profile?.avatarBytes?.contentEquals(newPhoto) == true)
        assertFalse(viewModel.uiState.value.isUsernameSaving)
      }

  @Test
  fun renameUsername_unexpectedFailureSetsGenericUpdateError() =
      runTest(dispatcher) {
        whenever(publicProfileRepository.renameUsername("failure_name")).thenAnswer {
          throw IllegalStateException("Update failed")
        }
        val viewModel = newViewModel()

        viewModel.renameUsername("failure_name")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isUsernameSaving)
        assertEquals(
            R.string.settings_username_error_update,
            viewModel.uiState.value.usernameErrorMsg,
        )
      }

  @Test
  fun renameUsername_invalidAndTakenNamesExposeSpecificErrors() =
      runTest(dispatcher) {
        whenever(publicProfileRepository.renameUsername("bad-name")).thenAnswer {
          throw PublicProfileException.InvalidUsername()
        }
        whenever(publicProfileRepository.renameUsername("taken_name")).thenAnswer {
          throw PublicProfileException.UsernameTaken()
        }
        val viewModel = newViewModel()

        viewModel.renameUsername("bad-name")
        advanceUntilIdle()
        assertEquals(
            R.string.settings_username_error_invalid,
            viewModel.uiState.value.usernameErrorMsg,
        )

        viewModel.renameUsername("taken_name")
        advanceUntilIdle()
        assertEquals(
            R.string.settings_username_error_taken,
            viewModel.uiState.value.usernameErrorMsg,
        )
      }

  @Test
  fun renameUsername_whilePublicProfileLoading_isIgnored() =
      runTest(dispatcher) {
        val initialProfile = PublicProfile("uid", "old_name")
        val updatedProfile = PublicProfile("uid", "new_name")
        val loadingResult = CompletableDeferred<PublicProfile>()

        whenever(profileRepository.loadProfile())
            .thenReturn(Result.success(UserProfile("Name", "user@example.com", "Google")))

        whenever(publicProfileRepository.renameUsername("new_name")).thenReturn(updatedProfile)

        val blockingRepository =
            object : PublicProfileRepository by publicProfileRepository {
              override suspend fun getCurrentProfile(): PublicProfile {
                return loadingResult.await()
              }
            }

        val viewModel = newViewModel(publicProfileRepository = blockingRepository)

        viewModel.loadProfile()
        runCurrent()

        // Attempt to rename while the initial request is pending.
        viewModel.renameUsername("new_name")
        runCurrent()

        verify(publicProfileRepository, org.mockito.kotlin.never()).renameUsername("new_name")

        // Complete the initial profile request.
        loadingResult.complete(initialProfile)
        advanceUntilIdle()

        assertEquals(initialProfile, viewModel.uiState.value.publicProfile)

        // Renaming should now be possible.
        viewModel.renameUsername("new_name")
        advanceUntilIdle()

        assertEquals(updatedProfile, viewModel.uiState.value.publicProfile)
        verify(publicProfileRepository).renameUsername("new_name")
      }

  /** Verifies that a profile load already in progress is not started a second time. */
  @Test
  fun loadProfile_whileAlreadyLoading_ignoresSecondRequest() =
      runTest(dispatcher) {
        val result = CompletableDeferred<Result<UserProfile>>()
        var loadCalls = 0
        val blockingProfileRepository =
            object : ProfileRepository {
              override suspend fun loadProfile(): Result<UserProfile> {
                loadCalls++
                return result.await()
              }
            }
        val viewModel = newViewModel(profileRepository = blockingProfileRepository)

        viewModel.loadProfile()
        runCurrent()
        viewModel.loadProfile()

        assertEquals(1, loadCalls)
        result.complete(Result.success(UserProfile("Victor", "victor@epfl.ch", "Google")))
        advanceUntilIdle()
      }

  @Test
  fun setAvatarError_setsErrorAndStopsSaving() {
    val viewModel = newViewModel()

    viewModel.setAvatarError(IllegalStateException("Invalid image"))

    assertFalse(viewModel.uiState.value.isAvatarSaving)
    assertEquals(
        R.string.settings_avatar_error_update,
        viewModel.uiState.value.avatarErrorMsg,
    )
  }

  @Test
  fun uploadAvatar_withoutRepositorySetsError() {
    val viewModel = newViewModel(publicProfileRepository = null)

    viewModel.uploadAvatar(byteArrayOf(1, 2, 3))

    assertFalse(viewModel.uiState.value.isAvatarSaving)
    assertEquals(
        R.string.settings_avatar_error_update,
        viewModel.uiState.value.avatarErrorMsg,
    )
  }

  @Test
  fun removeAvatar_withoutRepositorySetsError() {
    val viewModel = newViewModel(publicProfileRepository = null)

    viewModel.removeAvatar()

    assertFalse(viewModel.uiState.value.isAvatarSaving)
    assertEquals(
        R.string.settings_avatar_error_remove,
        viewModel.uiState.value.avatarErrorMsg,
    )
  }

  @Test
  fun removeAvatar_ignoresSecondModificationWhileSaving() =
      runTest(dispatcher) {
        val result = CompletableDeferred<PublicProfile>()
        var removeCalls = 0

        val blockingRepository =
            object : PublicProfileRepository by publicProfileRepository {
              override suspend fun removeAvatar(): PublicProfile {
                removeCalls++
                return result.await()
              }
            }

        val viewModel = newViewModel(publicProfileRepository = blockingRepository)

        viewModel.removeAvatar()
        runCurrent()

        viewModel.removeAvatar()
        runCurrent()

        assertTrue(viewModel.uiState.value.isAvatarSaving)
        assertEquals(1, removeCalls)

        result.complete(PublicProfile("uid", "traveler"))
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isAvatarSaving)
        assertNull(viewModel.uiState.value.avatarErrorMsg)
      }

  @Test
  fun uploadAvatar_cancellationDoesNotSetError() =
      runTest(dispatcher) {
        whenever(publicProfileRepository.uploadAvatar(byteArrayOf(1))).thenAnswer {
          throw CancellationException("Upload cancelled")
        }

        val viewModel = newViewModel()
        viewModel.uploadAvatar(byteArrayOf(1))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isAvatarSaving)
        assertNull(viewModel.uiState.value.avatarErrorMsg)
      }

  @Test
  fun removeAvatar_cancellationDoesNotSetError() =
      runTest(dispatcher) {
        whenever(publicProfileRepository.removeAvatar()).thenAnswer {
          throw CancellationException("Removal cancelled")
        }

        val viewModel = newViewModel()
        viewModel.removeAvatar()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isAvatarSaving)
        assertNull(viewModel.uiState.value.avatarErrorMsg)
      }

  @Test
  fun setAvatarErrorWithoutExceptionSetsFallbackError() {
    val viewModel =
        newViewModel(
            publicProfileRepository = null,
            notificationInstallationRepository = mock(),
        )

    viewModel.setAvatarError()

    assertEquals(
        R.string.settings_avatar_error_update,
        viewModel.uiState.value.avatarErrorMsg,
    )
    assertFalse(viewModel.uiState.value.isAvatarSaving)
  }

  @Test
  fun setPassword_googleCredentialFailureShowsError() =
      runTest(dispatcher) {
        val context = mock<Context>()
        whenever(context.getString(R.string.default_web_client_id)).thenReturn("client-id")
        doAnswer { throw GetCredentialUnknownException("error") }
            .whenever(credentialManager)
            .getCredential(any<Context>(), any<GetCredentialRequest>())

        val viewModel = newViewModel()
        viewModel.setPassword(context, credentialManager, "new-pass", "new-pass")
        advanceUntilIdle()

        assertEquals(
            R.string.settings_password_google_error,
            viewModel.uiState.value.passwordChangeErrorMsg,
        )
        assertFalse(viewModel.uiState.value.isPasswordChanging)
      }

  @Test
  fun setPassword_coroutineCancellationResetsLoading() =
      runTest(dispatcher) {
        val context = mock<Context>()
        whenever(context.getString(R.string.default_web_client_id)).thenReturn("client-id")
        doAnswer { throw CancellationException() }
            .whenever(credentialManager)
            .getCredential(any<Context>(), any<GetCredentialRequest>())

        val viewModel = newViewModel()
        viewModel.setPassword(context, credentialManager, "new-pass", "new-pass")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isPasswordChanging)
        assertNull(viewModel.uiState.value.passwordChangeErrorMsg)
        assertFalse(viewModel.uiState.value.passwordChangeSucceeded)
      }

  @Test
  fun setPassword_mapsKnownFailuresToLocalizedMessages() =
      runTest(dispatcher) {
        val context = mock<Context>()
        val credential = CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())

        whenever(context.getString(R.string.default_web_client_id)).thenReturn("client-id")
        whenever(credentialManager.getCredential(any<Context>(), any<GetCredentialRequest>()))
            .thenReturn(GetCredentialResponse(credential))

        val cases =
            mapOf(
                PasswordSetupFailureReason.WEAK_PASSWORD to R.string.settings_password_change_weak,
                PasswordSetupFailureReason.TOO_MANY_REQUESTS to
                    R.string.settings_password_change_rate_limited,
                PasswordSetupFailureReason.NETWORK to R.string.settings_password_change_network,
            )

        cases.forEach { (reason, message) ->
          whenever(repository.addPasswordWithGoogle(any(), any()))
              .thenReturn(Result.failure(PasswordSetupException(reason, IllegalStateException())))

          val viewModel = newViewModel()
          viewModel.setPassword(context, credentialManager, "new-pass", "new-pass")
          advanceUntilIdle()

          assertEquals(message, viewModel.uiState.value.passwordChangeErrorMsg)
          assertFalse(viewModel.uiState.value.isPasswordChanging)
        }
      }

  /** Stubs the repositories so [SettingsViewModel.loadProfile] resolves the given profile. */
  private suspend fun loadProfileOf(publicProfile: PublicProfile) {
    whenever(profileRepository.loadProfile())
        .thenReturn(Result.success(UserProfile("Name", "user@example.com", "Google")))
    whenever(publicProfileRepository.getCurrentProfile()).thenReturn(publicProfile)
  }

  private fun newViewModel(
      authRepository: AuthRepository = repository,
      profileRepository: ProfileRepository = this.profileRepository,
      publicProfileRepository: PublicProfileRepository? = this.publicProfileRepository,
      notificationInstallationRepository: NotificationInstallationRepository =
          this.notificationInstallationRepository,
      pendingAchievementEvaluationStore: PendingAchievementEvaluationStore =
          this.pendingAchievementEvaluationStore,
      networkStatus: NetworkStatus = NetworkStatus.AlwaysOnline,
  ) =
      SettingsViewModel(
          authRepository = authRepository,
          profileRepository = profileRepository,
          userInterestsRepository = userInterestsRepository,
          publicProfileRepository = publicProfileRepository,
          notificationInstallationRepository = notificationInstallationRepository,
          pendingAchievementEvaluationStore = pendingAchievementEvaluationStore,
          networkStatus = networkStatus,
      )

  private class FakePendingAchievementEvaluationStore : PendingAchievementEvaluationStore {
    private var pending = false
    var clearCalls = 0
      private set

    override fun isPending(): Boolean = pending

    override fun markPending() {
      pending = true
    }

    override fun clearPending() {
      pending = false
      clearCalls++
    }
  }

  private class BlockingRenamePublicProfileRepository(
      private val renameResult: CompletableDeferred<PublicProfile>
  ) : PublicProfileRepository {
    var renameCalls = 0

    override suspend fun getCurrentProfile(): PublicProfile? = null

    override suspend fun getProfile(uid: String): PublicProfile? = null

    override suspend fun registerUsername(username: String): PublicProfile =
        error("Registration is not used in this test.")

    override suspend fun renameUsername(username: String): PublicProfile {
      renameCalls++
      return renameResult.await()
    }

    override suspend fun uploadAvatar(imageBytes: ByteArray): PublicProfile =
        error("Not used in this test")

    override suspend fun removeAvatar(): PublicProfile = error("Not used in this test")

    override suspend fun searchProfiles(prefix: String): List<PublicProfile> = emptyList()

    override suspend fun updatePrivacySettings(
        isPublic: Boolean,
        allowFriendRequests: Boolean,
    ): PublicProfile = error("Privacy settings are not used in this test.")
  }

  private class FakeUserInterestsRepository(
      private var hasBeenAsked: Boolean = false,
      private var interests: List<String> = emptyList(),
  ) : UserInterestsRepository {
    override fun getUserInterests() = UserInterestsState(hasBeenAsked, interests)

    override fun updateInterests(interests: List<String>) {
      this.interests = interests
    }

    override fun saveInterests(interests: List<String>) {
      hasBeenAsked = true
      this.interests = interests
    }

    override fun skipInterests() {
      hasBeenAsked = true
      interests = emptyList()
    }

    override fun clear() {
      hasBeenAsked = false
      interests = emptyList()
    }
  }
}
