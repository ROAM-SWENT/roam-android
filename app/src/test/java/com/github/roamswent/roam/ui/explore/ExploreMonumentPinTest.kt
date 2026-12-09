// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import com.github.roamswent.roam.model.location.Coordinates
import org.junit.Assert.assertEquals
import org.junit.Test

/** Verifies scan matching, stable anchors, and avatar overflow in Explore groups. */
class ExploreMonumentPinTest {
  @Test
  fun distinctWikidataIdsStaySeparateWhenLegacyScanIsAmbiguous() {
    val groups =
        listOf(
                shares("alice", pin("a", "Clock tower", 0.0, "Q1")),
                shares("bob", pin("b", "Tour de l’horloge", 1.0, "Q1")),
                shares("cora", pin("c", "Clock tower", 0.0, "Q2")),
                shares("dora", pin("d", "Clock tower", 0.0, null)),
                shares("emma"),
            )
            .groupMonumentPins()

    assertEquals(
        setOf(setOf("a", "b"), setOf("c"), setOf("d")),
        groups.map { group -> group.pins.map { it.monument.guideId }.toSet() }.toSet(),
    )
  }

  @Test
  fun changingFriendOrderKeepsTheSameClustersAndAnchors() {
    val alice = shares("alice", pin("a", "Clock tower", 0.0))
    val bob = shares("bob", pin("b", "Clock tower", 0.00035))
    val cora = shares("cora", pin("c", "Clock tower", 0.00070, "Q2"))
    val orderings =
        listOf(
            listOf(alice, bob, cora),
            listOf(alice, cora, bob),
            listOf(bob, alice, cora),
            listOf(bob, cora, alice),
            listOf(cora, alice, bob),
            listOf(cora, bob, alice),
        )

    for (friends in orderings) {
      val groups = friends.groupMonumentPins()
      assertEquals(
          listOf(listOf("a", "b"), listOf("c")),
          groups.map { group -> group.pins.map { it.monument.guideId } },
      )
      assertEquals(listOf("a", "c"), groups.map { it.first.monument.guideId })
    }
  }

  @Test
  fun legacyScansJoinKnownGroupByNormalizedNameWithoutChaining() {
    val groups =
        listOf(
                shares("alice", pin("a", "Caf\u00e9 clock tower", 0.0, null)),
                shares("bob", pin("b", " CAFE\u0301 CLOCK TOWER ", 0.00035, null)),
                shares("cora", pin("c", "Caf\u00e9 clock tower", 0.00070, null)),
                shares("dora", pin("d", "Town hall", 0.0, null)),
                shares("emma", pin("e", "Caf\u00e9 clock tower", 0.0, "Q1")),
            )
            .groupMonumentPins()

    assertEquals(
        listOf(listOf("a", "e", "b"), listOf("d"), listOf("c")),
        groups.map { group -> group.pins.map { it.monument.guideId } },
    )
  }

  @Test
  fun repeatSharesKeepEveryGuideAndCountEachFriendOnceForOverflow() {
    val group =
        listOf(
                shares("dora", pin("d", "Tower", 0.0)),
                shares("cora", pin("c", "Tower", 0.0)),
                shares("bob", pin("b", "Tower", 0.0)),
                shares("alice", pin("a2", "Tower", 0.0), pin("a", "Tower", 0.0)),
            )
            .groupMonumentPins()
            .single()

    assertEquals(listOf("alice", "bob", "cora"), group.visibleOwnerUids)
    assertEquals("a", group.first.monument.guideId)
    assertEquals(1, group.additionalOwnerCount)
    assertEquals(setOf("a", "a2", "b", "c", "d"), group.pins.map { it.monument.guideId }.toSet())
  }

  @Test
  fun mixedLegacyStackMatchesFromThePersonalAnchorWithoutChaining() {
    val personal = pin("mine", "Clock tower", 0.0, null)
    val inner = pin("near", " CLOCK TOWER ", latitudeAtDistance(-49.0), null)
    val outer = pin("far", "Clock Tower", latitudeAtDistance(-51.0), null)
    val groups =
        listOf(shares("alice", inner), shares("bob", outer))
            .groupMonumentPins(personal = listOf(personal))

    assertEquals(listOf("mine", "near"), groups.first().pins.map { it.monument.guideId })
    assertEquals(personal.coordinates, groups.first().first.monument.coordinates)
    assertEquals(outer, groups.last().first.monument)
    assertEquals(2, groups.size)
  }

  private fun latitudeAtDistance(metres: Double): Double =
      Math.toDegrees(metres / Coordinates.EARTH_RADIUS_METERS)

  private fun pin(guideId: String, name: String, latitude: Double, wikidataId: String? = "Q1") =
      ExploreMonument(guideId, name, Coordinates(latitude, 0.0), wikidataId = wikidataId)

  private fun shares(owner: String, vararg pins: ExploreMonument) =
      ExploreFriendMonuments(owner, null, pins.toList())
}
