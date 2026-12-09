// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import android.content.SharedPreferences
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.nearby.NearbyLandmark
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey

/** Identifies a monument source or the All reset control. */
enum class ExploreFilter {
  ALL,
  MINE,
  FRIENDS,
  NEARBY,
  WISHLIST,
}

/** An empty category set displays All. An empty friend set displays Everyone. */
data class ExploreFilterSelection(
    val categories: Set<ExploreFilter> = emptySet(),
    val friendUids: Set<String> = emptySet(),
) {
  /** Whether the corresponding chip is selected explicitly. */
  fun isSelected(filter: ExploreFilter): Boolean =
      if (filter == ExploreFilter.ALL) categories.isEmpty() else filter in categories

  /** Toggles a source or resets both levels of selection with All. */
  fun toggle(filter: ExploreFilter): ExploreFilterSelection =
      if (filter == ExploreFilter.ALL) ExploreFilterSelection()
      else copy(categories = categories.toggled(filter))

  /** Whether the friend chip is selected, with null identifying Everyone. */
  fun isFriendSelected(uid: String?): Boolean =
      if (uid == null) friendUids.isEmpty() else uid in friendUids

  /** Toggles a friend or resets to Everyone without changing category filters. */
  fun toggleFriend(uid: String?): ExploreFilterSelection =
      copy(friendUids = if (uid == null) emptySet() else friendUids.toggled(uid))

  /** Whether pins from this source are visible under the category selection. */
  internal fun includes(filter: ExploreFilter): Boolean =
      categories.isEmpty() || filter in categories
}

private fun <T> Set<T>.toggled(value: T): Set<T> = if (value in this) this - value else this + value

/** Saves Explore selections independently for each signed-in account. */
internal class ExploreFilterPreferences(
    private val preferences: SharedPreferences,
    private val accountUid: String,
) {
  /** Restores account preferences, including legacy single-category and single-friend values. */
  fun load(): ExploreFilterSelection {
    val names = preferences.getStringSet("categories_$accountUid", null)
    val categories =
        if (names == null) loadLegacyCategory()
        else ExploreFilter.entries.filter { it != ExploreFilter.ALL && it.name in names }.toSet()
    val friendUids =
        preferences.getStringSet("friends_$accountUid", null)?.toSet()
            ?: setOfNotNull(preferences.getString("friend_$accountUid", null))
    return ExploreFilterSelection(categories, friendUids)
  }

  /** Restores the single category saved by earlier versions of Explore. */
  private fun loadLegacyCategory(): Set<ExploreFilter> {
    val name = preferences.getString("category_$accountUid", null)
    return when (name) {
      ExploreFilter.MINE.name -> setOf(ExploreFilter.MINE)
      ExploreFilter.FRIENDS.name -> setOf(ExploreFilter.FRIENDS)
      ExploreFilter.NEARBY.name -> setOf(ExploreFilter.NEARBY)
      else -> emptySet()
    }
  }

  /** Writes both selections together so they are restored as one preference. */
  fun save(selection: ExploreFilterSelection) {
    preferences
        .edit()
        .putStringSet("categories_$accountUid", selection.categories.map { it.name }.toSet())
        .remove("category_$accountUid")
        .putStringSet("friends_$accountUid", selection.friendUids)
        .remove("friend_$accountUid")
        .apply()
  }
}

/** A nearby recommendation annotated with its membership in the user's collection. */
internal data class ExploreNearbyEntry(val landmark: NearbyLandmark, val scanned: Boolean)

/** Indicates whether a Friends snapshot is pending, confirmed, or incomplete due to an error. */
internal enum class ExploreFriendsStatus {
  LOADING,
  LOADED,
  FAILED,
}

/** Carries available friend pins separately from the current reload status. */
internal data class ExploreFriendsState(
    val friends: List<ExploreFriendMonuments> = emptyList(),
    val status: ExploreFriendsStatus = ExploreFriendsStatus.LOADING,
)

/** A mapped Wishlist reference used to find an existing scan or render a standalone pin. */
internal data class ExploreWishlistPin(val item: WishlistItem, val monument: ExploreMonument)

