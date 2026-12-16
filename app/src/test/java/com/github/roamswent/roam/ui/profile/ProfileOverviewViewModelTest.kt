// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import androidx.lifecycle.ViewModelStore
import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.achievement.AchievementEvaluationResult
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.AchievementMetric
import com.github.roamswent.roam.model.achievement.AchievementProgress
import com.github.roamswent.roam.model.achievement.AchievementRepository
import com.github.roamswent.roam.model.achievement.AchievementRepositoryException
import com.github.roamswent.roam.model.achievement.DefaultAchievementEvaluatorProvider
import com.github.roamswent.roam.model.achievement.UnlockedAchievement
import com.github.roamswent.roam.model.achievement.asLazyEvaluator
import com.github.roamswent.roam.model.follow.Follow
import com.github.roamswent.roam.model.follow.FollowRepository
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.model.showcase.ShowcaseRepository
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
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

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileOverviewViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val store = ViewModelStore()
  private val zurich = ZoneId.of("Europe/Zurich")
  // Saturday 2026-12-05 at noon in Zurich.
  private val fixedClock =
      Clock.fixed(LocalDateTime.of(2026, 12, 5, 12, 0).atZone(zurich).toInstant(), zurich)

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    store.clear()
    Dispatchers.resetMain()
  }

  @Test
  fun loadOnline_populatesAllStatsWishlistMatchingAndRecentAchievements() =
      runTest(dispatcher) {
        val eiffelCoords = Coordinates(48.8584, 2.2945)
        val guides =
            listOf(
                guide("g1", "Eiffel Tower", location = eiffelCoords),
                guide("g2", "  Colosseum  ", location = null),
                guide("g3", "   ", location = null),
            )
        val wishlist =
            listOf(
                // Matches by coordinate key even though name differs
                wishlistItem(
                    key = WishlistMonumentKey.fromCoordinates(eiffelCoords),
                    name = "Tour Eiffel",
                ),
                // Matches by normalized monument name
                wishlistItem(key = "ref_other~g2", name = "colosseum"),
                // Non-matching item
                wishlistItem(key = "ref_other~g9", name = "Big Ben"),
                // Blank name must not falsely match blank guide name
                wishlistItem(key = "ref_other~g10", name = "   "),
            )
        val progress =
            sampleProgress(
                citiesCount = 4,
                unlockedById =
                    mapOf(
                        AchievementCatalog.ID_FIRST_DISCOVERY to 1_000L,
                        AchievementCatalog.ID_FRIENDS_5 to 3_000L,
                        AchievementCatalog.ID_CITIES_3 to 3_000L,
                        AchievementCatalog.ID_MONUMENTS_5 to 2_000L,
                    ),
            )
        val evaluator = mockEvaluator(evaluateResult = progress)
        val followRepo =
            mockFollowRepository(
                followers = listOf(Follow("me~u1", "me", "u1"), Follow("me~u2", "me", "u2")),
                following = listOf(Follow("u3~me", "u3", "me")),
            )
        val viewModel =
            createViewModel(
                evaluator = evaluator,
                guides = guides,
                friends = listOf(Friendship("f1", "u1"), Friendship("f2", "u2")),
                wishlist = wishlist,
                followRepository = followRepo,
                publicProfileRepository =
                    mockPublicProfileRepository(PublicProfile("me", "roamer", isPublic = true)),
            )

        viewModel.load(isOnline = true)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.hasLoaded)
        assertFalse(state.isOffline)
        assertFalse(state.hasError)
        assertEquals(
            ProfileOverviewStats(
                monumentsScanned = 3,
                citiesVisited = 4,
                wishlistCount = 4,
                wishlistVisitedCount = 2,
                friendsCount = 2,
                isPublicAccount = true,
                followersCount = 2,
                followingCount = 1,
            ),
            state.stats,
        )
        assertEquals(4, state.unlockedCount)
        assertEquals(AchievementCatalog.all.size, state.totalCount)
        // Sorted by unlockedAtMillis desc, tie-broken by definition.id asc, capped at 3
        assertEquals(
            listOf(
                AchievementCatalog.ID_CITIES_3,
                AchievementCatalog.ID_FRIENDS_5,
                AchievementCatalog.ID_MONUMENTS_5,
            ),
            state.recentUnlockedAchievements.map { it.definition.id },
        )
        coVerify(exactly = 1) { evaluator.evaluateAndUnlock(any()) }
        coVerify(exactly = 0) { evaluator.getProgress(any()) }
      }

  @Test
  fun loadShowcase_preservesSelectedOrderAndFiltersUnknownIds() =
      runTest(dispatcher) {
        val showcaseRepository = mockk<ShowcaseRepository>()
        coEvery { showcaseRepository.getSelectedMonumentIds() } returns
            listOf("m3", "unknown", "m1", "m3")

        val viewModel =
            createViewModel(
                guides =
                    listOf(
                        guide("m1", "Monument 1"),
                        guide("m2", "Monument 2"),
                        guide("m3", "Monument 3"),
                    ),
                showcaseRepository = showcaseRepository,
            )
        viewModel.load()
        advanceUntilIdle()

        assertEquals(listOf("m3", "m1"), viewModel.uiState.value.showcase.map { it.id })
      }

  @Test
  fun loadShowcase_reusesLoadedGuidesWithoutResolvingLocations() =
      runTest(dispatcher) {
        val photo = byteArrayOf(1, 2, 3)
        val guides =
            listOf(
                guide("m1", "Chillon Castle")
                    .copy(photoBytes = photo, discoveryDate = 1_791_806_400_000)
            )
        val savedGuideRepository = mockSavedGuideRepository(guides)
        val showcaseRepository = mockk<ShowcaseRepository>()
        coEvery { showcaseRepository.getSelectedMonumentIds() } returns listOf("m1")

        val viewModel =
            createViewModel(
                savedGuideRepository = savedGuideRepository,
                showcaseRepository = showcaseRepository,
            )
        viewModel.load()
        advanceUntilIdle()

        assertEquals(
            listOf(
                ShowcaseMonument(
                    "m1",
                    "Chillon Castle",
                    photoBytes = photo,
                    discoveryDate = 1_791_806_400_000,
                )
            ),
            viewModel.uiState.value.showcase,
        )
        // The guides of the stats are reused: no second read, no reverse geocoding.
        coVerify(exactly = 1) { savedGuideRepository.getSavedGuides() }
        coVerify(exactly = 0) { showcaseRepository.getAvailableMonuments() }
      }

  @Test
  fun loadShowcaseFailure_keepsOverviewLoadedAndUsesEmptyShowcase() =
      runTest(dispatcher) {
        val showcaseRepository = mockk<ShowcaseRepository>()
        coEvery { showcaseRepository.getSelectedMonumentIds() } throws
            IllegalStateException("showcase unavailable")

        val viewModel =
            createViewModel(
                guides = listOf(guide("m1", "Monument 1")),
                showcaseRepository = showcaseRepository,
            )
        viewModel.load()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasLoaded)
        assertFalse(viewModel.uiState.value.hasError)
        assertTrue(viewModel.uiState.value.showcase.isEmpty())
      }

  @Test
  fun load_exposesActivityFromAlreadyLoadedGuides() =
      runTest(dispatcher) {
        val guides =
            listOf(
                guide("morning", "Chillon Castle")
                    .copy(discoveryDate = zurichMillis(2026, 12, 3, 8)),
                guide("evening", "Jet d'Eau").copy(discoveryDate = zurichMillis(2026, 12, 3, 21)),
                guide("other", "Lavaux").copy(discoveryDate = zurichMillis(2026, 12, 1, 12)),
                guide("legacy", "Old Town").copy(discoveryDate = null),
            )
        val repository = mockSavedGuideRepository(guides)
        val viewModel =
            createViewModel(savedGuideRepository = repository, clockProvider = { fixedClock })

        assertNull(viewModel.uiState.value.activity)
        viewModel.load()
        advanceUntilIdle()

        val activity = viewModel.uiState.value.activity!!
        assertEquals(LocalDate.of(2026, 12, 5), activity.endDate)
        assertEquals(ActivityCalendar.DEFAULT_WEEK_COUNT, activity.weeks.size)
        assertEquals(3, activity.totalScans)
        val busyDay = activity.dayOf(LocalDate.of(2026, 12, 3))!!
        assertEquals(listOf("evening", "morning"), busyDay.guides.map(Guide::id))
        assertEquals(ActivityLevel.TWO, busyDay.level)
        assertEquals(ActivityLevel.ONE, activity.dayOf(LocalDate.of(2026, 12, 1))!!.level)
        // The activity reuses the guides of the stats, so the collection is read only once.
        assertEquals(4, viewModel.uiState.value.stats.monumentsScanned)
        coVerify(exactly = 1) { repository.getSavedGuides() }
      }

  @Test
  fun load_withoutGuides_exposesEmptyActivity() =
      runTest(dispatcher) {
        val viewModel = createViewModel(clockProvider = { fixedClock })

        viewModel.load()
        advanceUntilIdle()

        val activity = viewModel.uiState.value.activity!!
        assertFalse(activity.hasActivity)
        assertEquals(LocalDate.of(2026, 12, 5), activity.endDate)
      }

  @Test
  fun load_usesTimeZoneOfCurrentClockOnEveryLoad() =
      runTest(dispatcher) {
        // 23:30 UTC on Dec 3 is Dec 4 in Zurich.
        val lateUtc = LocalDateTime.of(2026, 12, 3, 23, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        var clock = fixedClock
        val viewModel =
            createViewModel(
                guides = listOf(guide("g1", "Monument").copy(discoveryDate = lateUtc)),
                clockProvider = { clock },
            )

        viewModel.load()
        advanceUntilIdle()
        assertEquals(
            1,
            viewModel.uiState.value.activity!!.dayOf(LocalDate.of(2026, 12, 4))!!.scanCount,
        )

        clock = fixedClock.withZone(ZoneOffset.UTC)
        viewModel.load()
        advanceUntilIdle()
        val activity = viewModel.uiState.value.activity!!
        assertEquals(1, activity.dayOf(LocalDate.of(2026, 12, 3))!!.scanCount)
        assertEquals(0, activity.dayOf(LocalDate.of(2026, 12, 4))!!.scanCount)
      }

  @Test
  fun loadFailure_keepsPreviousActivity() =
      runTest(dispatcher) {
        val repository = mockk<SavedGuideRepository>()
        coEvery { repository.getSavedGuides() } returns
            listOf(
                guide("g1", "Monument").copy(discoveryDate = zurichMillis(2026, 12, 2, 10))
            ) andThenThrows
            IllegalStateException("offline")
        val viewModel =
            createViewModel(savedGuideRepository = repository, clockProvider = { fixedClock })

        viewModel.load()
        advanceUntilIdle()
        val loaded = viewModel.uiState.value.activity
        viewModel.load()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasError)
        assertEquals(loaded, viewModel.uiState.value.activity)
        assertEquals(1, viewModel.uiState.value.activity!!.totalScans)
      }

  @Test
  fun load_privateOrNullPublicProfile_skipsFollowRepositoryAndKeepsZeroCounts() =
      runTest(dispatcher) {
        for (profile in listOf(PublicProfile("me", "roamer", isPublic = false), null)) {
          val followRepo = mockk<FollowRepository>()
          val viewModel =
              createViewModel(
                  followRepository = followRepo,
                  publicProfileRepository = mockPublicProfileRepository(profile),
              )

          viewModel.load()
          advanceUntilIdle()

          val stats = viewModel.uiState.value.stats
          assertFalse(stats.isPublicAccount)
          assertEquals(0, stats.followersCount)
          assertEquals(0, stats.followingCount)
          coVerify(exactly = 0) { followRepo.getFollowers() }
          coVerify(exactly = 0) { followRepo.getFollowing() }
        }
      }

  @Test
  fun load_publicAccountWithoutFollowRepository_keepsZeroFollowCounts() =
      runTest(dispatcher) {
        val viewModel =
            createViewModel(
                followRepository = null,
                publicProfileRepository =
                    mockPublicProfileRepository(PublicProfile("me", "roamer", isPublic = true)),
            )

        viewModel.load()
        advanceUntilIdle()

        val stats = viewModel.uiState.value.stats
        assertTrue(stats.isPublicAccount)
        assertEquals(0, stats.followersCount)
        assertEquals(0, stats.followingCount)
      }

  @Test
  fun loadOffline_callsGetProgressDirectlyAndSetsOfflineFlag() =
      runTest(dispatcher) {
        val progress = sampleProgress(citiesCount = 2)
        val evaluator = mockEvaluator(progressResult = progress)
        val viewModel = createViewModel(evaluator = evaluator)

        viewModel.load(isOnline = false)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.hasLoaded)
        assertTrue(state.isOffline)
        assertFalse(state.hasError)
        assertEquals(2, state.stats.citiesVisited)
        coVerify(exactly = 0) { evaluator.evaluateAndUnlock(any()) }
        coVerify(exactly = 1) { evaluator.getProgress(any()) }
      }

  @Test
  fun loadOnline_fallsBackToGetProgressWhenEvaluateAndUnlockFails() =
      runTest(dispatcher) {
        val fallbackProgress =
            sampleProgress(
                citiesCount = 3,
                unlockedById = mapOf(AchievementCatalog.ID_FIRST_DISCOVERY to 500L),
            )
        val evaluator = mockk<AchievementEvaluator>()
        coEvery { evaluator.evaluateAndUnlock(any()) } throws IllegalStateException("write failed")
        coEvery { evaluator.getProgress() } returns fallbackProgress
        val viewModel = createViewModel(evaluator = evaluator)

        viewModel.load(isOnline = true)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.hasLoaded)
        assertFalse(state.hasError)
        assertEquals(3, state.stats.citiesVisited)
        assertEquals(1, state.unlockedCount)
        coVerify(exactly = 1) { evaluator.evaluateAndUnlock(any()) }
        coVerify(exactly = 1) { evaluator.getProgress() }
      }

  @Test
  fun load_whenCoreSourceFails_setsHasErrorAndPreservesLoadedDataOnRefresh() =
      runTest(dispatcher) {
        var shouldFail = false
        val savedGuideRepo = mockk<SavedGuideRepository>()
        coEvery { savedGuideRepo.getSavedGuides() } answers
            {
              if (shouldFail) throw RuntimeException("network down")
              listOf(guide("g1", "Louvre"))
            }
        val evaluator = mockEvaluator(evaluateResult = sampleProgress(citiesCount = 1))
        val viewModel =
            createViewModel(
                evaluator = evaluator,
                savedGuideRepository = savedGuideRepo,
            )

        viewModel.load()
        advanceUntilIdle()
        val loadedState = viewModel.uiState.value
        assertTrue(loadedState.hasLoaded)
        assertEquals(1, loadedState.stats.monumentsScanned)

        shouldFail = true
        viewModel.refresh(isOnline = false)
        advanceUntilIdle()

        val failedRefreshState = viewModel.uiState.value
        assertFalse(failedRefreshState.isLoading)
        assertTrue(failedRefreshState.hasLoaded)
        assertTrue(failedRefreshState.hasError)
        assertTrue(failedRefreshState.isOffline)
        assertEquals(loadedState.stats, failedRefreshState.stats)
        assertEquals(loadedState.achievements, failedRefreshState.achievements)
      }

  @Test
  fun load_whenBothEvaluateAndGetProgressFail_showsStatsWithError() =
      runTest(dispatcher) {
        val evaluator = mockk<AchievementEvaluator>()
        coEvery { evaluator.evaluateAndUnlock(any()) } throws RuntimeException("eval failed")
        coEvery { evaluator.getProgress() } throws RuntimeException("read failed")
        val viewModel =
            createViewModel(evaluator = evaluator, guides = listOf(guide("g1", "Louvre")))

        viewModel.load()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.hasLoaded)
        assertTrue(state.hasError)
        assertEquals(1, state.stats.monumentsScanned)
        assertTrue(state.achievements.isEmpty())
      }

  @Test
  fun load_startsAllIndependentSourcesInParallel() =
      runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val started = mutableSetOf<String>()
        suspend fun <T> blocked(source: String, value: T): T {
          started += source
          gate.await()
          return value
        }
        val savedGuideRepo = mockk<SavedGuideRepository>()
        coEvery { savedGuideRepo.getSavedGuides() } coAnswers { blocked("guides", emptyList()) }
        val friendRepo = mockk<FriendRepository>()
        coEvery { friendRepo.getFriends() } coAnswers { blocked("friends", emptyList()) }
        val wishlistRepo = mockk<WishlistRepository>()
        coEvery { wishlistRepo.getWishlist() } coAnswers { blocked("wishlist", emptyList()) }
        val showcaseRepo = mockk<ShowcaseRepository>()
        coEvery { showcaseRepo.getSelectedMonumentIds() } coAnswers
            {
              blocked("showcase", emptyList())
            }
        val profileRepo = mockk<PublicProfileRepository>()
        coEvery { profileRepo.getCurrentProfile() } coAnswers { blocked("profile", null) }
        val viewModel =
            createViewModel(
                savedGuideRepository = savedGuideRepo,
                friendRepository = friendRepo,
                wishlistRepository = wishlistRepo,
                showcaseRepository = showcaseRepo,
                publicProfileRepository = profileRepo,
            )

        viewModel.load()
        runCurrent()

        assertEquals(setOf("guides", "friends", "wishlist", "showcase", "profile"), started)
        assertFalse(viewModel.uiState.value.hasLoaded)

        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.hasLoaded)
      }

  @Test
  fun load_showsStatsBeforeAchievementCheckFinishes() =
      runTest(dispatcher) {
        val gate = CompletableDeferred<AchievementEvaluationResult>()
        val evaluator = mockk<AchievementEvaluator>()
        coEvery { evaluator.evaluateAndUnlock(any()) } coAnswers { gate.await() }
        val showcaseRepository = mockk<ShowcaseRepository>()
        coEvery { showcaseRepository.getSelectedMonumentIds() } returns listOf("g1")
        val viewModel =
            createViewModel(
                evaluator = evaluator,
                guides =
                    listOf(
                        guide("g1", "Louvre").copy(resolvedCityKey = "paris|france"),
                        guide("g2", "Colosseum").copy(resolvedCityKey = "rome|italy"),
                    ),
                friends = listOf(Friendship("f1", "u1")),
                showcaseRepository = showcaseRepository,
            )

        viewModel.load()
        advanceUntilIdle()

        val partial = viewModel.uiState.value
        assertTrue(partial.hasLoaded)
        assertTrue(partial.isLoading)
        assertEquals(
            ProfileOverviewStats(monumentsScanned = 2, citiesVisited = 2, friendsCount = 1),
            partial.stats,
        )
        assertEquals(listOf("g1"), partial.showcase.map { it.id })
        assertTrue(partial.activity != null)
        assertTrue(partial.achievements.isEmpty())

        // The check resolved a third city on the server.
        gate.complete(AchievementEvaluationResult(emptyList(), sampleProgress(citiesCount = 3)))
        advanceUntilIdle()

        val complete = viewModel.uiState.value
        assertFalse(complete.isLoading)
        assertEquals(partial.stats.copy(citiesVisited = 3), complete.stats)
        assertEquals(AchievementCatalog.all.size, complete.totalCount)
      }

  @Test
  fun load_readsGuidesAndFriendsOnceWithTheRealEvaluator() =
      runTest(dispatcher) {
        val savedGuideRepo = mockSavedGuideRepository(listOf(guide("g1", "Louvre")))
        val friendRepo = mockFriendRepository(listOf(Friendship("f1", "u1")))
        val achievementRepo = mockk<AchievementRepository>()
        coEvery { achievementRepo.getUnlockedAchievements() } returns
            listOf(AchievementCatalog.ID_FIRST_DISCOVERY, AchievementCatalog.ID_FIRST_FRIEND).map {
              UnlockedAchievement(it, 1_000L)
            }
        val viewModel =
            createViewModelWithRealEvaluator(achievementRepo, savedGuideRepo, friendRepo)

        viewModel.load()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.hasError)
        assertEquals(2, viewModel.uiState.value.unlockedCount)
        coVerify(exactly = 1) { savedGuideRepo.getSavedGuides() }
        coVerify(exactly = 1) { friendRepo.getFriends() }
      }

  @Test
  fun load_whenUnlockFailsAfterCityBackfill_showsTheBackfilledCityCount() =
      runTest(dispatcher) {
        val unresolved = guide("g1", "Louvre", location = Coordinates(48.8606, 2.3376))
        val savedGuideRepo = mockk<SavedGuideRepository>()
        coEvery { savedGuideRepo.getSavedGuides() } returnsMany
            listOf(listOf(unresolved), listOf(unresolved.copy(resolvedCityKey = "paris|france")))
        val achievementRepo = mockk<AchievementRepository>()
        coEvery { achievementRepo.getUnlockedAchievements() } returns emptyList()
        coEvery { achievementRepo.backfillResolvedCityKeys() } returns 1
        coEvery { achievementRepo.unlockAchievement(any()) } throws
            AchievementRepositoryException.FirestoreFailure(IllegalStateException("unlock failed"))
        val viewModel =
            createViewModelWithRealEvaluator(
                achievementRepo,
                savedGuideRepo,
                mockFriendRepository(emptyList()),
            )

        viewModel.load()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.hasError)
        assertEquals(1, viewModel.uiState.value.stats.citiesVisited)
      }

  @Test
  fun refresh_keepsPreviousAchievementsWhileCheckingAndIgnoresCancelledCheck() =
      runTest(dispatcher) {
        val first = sampleProgress(unlockedById = mapOf(AchievementCatalog.ID_CITIES_3 to 1L))
        val stale = CompletableDeferred<AchievementEvaluationResult>()
        val latest = sampleProgress(citiesCount = 5)
        var checks = 0
        val evaluator = mockk<AchievementEvaluator>()
        coEvery { evaluator.evaluateAndUnlock(any()) } coAnswers
            {
              when (checks++) {
                0 -> AchievementEvaluationResult(emptyList(), first)
                1 -> stale.await()
                else -> AchievementEvaluationResult(emptyList(), latest)
              }
            }
        val viewModel = createViewModel(evaluator = evaluator)
        viewModel.load()
        advanceUntilIdle()

        viewModel.refresh()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isLoading)
        assertEquals(first, viewModel.uiState.value.achievements)

        viewModel.refresh()
        advanceUntilIdle()
        stale.complete(AchievementEvaluationResult(emptyList(), emptyList()))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(latest, viewModel.uiState.value.achievements)
      }

  @Test
  fun load_optionalSourceFailuresDegradeGracefullyWithoutError() =
      runTest(dispatcher) {
        val wishlistRepo = mockk<WishlistRepository>()
        coEvery { wishlistRepo.getWishlist() } throws RuntimeException("wishlist down")
        val publicProfileRepo = mockk<PublicProfileRepository>()
        coEvery { publicProfileRepo.getCurrentProfile() } throws RuntimeException("profile down")

        val viewModelA =
            createViewModel(
                guides = listOf(guide("g1", "Eiffel Tower")),
                wishlistRepository = wishlistRepo,
                publicProfileRepository = publicProfileRepo,
            )
        viewModelA.load()
        advanceUntilIdle()

        val stateA = viewModelA.uiState.value
        assertTrue(stateA.hasLoaded)
        assertFalse(stateA.hasError)
        assertEquals(1, stateA.stats.monumentsScanned)
        assertEquals(0, stateA.stats.wishlistCount)
        assertFalse(stateA.stats.isPublicAccount)

        val failingFollowRepo = mockk<FollowRepository>()
        coEvery { failingFollowRepo.getFollowers() } throws RuntimeException("followers down")
        coEvery { failingFollowRepo.getFollowing() } throws RuntimeException("following down")

        val viewModelB =
            createViewModel(
                publicProfileRepository =
                    mockPublicProfileRepository(PublicProfile("me", "roamer", isPublic = true)),
                followRepository = failingFollowRepo,
            )
        viewModelB.load()
        advanceUntilIdle()

        val stateB = viewModelB.uiState.value
        assertTrue(stateB.hasLoaded)
        assertFalse(stateB.hasError)
        assertTrue(stateB.stats.isPublicAccount)
        assertEquals(0, stateB.stats.followersCount)
        assertEquals(0, stateB.stats.followingCount)
      }

  @Test
  fun load_emptyGuidesOrMissingCitiesMetric_yieldsZeroVisitedAndZeroCities() =
      runTest(dispatcher) {
        val evaluator = mockEvaluator(evaluateResult = emptyList())
        val viewModel =
            createViewModel(
                evaluator = evaluator,
                guides = emptyList(),
                wishlist = listOf(wishlistItem("ref_u~g1", "Eiffel Tower")),
            )

        viewModel.load()
        advanceUntilIdle()

        val stats = viewModel.uiState.value.stats
        assertEquals(0, stats.citiesVisited)
        assertEquals(1, stats.wishlistCount)
        assertEquals(0, stats.wishlistVisitedCount)
      }

  @Test
  fun load_propagatesCancellationExceptionWithoutSettingError() =
      runTest(dispatcher) {
        val savedGuideRepo = mockk<SavedGuideRepository>()
        coEvery { savedGuideRepo.getSavedGuides() } throws CancellationException("cancelled")
        val viewModelCore = createViewModel(savedGuideRepository = savedGuideRepo)

        viewModelCore.load()
        advanceUntilIdle()
        assertFalse(viewModelCore.uiState.value.hasError)

        val evaluator = mockk<AchievementEvaluator>()
        coEvery { evaluator.evaluateAndUnlock(any()) } throws
            CancellationException("eval cancelled")
        val viewModelEval = createViewModel(evaluator = evaluator)

        viewModelEval.load()
        advanceUntilIdle()
        assertFalse(viewModelEval.uiState.value.hasError)
        coVerify(exactly = 0) { evaluator.getProgress() }

        val wishlistRepo = mockk<WishlistRepository>()
        coEvery { wishlistRepo.getWishlist() } throws CancellationException("wishlist cancelled")
        val viewModelOptional = createViewModel(wishlistRepository = wishlistRepo)

        viewModelOptional.load()
        advanceUntilIdle()
        assertFalse(viewModelOptional.uiState.value.hasError)
        assertFalse(viewModelOptional.uiState.value.hasLoaded)
      }

  @Test
  fun loadAndRefresh_overlappingCallsCancelPreviousAndDoNotCorruptLoadedState() =
      runTest(dispatcher) {
        val firstGate = CompletableDeferred<List<Guide>>()
        var callIndex = 0
        val savedGuideRepo = mockk<SavedGuideRepository>()
        coEvery { savedGuideRepo.getSavedGuides() } coAnswers
            {
              when (callIndex++) {
                0 -> firstGate.await()
                else -> listOf(guide("g2", "Colosseum"), guide("g3", "Pantheon"))
              }
            }
        val viewModel = createViewModel(savedGuideRepository = savedGuideRepo)

        viewModel.load()
        runCurrent()
        assertTrue(viewModel.uiState.value.isLoading)

        // Trigger overlapping refresh while first load is suspended
        viewModel.refresh()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.hasLoaded)
        assertEquals(2, viewModel.uiState.value.stats.monumentsScanned)

        // Completing the stale gate afterwards must not overwrite the newer state
        firstGate.complete(listOf(guide("g1", "Stale")))
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.stats.monumentsScanned)
      }

  @Test
  fun load_sameNameDifferentCoordinates_doesNotFalseMatchWishlistItems() =
      runTest(dispatcher) {
        val parisNotreDame = Coordinates(48.8530, 2.3499)
        val montrealNotreDame = Coordinates(45.5045, -73.5567)
        val guides =
            listOf(
                guide("g1", "Notre-Dame", location = parisNotreDame),
            )
        val wishlist =
            listOf(
                wishlistItem(
                    key = WishlistMonumentKey.fromCoordinates(montrealNotreDame),
                    name = "Notre-Dame",
                    location = montrealNotreDame,
                ),
                wishlistItem(
                    key = WishlistMonumentKey.fromCoordinates(montrealNotreDame),
                    name = "Notre-Dame",
                    location = null,
                ),
                wishlistItem(
                    key = "ref_owner~g1",
                    name = "Notre-Dame",
                    location = montrealNotreDame,
                ),
                wishlistItem(
                    key = "guide_g1",
                    name = "Notre-Dame",
                    location = montrealNotreDame,
                ),
                wishlistItem(
                    key = WishlistMonumentKey.fromCoordinates(montrealNotreDame),
                    name = "   ",
                    location = montrealNotreDame,
                ),
            )
        val viewModel = createViewModel(guides = guides, wishlist = wishlist)

        viewModel.load()
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.stats.wishlistVisitedCount)
      }

  @Test
  fun load_locatedWishlistItem_fallsBackToNameWhenGuideLacksLocation() =
      runTest(dispatcher) {
        val parisNotreDame = Coordinates(48.8530, 2.3499)
        val viewModel =
            createViewModel(
                guides = listOf(guide("g1", "  Notre-Dame  ", location = null)),
                wishlist =
                    listOf(
                        wishlistItem(
                            key = WishlistMonumentKey.fromCoordinates(parisNotreDame),
                            name = "notre-dame",
                            location = parisNotreDame,
                        )
                    ),
            )

        viewModel.load()
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.stats.wishlistVisitedCount)
      }

  @Test
  fun load_unlocatedFallbackOrGuideKeyWishlistItem_fallsBackToNameAgainstLocatedGuide() =
      runTest(dispatcher) {
        val parisNotreDame = Coordinates(48.8530, 2.3499)
        for (fallbackKey in listOf("ref_owner~g1", "guide_g1")) {
          val viewModel =
              createViewModel(
                  guides = listOf(guide("g1", "Notre-Dame", location = parisNotreDame)),
                  wishlist =
                      listOf(
                          wishlistItem(
                              key = fallbackKey,
                              name = "  notre-dame  ",
                              location = null,
                          )
                      ),
              )

          viewModel.load()
          advanceUntilIdle()

          assertEquals(1, viewModel.uiState.value.stats.wishlistVisitedCount)
        }
      }

  @Test
  fun load_coordinateKeyMatch_countsVisitedForBothNullAndNonNullWishlistLocation() =
      runTest(dispatcher) {
        val parisGuideCoords = Coordinates(48.8531, 2.3491)
        val parisSameCellCoords = Coordinates(48.8534, 2.3494)
        assertEquals(
            WishlistMonumentKey.fromCoordinates(parisGuideCoords),
            WishlistMonumentKey.fromCoordinates(parisSameCellCoords),
        )
        val coordKey = WishlistMonumentKey.fromCoordinates(parisSameCellCoords)

        for (item in
            listOf(
                wishlistItem(key = coordKey, name = "Different Name", location = null),
                wishlistItem(
                    key = coordKey,
                    name = "Different Name",
                    location = parisSameCellCoords,
                ),
                wishlistItem(
                    key = "ref_owner~g1",
                    name = "Different Name",
                    location = parisSameCellCoords,
                ),
            )) {
          val viewModel =
              createViewModel(
                  guides = listOf(guide("g1", "Notre-Dame", location = parisGuideCoords)),
                  wishlist = listOf(item),
              )

          viewModel.load()
          advanceUntilIdle()

          assertEquals(1, viewModel.uiState.value.stats.wishlistVisitedCount)
        }
      }

  private fun createViewModel(
      evaluator: AchievementEvaluator = mockEvaluator(),
      guides: List<Guide> = emptyList(),
      savedGuideRepository: SavedGuideRepository = mockSavedGuideRepository(guides),
      friends: List<Friendship> = emptyList(),
      friendRepository: FriendRepository = mockFriendRepository(friends),
      wishlist: List<WishlistItem> = emptyList(),
      wishlistRepository: WishlistRepository = mockWishlistRepository(wishlist),
      followRepository: FollowRepository? = null,
      publicProfileRepository: PublicProfileRepository? = null,
      showcaseRepository: ShowcaseRepository? = null,
      clockProvider: () -> Clock = Clock::systemDefaultZone,
  ): ProfileOverviewViewModel =
      (if (followRepository == null && publicProfileRepository == null) {
            ProfileOverviewViewModel(
                achievementEvaluator = evaluator,
                savedGuideRepository = savedGuideRepository,
                friendRepository = friendRepository,
                wishlistRepository = wishlistRepository,
                showcaseRepository = showcaseRepository,
                clockProvider = clockProvider,
            )
          } else {
            ProfileOverviewViewModel(
                achievementEvaluator = evaluator,
                savedGuideRepository = savedGuideRepository,
                friendRepository = friendRepository,
                wishlistRepository = wishlistRepository,
                followRepository = followRepository,
                publicProfileRepository = publicProfileRepository,
                showcaseRepository = showcaseRepository,
                clockProvider = clockProvider,
            )
          })
          .also { store.put("overview-${System.identityHashCode(it)}", it) }

  private fun createViewModelWithRealEvaluator(
      achievementRepository: AchievementRepository,
      savedGuideRepository: SavedGuideRepository,
      friendRepository: FriendRepository,
  ): ProfileOverviewViewModel =
      createViewModel(
          evaluator =
              DefaultAchievementEvaluatorProvider(
                      savedGuideRepository,
                      friendRepository,
                      achievementRepository,
                  )
                  .asLazyEvaluator(),
          savedGuideRepository = savedGuideRepository,
          friendRepository = friendRepository,
      )

  private fun mockEvaluator(
      evaluateResult: List<AchievementProgress> = sampleProgress(),
      progressResult: List<AchievementProgress> = evaluateResult,
  ): AchievementEvaluator =
      mockk<AchievementEvaluator>().also { evaluator ->
        coEvery { evaluator.evaluateAndUnlock(any()) } returns
            AchievementEvaluationResult(emptyList(), evaluateResult)
        coEvery { evaluator.getProgress(any()) } returns progressResult
      }

  private fun zurichMillis(year: Int, month: Int, day: Int, hour: Int): Long =
      LocalDateTime.of(year, month, day, hour, 0).atZone(zurich).toInstant().toEpochMilli()

  private fun mockSavedGuideRepository(guides: List<Guide>): SavedGuideRepository =
      mockk<SavedGuideRepository>().also { repo ->
        coEvery { repo.getSavedGuides() } returns guides
      }

  private fun mockFriendRepository(friends: List<Friendship>): FriendRepository =
      mockk<FriendRepository>().also { repo -> coEvery { repo.getFriends() } returns friends }

  private fun mockWishlistRepository(items: List<WishlistItem>): WishlistRepository =
      mockk<WishlistRepository>().also { repo -> coEvery { repo.getWishlist() } returns items }

  private fun mockFollowRepository(
      followers: List<Follow>,
      following: List<Follow>,
  ): FollowRepository =
      mockk<FollowRepository>().also { repo ->
        coEvery { repo.getFollowers() } returns followers
        coEvery { repo.getFollowing() } returns following
      }

  private fun mockPublicProfileRepository(profile: PublicProfile?): PublicProfileRepository =
      mockk<PublicProfileRepository>().also { repo ->
        coEvery { repo.getCurrentProfile() } returns profile
      }

  private fun sampleProgress(
      citiesCount: Int = 0,
      unlockedById: Map<String, Long> = emptyMap(),
  ): List<AchievementProgress> =
      AchievementCatalog.all.map { def ->
        AchievementProgress(
            definition = def,
            currentCount =
                if (def.condition.metric == AchievementMetric.DISTINCT_CITIES) citiesCount else 0,
            unlockedAtMillis = unlockedById[def.id],
        )
      }

  private fun guide(id: String, name: String, location: Coordinates? = null): Guide =
      Guide(
          id = id,
          photoBytes = byteArrayOf(1),
          monumentName = name,
          confidence = 0.9,
          history = "History",
          facts = emptyList(),
          culture = "Culture",
          location = location,
      )

  private fun wishlistItem(
      key: String,
      name: String,
      location: Coordinates? = null,
  ): WishlistItem =
      WishlistItem(
          monumentKey = key,
          sourceOwnerUid = "owner-1",
          sourceGuideId = "guide-1",
          monumentName = name,
          addedAt = 1_000L,
          location = location,
      )
}
