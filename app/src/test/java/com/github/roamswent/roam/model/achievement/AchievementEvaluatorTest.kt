// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Mistral Vibe <noreply@mistral.ai>

package com.github.roamswent.roam.model.achievement

import android.content.Context
import android.content.SharedPreferences
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.model.location.Coordinates
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementEvaluatorTest {

  @Test
  fun activitySnapshot_rejectsNegativeCounts() {
    val invalidBuilders: List<Pair<String, () -> AchievementActivitySnapshot>> =
        listOf(
            "savedScans" to { AchievementActivitySnapshot(savedScans = -1) },
            "uniqueMonuments" to { AchievementActivitySnapshot(uniqueMonuments = -1) },
            "distinctCities" to { AchievementActivitySnapshot(distinctCities = -1) },
            "sharedMonuments" to { AchievementActivitySnapshot(sharedMonuments = -1) },
            "acceptedFriends" to { AchievementActivitySnapshot(acceptedFriends = -1) },
            "from negative friends" to { AchievementActivitySnapshot.from(emptyList(), -1) },
        )
    for ((label, builder) in invalidBuilders) {
      val error =
          try {
            builder()
            null
          } catch (e: IllegalArgumentException) {
            e
          }
      assertNotNull("Expected IllegalArgumentException for $label", error)
    }
  }

  @Test
  fun activitySnapshot_countForReturnsMatchingMetricValue() {
    val snapshot =
        AchievementActivitySnapshot(
            savedScans = 7,
            uniqueMonuments = 4,
            distinctCities = 2,
            sharedMonuments = 3,
            acceptedFriends = 5,
        )
    assertEquals(7, snapshot.countFor(AchievementMetric.SAVED_SCANS))
    assertEquals(4, snapshot.countFor(AchievementMetric.UNIQUE_MONUMENTS))
    assertEquals(2, snapshot.countFor(AchievementMetric.DISTINCT_CITIES))
    assertEquals(3, snapshot.countFor(AchievementMetric.SHARED_MONUMENTS))
    assertEquals(5, snapshot.countFor(AchievementMetric.ACCEPTED_FRIENDS))
  }

  @Test
  fun activitySnapshotFrom_normalizesNamesExcludesBlanksAndCountsNonNoneAudiences() {
    val empty = AchievementActivitySnapshot.from(emptyList(), 0)
    assertEquals(AchievementActivitySnapshot(), empty)

    val guides =
        listOf(
            guide(id = "g1", name = "Eiffel Tower", audience = ShareAudience.NONE),
            guide(id = "g2", name = "  eiffel tower  ", audience = ShareAudience.ALL_FRIENDS),
            guide(id = "g3", name = "   ", audience = ShareAudience.SELECTED_FRIENDS),
            guide(id = "g4", name = "", audience = ShareAudience.ALL_FOLLOWERS),
            guide(id = "g5", name = "Colosseum", audience = ShareAudience.NONE),
        )
    val snapshot =
        AchievementActivitySnapshot.from(
            guides = guides,
            acceptedFriendCount = 3,
            distinctCities = setOf("paris", "rome"),
        )

    assertEquals(5, snapshot.savedScans)
    assertEquals(2, snapshot.uniqueMonuments)
    assertEquals(2, snapshot.distinctCities)
    assertEquals(3, snapshot.sharedMonuments)
    assertEquals(3, snapshot.acceptedFriends)
  }

  @Test
  fun noOpCityResolver_returnsEmptySetKeepingCitiesLockedEvenWithCoordinates() = runTest {
    val guides =
        listOf(
            guide("g1", "Eiffel Tower", location = Coordinates(48.8584, 2.2945)),
            guide("g2", "Colosseum", location = Coordinates(41.8902, 12.4922)),
            guide("g3", "Big Ben", location = Coordinates(51.5007, -0.1246)),
        )
    assertEquals(emptySet<String>(), NoOpCityResolver.resolveDistinctCities(guides))

    val achievementRepo = mockk<AchievementRepository>()
    val savedGuideRepo = mockk<SavedGuideRepository>()
    val friendRepo = mockk<FriendRepository>()
    coEvery { savedGuideRepo.getSavedGuides() } returns guides
    coEvery { friendRepo.getFriends() } returns emptyList()
    coEvery { achievementRepo.getUnlockedAchievements() } returns
        listOf(UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 100L))

    val evaluator = DefaultAchievementEvaluator(achievementRepo, savedGuideRepo, friendRepo)
    val result = evaluator.evaluateAndUnlock()
    val citiesProgress =
        result.progress.single { it.definition.id == AchievementCatalog.ID_CITIES_3 }

    assertEquals(0, citiesProgress.currentCount)
    assertEquals(3, citiesProgress.targetCount)
    assertFalse(citiesProgress.isUnlocked)
    assertNull(citiesProgress.unlockedAtMillis)
    assertTrue(result.newlyUnlocked.isEmpty())
    coVerify(exactly = 0) { achievementRepo.unlockAchievement(any()) }
  }

  @Test
  fun getProgress_returnsAllEightCatalogEntriesInOrderWithAccurateCountsAndTimestamps() = runTest {
    val achievementRepo = mockk<AchievementRepository>()
    val savedGuideRepo = mockk<SavedGuideRepository>()
    val friendRepo = mockk<FriendRepository>()
    coEvery { savedGuideRepo.getSavedGuides() } returns
        listOf(
            guide("g1", "Eiffel Tower", audience = ShareAudience.ALL_FRIENDS),
            guide("g2", "Louvre", audience = ShareAudience.NONE),
        )
    coEvery { friendRepo.getFriends() } returns listOf(Friendship("f1", "friend-1"))
    coEvery { achievementRepo.getUnlockedAchievements() } returns
        listOf(
            UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 1_000L),
            UnlockedAchievement(AchievementCatalog.ID_FIRST_FRIEND, 2_000L),
        )

    val evaluator =
        DefaultAchievementEvaluator(
            achievementRepo,
            savedGuideRepo,
            friendRepo,
            cityResolver = CityResolver { setOf("paris") },
        )
    val progress = evaluator.getProgress()

    assertEquals(AchievementCatalog.all, progress.map { it.definition })
    assertEquals(
        mapOf(
            AchievementCatalog.ID_FIRST_DISCOVERY to (2 to 1_000L),
            AchievementCatalog.ID_MONUMENTS_5 to (2 to null),
            AchievementCatalog.ID_MONUMENTS_10 to (2 to null),
            AchievementCatalog.ID_CITIES_3 to (1 to null),
            AchievementCatalog.ID_FIRST_SHARE to (1 to null),
            AchievementCatalog.ID_SHARES_5 to (1 to null),
            AchievementCatalog.ID_FIRST_FRIEND to (1 to 2_000L),
            AchievementCatalog.ID_FRIENDS_5 to (1 to null),
        ),
        progress.associate { it.definition.id to (it.currentCount to it.unlockedAtMillis) },
    )
    coVerify(exactly = 0) { achievementRepo.unlockAchievement(any()) }
  }

  @Test
  fun evaluateAndUnlock_retroactivelyUnlocksAllSevenNonCityAchievementsAndRefreshesProgress() =
      runTest {
        val guides =
            (1..10).map { i ->
              guide(
                  id = "g$i",
                  name = "Monument $i",
                  audience = if (i <= 5) ShareAudience.ALL_FRIENDS else ShareAudience.NONE,
              )
            }
        val friends = (1..5).map { i -> Friendship("pair-$i", "friend-$i") }
        val expectedIds =
            listOf(
                AchievementCatalog.ID_FIRST_DISCOVERY,
                AchievementCatalog.ID_MONUMENTS_5,
                AchievementCatalog.ID_MONUMENTS_10,
                AchievementCatalog.ID_FIRST_SHARE,
                AchievementCatalog.ID_SHARES_5,
                AchievementCatalog.ID_FIRST_FRIEND,
                AchievementCatalog.ID_FRIENDS_5,
            )
        val unlockedRecords = expectedIds.mapIndexed { index, id ->
          UnlockedAchievement(id, (index + 1) * 1_000L)
        }

        val achievementRepo = mockk<AchievementRepository>()
        val savedGuideRepo = mockk<SavedGuideRepository>()
        val friendRepo = mockk<FriendRepository>()
        coEvery { savedGuideRepo.getSavedGuides() } returns guides
        coEvery { friendRepo.getFriends() } returns friends
        coEvery { achievementRepo.getUnlockedAchievements() } returnsMany
            listOf(emptyList(), unlockedRecords)
        coEvery { achievementRepo.unlockAchievement(any()) } returns
            UnlockAchievementResult.UNLOCKED

        val evaluator = DefaultAchievementEvaluator(achievementRepo, savedGuideRepo, friendRepo)
        val result = evaluator.evaluateAndUnlock()

        assertEquals(expectedIds, result.newlyUnlocked.map { it.id })
        for ((index, id) in expectedIds.withIndex()) {
          val item = result.progress.single { it.definition.id == id }
          assertEquals((index + 1) * 1_000L, item.unlockedAtMillis)
          assertTrue(item.isUnlocked)
        }
        assertFalse(
            result.progress.single { it.definition.id == AchievementCatalog.ID_CITIES_3 }.isUnlocked
        )
        coVerify(exactly = 2) { achievementRepo.getUnlockedAchievements() }
      }

  @Test
  fun evaluateAndUnlock_respectsExactThresholdBoundariesAcrossAllMetrics() = runTest {
    suspend fun evaluateIds(
        monuments: Int,
        shares: Int,
        friends: Int,
        cities: Int,
    ): List<String> {
      val guides =
          (1..monuments).map { i ->
            guide(
                id = "g$i",
                name = "Monument $i",
                audience = if (i <= shares) ShareAudience.ALL_FRIENDS else ShareAudience.NONE,
            )
          }
      val achievementRepo = mockk<AchievementRepository>()
      val savedGuideRepo = mockk<SavedGuideRepository>()
      val friendRepo = mockk<FriendRepository>()
      coEvery { savedGuideRepo.getSavedGuides() } returns guides
      coEvery { friendRepo.getFriends() } returns (1..friends).map { Friendship("p$it", "f$it") }
      coEvery { achievementRepo.getUnlockedAchievements() } returns emptyList()
      coEvery { achievementRepo.unlockAchievement(any()) } returns UnlockAchievementResult.UNLOCKED

      val evaluator =
          DefaultAchievementEvaluator(
              achievementRepo,
              savedGuideRepo,
              friendRepo,
              cityResolver = CityResolver { (1..cities).map { "city-$it" }.toSet() },
          )
      return evaluator.evaluateAndUnlock().newlyUnlocked.map { it.id }
    }

    assertEquals(emptyList<String>(), evaluateIds(0, 0, 0, 0))
    assertEquals(
        listOf(
            AchievementCatalog.ID_FIRST_DISCOVERY,
            AchievementCatalog.ID_FIRST_SHARE,
            AchievementCatalog.ID_FIRST_FRIEND,
        ),
        evaluateIds(monuments = 1, shares = 1, friends = 1, cities = 0),
    )
    assertEquals(
        listOf(
            AchievementCatalog.ID_FIRST_DISCOVERY,
            AchievementCatalog.ID_FIRST_SHARE,
            AchievementCatalog.ID_FIRST_FRIEND,
        ),
        evaluateIds(monuments = 4, shares = 4, friends = 4, cities = 2),
    )
    assertEquals(
        listOf(
            AchievementCatalog.ID_FIRST_DISCOVERY,
            AchievementCatalog.ID_MONUMENTS_5,
            AchievementCatalog.ID_CITIES_3,
            AchievementCatalog.ID_FIRST_SHARE,
            AchievementCatalog.ID_SHARES_5,
            AchievementCatalog.ID_FIRST_FRIEND,
            AchievementCatalog.ID_FRIENDS_5,
        ),
        evaluateIds(monuments = 5, shares = 5, friends = 5, cities = 3),
    )
    assertFalse(
        AchievementCatalog.ID_MONUMENTS_10 in
            evaluateIds(monuments = 9, shares = 0, friends = 0, cities = 0)
    )
    assertTrue(
        AchievementCatalog.ID_MONUMENTS_10 in
            evaluateIds(monuments = 10, shares = 0, friends = 0, cities = 0)
    )
  }

  @Test
  fun evaluateAndUnlock_skipsAlreadyUnlockedIdsAndAvoidsSecondReadWhenNothingUnlocks() = runTest {
    val achievementRepo = mockk<AchievementRepository>()
    val savedGuideRepo = mockk<SavedGuideRepository>()
    val friendRepo = mockk<FriendRepository>()
    coEvery { savedGuideRepo.getSavedGuides() } returns listOf(guide("g1", "Eiffel Tower"))
    coEvery { friendRepo.getFriends() } returns listOf(Friendship("p1", "f1"))
    coEvery { achievementRepo.getUnlockedAchievements() } returns
        listOf(
            UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 100L),
            UnlockedAchievement(AchievementCatalog.ID_FIRST_FRIEND, 200L),
        )

    val evaluator = DefaultAchievementEvaluator(achievementRepo, savedGuideRepo, friendRepo)
    val result = evaluator.evaluateAndUnlock()

    assertTrue(result.newlyUnlocked.isEmpty())
    coVerify(exactly = 0) { achievementRepo.unlockAchievement(any()) }
    coVerify(exactly = 1) { achievementRepo.getUnlockedAchievements() }
  }

  @Test
  fun evaluateAndUnlock_excludesAlreadyUnlockedResultOnConcurrentRace() = runTest {
    val achievementRepo = mockk<AchievementRepository>()
    val savedGuideRepo = mockk<SavedGuideRepository>()
    val friendRepo = mockk<FriendRepository>()
    coEvery { savedGuideRepo.getSavedGuides() } returns listOf(guide("g1", "Eiffel Tower"))
    coEvery { friendRepo.getFriends() } returns emptyList()
    coEvery { achievementRepo.getUnlockedAchievements() } returnsMany
        listOf(
            emptyList(),
            listOf(UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 4_200L)),
        )
    coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_DISCOVERY) } returns
        UnlockAchievementResult.ALREADY_UNLOCKED

    val evaluator = DefaultAchievementEvaluator(achievementRepo, savedGuideRepo, friendRepo)
    val result = evaluator.evaluateAndUnlock()
    val firstDiscoveryProgress =
        result.progress.single { it.definition.id == AchievementCatalog.ID_FIRST_DISCOVERY }

    assertTrue(result.newlyUnlocked.isEmpty())
    assertTrue(firstDiscoveryProgress.isUnlocked)
    assertEquals(4_200L, firstDiscoveryProgress.unlockedAtMillis)
    coVerify(exactly = 1) {
      achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_DISCOVERY)
    }
    coVerify(exactly = 2) { achievementRepo.getUnlockedAchievements() }
  }

  @Test
  fun evaluateAndUnlock_mergesCloudConfirmedUnlocksWhenPostLoopReadServesStaleCache() = runTest {
    val achievementRepo = mockk<AchievementRepository>()
    val savedGuideRepo = mockk<SavedGuideRepository>()
    val friendRepo = mockk<FriendRepository>()
    coEvery { savedGuideRepo.getSavedGuides() } returns
        listOf(guide("g1", "Eiffel Tower", audience = ShareAudience.ALL_FRIENDS))
    coEvery { friendRepo.getFriends() } returns listOf(Friendship("p1", "f1"))
    // Brand-new user: the initial read and the post-loop read both serve an empty stale cache.
    coEvery { achievementRepo.getUnlockedAchievements() } returnsMany
        listOf(emptyList(), emptyList())
    coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_DISCOVERY) } returns
        UnlockAchievementResult.UNLOCKED
    coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_SHARE) } returns
        UnlockAchievementResult.ALREADY_UNLOCKED
    coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_FRIEND) } returns
        UnlockAchievementResult.UNLOCKED
    val clockMillis = 123_456L

    val evaluator =
        DefaultAchievementEvaluator(
            achievementRepo,
            savedGuideRepo,
            friendRepo,
            clock = { clockMillis },
        )
    val result = evaluator.evaluateAndUnlock()

    for (id in
        listOf(
            AchievementCatalog.ID_FIRST_DISCOVERY,
            AchievementCatalog.ID_FIRST_SHARE,
            AchievementCatalog.ID_FIRST_FRIEND,
        )) {
      val item = result.progress.single { it.definition.id == id }
      assertTrue("Expected $id to be unlocked", item.isUnlocked)
      assertEquals(clockMillis, item.unlockedAtMillis)
    }
    // The ALREADY_UNLOCKED confirmation must not be reported as newly unlocked.
    assertEquals(
        listOf(AchievementCatalog.ID_FIRST_DISCOVERY, AchievementCatalog.ID_FIRST_FRIEND),
        result.newlyUnlocked.map { it.id },
    )
    assertFalse(
        result.progress.single { it.definition.id == AchievementCatalog.ID_MONUMENTS_5 }.isUnlocked,
    )
    coVerify(exactly = 2) { achievementRepo.getUnlockedAchievements() }
  }

  @Test
  fun evaluateAndUnlock_fallsBackToInitialUnlocksWhenPostLoopReadFails() = runTest {
    val achievementRepo = mockk<AchievementRepository>()
    val savedGuideRepo = mockk<SavedGuideRepository>()
    val friendRepo = mockk<FriendRepository>()
    val initialUnlocked = listOf(UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 1_000L))
    coEvery { savedGuideRepo.getSavedGuides() } returns
        listOf(guide("g1", "Eiffel Tower", audience = ShareAudience.ALL_FRIENDS))
    coEvery { friendRepo.getFriends() } returns emptyList()
    coEvery { achievementRepo.getUnlockedAchievements() } returns
        initialUnlocked andThenThrows
        AchievementRepositoryException.FirestoreFailure(IllegalStateException("read failed"))
    coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_SHARE) } returns
        UnlockAchievementResult.UNLOCKED
    val clockMillis = 555L

    val evaluator =
        DefaultAchievementEvaluator(
            achievementRepo,
            savedGuideRepo,
            friendRepo,
            clock = { clockMillis },
        )
    val result = evaluator.evaluateAndUnlock()

    assertEquals(
        1_000L,
        result.progress
            .single { it.definition.id == AchievementCatalog.ID_FIRST_DISCOVERY }
            .unlockedAtMillis,
    )
    val firstShareProgress =
        result.progress.single { it.definition.id == AchievementCatalog.ID_FIRST_SHARE }
    assertTrue(firstShareProgress.isUnlocked)
    assertEquals(clockMillis, firstShareProgress.unlockedAtMillis)
    assertEquals(
        listOf(AchievementCatalog.ID_FIRST_SHARE),
        result.newlyUnlocked.map { it.id },
    )
  }

  @Test
  fun evaluateAndUnlock_propagatesCancellationFromPostLoopRead() = runTest {
    val achievementRepo = mockk<AchievementRepository>()
    val savedGuideRepo = mockk<SavedGuideRepository>()
    val friendRepo = mockk<FriendRepository>()
    coEvery { savedGuideRepo.getSavedGuides() } returns listOf(guide("g1", "Eiffel Tower"))
    coEvery { friendRepo.getFriends() } returns emptyList()
    val cancel = CancellationException("read cancelled")
    coEvery { achievementRepo.getUnlockedAchievements() } returns
        emptyList<UnlockedAchievement>() andThenThrows
        cancel
    coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_DISCOVERY) } returns
        UnlockAchievementResult.UNLOCKED

    val evaluator =
        DefaultAchievementEvaluator(achievementRepo, savedGuideRepo, friendRepo, clock = { 1L })
    val caught =
        try {
          evaluator.evaluateAndUnlock()
          null
        } catch (exception: Throwable) {
          exception
        }

    assertSame(cancel, caught)
    coVerify(exactly = 1) {
      achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_DISCOVERY)
    }
  }

  @Test
  fun evaluateAndUnlock_continuesPastSingleCandidateFirestoreFailureAndMergesConfirmedIds() =
      runTest {
        val achievementRepo = mockk<AchievementRepository>()
        val savedGuideRepo = mockk<SavedGuideRepository>()
        val friendRepo = mockk<FriendRepository>()
        coEvery { savedGuideRepo.getSavedGuides() } returns
            listOf(guide("g1", "Eiffel Tower", audience = ShareAudience.ALL_FRIENDS))
        coEvery { friendRepo.getFriends() } returns listOf(Friendship("p1", "f1"))
        coEvery { achievementRepo.getUnlockedAchievements() } returnsMany
            listOf(
                emptyList(),
                // Fresh for first_share but stale for first_friend, exercising both merge sides.
                listOf(UnlockedAchievement(AchievementCatalog.ID_FIRST_SHARE, 5_000L)),
            )
        coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_DISCOVERY) } throws
            AchievementRepositoryException.FirestoreFailure(IllegalStateException("candidate 1"))
        coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_SHARE) } returns
            UnlockAchievementResult.UNLOCKED
        coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_FRIEND) } returns
            UnlockAchievementResult.UNLOCKED
        val clockMillis = 999L

        val evaluator =
            DefaultAchievementEvaluator(
                achievementRepo,
                savedGuideRepo,
                friendRepo,
                clock = { clockMillis },
            )
        val result = evaluator.evaluateAndUnlock()

        assertEquals(
            listOf(AchievementCatalog.ID_FIRST_SHARE, AchievementCatalog.ID_FIRST_FRIEND),
            result.newlyUnlocked.map { it.id },
        )
        val firstDiscovery =
            result.progress.single { it.definition.id == AchievementCatalog.ID_FIRST_DISCOVERY }
        assertFalse(firstDiscovery.isUnlocked)
        assertNull(firstDiscovery.unlockedAtMillis)
        assertEquals(
            5_000L,
            result.progress
                .single { it.definition.id == AchievementCatalog.ID_FIRST_SHARE }
                .unlockedAtMillis,
        )
        val firstFriend =
            result.progress.single { it.definition.id == AchievementCatalog.ID_FIRST_FRIEND }
        assertTrue(firstFriend.isUnlocked)
        assertEquals(clockMillis, firstFriend.unlockedAtMillis)
        coVerify(exactly = 1) {
          achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_DISCOVERY)
          achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_SHARE)
          achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_FRIEND)
        }
      }

  @Test
  fun evaluateAndUnlock_rethrowsFirstFirestoreFailureWhenNoCandidateIsConfirmed() = runTest {
    val achievementRepo = mockk<AchievementRepository>()
    val savedGuideRepo = mockk<SavedGuideRepository>()
    val friendRepo = mockk<FriendRepository>()
    coEvery { savedGuideRepo.getSavedGuides() } returns
        listOf(guide("g1", "Eiffel Tower", audience = ShareAudience.ALL_FRIENDS))
    coEvery { friendRepo.getFriends() } returns listOf(Friendship("p1", "f1"))
    coEvery { achievementRepo.getUnlockedAchievements() } returns emptyList()
    val firstFailure =
        AchievementRepositoryException.FirestoreFailure(IllegalStateException("candidate 1"))
    coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_DISCOVERY) } throws
        firstFailure
    coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_SHARE) } throws
        AchievementRepositoryException.FirestoreFailure(IllegalStateException("candidate 2"))
    coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_FRIEND) } throws
        AchievementRepositoryException.FirestoreFailure(IllegalStateException("candidate 3"))

    val evaluator =
        DefaultAchievementEvaluator(achievementRepo, savedGuideRepo, friendRepo, clock = { 1L })
    val caught =
        try {
          evaluator.evaluateAndUnlock()
          null
        } catch (exception: Throwable) {
          exception
        }

    assertSame(firstFailure, caught)
    coVerify(exactly = 1) {
      achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_DISCOVERY)
      achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_SHARE)
      achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_FRIEND)
    }
    // Zero confirmed candidates means no post-loop read.
    coVerify(exactly = 1) { achievementRepo.getUnlockedAchievements() }
  }

  @Test
  fun evaluateAndUnlock_abortsLoopImmediatelyOnNonFirestoreFailure() = runTest {
    val failures =
        listOf(
            AchievementRepositoryException.UnauthenticatedUser(),
            AchievementRepositoryException.UnknownAchievementId("unknown_id"),
            CancellationException("cancelled"),
        )

    for (failure in failures) {
      val achievementRepo = mockk<AchievementRepository>()
      val savedGuideRepo = mockk<SavedGuideRepository>()
      val friendRepo = mockk<FriendRepository>()
      coEvery { savedGuideRepo.getSavedGuides() } returns
          listOf(guide("g1", "Eiffel Tower", audience = ShareAudience.ALL_FRIENDS))
      coEvery { friendRepo.getFriends() } returns listOf(Friendship("p1", "f1"))
      coEvery { achievementRepo.getUnlockedAchievements() } returns emptyList()
      coEvery { achievementRepo.unlockAchievement(any()) } throws failure

      val evaluator =
          DefaultAchievementEvaluator(achievementRepo, savedGuideRepo, friendRepo, clock = { 1L })
      val caught =
          try {
            evaluator.evaluateAndUnlock()
            null
          } catch (exception: Throwable) {
            exception
          }

      assertSame("Expected ${failure.javaClass.simpleName} to propagate", failure, caught)
      // The first candidate (first_discovery) fails; later candidates must never be attempted.
      coVerify(exactly = 1) { achievementRepo.unlockAchievement(any()) }
      coVerify(exactly = 1) { achievementRepo.getUnlockedAchievements() }
    }
  }

  @Test
  fun evaluateAndUnlock_skipsPostLoopReadWhenEveryCandidateIsSkippedAsRequirementsNotMet() =
      runTest {
        val achievementRepo = mockk<AchievementRepository>()
        val savedGuideRepo = mockk<SavedGuideRepository>()
        val friendRepo = mockk<FriendRepository>()
        coEvery { savedGuideRepo.getSavedGuides() } returns
            listOf(guide("g1", "Eiffel Tower", audience = ShareAudience.ALL_FRIENDS))
        coEvery { friendRepo.getFriends() } returns listOf(Friendship("p1", "f1"))
        coEvery { achievementRepo.getUnlockedAchievements() } returns emptyList()
        coEvery { achievementRepo.unlockAchievement(any()) } throws
            AchievementRepositoryException.RequirementsNotMet(
                AchievementCatalog.ID_FIRST_DISCOVERY,
            )

        val evaluator =
            DefaultAchievementEvaluator(achievementRepo, savedGuideRepo, friendRepo, clock = { 1L })
        val result = evaluator.evaluateAndUnlock()

        assertTrue(result.newlyUnlocked.isEmpty())
        assertTrue(result.progress.none { it.isUnlocked })
        coVerify(exactly = 3) { achievementRepo.unlockAchievement(any()) }
        coVerify(exactly = 1) { achievementRepo.getUnlockedAchievements() }
      }

  @Test
  fun evaluateAndUnlock_skipsIneligibleCandidateAndStillUnlocksEarlierAndSubsequentCandidates() =
      runTest {
        val achievementRepo = mockk<AchievementRepository>()
        val savedGuideRepo = mockk<SavedGuideRepository>()
        val friendRepo = mockk<FriendRepository>()
        coEvery { savedGuideRepo.getSavedGuides() } returns listOf(guide("g1", "Eiffel Tower"))
        coEvery { friendRepo.getFriends() } returns listOf(Friendship("p1", "f1"))
        coEvery { achievementRepo.getUnlockedAchievements() } returnsMany
            listOf(
                emptyList(),
                listOf(
                    UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 1_000L),
                    UnlockedAchievement(AchievementCatalog.ID_FIRST_FRIEND, 2_000L),
                ),
            )
        coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_DISCOVERY) } returns
            UnlockAchievementResult.UNLOCKED
        coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_CITIES_3) } throws
            AchievementRepositoryException.RequirementsNotMet(AchievementCatalog.ID_CITIES_3)
        coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_FRIEND) } returns
            UnlockAchievementResult.UNLOCKED

        val evaluator =
            DefaultAchievementEvaluator(
                achievementRepo,
                savedGuideRepo,
                friendRepo,
                cityResolver = CityResolver { setOf("paris", "rome", "london") },
            )
        val result = evaluator.evaluateAndUnlock()
        val unlockedIds = result.progress.filter { it.isUnlocked }.map { it.definition.id }

        assertEquals(
            listOf(AchievementCatalog.ID_FIRST_DISCOVERY, AchievementCatalog.ID_FIRST_FRIEND),
            result.newlyUnlocked.map { it.id },
        )
        assertEquals(
            listOf(AchievementCatalog.ID_FIRST_DISCOVERY, AchievementCatalog.ID_FIRST_FRIEND),
            unlockedIds,
        )
        val citiesProgress =
            result.progress.single { it.definition.id == AchievementCatalog.ID_CITIES_3 }
        assertFalse(citiesProgress.isUnlocked)
        assertNull(citiesProgress.unlockedAtMillis)
        coVerify(exactly = 1) {
          achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_DISCOVERY)
          achievementRepo.unlockAchievement(AchievementCatalog.ID_CITIES_3)
          achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_FRIEND)
        }
      }

  @Test
  fun evaluateAndUnlock_propagatesDependencyErrorsAndCancellationUntouched() = runTest {
    val boom = IllegalStateException("boom")
    val firestoreFailure = AchievementRepositoryException.FirestoreFailure(boom)
    val unauthenticated = AchievementRepositoryException.UnauthenticatedUser()
    val cancel = CancellationException("cancelled")

    suspend fun runWith(
        savedGuideBlock: suspend () -> List<Guide> = { listOf(guide("g1", "Eiffel Tower")) },
        friendBlock: suspend () -> List<Friendship> = { emptyList() },
        cityBlock: suspend (List<Guide>) -> Set<String> = { emptySet() },
        unlockedBlock: suspend () -> List<UnlockedAchievement> = { emptyList() },
        unlockBlock: suspend (String) -> UnlockAchievementResult = {
          UnlockAchievementResult.UNLOCKED
        },
    ): Throwable {
      val achievementRepo = mockk<AchievementRepository>()
      val savedGuideRepo = mockk<SavedGuideRepository>()
      val friendRepo = mockk<FriendRepository>()
      coEvery { savedGuideRepo.getSavedGuides() } coAnswers { savedGuideBlock() }
      coEvery { friendRepo.getFriends() } coAnswers { friendBlock() }
      coEvery { achievementRepo.getUnlockedAchievements() } coAnswers { unlockedBlock() }
      coEvery { achievementRepo.unlockAchievement(any()) } coAnswers { unlockBlock(firstArg()) }
      val evaluator =
          DefaultAchievementEvaluator(
              achievementRepo,
              savedGuideRepo,
              friendRepo,
              cityResolver = CityResolver { cityBlock(it) },
          )
      return try {
        evaluator.evaluateAndUnlock()
        throw AssertionError("Expected failure")
      } catch (t: Throwable) {
        t
      }
    }

    assertSame(boom, runWith(savedGuideBlock = { throw boom }))
    assertSame(boom, runWith(friendBlock = { throw boom }))
    assertSame(boom, runWith(cityBlock = { throw boom }))
    assertSame(boom, runWith(unlockedBlock = { throw boom }))
    assertSame(boom, runWith(unlockBlock = { throw boom }))
    assertSame(firestoreFailure, runWith(unlockBlock = { throw firestoreFailure }))
    assertSame(unauthenticated, runWith(unlockBlock = { throw unauthenticated }))
    assertSame(cancel, runWith(unlockBlock = { throw cancel }))
  }

  @Test
  fun defaultAchievementEvaluatorProvider_reusesInjectedDependenciesLazilyWithoutFirebase() =
      runTest {
        val achievementRepo = mockk<AchievementRepository>()
        val savedGuideRepo = mockk<SavedGuideRepository>()
        val friendRepo = mockk<FriendRepository>()
        coEvery { savedGuideRepo.getSavedGuides() } returns listOf(guide("g1", "Eiffel Tower"))
        coEvery { friendRepo.getFriends() } returns emptyList()
        coEvery { achievementRepo.getUnlockedAchievements() } returns emptyList()
        coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_FIRST_DISCOVERY) } returns
            UnlockAchievementResult.UNLOCKED

        val provider =
            DefaultAchievementEvaluatorProvider(
                savedGuideRepository = savedGuideRepo,
                friendRepository = friendRepo,
                achievementRepository = achievementRepo,
                cityResolver = CityResolver { setOf("paris") },
            )
        val first = provider.evaluator()
        val second = provider.evaluator()
        assertSame(first, second)

        val result = first.evaluateAndUnlock()
        assertEquals(
            listOf(AchievementCatalog.ID_FIRST_DISCOVERY),
            result.newlyUnlocked.map { it.id },
        )
      }

  @Test
  fun asLazyEvaluator_defersProviderCreationAndDelegatesBothMethodsOnce() = runTest {
    val delegate = mockk<AchievementEvaluator>()
    val firstDef =
        requireNotNull(AchievementCatalog.findById(AchievementCatalog.ID_FIRST_DISCOVERY))
    val expectedProgress = listOf(AchievementProgress(firstDef, 1, 100L))
    val expectedResult = AchievementEvaluationResult(listOf(firstDef), expectedProgress)
    coEvery { delegate.getProgress() } returns expectedProgress
    coEvery { delegate.evaluateAndUnlock() } returns expectedResult

    var providerCalls = 0
    val provider = AchievementEvaluatorProvider {
      providerCalls++
      delegate
    }

    val lazyEvaluator = provider.asLazyEvaluator()
    assertEquals(0, providerCalls)

    assertEquals(expectedProgress, lazyEvaluator.getProgress())
    assertEquals(1, providerCalls)

    assertEquals(expectedResult, lazyEvaluator.evaluateAndUnlock())
    assertEquals(expectedProgress, lazyEvaluator.getProgress())
    assertEquals(1, providerCalls)
    coVerify(exactly = 2) { delegate.getProgress() }
    coVerify(exactly = 1) { delegate.evaluateAndUnlock() }
  }

  @Test
  fun suppliedActivity_isUsedWithoutReadingGuidesOrFriendsThroughTheLazyEvaluator() = runTest {
    val achievementRepo = mockk<AchievementRepository>()
    val savedGuideRepo = mockk<SavedGuideRepository>()
    val friendRepo = mockk<FriendRepository>()
    coEvery { achievementRepo.getUnlockedAchievements() } returns
        listOf(
            UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 100L),
            UnlockedAchievement(AchievementCatalog.ID_FIRST_FRIEND, 200L),
        )
    val evaluator =
        DefaultAchievementEvaluatorProvider(savedGuideRepo, friendRepo, achievementRepo)
            .asLazyEvaluator()
    val activity = AchievementActivity(listOf(guide("g1", "Eiffel Tower")), acceptedFriendCount = 2)

    val progress = evaluator.getProgress(activity)

    fun countOf(id: String) = progress.single { it.definition.id == id }.currentCount
    assertEquals(1, countOf(AchievementCatalog.ID_FIRST_DISCOVERY))
    assertEquals(2, countOf(AchievementCatalog.ID_FIRST_FRIEND))
    assertEquals(progress, evaluator.evaluateAndUnlock(activity).progress)
    coVerify(exactly = 0) { savedGuideRepo.getSavedGuides() }
    coVerify(exactly = 0) { friendRepo.getFriends() }
  }

  @Test
  fun suppliedActivity_stillReloadsGuidesAfterACityBackfill() = runTest {
    val achievementRepo = mockk<AchievementRepository>()
    val savedGuideRepo = mockk<SavedGuideRepository>()
    coEvery { achievementRepo.getUnlockedAchievements() } returns
        listOf(UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 100L))
    coEvery { achievementRepo.backfillResolvedCityKeys() } returns 1
    coEvery { savedGuideRepo.getSavedGuides() } returns
        listOf(guide("g1", "Morges Castle", resolvedCityKey = "morges|switzerland"))
    val evaluator =
        DefaultAchievementEvaluator(
            achievementRepo,
            savedGuideRepo,
            mockk<FriendRepository>(),
            ResolvedCityKeyResolver,
        )
    val unresolved = guide("g1", "Morges Castle", location = Coordinates(46.5113, 6.4985))

    val result = evaluator.evaluateAndUnlock(AchievementActivity(listOf(unresolved), 0))

    assertEquals(
        1,
        result.progress.single { it.definition.id == AchievementCatalog.ID_CITIES_3 }.currentCount,
    )
    coVerify(exactly = 1) { savedGuideRepo.getSavedGuides() }
  }

  @Test
  fun warmUp_isForwardedToTheRepositoryAndThroughTheLazyEvaluator() = runTest {
    val achievementRepo = mockk<AchievementRepository>()
    coEvery { achievementRepo.warmUp() } returns Unit
    val evaluator =
        DefaultAchievementEvaluator(achievementRepo, mockk<SavedGuideRepository>(), mockk())

    AchievementEvaluatorProvider { evaluator }.asLazyEvaluator().warmUp()

    coVerify(exactly = 1) { achievementRepo.warmUp() }
  }

  @Test
  fun warmUp_doesNothingByDefault() = runTest {
    val repository =
        object : AchievementRepository {
          override suspend fun unlockAchievement(achievementId: String) = error("not called")

          override suspend fun getUnlockedAchievements() = error("not called")

          override fun observeUnlockedAchievements() = error("not called")

          override suspend fun getUnlockedAchievementsForUser(userUid: String) = error("not called")
        }
    val evaluator =
        object : AchievementEvaluator {
          override suspend fun getProgress() = error("not called")

          override suspend fun evaluateAndUnlock() = error("not called")
        }

    // Neither default touches anything the implementation provides.
    repository.warmUp()
    assertEquals(0, repository.backfillResolvedCityKeys())
    evaluator.warmUp()
  }

  @Test
  fun evaluateSafely_handlesNullUnlocksEmptyErrorsCancellationAndDefaultOnStart() = runTest {
    val firstDef =
        requireNotNull(AchievementCatalog.findById(AchievementCatalog.ID_FIRST_DISCOVERY))
    val events = mutableListOf<String>()

    val nullEvaluator: AchievementEvaluator? = null
    nullEvaluator.evaluateSafely(
        onStart = { events += "start" },
        onUnlocked = { events += "unlocked" },
        onError = { events += "error" },
    )
    assertTrue(events.isEmpty())

    val evaluator = mockk<AchievementEvaluator>()
    coEvery { evaluator.evaluateAndUnlock() } returns
        AchievementEvaluationResult(listOf(firstDef), emptyList())
    evaluator.evaluateSafely(
        onStart = { events += "start" },
        onUnlocked = { events += "unlocked:${it.map(AchievementDefinition::id)}" },
        onError = { events += "error" },
    )
    assertEquals(listOf("start", "unlocked:[first_discovery]"), events)

    // Exercise default onStart parameter
    var defaultUnlocked = emptyList<AchievementDefinition>()
    evaluator.evaluateSafely(
        onUnlocked = { defaultUnlocked = it },
        onError = { throw AssertionError("Unexpected error", it) },
    )
    assertEquals(listOf(firstDef), defaultUnlocked)

    events.clear()
    coEvery { evaluator.evaluateAndUnlock() } returns
        AchievementEvaluationResult(emptyList(), emptyList())
    evaluator.evaluateSafely(
        onStart = { events += "start" },
        onUnlocked = { events += "unlocked" },
        onError = { events += "error" },
    )
    assertEquals(listOf("start"), events)

    events.clear()
    val failure = IllegalStateException("eval boom")
    var capturedError: Exception? = null
    coEvery { evaluator.evaluateAndUnlock() } throws failure
    evaluator.evaluateSafely(
        onStart = { events += "start" },
        onUnlocked = { events += "unlocked" },
        onError = {
          events += "error"
          capturedError = it
        },
    )
    assertEquals(listOf("start", "error"), events)
    assertSame(failure, capturedError)

    events.clear()
    val cancel = CancellationException("cancelled")
    coEvery { evaluator.evaluateAndUnlock() } throws cancel
    val caught =
        try {
          evaluator.evaluateSafely(
              onStart = { events += "start" },
              onUnlocked = { events += "unlocked" },
              onError = { events += "error" },
          )
          null
        } catch (e: CancellationException) {
          e
        }
    assertSame(cancel, caught)
    assertEquals(listOf("start"), events)
  }

  @Test
  fun evaluateSafely_handlesOnStartFailureAndCancellationWithoutInvokingEvaluator() = runTest {
    val evaluator = mockk<AchievementEvaluator>()
    val onStartFailure = IllegalStateException("onStart boom")
    val events = mutableListOf<String>()
    var capturedError: Exception? = null

    evaluator.evaluateSafely(
        onStart = {
          events += "start"
          throw onStartFailure
        },
        onUnlocked = { events += "unlocked" },
        onError = {
          events += "error"
          capturedError = it
        },
        onSuccess = { events += "success" },
    )

    assertEquals(listOf("start", "error"), events)
    assertSame(onStartFailure, capturedError)
    coVerify(exactly = 0) { evaluator.evaluateAndUnlock() }

    events.clear()
    val onStartCancel = CancellationException("onStart cancelled")
    val caught =
        try {
          evaluator.evaluateSafely(
              onStart = {
                events += "start"
                throw onStartCancel
              },
              onUnlocked = { events += "unlocked" },
              onError = { events += "error" },
              onSuccess = { events += "success" },
          )
          null
        } catch (e: CancellationException) {
          e
        }

    assertSame(onStartCancel, caught)
    assertEquals(listOf("start"), events)
    coVerify(exactly = 0) { evaluator.evaluateAndUnlock() }
  }

  @Test
  fun evaluateSafely_invokesOnSuccessForEmptyAndNonEmptyUnlocksAndSkipsOnFailure() = runTest {
    val firstDef =
        requireNotNull(AchievementCatalog.findById(AchievementCatalog.ID_FIRST_DISCOVERY))
    val evaluator = mockk<AchievementEvaluator>()
    val events = mutableListOf<String>()

    coEvery { evaluator.evaluateAndUnlock() } returns
        AchievementEvaluationResult(listOf(firstDef), emptyList())
    evaluator.evaluateSafely(
        onStart = { events += "start" },
        onUnlocked = { events += "unlocked:${it.map(AchievementDefinition::id)}" },
        onError = { events += "error" },
        onSuccess = { events += "success" },
    )
    assertEquals(listOf("start", "success", "unlocked:[first_discovery]"), events)

    events.clear()
    coEvery { evaluator.evaluateAndUnlock() } returns
        AchievementEvaluationResult(emptyList(), emptyList())
    evaluator.evaluateSafely(
        onStart = { events += "start" },
        onUnlocked = { events += "unlocked" },
        onError = { events += "error" },
        onSuccess = { events += "success" },
    )
    assertEquals(listOf("start", "success"), events)

    events.clear()
    coEvery { evaluator.evaluateAndUnlock() } throws IllegalStateException("eval failed")
    evaluator.evaluateSafely(
        onStart = { events += "start" },
        onUnlocked = { events += "unlocked" },
        onError = { events += "error" },
        onSuccess = { events += "success" },
    )
    assertEquals(listOf("start", "error"), events)
  }

  @Test
  fun sharedPreferencesPendingStore_readsMarksAndClearsPendingFlag() {
    val context = mockk<Context>()
    val appContext = mockk<Context>()
    val prefs = mockk<SharedPreferences>()
    val editor = mockk<SharedPreferences.Editor>()

    every { context.applicationContext } returns appContext
    every {
      appContext.getSharedPreferences("roam_pending_achievement_evaluation", Context.MODE_PRIVATE)
    } returns prefs
    every { prefs.getBoolean("pending_evaluation", false) } returnsMany listOf(false, true)
    every { prefs.edit() } returns editor
    every { editor.putBoolean("pending_evaluation", any()) } returns editor
    every { editor.apply() } just Runs

    val store = SharedPreferencesPendingAchievementEvaluationStore(context)

    assertFalse(store.isPending())
    assertTrue(store.isPending())

    store.markPending()
    store.clearPending()

    verify(exactly = 1) { editor.putBoolean("pending_evaluation", true) }
    verify(exactly = 1) { editor.putBoolean("pending_evaluation", false) }
    verify(exactly = 2) { editor.apply() }
  }

  @Test
  fun evaluateAndUnlock_withResolvedCityKeyResolverHandlesUnresolvedGeolocatedCandidate() =
      runTest {
        val twoResolved =
            listOf(
                guide("g1", "Lausanne Cathedral", resolvedCityKey = "lausanne|switzerland"),
                guide("g2", "Morges Castle", resolvedCityKey = "morges|switzerland"),
            )
        val unresolvedWithLoc =
            twoResolved + guide("g3", "Renens Town Hall", location = Coordinates(46.5359, 6.5881))
        val unresolvedNoLoc = twoResolved + guide("g3", "Unknown Place", location = null)
        val initialUnlocked =
            listOf(UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 100L))

        fun setupEvaluator(
            guides: List<Guide>,
            onUnlockCities: suspend () -> UnlockAchievementResult = {
              UnlockAchievementResult.UNLOCKED
            },
            refreshedUnlocked: List<UnlockedAchievement> = initialUnlocked,
        ): Pair<DefaultAchievementEvaluator, AchievementRepository> {
          val achievementRepo = mockk<AchievementRepository>()
          val savedGuideRepo = mockk<SavedGuideRepository>()
          val friendRepo = mockk<FriendRepository>()
          coEvery { savedGuideRepo.getSavedGuides() } returns guides
          coEvery { friendRepo.getFriends() } returns emptyList()
          coEvery { achievementRepo.getUnlockedAchievements() } returnsMany
              listOf(initialUnlocked, refreshedUnlocked)
          coEvery { achievementRepo.unlockAchievement(AchievementCatalog.ID_CITIES_3) } coAnswers
              {
                onUnlockCities()
              }
          return DefaultAchievementEvaluator(
              achievementRepo,
              savedGuideRepo,
              friendRepo,
              cityResolver = ResolvedCityKeyResolver,
          ) to achievementRepo
        }

        // 1. Unresolved geolocated guide triggers server check, unlocks cities_3, keeps
        // currentCount=2
        val (unlockEval, unlockRepo) =
            setupEvaluator(
                unresolvedWithLoc,
                refreshedUnlocked =
                    initialUnlocked + UnlockedAchievement(AchievementCatalog.ID_CITIES_3, 500L),
            )
        val unlockedResult = unlockEval.evaluateAndUnlock()
        val unlockedCities =
            unlockedResult.progress.single { it.definition.id == AchievementCatalog.ID_CITIES_3 }
        coVerify(exactly = 1) { unlockRepo.unlockAchievement(AchievementCatalog.ID_CITIES_3) }
        assertEquals(
            listOf(AchievementCatalog.ID_CITIES_3),
            unlockedResult.newlyUnlocked.map { it.id },
        )
        assertTrue(unlockedCities.isUnlocked)
        assertEquals(2, unlockedCities.currentCount)

        // 2. Server RequirementsNotMet leaves cities_3 locked without throwing
        val (rejectedEval, rejectedRepo) =
            setupEvaluator(
                unresolvedWithLoc,
                onUnlockCities = {
                  throw AchievementRepositoryException.RequirementsNotMet("same city")
                },
            )
        val rejectedResult = rejectedEval.evaluateAndUnlock()
        val rejectedCities =
            rejectedResult.progress.single { it.definition.id == AchievementCatalog.ID_CITIES_3 }
        coVerify(exactly = 1) { rejectedRepo.unlockAchievement(AchievementCatalog.ID_CITIES_3) }
        assertTrue(rejectedResult.newlyUnlocked.isEmpty())
        assertFalse(rejectedCities.isUnlocked)
        assertEquals(2, rejectedCities.currentCount)

        // 3. Unresolved guide without location does not invoke unlockAchievement(cities_3)
        val (noLocEval, noLocRepo) = setupEvaluator(unresolvedNoLoc)
        noLocEval.evaluateAndUnlock()
        coVerify(exactly = 0) { noLocRepo.unlockAchievement(AchievementCatalog.ID_CITIES_3) }
      }

  @Test
  fun defaultAchievementEvaluatorProvider_defaultsToResolvedCityKeyResolver() = runTest {
    val achievementRepo = mockk<AchievementRepository>()
    val savedGuideRepo = mockk<SavedGuideRepository>()
    val friendRepo = mockk<FriendRepository>()
    coEvery { savedGuideRepo.getSavedGuides() } returns
        listOf(
            guide("g1", "Lausanne Cathedral", resolvedCityKey = "lausanne|switzerland"),
            guide("g2", "Morges Castle", resolvedCityKey = "morges|switzerland"),
            guide("g3", "Renens Town Hall", resolvedCityKey = "renens|switzerland"),
        )
    coEvery { friendRepo.getFriends() } returns emptyList()
    coEvery { achievementRepo.getUnlockedAchievements() } returns emptyList()

    val provider =
        DefaultAchievementEvaluatorProvider(
            savedGuideRepository = savedGuideRepo,
            friendRepository = friendRepo,
            achievementRepository = achievementRepo,
        )
    val citiesProgress =
        provider.evaluator().getProgress().single {
          it.definition.id == AchievementCatalog.ID_CITIES_3
        }
    assertEquals(3, citiesProgress.currentCount)
  }

  @Test
  fun evaluateAndUnlock_backfillsUnresolvedCitiesBelowTargetAndWhenCities3AlreadyUnlocked() =
      runTest {
        val initialUnlocked =
            listOf(UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 100L))
        val twoUnresolved =
            listOf(
                guide("g1", "Lausanne Cathedral", location = Coordinates(46.5226, 6.6356)),
                guide("g2", "Morges Castle", location = Coordinates(46.5113, 6.4985)),
            )
        val twoResolved =
            listOf(
                guide("g1", "Lausanne Cathedral", resolvedCityKey = "lausanne|switzerland"),
                guide("g2", "Morges Castle", resolvedCityKey = "morges|switzerland"),
            )

        // 1. Below target (< 3 cities): still backfills, reloads guides, updates progress to 2
        val belowRepo = mockk<AchievementRepository>()
        val belowGuides = mockk<SavedGuideRepository>()
        val friendRepo = mockk<FriendRepository>()
        coEvery { belowGuides.getSavedGuides() } returnsMany listOf(twoUnresolved, twoResolved)
        coEvery { friendRepo.getFriends() } returns emptyList()
        coEvery { belowRepo.getUnlockedAchievements() } returns initialUnlocked
        coEvery { belowRepo.backfillResolvedCityKeys() } returns 2

        val belowResult =
            DefaultAchievementEvaluator(belowRepo, belowGuides, friendRepo, ResolvedCityKeyResolver)
                .evaluateAndUnlock()
        val belowCities =
            belowResult.progress.single { it.definition.id == AchievementCatalog.ID_CITIES_3 }
        assertEquals(2, belowCities.currentCount)
        assertFalse(belowCities.isUnlocked)
        coVerify(exactly = 1) { belowRepo.backfillResolvedCityKeys() }
        coVerify(exactly = 2) { belowGuides.getSavedGuides() }
        coVerify(exactly = 0) { belowRepo.unlockAchievement(AchievementCatalog.ID_CITIES_3) }

        // 2. cities_3 already unlocked + 1 unresolved guide: still backfills & updates count
        val threeResolved =
            twoResolved + guide("g3", "Renens Town Hall", resolvedCityKey = "renens|switzerland")
        val withExtraUnresolved =
            threeResolved + guide("g4", "Eiffel Tower", location = Coordinates(48.8584, 2.2945))
        val fourResolved =
            threeResolved + guide("g4", "Eiffel Tower", resolvedCityKey = "paris|france")
        val unlockedRepo = mockk<AchievementRepository>()
        val unlockedGuides = mockk<SavedGuideRepository>()
        coEvery { unlockedGuides.getSavedGuides() } returnsMany
            listOf(withExtraUnresolved, fourResolved)
        coEvery { unlockedRepo.getUnlockedAchievements() } returns
            initialUnlocked + UnlockedAchievement(AchievementCatalog.ID_CITIES_3, 500L)
        coEvery { unlockedRepo.backfillResolvedCityKeys() } returns 1

        val unlockedResult =
            DefaultAchievementEvaluator(
                    unlockedRepo,
                    unlockedGuides,
                    friendRepo,
                    ResolvedCityKeyResolver,
                )
                .evaluateAndUnlock()
        val unlockedCities =
            unlockedResult.progress.single { it.definition.id == AchievementCatalog.ID_CITIES_3 }
        assertEquals(4, unlockedCities.currentCount)
        assertTrue(unlockedCities.isUnlocked)
        coVerify(exactly = 1) { unlockedRepo.backfillResolvedCityKeys() }
        coVerify(exactly = 2) { unlockedGuides.getSavedGuides() }
        coVerify(exactly = 0) { unlockedRepo.unlockAchievement(AchievementCatalog.ID_CITIES_3) }
      }

  @Test
  fun evaluateAndUnlock_reloadsGuidesAfterCities3UnlockFallbackAndPropagatesCancellation() =
      runTest {
        val initialUnlocked =
            listOf(UnlockedAchievement(AchievementCatalog.ID_FIRST_DISCOVERY, 100L))
        val twoResolved =
            listOf(
                guide("g1", "Lausanne Cathedral", resolvedCityKey = "lausanne|switzerland"),
                guide("g2", "Morges Castle", resolvedCityKey = "morges|switzerland"),
            )
        val withUnresolved =
            twoResolved + guide("g3", "Renens Town Hall", location = Coordinates(46.5359, 6.5881))
        val threeResolved =
            twoResolved + guide("g3", "Renens Town Hall", resolvedCityKey = "renens|switzerland")
        val friendRepo = mockk<FriendRepository>()
        coEvery { friendRepo.getFriends() } returns emptyList()

        // 1. Backfill throws non-cancellation error, unlock succeeds, post-unlock reload updates to
        // 3
        val reloadRepo = mockk<AchievementRepository>()
        val reloadGuides = mockk<SavedGuideRepository>()
        coEvery { reloadGuides.getSavedGuides() } returnsMany listOf(withUnresolved, threeResolved)
        coEvery { reloadRepo.getUnlockedAchievements() } returnsMany
            listOf(
                initialUnlocked,
                initialUnlocked + UnlockedAchievement(AchievementCatalog.ID_CITIES_3, 500L),
            )
        coEvery { reloadRepo.backfillResolvedCityKeys() } throws IllegalStateException("transient")
        coEvery { reloadRepo.unlockAchievement(AchievementCatalog.ID_CITIES_3) } returns
            UnlockAchievementResult.UNLOCKED

        val reloadResult =
            DefaultAchievementEvaluator(
                    reloadRepo,
                    reloadGuides,
                    friendRepo,
                    ResolvedCityKeyResolver,
                )
                .evaluateAndUnlock()
        val reloadCities =
            reloadResult.progress.single { it.definition.id == AchievementCatalog.ID_CITIES_3 }
        assertEquals(
            listOf(AchievementCatalog.ID_CITIES_3),
            reloadResult.newlyUnlocked.map { it.id },
        )
        assertEquals(3, reloadCities.currentCount)
        assertTrue(reloadCities.isUnlocked)
        coVerify(exactly = 2) { reloadGuides.getSavedGuides() }

        // 2. Post-unlock reload failure falls back to previous snapshot (count=2) without failing
        val fallbackRepo = mockk<AchievementRepository>()
        val fallbackGuides = mockk<SavedGuideRepository>()
        coEvery { fallbackGuides.getSavedGuides() } returns
            withUnresolved andThenThrows
            IllegalStateException("reload failed")
        coEvery { fallbackRepo.getUnlockedAchievements() } returnsMany
            listOf(
                initialUnlocked,
                initialUnlocked + UnlockedAchievement(AchievementCatalog.ID_CITIES_3, 500L),
            )
        coEvery { fallbackRepo.backfillResolvedCityKeys() } returns 0
        coEvery { fallbackRepo.unlockAchievement(AchievementCatalog.ID_CITIES_3) } returns
            UnlockAchievementResult.UNLOCKED

        val fallbackResult =
            DefaultAchievementEvaluator(
                    fallbackRepo,
                    fallbackGuides,
                    friendRepo,
                    ResolvedCityKeyResolver,
                )
                .evaluateAndUnlock()
        val fallbackCities =
            fallbackResult.progress.single { it.definition.id == AchievementCatalog.ID_CITIES_3 }
        assertEquals(
            listOf(AchievementCatalog.ID_CITIES_3),
            fallbackResult.newlyUnlocked.map { it.id },
        )
        assertEquals(2, fallbackCities.currentCount)
        assertTrue(fallbackCities.isUnlocked)

        // 3. CancellationException from backfill or reload propagates untouched
        val cancelBackfill = CancellationException("backfill cancelled")
        val cancelRepo = mockk<AchievementRepository>()
        val cancelGuides = mockk<SavedGuideRepository>()
        coEvery { cancelGuides.getSavedGuides() } returns withUnresolved
        coEvery { cancelRepo.getUnlockedAchievements() } returns initialUnlocked
        coEvery { cancelRepo.backfillResolvedCityKeys() } throws cancelBackfill
        val caughtBackfill =
            try {
              DefaultAchievementEvaluator(
                      cancelRepo,
                      cancelGuides,
                      friendRepo,
                      ResolvedCityKeyResolver,
                  )
                  .evaluateAndUnlock()
              null
            } catch (e: CancellationException) {
              e
            }
        assertSame(cancelBackfill, caughtBackfill)

        val cancelReload = CancellationException("reload cancelled")
        coEvery { cancelRepo.backfillResolvedCityKeys() } returns 1
        coEvery { cancelGuides.getSavedGuides() } returns withUnresolved andThenThrows cancelReload
        val caughtReload =
            try {
              DefaultAchievementEvaluator(
                      cancelRepo,
                      cancelGuides,
                      friendRepo,
                      ResolvedCityKeyResolver,
                  )
                  .evaluateAndUnlock()
              null
            } catch (e: CancellationException) {
              e
            }
        assertSame(cancelReload, caughtReload)
      }

  private fun guide(
      id: String,
      name: String,
      audience: ShareAudience = ShareAudience.NONE,
      location: Coordinates? = null,
      resolvedCityKey: String? = null,
  ) =
      Guide(
          id = id,
          photoBytes = byteArrayOf(1),
          monumentName = name,
          confidence = 0.95,
          history = "History",
          facts = listOf("Fact"),
          culture = "Culture",
          location = location,
          shareSettings = MonumentShareSettings(audience = audience),
          resolvedCityKey = resolvedCityKey,
      )
}
