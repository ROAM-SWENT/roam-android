/*
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.home

import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.authentication.AuthenticatedUser
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private lateinit var repository: AuthRepository

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    repository = mockk()
    HomeViewModel.clearProfileCacheForTests()
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun authenticatedUser(
      displayName: String?,
      email: String?,
      uid: String = "user-id",
  ): AuthenticatedUser =
      AuthenticatedUser(
          uid = uid,
          displayName = displayName,
          email = email,
          isEmailVerified = true,
          hasEmailPasswordProvider = false,
      )

  @Test
  fun publicProfileLoadsAvatarBytes() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Google Name", email = null)
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val avatarBytes = byteArrayOf(1, 2, 3)
        val publicProfileRepository = mockk<PublicProfileRepository>()
        coEvery { publicProfileRepository.getCurrentProfile() } returns
            PublicProfile("uid", "app_username", avatarBytes = avatarBytes)

        val viewModel = HomeViewModel(repository, publicProfileRepository)
        advanceUntilIdle()

        assertEquals("app_username", viewModel.userName.value)
        assertEquals(true, viewModel.avatarBytes.value.contentEquals(avatarBytes))
      }

  @Test
  fun recreatedViewModelImmediatelyUsesCachedProfile() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Google Name", email = null)
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        val avatarBytes = byteArrayOf(9, 8, 7)
        coEvery { publicProfileRepository.getCurrentProfile() } returns
            PublicProfile("uid", "cached_name", avatarBytes = avatarBytes)

        val first = HomeViewModel(repository, publicProfileRepository)
        advanceUntilIdle()
        val recreated = HomeViewModel(repository, publicProfileRepository)

        assertEquals("cached_name", recreated.userName.value)
        assertEquals(true, recreated.avatarBytes.value.contentEquals(avatarBytes))
      }

  @Test
  fun changingUsersClearsCachedProfileBeforeNewLookupCompletes() =
      runTest(dispatcher) {
        val userA = authenticatedUser(displayName = "User A", email = null, uid = "uid-a")
        val userB = authenticatedUser(displayName = "User B", email = null, uid = "uid-b")
        every { repository.currentUser() } returns userA
        every { repository.currentUserFlow() } returns flowOf(userB)
        val secondLookup = CompletableDeferred<PublicProfile?>()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        var lookupCount = 0
        coEvery { publicProfileRepository.getCurrentProfile() } coAnswers
            {
              if (lookupCount++ == 0) {
                PublicProfile("uid-a", "name-a", avatarBytes = byteArrayOf(1))
              } else {
                secondLookup.await()
              }
            }

        val viewModel = HomeViewModel(repository, publicProfileRepository)
        runCurrent()

        assertEquals(HomeViewModel.DEFAULT_USER_NAME, viewModel.userName.value)
        assertEquals(null, viewModel.avatarBytes.value)

        secondLookup.complete(PublicProfile("uid-b", "name-b", avatarBytes = byteArrayOf(2)))
        advanceUntilIdle()
        assertEquals("name-b", viewModel.userName.value)
        assertEquals(true, viewModel.avatarBytes.value.contentEquals(byteArrayOf(2)))
      }

  @Test
  fun seedUsesCurrentUserImmediately() {
    val user = authenticatedUser(displayName = "Ada Lovelace", email = null)
    every { repository.currentUser() } returns user
    every { repository.currentUserFlow() } returns emptyFlow()

    val viewModel = HomeViewModel(repository)

    assertEquals("Ada Lovelace", viewModel.userName.value)
  }

  @Test
  fun signedOutSeedFallsBackToDefault() {
    every { repository.currentUser() } returns null
    every { repository.currentUserFlow() } returns emptyFlow()

    val viewModel = HomeViewModel(repository)

    assertEquals(HomeViewModel.DEFAULT_USER_NAME, viewModel.userName.value)
  }

  @Test
  fun seedFallsBackToEmailLocalPart() {
    val user = authenticatedUser(displayName = "", email = "grace.hopper@example.com")
    every { repository.currentUser() } returns user
    every { repository.currentUserFlow() } returns emptyFlow()

    val viewModel = HomeViewModel(repository)

    assertEquals("grace.hopper", viewModel.userName.value)
  }

  @Test
  fun seedHandlesBlankDisplayName() {
    val user = authenticatedUser(displayName = " ", email = null)
    every { repository.currentUser() } returns user
    every { repository.currentUserFlow() } returns emptyFlow()

    val viewModel = HomeViewModel(repository)

    assertEquals(HomeViewModel.DEFAULT_USER_NAME, viewModel.userName.value)
  }

  @Test
  fun seedHandlesBlankEmailFallbackToDefault() {
    val blankEmailUser = authenticatedUser(displayName = " ", email = "   ")
    every { repository.currentUser() } returns blankEmailUser
    every { repository.currentUserFlow() } returns emptyFlow()

    val viewModel = HomeViewModel(repository)

    assertEquals(HomeViewModel.DEFAULT_USER_NAME, viewModel.userName.value)
  }

  @Test
  fun flowUpdatesNameOnAuthChange() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Grace Hopper", email = null)
        every { repository.currentUser() } returns null
        every { repository.currentUserFlow() } returns flowOf(user)

        val viewModel = HomeViewModel(repository)
        assertEquals(HomeViewModel.DEFAULT_USER_NAME, viewModel.userName.value)

        advanceUntilIdle()

        assertEquals("Grace Hopper", viewModel.userName.value)
      }

  @Test
  fun flowSignOutRestoresDefault() =
      runTest(dispatcher) {
        every { repository.currentUser() } returns
            authenticatedUser(displayName = "Ada Lovelace", email = null)
        every { repository.currentUserFlow() } returns flowOf(null)

        val viewModel = HomeViewModel(repository)
        assertEquals("Ada Lovelace", viewModel.userName.value)

        advanceUntilIdle()

        assertEquals(HomeViewModel.DEFAULT_USER_NAME, viewModel.userName.value)
      }

  @Test
  fun flowFallsBackToEmailLocalPart() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "", email = "grace.hopper@example.com")
        every { repository.currentUser() } returns null
        every { repository.currentUserFlow() } returns flowOf(user)

        val viewModel = HomeViewModel(repository)

        advanceUntilIdle()

        assertEquals("grace.hopper", viewModel.userName.value)
      }

  @Test
  fun seedImmediatelyThenFlowChange() =
      runTest(dispatcher) {
        val userA = authenticatedUser(displayName = "Ada Lovelace", email = null)
        val userB = authenticatedUser(displayName = "Grace Hopper", email = null)
        every { repository.currentUser() } returns userA
        every { repository.currentUserFlow() } returns flowOf(userB)

        val viewModel = HomeViewModel(repository)
        assertEquals("Ada Lovelace", viewModel.userName.value)

        advanceUntilIdle()

        assertEquals("Grace Hopper", viewModel.userName.value)
      }

  @Test
  fun publicUsernameOverridesAuthenticationDisplayName() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Ada Lovelace", email = null, uid = "uid")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        coEvery { publicProfileRepository.getCurrentProfile() } returns
            PublicProfile("uid", "roamer")

        val viewModel = HomeViewModel(repository, publicProfileRepository)
        advanceUntilIdle()

        assertEquals("roamer", viewModel.userName.value)
      }

  @Test
  fun refreshUserNamePicksUpUsernameRenamedInSettings() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Ada Lovelace", email = null, uid = "uid")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        var username = "old_name"
        coEvery { publicProfileRepository.getCurrentProfile() } coAnswers
            {
              PublicProfile("uid", username)
            }

        val viewModel = HomeViewModel(repository, publicProfileRepository)
        advanceUntilIdle()
        username = "new_name"
        viewModel.refreshUserName()
        advanceUntilIdle()

        assertEquals("new_name", viewModel.userName.value)
      }

  @Test
  fun refreshUserNameKeepsCurrentUsernameVisibleUntilProfileLoads() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Ada Lovelace", email = null, uid = "uid")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val refreshedProfile = CompletableDeferred<PublicProfile?>()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        var lookupCount = 0
        coEvery { publicProfileRepository.getCurrentProfile() } coAnswers
            {
              if (lookupCount++ == 0) PublicProfile("uid", "old_name") else refreshedProfile.await()
            }

        val viewModel = HomeViewModel(repository, publicProfileRepository)
        advanceUntilIdle()
        viewModel.refreshUserName()
        runCurrent()

        assertEquals("old_name", viewModel.userName.value)

        refreshedProfile.complete(PublicProfile("uid", "new_name"))
        advanceUntilIdle()

        assertEquals("new_name", viewModel.userName.value)
      }

  @Test
  fun authUidChangeClearsUsernameUntilNewPublicProfileLoads() =
      runTest(dispatcher) {
        val userA = authenticatedUser(displayName = "Ada Lovelace", email = null, uid = "uid-a")
        val userB = authenticatedUser(displayName = "Grace Hopper", email = null, uid = "uid-b")
        every { repository.currentUser() } returns userA
        every { repository.currentUserFlow() } returns flowOf(userB)
        val newProfile = CompletableDeferred<PublicProfile?>()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        var lookupCount = 0
        coEvery { publicProfileRepository.getCurrentProfile() } coAnswers
            {
              if (lookupCount++ == 0) PublicProfile("uid-a", "ada") else newProfile.await()
            }

        val viewModel = HomeViewModel(repository, publicProfileRepository)
        runCurrent()

        assertEquals(2, lookupCount)
        assertEquals(HomeViewModel.DEFAULT_USER_NAME, viewModel.userName.value)

        newProfile.complete(PublicProfile("uid-b", "grace"))
        advanceUntilIdle()

        assertEquals("grace", viewModel.userName.value)
      }

  @Test
  fun cancelledPublicProfileLookupIsNotConvertedToFallback() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Ada Lovelace", email = null, uid = "uid")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val firstLookup = CompletableDeferred<PublicProfile?>()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        var lookupCount = 0
        coEvery { publicProfileRepository.getCurrentProfile() } coAnswers
            {
              if (lookupCount++ == 0) firstLookup.await()
              else throw CancellationException("Profile lookup cancelled")
            }

        val viewModel = HomeViewModel(repository, publicProfileRepository)
        runCurrent()
        assertEquals(1, lookupCount)

        viewModel.refreshUserName()
        runCurrent()

        assertEquals(2, lookupCount)
        assertEquals(HomeViewModel.DEFAULT_USER_NAME, viewModel.userName.value)
      }

  @Test
  fun initialPublicProfileLookupFailurePreservesDefaultUsername() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Ada Lovelace", email = null, uid = "uid")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        coEvery { publicProfileRepository.getCurrentProfile() } throws
            IllegalStateException("Profile lookup failed")

        val viewModel = HomeViewModel(repository, publicProfileRepository)
        advanceUntilIdle()

        assertEquals(HomeViewModel.DEFAULT_USER_NAME, viewModel.userName.value)
      }

  @Test
  fun missingOrFailedRefreshPreservesLastKnownUsername() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Ada Lovelace", email = null, uid = "uid")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        var lookupCount = 0
        coEvery { publicProfileRepository.getCurrentProfile() } coAnswers
            {
              when (lookupCount++) {
                0 -> PublicProfile("uid", "roamer")
                1 -> null
                else -> throw IllegalStateException("Profile lookup failed")
              }
            }

        val viewModel = HomeViewModel(repository, publicProfileRepository)
        advanceUntilIdle()
        assertEquals("roamer", viewModel.userName.value)

        viewModel.refreshUserName()
        advanceUntilIdle()
        assertEquals("roamer", viewModel.userName.value)

        viewModel.refreshUserName()
        advanceUntilIdle()

        assertEquals("roamer", viewModel.userName.value)
      }

  @Test
  fun profileIsLoadedOnlyOnceTheReadFinishes() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Google Name", email = null, uid = "uid")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val lookup = CompletableDeferred<PublicProfile?>()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        coEvery { publicProfileRepository.getCurrentProfile() } coAnswers { lookup.await() }

        val viewModel = HomeViewModel(repository, publicProfileRepository)
        runCurrent()
        assertFalse(viewModel.isProfileLoaded.value)

        lookup.complete(PublicProfile("uid", "read_name"))
        advanceUntilIdle()
        assertTrue(viewModel.isProfileLoaded.value)
        assertEquals("read_name", viewModel.userName.value)
      }

  @Test
  fun failedReadStillCountsAsLoadedSoHomeIsNotBlocked() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Google Name", email = null, uid = "uid")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        coEvery { publicProfileRepository.getCurrentProfile() } throws IllegalStateException()

        val viewModel = HomeViewModel(repository, publicProfileRepository)
        advanceUntilIdle()

        assertTrue(viewModel.isProfileLoaded.value)
        assertEquals(HomeViewModel.DEFAULT_USER_NAME, viewModel.userName.value)
      }

  @Test
  fun initialProfileIsShownAtOnceWithoutReadingIt() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Google Name", email = null, uid = "uid")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        val avatarBytes = byteArrayOf(4, 5, 6)

        val viewModel =
            HomeViewModel(
                repository,
                publicProfileRepository,
                initialProfile = PublicProfile("uid", "given_name", avatarBytes = avatarBytes),
            )

        assertTrue(viewModel.isProfileLoaded.value)
        assertEquals("given_name", viewModel.userName.value)
        assertEquals(true, viewModel.avatarBytes.value.contentEquals(avatarBytes))
        advanceUntilIdle()
        coVerify(exactly = 0) { publicProfileRepository.getCurrentProfile() }
      }

  @Test
  fun initialProfileOfAnotherUserIsIgnored() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Google Name", email = null, uid = "uid-b")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val lookup = CompletableDeferred<PublicProfile?>()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        coEvery { publicProfileRepository.getCurrentProfile() } coAnswers { lookup.await() }

        val viewModel =
            HomeViewModel(
                repository,
                publicProfileRepository,
                initialProfile = PublicProfile("uid-a", "name_a", avatarBytes = byteArrayOf(1)),
            )

        assertFalse(viewModel.isProfileLoaded.value)
        assertEquals(HomeViewModel.DEFAULT_USER_NAME, viewModel.userName.value)
        assertEquals(null, viewModel.avatarBytes.value)
        lookup.complete(PublicProfile("uid-b", "name_b"))
        advanceUntilIdle()
        assertEquals("name_b", viewModel.userName.value)
      }

  @Test
  fun onProfileUpdatedWithMatchingUidImmediatelyUpdatesStateAndCache() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Ada Lovelace", email = null, uid = "uid")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        coEvery { publicProfileRepository.getCurrentProfile() } returns
            PublicProfile("uid", "old_name", avatarBytes = byteArrayOf(1))
        val viewModel = HomeViewModel(repository, publicProfileRepository)
        advanceUntilIdle()
        val newAvatarBytes = byteArrayOf(7, 8, 9)

        viewModel.onProfileUpdated(PublicProfile("uid", "new_name", avatarBytes = newAvatarBytes))

        assertEquals("new_name", viewModel.userName.value)
        assertEquals(true, viewModel.avatarBytes.value.contentEquals(newAvatarBytes))
        assertTrue(viewModel.isProfileLoaded.value)

        // The update also refreshed the in-memory cache used when the Home ViewModel is rebuilt.
        val recreated = HomeViewModel(repository, publicProfileRepository)
        assertEquals("new_name", recreated.userName.value)
        assertEquals(true, recreated.avatarBytes.value.contentEquals(newAvatarBytes))
        assertTrue(recreated.isProfileLoaded.value)
      }

  @Test
  fun onProfileUpdatedWithNullAvatarBytesClearsStateAndCache() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Ada Lovelace", email = null, uid = "uid")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        coEvery { publicProfileRepository.getCurrentProfile() } returns
            PublicProfile("uid", "old_name", avatarBytes = byteArrayOf(1))
        val viewModel = HomeViewModel(repository, publicProfileRepository)
        advanceUntilIdle()
        assertEquals(true, viewModel.avatarBytes.value?.isNotEmpty() == true)

        viewModel.onProfileUpdated(PublicProfile("uid", "new_name", avatarBytes = null))

        assertEquals("new_name", viewModel.userName.value)
        assertEquals(null, viewModel.avatarBytes.value)
        assertTrue(viewModel.isProfileLoaded.value)

        val recreated = HomeViewModel(repository, publicProfileRepository)
        assertEquals("new_name", recreated.userName.value)
        assertEquals(null, recreated.avatarBytes.value)
      }

  @Test
  fun onProfileUpdatedIgnoresProfileOfAnotherUid() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Ada Lovelace", email = null, uid = "uid")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        coEvery { publicProfileRepository.getCurrentProfile() } returns
            PublicProfile("uid", "old_name", avatarBytes = byteArrayOf(1))
        val viewModel = HomeViewModel(repository, publicProfileRepository)
        advanceUntilIdle()

        viewModel.onProfileUpdated(
            PublicProfile("other-uid", "other_name", avatarBytes = byteArrayOf(2))
        )

        assertEquals("old_name", viewModel.userName.value)
        assertEquals(true, viewModel.avatarBytes.value.contentEquals(byteArrayOf(1)))
      }

  @Test
  fun onProfileUpdatedWithoutPendingLookupStillAppliesTheProfile() =
      runTest(dispatcher) {
        val user = authenticatedUser(displayName = "Ada Lovelace", email = null, uid = "uid")
        every { repository.currentUser() } returns user
        every { repository.currentUserFlow() } returns emptyFlow()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        // The initial profile is shown without launching a lookup, so no job is pending.
        val viewModel =
            HomeViewModel(
                repository,
                publicProfileRepository,
                initialProfile = PublicProfile("uid", "given_name"),
            )

        viewModel.onProfileUpdated(
            PublicProfile("uid", "updated_name", avatarBytes = byteArrayOf(3))
        )

        assertEquals("updated_name", viewModel.userName.value)
        assertEquals(true, viewModel.avatarBytes.value.contentEquals(byteArrayOf(3)))
        assertTrue(viewModel.isProfileLoaded.value)
        coVerify(exactly = 0) { publicProfileRepository.getCurrentProfile() }
      }

  @Test
  fun onProfileUpdatedIsIgnoredWhenSignedOut() =
      runTest(dispatcher) {
        every { repository.currentUser() } returns null
        every { repository.currentUserFlow() } returns emptyFlow()
        val publicProfileRepository = mockk<PublicProfileRepository>()
        coEvery { publicProfileRepository.getCurrentProfile() } returns
            PublicProfile("uid", "old_name", avatarBytes = byteArrayOf(1))
        val viewModel = HomeViewModel(repository, publicProfileRepository)
        advanceUntilIdle()
        assertEquals(HomeViewModel.DEFAULT_USER_NAME, viewModel.userName.value)
        assertEquals(null, viewModel.avatarBytes.value)

        viewModel.onProfileUpdated(PublicProfile("uid", "new_name", avatarBytes = byteArrayOf(2)))

        assertEquals(HomeViewModel.DEFAULT_USER_NAME, viewModel.userName.value)
        assertEquals(null, viewModel.avatarBytes.value)
      }
}
