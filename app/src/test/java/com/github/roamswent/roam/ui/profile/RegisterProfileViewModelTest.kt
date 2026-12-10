/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.profile

import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.profile.ProfileRepository
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileException
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class RegisterProfileViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val repository: PublicProfileRepository = mock()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun checkCurrentProfile_missingProfileRequiresRegistration() =
      runTest(dispatcher) {
        whenever(repository.getCurrentProfile()).thenReturn(null)
        val viewModel = RegisterProfileViewModel(repository)

        viewModel.checkCurrentProfile()
        advanceUntilIdle()

        assertEquals(
            ProfileRegistrationStatus.REGISTRATION_REQUIRED,
            viewModel.uiState.value.status,
        )
      }

  @Test
  fun checkCurrentProfile_existingProfileMarksUserRegistered() =
      runTest(dispatcher) {
        whenever(repository.getCurrentProfile()).thenReturn(PublicProfile("uid", "traveler"))
        val viewModel = RegisterProfileViewModel(repository)

        viewModel.checkCurrentProfile()
        advanceUntilIdle()

        assertEquals(ProfileRegistrationStatus.REGISTERED, viewModel.uiState.value.status)
      }

  @Test
  fun checkCurrentProfile_initializesPrivateProfileBeforePublicLookup() =
      runTest(dispatcher) {
        whenever(repository.getCurrentProfile()).thenReturn(null)
        val privateRepository: ProfileRepository = mock()
        whenever(privateRepository.initializePrivateProfile()).thenReturn(Result.success(Unit))
        val viewModel = RegisterProfileViewModel(repository, privateRepository)

        viewModel.checkCurrentProfile()
        advanceUntilIdle()

        verify(privateRepository).initializePrivateProfile()
        verify(repository).getCurrentProfile()
      }

  @Test
  fun checkCurrentProfile_privateProfileFailureSetsErrorWithoutPublicLookup() =
      runTest(dispatcher) {
        val privateRepository: ProfileRepository = mock()
        val failure = IllegalStateException("Private profile unavailable")
        whenever(privateRepository.initializePrivateProfile()).thenReturn(Result.failure(failure))
        val viewModel = RegisterProfileViewModel(repository, privateRepository)

        viewModel.checkCurrentProfile()
        advanceUntilIdle()

        assertEquals(ProfileRegistrationStatus.ERROR, viewModel.uiState.value.status)
        assertEquals(R.string.register_profile_check_error, viewModel.uiState.value.errorMessageRes)
        verify(repository, never()).getCurrentProfile()
      }

  @Test
  fun checkCurrentProfile_failureSetsErrorStatusAndMessage() =
      runTest(dispatcher) {
        val failure = IllegalStateException("Profile lookup failed")
        whenever(repository.getCurrentProfile()).thenThrow(failure)
        val viewModel = RegisterProfileViewModel(repository)

        viewModel.checkCurrentProfile()
        advanceUntilIdle()

        assertEquals(ProfileRegistrationStatus.ERROR, viewModel.uiState.value.status)
        assertEquals(R.string.register_profile_check_error, viewModel.uiState.value.errorMessageRes)
        assertFalse(viewModel.uiState.value.isLoading)
      }

  @Test
  fun checkCurrentProfile_failureIsReportedOnceUntilTheNextCheck() =
      runTest(dispatcher) {
        whenever(repository.getCurrentProfile()).thenThrow(IllegalStateException("offline"))
        val viewModel = RegisterProfileViewModel(repository)

        viewModel.checkCurrentProfile()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.showCheckError)

        viewModel.onCheckErrorShown()
        assertFalse(viewModel.uiState.value.showCheckError)
        assertEquals(ProfileRegistrationStatus.ERROR, viewModel.uiState.value.status)

        // A new check that fails again is reported again.
        viewModel.checkCurrentProfile()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.showCheckError)
      }

  @Test
  fun checkCurrentProfile_ignoresDuplicateChecksWhileLoading() =
      runTest(dispatcher) {
        val result = CompletableDeferred<PublicProfile?>()
        val blockingRepository = BlockingPublicProfileRepository(result)
        val viewModel = RegisterProfileViewModel(blockingRepository)

        viewModel.checkCurrentProfile()
        runCurrent()
        viewModel.checkCurrentProfile()
        viewModel.registerUsername("too_soon")
        assertEquals(0, blockingRepository.registrations)
        result.complete(null)
        advanceUntilIdle()

        assertEquals(1, blockingRepository.profileLookups)
        assertEquals(
            ProfileRegistrationStatus.REGISTRATION_REQUIRED,
            viewModel.uiState.value.status,
        )
      }

  @Test
  fun checkCurrentProfile_cancellationLeavesTheCheckCancelled() =
      runTest(dispatcher) {
        whenever(repository.getCurrentProfile())
            .thenThrow(CancellationException("Profile lookup cancelled"))
        val viewModel = RegisterProfileViewModel(repository)

        viewModel.checkCurrentProfile()
        advanceUntilIdle()

        assertEquals(ProfileRegistrationStatus.CHECKING, viewModel.uiState.value.status)
        assertEquals(true, viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.errorMessageRes)
      }

  @Test
  fun registerUsername_beforeProfileCheckIsIgnored() =
      runTest(dispatcher) {
        val viewModel = RegisterProfileViewModel(repository)

        viewModel.registerUsername("too_soon")
        advanceUntilIdle()

        assertEquals(ProfileRegistrationStatus.UNKNOWN, viewModel.uiState.value.status)
        assertFalse(viewModel.uiState.value.isLoading)
        verify(repository, never()).registerUsername("too_soon")
      }

  @Test
  fun registerUsername_cancellationDoesNotBecomeARegistrationError() =
      runTest(dispatcher) {
        whenever(repository.getCurrentProfile()).thenReturn(null)
        whenever(repository.registerUsername("traveler"))
            .thenThrow(CancellationException("Registration cancelled"))
        val viewModel = RegisterProfileViewModel(repository)
        viewModel.checkCurrentProfile()
        advanceUntilIdle()

        viewModel.registerUsername("traveler")
        advanceUntilIdle()

        assertEquals(
            ProfileRegistrationStatus.REGISTRATION_REQUIRED,
            viewModel.uiState.value.status,
        )
        assertEquals(true, viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.errorMessageRes)
      }

  @Test
  fun registerUsername_successMarksUserRegistered() =
      runTest(dispatcher) {
        whenever(repository.getCurrentProfile()).thenReturn(null)
        whenever(repository.registerUsername("traveler"))
            .thenReturn(PublicProfile("uid", "traveler"))
        val viewModel = RegisterProfileViewModel(repository)

        viewModel.checkCurrentProfile()
        advanceUntilIdle()
        viewModel.registerUsername("traveler")
        advanceUntilIdle()

        assertEquals(ProfileRegistrationStatus.REGISTERED, viewModel.uiState.value.status)
      }

  @Test
  fun checkCurrentProfile_keepsTheProfileFoundForHome() =
      runTest(dispatcher) {
        val profile = PublicProfile("uid", "traveler", avatarBytes = byteArrayOf(1, 2))
        whenever(repository.getCurrentProfile()).thenReturn(profile)
        val viewModel = RegisterProfileViewModel(repository)

        viewModel.checkCurrentProfile()
        advanceUntilIdle()

        assertEquals(profile, viewModel.uiState.value.profile)
      }

  @Test
  fun registerUsername_keepsTheRegisteredProfileForHome() =
      runTest(dispatcher) {
        val profile = PublicProfile("uid", "traveler")
        whenever(repository.getCurrentProfile()).thenReturn(null)
        whenever(repository.registerUsername("traveler")).thenReturn(profile)
        val viewModel = RegisterProfileViewModel(repository)

        viewModel.checkCurrentProfile()
        advanceUntilIdle()
        viewModel.registerUsername("traveler")
        advanceUntilIdle()

        assertEquals(profile, viewModel.uiState.value.profile)
      }

  @Test
  fun registerUsername_failureKeepsRegistrationAvailableAndReportsError() =
      runTest(dispatcher) {
        val failure = IllegalStateException("That username is already taken.")
        whenever(repository.getCurrentProfile()).thenReturn(null)
        whenever(repository.registerUsername("taken_name")).thenThrow(failure)
        val viewModel = RegisterProfileViewModel(repository)

        viewModel.checkCurrentProfile()
        advanceUntilIdle()
        viewModel.registerUsername("taken_name")
        advanceUntilIdle()

        assertEquals(
            ProfileRegistrationStatus.REGISTRATION_REQUIRED,
            viewModel.uiState.value.status,
        )
        assertEquals(R.string.register_profile_error, viewModel.uiState.value.errorMessageRes)
      }

  @Test
  fun registerUsername_explainsTakenAndInvalidUsernames() =
      runTest(dispatcher) {
        whenever(repository.getCurrentProfile()).thenReturn(null)
        whenever(repository.registerUsername("taken_name")).doAnswer {
          throw PublicProfileException.UsernameTaken()
        }
        whenever(repository.registerUsername("x")).doAnswer {
          throw PublicProfileException.InvalidUsername()
        }
        val viewModel = RegisterProfileViewModel(repository)
        viewModel.checkCurrentProfile()
        advanceUntilIdle()

        viewModel.registerUsername("taken_name")
        advanceUntilIdle()
        assertEquals(
            R.string.settings_username_error_taken,
            viewModel.uiState.value.errorMessageRes,
        )

        viewModel.registerUsername("x")
        advanceUntilIdle()
        assertEquals(
            R.string.settings_username_error_invalid,
            viewModel.uiState.value.errorMessageRes,
        )
      }

  @Test
  fun resetCancelsInFlightProfileCheck() =
      runTest(dispatcher) {
        val result = CompletableDeferred<PublicProfile?>()
        val repository = BlockingPublicProfileRepository(result)
        val viewModel = RegisterProfileViewModel(repository)

        viewModel.checkCurrentProfile()
        runCurrent()

        viewModel.reset()
        result.complete(PublicProfile("userA", "Michael_Jordan"))
        advanceUntilIdle()

        assertEquals(
            ProfileRegistrationStatus.UNKNOWN,
            viewModel.uiState.value.status,
        )
        assertFalse(viewModel.uiState.value.isLoading)
      }

  @Test
  fun registerUsername_trimsSurroundingWhitespace() =
      runTest(dispatcher) {
        whenever(repository.getCurrentProfile()).thenReturn(null)
        whenever(repository.registerUsername("traveler"))
            .thenReturn(PublicProfile("uid", "traveler"))

        val viewModel = RegisterProfileViewModel(repository)

        viewModel.checkCurrentProfile()
        advanceUntilIdle()

        viewModel.registerUsername("  traveler  ")
        advanceUntilIdle()

        verify(repository).registerUsername("traveler")
      }

  private class BlockingPublicProfileRepository(
      private val result: CompletableDeferred<PublicProfile?>
  ) : PublicProfileRepository {
    var profileLookups = 0
      private set

    var registrations = 0
      private set

    override suspend fun getCurrentProfile(): PublicProfile? {
      profileLookups++
      return result.await()
    }

    override suspend fun getProfile(uid: String): PublicProfile? = null

    override suspend fun registerUsername(username: String): PublicProfile {
      registrations++
      return PublicProfile("uid", username)
    }

    override suspend fun renameUsername(username: String): PublicProfile =
        error("Not used in this test")

    override suspend fun uploadAvatar(imageBytes: ByteArray): PublicProfile =
        error("Not used in this test")

    override suspend fun removeAvatar(): PublicProfile = error("Not used in this test")

    override suspend fun searchProfiles(prefix: String): List<PublicProfile> = emptyList()

    override suspend fun updatePrivacySettings(
        isPublic: Boolean,
        allowFriendRequests: Boolean,
    ): PublicProfile = error("Not used in this test")
  }
}
