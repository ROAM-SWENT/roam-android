// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.profile

import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.achievement.AchievementRepository
import com.github.roamswent.roam.model.achievement.AchievementRepositoryException
import com.github.roamswent.roam.model.achievement.UnlockedAchievement
import com.github.roamswent.roam.model.guide.FakeMonumentSharingRepository
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.ShareAudience
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultFriendActivityRepositoryTest {
  private val achievements =
      mockk<AchievementRepository> {
        coEvery { getUnlockedAchievementsForUser(FRIEND) } returns emptyList()
      }

  @Test
  fun mergesScansSharesAndAchievementsNewestFirst() = runTest {
    coEvery { achievements.getUnlockedAchievementsForUser(FRIEND) } returns
        listOf(UnlockedAchievement(AchievementCatalog.ID_FIRST_SHARE, 25L))
    val repository =
        repository(
            guide("Louvre", scannedAt = 10L, sharedAt = 30L),
            guide("Colosseum", scannedAt = 20L, sharedAt = 40L),
        )

    assertEquals(
        listOf(
            FriendActivity.Share("Colosseum", 40L),
            FriendActivity.Share("Louvre", 30L),
            FriendActivity.AchievementUnlocked(
                checkNotNull(AchievementCatalog.findById(AchievementCatalog.ID_FIRST_SHARE)),
                25L,
            ),
            FriendActivity.Scan("Colosseum", 20L),
            FriendActivity.Scan("Louvre", 10L),
        ),
        repository.getRecentActivity(FRIEND),
    )
  }

  @Test
  fun keepsOnlyTheFiveLatestActivities() = runTest {
    val guides = (1L..6L).map { guide("Monument $it", scannedAt = it) }

    val activity = repository(*guides.toTypedArray()).getRecentActivity(FRIEND)

    assertEquals(listOf(6L, 5L, 4L, 3L, 2L), activity.map { it.occurredAtMillis })
  }

  @Test
  fun leavesOutActivitiesWithoutDateAndUnknownAchievements() = runTest {
    coEvery { achievements.getUnlockedAchievementsForUser(FRIEND) } returns
        listOf(UnlockedAchievement("retired_achievement", 50L))
    val repository =
        repository(
            guide("No dates", scannedAt = null),
            guide("No share date", scannedAt = 10L),
            guide("No scan date", scannedAt = null, sharedAt = 20L),
        )

    assertEquals(
        listOf(
            FriendActivity.Share("No scan date", 20L),
            FriendActivity.Scan("No share date", 10L),
        ),
        repository.getRecentActivity(FRIEND),
    )
  }

  @Test
  fun leavesOutGuidesThatAreNotShared() = runTest {
    val repository = repository(guide("Secret", scannedAt = 10L, audience = ShareAudience.NONE))

    assertTrue(repository.getRecentActivity(FRIEND).isEmpty())
  }

  @Test
  fun deniedAchievementsKeepTheSharedGuides() = runTest {
    coEvery { achievements.getUnlockedAchievementsForUser(FRIEND) } throws
        AchievementRepositoryException.PermissionDenied()

    assertEquals(
        listOf(FriendActivity.Scan("Louvre", 10L)),
        repository(guide("Louvre", scannedAt = 10L)).getRecentActivity(FRIEND),
    )
  }

  @Test
  fun achievementFailureIsNotMistakenForNoActivity() = runTest {
    val failure = AchievementRepositoryException.FirestoreFailure(IllegalStateException("offline"))
    coEvery { achievements.getUnlockedAchievementsForUser(FRIEND) } throws failure

    val thrown = runCatching { repository().getRecentActivity(FRIEND) }.exceptionOrNull()

    assertTrue(thrown is AchievementRepositoryException.FirestoreFailure)
  }

  @Test
  fun sharedGuideFailureIsNotMistakenForNoActivity() = runTest {
    val sharing = FakeMonumentSharingRepository()
    sharing.loadError = IllegalStateException("offline")
    val repository = DefaultFriendActivityRepository(sharing) { achievements }

    val thrown = runCatching { repository.getRecentActivity(FRIEND) }.exceptionOrNull()

    assertTrue(thrown is IllegalStateException)
    assertEquals("offline", thrown?.message)
  }

  private fun repository(vararg guides: Guide) =
      DefaultFriendActivityRepository(
          FakeMonumentSharingRepository(mapOf(FRIEND to guides.toList()))
      ) {
        achievements
      }

  private fun guide(
      name: String,
      scannedAt: Long?,
      sharedAt: Long? = null,
      audience: ShareAudience = ShareAudience.ALL_FRIENDS,
  ) =
      Guide(
          id = name,
          photoBytes = byteArrayOf(),
          monumentName = name,
          confidence = 1.0,
          history = "",
          facts = emptyList(),
          culture = "",
          discoveryDate = scannedAt,
          shareSettings = MonumentShareSettings(audience = audience, sharedAtMillis = sharedAt),
      )

  private companion object {
    const val FRIEND = "friend-1"
  }
}