/** Visible pin inputs and friend summary derived from unfiltered repository snapshots. */
internal data class ExploreFilteredMap(
    val selection: ExploreFilterSelection,
    val personal: List<ExploreMonument>,
    val friends: List<ExploreFriendMonuments>,
    val monumentGroups: List<ExploreMonumentPinGroup>,
    val friendOptions: List<ExploreFriendMonuments>,
    val summaryOwners: List<String>,
    val summaryMonumentCount: Int,
    val nearby: List<ExploreNearbyEntry>,
    val friendsStatus: ExploreFriendsStatus,
    val wishlist: List<ExploreWishlistPin>,
) {
  private val nearbyTargets = nearby.associate {
    it.landmark.id to resolveNearbyMarker(it.landmark)
  }

  /** Nearby markers with no matching scan or Wishlist marker. */
  val nearbyMarkers = nearby.mapNotNull { (landmark, _) ->
    landmark.takeIf { nearbyTargets[it.id]?.selection is ExploreMarkerSelection.Nearby }
  }

  /** Returns the map pin a recommendation row selects. */
  fun nearbyMarkerTarget(id: String): ExploreMarkerTarget? = nearbyTargets[id]
}

/** Identifies the one marker selection that can be active on the Explore map. */
internal sealed interface ExploreMarkerSelection {
  /** Selects a scan by owner and guide ID, including when it belongs to a stack. */
  data class Scan(val key: Pair<String?, String>) : ExploreMarkerSelection

  /** Selects a Wishlist-only pin by its stored monument key. */
  data class Wishlist(val key: String) : ExploreMarkerSelection

  /** Keeps a Nearby selection visible while the map reaches the marker zoom. */
  data class Nearby(val id: String, val awaitingZoom: Boolean = false) : ExploreMarkerSelection
}

/** Identifies a marker and the location where the map draws it. */
internal data class ExploreMarkerTarget(
    val selection: ExploreMarkerSelection,
    val coordinates: Coordinates,
)

/** Reuses a visible scan or wishlist pin before falling back to a Nearby marker. */
private fun ExploreFilteredMap.resolveNearbyMarker(landmark: NearbyLandmark): ExploreMarkerTarget {
  val monument = landmark.toExploreMonument()
  personal.firstOrNull(monument::matchesMapMonument)?.let { scan ->
    return ExploreMarkerTarget(ExploreMarkerSelection.Scan(null to scan.guideId), scan.coordinates)
  }
  monumentGroups
      .firstOrNull { group -> group.pins.any { monument.matchesMapMonument(it.monument) } }
      ?.let { group ->
        val anchor = group.first
        return ExploreMarkerTarget(
            ExploreMarkerSelection.Scan(anchor.key),
            anchor.monument.coordinates,
        )
      }
  wishlist
      .firstOrNull { monument.matchesMapMonument(it.monument) }
      ?.let { wish ->
        return ExploreMarkerTarget(
            ExploreMarkerSelection.Wishlist(wish.item.monumentKey),
            wish.monument.coordinates,
        )
      }
  return ExploreMarkerTarget(
      ExploreMarkerSelection.Nearby(landmark.id),
      landmark.coordinates,
  )
}

private fun NearbyLandmark.toExploreMonument(): ExploreMonument =
    ExploreMonument(id, name, coordinates, wikidataId = id)

