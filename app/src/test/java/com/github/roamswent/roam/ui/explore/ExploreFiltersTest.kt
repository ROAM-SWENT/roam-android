// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.NearbyLandmark
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Verifies filter derivation and account-scoped preferences against realistic snapshots. */
@RunWith(RobolectricTestRunner::class)
class ExploreFiltersTest {
  private val coordinates = Coordinates(46.52, 6.63)
  private val tower = NearbyLandmark("Q10", "Tower", coordinates)
  private val museum = NearbyLandmark("Q20", "Museum", coordinates)
  private val own = guide("own", "Different localized name", "Q10")
  private val legacy = guide("legacy", "Museum", null)
  private val alice = shares("alice", own, legacy)
  private val bob = shares("bob", guide("bob", "Another tower name", "Q10"), legacy)

  @Test
  fun categoriesSelectOnlyTheirPinsAndNearbyUsesMapIdentity() {
    val nearby = NearbyLandmarksState.Loaded(listOf(tower, museum))
    val guides = listOf(own, legacy)
    val friends = listOf(alice, bob)
    fun using(category: ExploreFilter) =
        filterExploreMap(ExploreFilterSelection().toggle(category), guides, friends, nearby)

    val all = using(ExploreFilter.ALL)
    assertTrue(all.personal.isEmpty())
    assertEquals(listOf("legacy", "own"), all.monumentGroups.map { it.first.monument.guideId })
    assertTrue(all.monumentGroups.all { it.hasPersonal && it.sharedPins.size == 2 })
    assertEquals(friends, all.friends)
    assertEquals(
        listOf(
            ExploreNearbyEntry(tower, true, scanners = friends),
            ExploreNearbyEntry(museum, true, scanners = friends),
        ),
        all.nearby,
    )
    assertTrue(all.summaryOwners.isEmpty())
    assertTrue(all.nearbyMarkers.isEmpty())
    assertEquals(
        ExploreMarkerTarget(ExploreMarkerSelection.Scan(null to own.id), coordinates),
        all.nearbyMarkerTarget(tower.id),
    )

    val mine = using(ExploreFilter.MINE)
    assertEquals(listOf("own", "legacy"), mine.personal.map { it.guideId })
    assertTrue(mine.monumentGroups.isEmpty())
    assertTrue(mine.nearby.isEmpty())

    val shared = using(ExploreFilter.FRIENDS)
    assertTrue(shared.personal.isEmpty())
    assertTrue(shared.nearby.isEmpty())
    assertEquals(listOf("alice", "bob"), shared.summaryOwners)
    assertEquals(2, shared.summaryMonumentCount)
    assertEquals(2, shared.monumentGroups.size)
    assertTrue(shared.monumentGroups.none { it.hasPersonal })

    val recommendations = using(ExploreFilter.NEARBY)
    assertTrue(recommendations.personal.isEmpty())
    assertTrue(recommendations.monumentGroups.isEmpty())
    assertEquals(all.nearby, recommendations.nearby)
    assertEquals(listOf(tower, museum), recommendations.nearbyMarkers)
    assertEquals(
        ExploreMarkerTarget(ExploreMarkerSelection.Nearby(tower.id), coordinates),
        recommendations.nearbyMarkerTarget(tower.id),
    )
  }

  @Test
  fun choosingFriendsUpdatesSummaryAndPrunesOnlyMissingFriends() {
    val selected = ExploreFilterSelection(setOf(ExploreFilter.FRIENDS), setOf("bob"))
    val friends = listOf(alice, bob)
    val filtered = filterExploreMap(selected, emptyList(), friends, NearbyLandmarksState.Idle)
    assertEquals(setOf("bob"), filtered.selection.friendUids)
    assertEquals(friends, filtered.friendOptions)
    assertEquals(listOf(bob), filtered.friends)
    assertEquals(listOf("bob"), filtered.summaryOwners)
    assertEquals(2, filtered.summaryMonumentCount)

    val both = selected.toggleFriend("alice")
    val combined = filterExploreMap(both, emptyList(), friends, NearbyLandmarksState.Idle)
    assertEquals(setOf("alice", "bob"), combined.selection.friendUids)
    assertEquals(listOf("alice", "bob"), combined.summaryOwners)
    assertEquals(2, combined.summaryMonumentCount)

    val oneRemaining = filterExploreMap(both, emptyList(), listOf(alice), NearbyLandmarksState.Idle)
    assertEquals(setOf("alice"), oneRemaining.selection.friendUids)
    assertEquals(listOf(alice), oneRemaining.friends)

    val incomplete =
        filterExploreMap(
            both,
            emptyList(),
            listOf(alice),
            NearbyLandmarksState.Idle,
            ExploreFriendsStatus.FAILED,
        )
    assertEquals(both, incomplete.selection)
    assertEquals(listOf(alice), incomplete.friends)
    assertEquals(both.copy(friendUids = emptySet()), both.toggleFriend(null))

    val removed = filterExploreMap(selected, emptyList(), listOf(alice), NearbyLandmarksState.Idle)
    assertTrue(removed.selection.friendUids.isEmpty())
    assertEquals(listOf(alice), removed.friends)

    val empty = filterExploreMap(selected, emptyList(), emptyList(), NearbyLandmarksState.Idle)
    assertTrue(empty.selection.friendUids.isEmpty())
    assertTrue(empty.monumentGroups.isEmpty())
    assertTrue(empty.summaryOwners.isEmpty())
    assertEquals(0, empty.summaryMonumentCount)
  }

