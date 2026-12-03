// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.profile

import androidx.lifecycle.ViewModelStore
import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.achievement.AchievementEvaluationResult
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.AchievementMetric
import com.github.roamswent.roam.model.achievement.AchievementProgress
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileOverviewViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val store = ViewModelStore()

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
        coVerify(exactly = 1) { evaluator.evaluateAndUnlock() }
        coVerify(exactly = 0) { evaluator.getProgress() }
      }

  @Test
  fun loadShowcase_preservesSelectedOrderAndFiltersUnknownIds() =
      runTest(dispatcher) {
        val showcaseRepository = mockk<ShowcaseRepository>()
        val monuments =
            listOf(
                ShowcaseMonument("m1", "Monument 1"),
                ShowcaseMonument("m2", "Monument 2"),
                ShowcaseMonument("m3", "Monument 3"),
            )
        coEvery { showcaseRepository.getAvailableMonuments() } returns monuments
        coEvery { showcaseRepository.getSelectedMonumentIds() } returns
            listOf("m3", "unknown", "m1", "m3")

        val viewModel = createViewModel(showcaseRepository = showcaseRepository)
        viewModel.load()
        advanceUntilIdle()

        assertEquals(listOf("m3", "m1"), viewModel.uiState.value.showcase.map { it.id })
      }

  @Test
  fun loadShowcaseFailure_keepsOverviewLoadedAndUsesEmptyShowcase() =
      runTest(dispatcher) {
        val showcaseRepository = mockk<ShowcaseRepository>()
        coEvery { showcaseRepository.getAvailableMonuments() } throws
            IllegalStateException("showcase unavailable")

        val viewModel = createViewModel(showcaseRepository = showcaseRepository)
        viewModel.load()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasLoaded)
        assertFalse(viewModel.uiState.value.hasError)
        assertTrue(viewModel.uiState.value.showcase.isEmpty())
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
        coVerify(exactly = 0) { evaluator.evaluateAndUnlock() }
        coVerify(exactly = 1) { evaluator.getProgress() }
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
        coEvery { evaluator.evaluateAndUnlock() } throws IllegalStateException("write failed")
        coEvery { evaluator.getProgress() } returns fallbackProgress
        val viewModel = createViewModel(evaluator = evaluator)

        viewModel.load(isOnline = true)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.hasLoaded)
        assertFalse(state.hasError)
        assertEquals(3, state.stats.citiesVisited)
        assertEquals(1, state.unlockedCount)
        coVerify(exactly = 1) { evaluator.evaluateAndUnlock() }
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
  fun load_whenBothEvaluateAndGetProgressFail_setsHasError() =
      runTest(dispatcher) {
        val evaluator = mockk<AchievementEvaluator>()
        coEvery { evaluator.evaluateAndUnlock() } throws RuntimeException("eval failed")
        coEvery { evaluator.getProgress() } throws RuntimeException("read failed")
        val viewModel = createViewModel(evaluator = evaluator)

        viewModel.load()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.hasLoaded)
        assertTrue(state.hasError)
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
        coEvery { evaluator.evaluateAndUnlock() } throws CancellationException("eval cancelled")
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
  ): ProfileOverviewViewModel =
      (if (followRepository == null && publicProfileRepository == null) {
            ProfileOverviewViewModel(
                achievementEvaluator = evaluator,
                savedGuideRepository = savedGuideRepository,
                friendRepository = friendRepository,
                wishlistRepository = wishlistRepository,
                showcaseRepository = showcaseRepository,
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
            )
          })
          .also { store.put("overview-${System.identityHashCode(it)}", it) }

  private fun mockEvaluator(
      evaluateResult: List<AchievementProgress> = sampleProgress(),
      progressResult: List<AchievementProgress> = evaluateResult,
  ): AchievementEvaluator =
      mockk<AchievementEvaluator>().also { evaluator ->
        coEvery { evaluator.evaluateAndUnlock() } returns
            AchievementEvaluationResult(emptyList(), evaluateResult)
        coEvery { evaluator.getProgress() } returns progressResult
      }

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
