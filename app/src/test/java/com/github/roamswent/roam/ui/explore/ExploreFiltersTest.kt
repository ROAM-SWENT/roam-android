// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.NearbyLandmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
  fun categoriesSelectOnlyTheirPinsAndNearbyCollectionStatusUsesWikidata() {
    val nearby = NearbyLandmarksState.Loaded(listOf(tower, museum))
    val guides = listOf(own, legacy)
    val friends = listOf(alice, bob)
    fun using(category: ExploreFilter) =
        filterExploreMap(ExploreFilterSelection(category), guides, friends, nearby)

    val all = using(ExploreFilter.ALL)
    assertTrue(all.personal.isEmpty())
    assertEquals(listOf("legacy", "own"), all.monumentGroups.map { it.first.monument.guideId })
    assertTrue(all.monumentGroups.all { it.hasPersonal && it.sharedPins.size == 2 })
    assertEquals(friends, all.friends)
    assertEquals(
        listOf(ExploreNearbyEntry(tower, true), ExploreNearbyEntry(museum, false)),
        all.nearby,
    )
    assertTrue(all.summaryOwners.isEmpty())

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
  }

  @Test
  fun choosingOneFriendUpdatesSummaryAndMissingFriendFallsBackToEveryone() {
    val selected = ExploreFilterSelection(ExploreFilter.FRIENDS, "bob")
    val friends = listOf(alice, bob)
    val filtered = filterExploreMap(selected, emptyList(), friends, NearbyLandmarksState.Idle)
    assertEquals("bob", filtered.selection.friendUid)
    assertEquals(friends, filtered.friendOptions)
    assertEquals(listOf(bob), filtered.friends)
    assertEquals(listOf("bob"), filtered.summaryOwners)
    assertEquals(2, filtered.summaryMonumentCount)

    val removed = filterExploreMap(selected, emptyList(), listOf(alice), NearbyLandmarksState.Idle)
    assertNull(removed.selection.friendUid)
    assertEquals(listOf(alice), removed.friends)

    val empty = filterExploreMap(selected, emptyList(), emptyList(), NearbyLandmarksState.Idle)
    assertNull(empty.selection.friendUid)
    assertTrue(empty.monumentGroups.isEmpty())
    assertTrue(empty.summaryOwners.isEmpty())
    assertEquals(0, empty.summaryMonumentCount)
  }

  @Test
  fun nearbyRetainsFailedResultsAndRecognizesPreviouslyScannedGuidesWithoutCoordinates() {
    val selection = ExploreFilterSelection(ExploreFilter.NEARBY)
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
    val selected = ExploreFilterSelection(ExploreFilter.FRIENDS, "friend")
    ExploreFilterPreferences(storage, "alice").save(selected)

    val restored = ExploreFilterPreferences(storage, "alice")
    assertEquals(selected, restored.load())
    assertEquals(ExploreFilterSelection(), ExploreFilterPreferences(storage, "bob").load())
    storage.edit().putString("category_alice", "WISHLIST").apply()
    assertEquals(ExploreFilterSelection(friendUid = "friend"), restored.load())

    restored.save(ExploreFilterSelection())
    assertEquals(ExploreFilterSelection(), ExploreFilterPreferences(storage, "alice").load())
    assertFalse(storage.contains("friend_alice"))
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