  @Test
  fun nearbyKeepsPersonalFlagsWhenFriendScansTakePriorityOverDirectShares() {
    val duplicate = own.copy(id = "second-visit")
    val scanner = shares("alice", own, duplicate)
    val sender = shares("bob", own).copy(directShareIds = setOf(own.id))
    val wish = WishlistItem(tower.id, sender.ownerUid, own.id, tower.name, 0)
    fun recommendation(vararg friends: ExploreFriendMonuments, saved: Boolean = true) =
        filterExploreMap(
                ExploreFilterSelection(setOf(ExploreFilter.NEARBY)),
                listOf(own, duplicate.copy(isFavorite = true, location = null)),
                friends.toList(),
                NearbyLandmarksState.Loaded(listOf(tower)),
                wishlist = if (saved) listOf(wish) else emptyList(),
            )
            .nearby
            .single()

    val combined = recommendation(sender, scanner)
    assertEquals(NearbyStatus.FRIENDS, combined.status)
    assertEquals(listOf(scanner), combined.scanners)
    assertEquals(listOf(scanner), combined.avatars)
    assertTrue(combined.liked && combined.wishlisted && combined.scanned)

    val shared = recommendation(sender)
    assertEquals(NearbyStatus.SHARED, shared.status)
    assertEquals(listOf(sender), shared.avatars)
    assertTrue(shared.liked && shared.wishlisted)
    assertEquals(NearbyStatus.WISHLIST, recommendation().status)
    assertEquals(NearbyStatus.LIKED, recommendation(saved = false).status)
  }

  @Test
  fun nearbyLegacyMatchesRequireOneLocalCandidateAndRespectConflictingIds() {
    val other = museum.copy(id = "Q21", name = "  MUSEUM ")
    val distant = other.copy(coordinates = Coordinates(46.54, 6.63))
    val conflicting = legacy.copy(id = "unrelated", wikidataId = "Q99")
    val wish =
        WishlistItem(
            WishlistMonumentKey.fromCoordinates(coordinates),
            "former-friend",
            legacy.id,
            museum.name,
            0,
            coordinates,
        )
    fun results(second: NearbyLandmark) =
        filterExploreMap(
                ExploreFilterSelection(setOf(ExploreFilter.NEARBY)),
                listOf(legacy, conflicting.copy(isFavorite = true)),
                listOf(shares("alice", legacy, conflicting)),
                NearbyLandmarksState.Loaded(listOf(museum, second)),
                wishlist = listOf(wish),
            )
            .nearby

    assertEquals(
        listOf(ExploreNearbyEntry(museum, false), ExploreNearbyEntry(other, false)),
        results(other),
    )
    val (local, remote) = results(distant)
    assertTrue(local.scanned && local.wishlisted)
    assertFalse(local.liked)
    assertEquals(listOf("alice"), local.scanners.map { it.ownerUid })
    assertEquals(ExploreNearbyEntry(distant, false), remote)
  }

  @Test
  fun nearbyRetainsFailedResultsAndRecognizesPreviouslyScannedGuidesWithoutCoordinates() {
    val selection = ExploreFilterSelection(setOf(ExploreFilter.NEARBY))
    val guides = listOf(own.copy(location = null))
    val failed = NearbyLandmarksState.Failed(NearbyLandmarksFailure.NETWORK, listOf(tower))
    assertTrue(filterExploreMap(selection, guides, emptyList(), failed).nearby.single().scanned)
    assertTrue(
        filterExploreMap(selection, guides, emptyList(), NearbyLandmarksState.Loading)
            .nearby
            .isEmpty()
    )
  }