/** Applies category and friend selections without changing data subscriptions or map framing. */
internal fun filterExploreMap(
    selection: ExploreFilterSelection,
    guides: List<Guide>,
    friends: List<ExploreFriendMonuments>,
    nearby: NearbyLandmarksState,
    friendsStatus: ExploreFriendsStatus = ExploreFriendsStatus.LOADED,
    wishlist: List<WishlistItem> = emptyList(),
): ExploreFilteredMap {
  val selectedFriends = selection.friendUids
  val effectiveFriends =
      if (selectedFriends.isEmpty() || friendsStatus != ExploreFriendsStatus.LOADED) selectedFriends
      else friends.mapNotNullTo(hashSetOf()) { it.ownerUid.takeIf(selectedFriends::contains) }
  val showSummary = selection.isSelected(ExploreFilter.FRIENDS)
  val eligibleFriends =
      if (showSummary && effectiveFriends.isNotEmpty()) {
        friends.filter { it.ownerUid in effectiveFriends }
      } else friends
  val includePersonal = selection.includes(ExploreFilter.MINE)
  val includeFriends = selection.includes(ExploreFilter.FRIENDS)
  val includeWishlist = wishlist.isNotEmpty() && selection.includes(ExploreFilter.WISHLIST)
  val allPersonal =
      if (includePersonal || includeWishlist) guides.toExploreMonuments() else emptyList()
  val landmarks = nearby.shownLandmarks()
  val wishes =
      if (includeWishlist) wishlist.resolveExploreWishlistPins(allPersonal, friends, landmarks)
      else emptyList()
  val wishedScanKeys =
      if (wishes.isNotEmpty() && (!includePersonal || !includeFriends)) {
        eligibleFriends.groupMonumentPins(allPersonal).flatMapTo(hashSetOf()) { group ->
          if (group.pins.any { scan -> wishes.any { it.matches(scan) } }) group.pins.map { it.key }
          else emptyList()
        }
      } else emptySet()
  val personal =
      if (includePersonal) allPersonal
      else if (wishedScanKeys.isEmpty()) emptyList()
      else allPersonal.filter { (null to it.guideId) in wishedScanKeys }
  val visibleFriends =
      if (includeFriends) eligibleFriends
      else if (wishedScanKeys.isEmpty()) emptyList()
      else
          eligibleFriends.mapNotNull { friend ->
            val monuments =
                friend.monuments.filter { (friend.ownerUid to it.guideId) in wishedScanKeys }
            if (monuments.isEmpty()) null else friend.copy(monuments = monuments)
          }
  val groups =
      if (visibleFriends.isEmpty()) emptyList()
      else visibleFriends.groupMonumentPins(personal).filter { it.sharedPins.isNotEmpty() }
  val stackedPersonalIds =
      groups
          .flatMap { it.pins.filterIsInstance<ExplorePersonalPin>() }
          .mapTo(hashSetOf()) { it.monument.guideId }
  val recommendations =
      if (selection.includes(ExploreFilter.NEARBY)) {
        val collectedIds = guides.mapNotNull { it.wikidataId }.toSet()
        landmarks.map { ExploreNearbyEntry(it, it.id in collectedIds) }
      } else emptyList()
  val wishlistPins =
      if (wishes.isEmpty()) emptyList()
      else {
        val visibleScans =
            personal.map(::ExplorePersonalPin) +
                visibleFriends.flatMap { friend ->
                  friend.monuments.map { ExploreSharedPin(friend.ownerUid, it) }
                }
        buildList<ExploreWishlistPin> {
          for (wish in wishes) {
            if (
                visibleScans.none(wish::matches) &&
                    none { it.monument.matchesMapMonument(wish.monument) }
            )
                add(wish)
          }
        }
      }
  return ExploreFilteredMap(
      selection = selection.copy(friendUids = effectiveFriends),
      personal = personal.filterNot { it.guideId in stackedPersonalIds },
      friends = visibleFriends,
      monumentGroups = groups,
      friendOptions = friends,
      summaryOwners =
          if (showSummary) groups.flatMap { it.ownerUids }.filterNotNull().distinct()
          else emptyList(),
      summaryMonumentCount = if (showSummary) groups.size else 0,
      nearby = recommendations,
      friendsStatus = friendsStatus,
      wishlist = wishlistPins,
  )
}

/**
 * Builds Wishlist candidates from stored coordinates and snapshots already available to Explore.
 */
private fun List<WishlistItem>.resolveExploreWishlistPins(
    personal: List<ExploreMonument>,
    friends: List<ExploreFriendMonuments>,
    landmarks: List<NearbyLandmark>,
): List<ExploreWishlistPin> {
  val sourceMonuments = friends.associate { friend ->
    friend.ownerUid to friend.monuments.associateBy { it.guideId }
  }
  val scansById = (personal + friends.flatMap { it.monuments }).associateBy { it.wikidataId }
  val landmarksById = landmarks.associateBy { it.id }
  return mapNotNull { item ->
    val qid = WishlistMonumentKey.wikidataIdOf(item.monumentKey)
    val source = sourceMonuments[item.sourceOwnerUid]?.get(item.sourceGuideId)
    val location =
        source?.coordinates
            ?: item.location
            ?: qid?.let { scansById[it]?.coordinates ?: landmarksById[it]?.coordinates }
            ?: return@mapNotNull null
    val monument =
        source?.copy(wikidataId = source.wikidataId ?: qid)
            ?: ExploreMonument(item.sourceGuideId, item.monumentName, location, wikidataId = qid)
    ExploreWishlistPin(item, monument)
  }
}

/** Matches a Wishlist reference to a scan by guide reference or monument identity. */
private fun ExploreWishlistPin.matches(scan: ExploreMonumentPin): Boolean =
    scan.key == (item.sourceOwnerUid to item.sourceGuideId) ||
        monument.matchesMapMonument(scan.monument)

/** Returns the last successful payload, including after a failed refresh. */
private fun NearbyLandmarksState.shownLandmarks(): List<NearbyLandmark> =
    when (this) {
      is NearbyLandmarksState.Loaded -> landmarks
      is NearbyLandmarksState.Failed -> landmarks
      else -> emptyList()
    }
