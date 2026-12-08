// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.leaderboard

import com.github.roamswent.roam.model.profile.PublicProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LeaderboardRankingTest {

  @Test
  fun noProfilesGiveAnEmptyLeaderboard() {
    assertTrue(rankLeaderboard(emptyList()).isEmpty())
  }

  @Test
  fun singleUserIsFirst() {
    assertEquals(
        listOf(LeaderboardEntry("me", "Me", 3, rank = 1)),
        rankLeaderboard(listOf(PublicProfile("me", "Me", 3))),
    )
  }

  @Test
  fun higherCountsComeFirstWithConsecutiveRanks() {
    val ranked =
        rankLeaderboard(
            listOf(
                PublicProfile("b", "Bea", 2),
                PublicProfile("a", "Ann", 9),
                PublicProfile("c", "Cal", 5),
            )
        )

    assertEquals(listOf("a", "c", "b"), ranked.map { it.uid })
    assertEquals(listOf(9, 5, 2), ranked.map { it.verifiedMonumentCount })
    assertEquals(listOf(1, 2, 3), ranked.map { it.rank })
  }

  @Test
  fun equalCountsShareACompetitionRank() {
    val ranked =
        rankLeaderboard(
            listOf(
                PublicProfile("c", "Cal", 1),
                PublicProfile("a", "Ann", 4),
                PublicProfile("b", "Bea", 4),
            )
        )

    assertEquals(listOf(1, 1, 3), ranked.map { it.rank })
  }

  @Test
  fun tiesInTheMiddleSkipTheFollowingRanks() {
    val ranked =
        rankLeaderboard(
            listOf(
                PublicProfile("a", "Ann", 7),
                PublicProfile("b", "Bea", 3),
                PublicProfile("c", "Cal", 3),
                PublicProfile("d", "Dan", 0),
            )
        )

    assertEquals(listOf(1, 2, 2, 4), ranked.map { it.rank })
  }

  @Test
  fun tiesAreOrderedByUsernameIgnoringCaseThenByUid() {
    val ranked =
        rankLeaderboard(
            listOf(
                PublicProfile("uid-3", "bob", 2),
                PublicProfile("uid-2", "Same", 2),
                PublicProfile("uid-1", "same", 2),
                PublicProfile("uid-4", "Alice", 2),
            )
        )

    assertEquals(listOf("uid-4", "uid-3", "uid-1", "uid-2"), ranked.map { it.uid })
  }

  @Test
  fun orderDoesNotDependOnInputOrder() {
    val profiles =
        listOf(
            PublicProfile("a", "Ann", 4),
            PublicProfile("b", "bea", 4),
            PublicProfile("c", "Cal", 6),
            PublicProfile("d", "Dan", 0),
        )

    assertEquals(rankLeaderboard(profiles), rankLeaderboard(profiles.reversed()))
  }

  @Test
  fun rankDependsOnlyOnCount() {
    val ranked = rankLeaderboard(listOf(PublicProfile("z", "Zed", 5), PublicProfile("a", "Amy", 5)))

    assertEquals(listOf("Amy", "Zed"), ranked.map { it.username })
    assertTrue(ranked.all { it.rank == 1 })
  }

  @Test
  fun profileWithoutCountRanksAsZero() {
    val ranked =
        rankLeaderboard(listOf(PublicProfile("new", "Newbie"), PublicProfile("a", "Ann", 1)))

    assertEquals(
        listOf(LeaderboardEntry("a", "Ann", 1, 1), LeaderboardEntry("new", "Newbie", 0, 2)),
        ranked,
    )
  }

  @Test
  fun higherLevelComesBeforeHigherCount() {
    val ranked =
        rankLeaderboard(
            listOf(PublicProfile("a", "Ann", 50), PublicProfile("b", "Bea", 1)),
            levels = mapOf("a" to 2, "b" to 5),
        )

    assertEquals(listOf("b", "a"), ranked.map { it.uid })
    assertEquals(listOf(5, 2), ranked.map { it.level })
    assertEquals(listOf(1, 2), ranked.map { it.rank })
  }

  @Test
  fun equalLevelsAreOrderedByCountAndShareRankOnlyWhenCountsMatch() {
    val ranked =
        rankLeaderboard(
            listOf(
                PublicProfile("a", "Ann", 3),
                PublicProfile("b", "Bea", 7),
                PublicProfile("c", "Cal", 3),
            ),
            levels = mapOf("a" to 4, "b" to 4, "c" to 4),
        )

    assertEquals(listOf("b", "a", "c"), ranked.map { it.uid })
    assertEquals(listOf(1, 2, 2), ranked.map { it.rank })
  }

  @Test
  fun sameLevelAndCountTieBreaksByUsernameThenUid() {
    val ranked =
        rankLeaderboard(
            listOf(PublicProfile("u2", "zed", 2), PublicProfile("u1", "Amy", 2)),
            levels = mapOf("u1" to 3, "u2" to 3),
        )

    assertEquals(listOf("u1", "u2"), ranked.map { it.uid })
    assertEquals(listOf(1, 1), ranked.map { it.rank })
  }

  @Test
  fun missingOrInvalidLevelsRankAsLevelOne() {
    val ranked =
        rankLeaderboard(
            listOf(
                PublicProfile("a", "Ann", 0),
                PublicProfile("b", "Bea", 0),
                PublicProfile("c", "Cal", 0),
            ),
            levels = mapOf("a" to 0, "b" to -3),
        )

    assertEquals(listOf(1, 1, 1), ranked.map { it.level })
    assertEquals(listOf(1, 1, 1), ranked.map { it.rank })
  }

  @Test
  fun orderWithLevelsDoesNotDependOnInputOrder() {
    val profiles =
        listOf(
            PublicProfile("a", "Ann", 4),
            PublicProfile("b", "Bea", 9),
            PublicProfile("c", "C", 1),
        )
    val levels = mapOf("a" to 3, "b" to 2, "c" to 3)

    assertEquals(rankLeaderboard(profiles, levels), rankLeaderboard(profiles.reversed(), levels))
  }
}
