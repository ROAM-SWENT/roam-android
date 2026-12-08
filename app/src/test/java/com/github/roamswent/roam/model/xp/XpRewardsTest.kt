// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.xp

import com.github.roamswent.roam.model.leaderboard.VerifiedMonumentResult
import org.junit.Assert.assertEquals
import org.junit.Test

class XpRewardsTest {

  @Test
  fun aNewVerifiedMonumentEarnsTheDiscoveryReward() {
    assertEquals(20L, XpRewards.predictedGain(VerifiedMonumentResult.Counted(3), 0))
  }

  @Test
  fun anAlreadyCountedMonumentEarnsNothing() {
    assertEquals(0L, XpRewards.predictedGain(VerifiedMonumentResult.AlreadyCounted(3), 0))
  }

  @Test
  fun anUnverifiedVisitEarnsOnlyItsAchievements() {
    assertEquals(200L, XpRewards.predictedGain(null, 2))
  }

  @Test
  fun rewardsAddUp() {
    assertEquals(120L, XpRewards.predictedGain(VerifiedMonumentResult.Counted(1), 1))
  }

  @Test(expected = IllegalArgumentException::class)
  fun aNegativeAchievementCountIsRejected() {
    XpRewards.predictedGain(null, -1)
  }
}