  @Test
  fun storedSelectionsAreRestoredPerAccountAndObsoleteCategoryFallsBackToAll() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val storage = context.getSharedPreferences("explore_filter_test", Context.MODE_PRIVATE)
    val selected =
        ExploreFilterSelection(
            setOf(ExploreFilter.FRIENDS, ExploreFilter.NEARBY),
            setOf("friend", "another-friend"),
        )
    ExploreFilterPreferences(storage, "alice").save(selected)

    val restored = ExploreFilterPreferences(storage, "alice")
    assertEquals(selected, restored.load())
    assertEquals(ExploreFilterSelection(), ExploreFilterPreferences(storage, "bob").load())
    storage
        .edit()
        .remove("categories_alice")
        .remove("friends_alice")
        .putString("category_alice", "FRIENDS")
        .putString("friend_alice", "friend")
        .apply()
    assertEquals(
        ExploreFilterSelection(setOf(ExploreFilter.FRIENDS), setOf("friend")),
        restored.load(),
    )
    for (legacyCategory in listOf(ExploreFilter.MINE, ExploreFilter.NEARBY)) {
      storage.edit().putString("category_alice", legacyCategory.name).apply()
      assertEquals(
          ExploreFilterSelection(setOf(legacyCategory), setOf("friend")),
          restored.load(),
      )
    }
    storage.edit().putString("category_alice", "OBSOLETE").apply()
    assertEquals(ExploreFilterSelection(friendUids = setOf("friend")), restored.load())

    restored.save(restored.load().toggle(ExploreFilter.ALL))
    assertEquals(ExploreFilterSelection(), ExploreFilterPreferences(storage, "alice").load())
    assertFalse(storage.contains("friend_alice"))
  }

  @Test
  fun wishlistUsesNearbyCoordinatesAndSharesTheMarkerWithItsRecommendation() {
    val wish = WishlistItem(tower.id, "former-friend", "tower", tower.name, 0)
    val legacy =
        wish.copy(
            monumentKey = WishlistMonumentKey.fromCoordinates(coordinates),
            location = coordinates,
        )
    val unavailable = wish.copy(monumentKey = "Q999", sourceGuideId = "missing")
    val map =
        filterExploreMap(
            ExploreFilterSelection(),
            emptyList(),
            emptyList(),
            NearbyLandmarksState.Loaded(listOf(tower, museum)),
            wishlist = listOf(wish, legacy, unavailable),
        )

    assertEquals(wish, map.wishlist.single().item)
    assertEquals(coordinates, map.wishlist.single().monument.coordinates)
    assertEquals(listOf(museum), map.nearbyMarkers)
    assertEquals(
        ExploreMarkerTarget(ExploreMarkerSelection.Wishlist(tower.id), coordinates),
        map.nearbyMarkerTarget(tower.id),
    )
  }

  @Test
  fun wishlistGroupsAnUnambiguousLegacyScanWithoutCombiningDistinctIds() {
    val personal = own.copy(wikidataId = null)
    val shared = own.copy(id = "shared")
    val wish = WishlistItem(tower.id, "alice", shared.id, shared.monumentName, 0, coordinates)
    val selected = ExploreFilterSelection(setOf(ExploreFilter.WISHLIST))
    val map =
        filterExploreMap(
            selected,
            listOf(personal),
            listOf(shares("alice", shared)),
            NearbyLandmarksState.Idle,
            wishlist = listOf(wish),
        )
    assertTrue(map.personal.isEmpty())
    assertTrue(map.wishlist.isEmpty())
    val stack = map.monumentGroups.single()
    assertEquals(personal.id, stack.first.monument.guideId)
    assertEquals(listOf(shared.id), stack.sharedPins.map { it.monument.guideId })

    val other = shared.copy(id = "other", wikidataId = "Q20")
    val ambiguous =
        listOf(shares("alice", shared, other))
            .groupMonumentPins(listOf(personal).toExploreMonuments())
    assertEquals(3, ambiguous.size)
    assertTrue(ambiguous.all { it.pins.size == 1 })
  }

  private fun shares(uid: String, vararg guides: Guide) =
      ExploreFriendMonuments(uid, null, guides.toList().toExploreMonuments())

  private fun guide(id: String, name: String, qid: String?) =
      Guide(
          id = id,
          photoBytes = ByteArray(0),
          monumentName = name,
          confidence = 1.0,
          history = "",
          facts = emptyList(),
          culture = "",
          location = coordinates,
          wikidataId = qid,
      )
}
