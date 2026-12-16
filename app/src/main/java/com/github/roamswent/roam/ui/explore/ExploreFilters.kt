// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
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

/** Keeps the Explore filter selection between visits. */
internal interface ExploreFilterStore {
  /** Returns the selection saved last, or the default selection when none was saved. */
  fun load(): ExploreFilterSelection

  /** Saves [selection] so that the next [load] returns it. */
  fun save(selection: ExploreFilterSelection)
}

/** Saves Explore selections independently for each signed-in account. */
internal class ExploreFilterPreferences(
    private val preferences: SharedPreferences,
    private val accountUid: String,
) : ExploreFilterStore {
  /** Restores account preferences, including legacy single-category and single-friend values. */
  override fun load(): ExploreFilterSelection {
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
  override fun save(selection: ExploreFilterSelection) {
    preferences
        .edit()
        .putStringSet("categories_$accountUid", selection.categories.map { it.name }.toSet())
        .remove("category_$accountUid")
        .putStringSet("friends_$accountUid", selection.friendUids)
        .remove("friend_$accountUid")
        .apply()
  }
}

/** Primary row treatment, in display priority order. */
internal enum class NearbyStatus {
  FRIENDS,
  SHARED,
  WISHLIST,
  LIKED,
  COLLECTED,
  NEW,
}

/** Unfiltered relationships for a result, independent of which map markers are visible. */
internal data class ExploreNearbyEntry(
    val landmark: NearbyLandmark,
    val scanned: Boolean,
    val liked: Boolean = false,
    val wishlisted: Boolean = false,
    val scanners: List<ExploreFriendMonuments> = emptyList(),
    val sender: ExploreFriendMonuments? = null,
) {
  val status =
      when {
        scanners.isNotEmpty() -> NearbyStatus.FRIENDS
        sender != null -> NearbyStatus.SHARED
        wishlisted -> NearbyStatus.WISHLIST
        liked -> NearbyStatus.LIKED
        scanned -> NearbyStatus.COLLECTED
        else -> NearbyStatus.NEW
      }
  val avatars = if (scanners.isEmpty()) listOfNotNull(sender) else scanners.take(MAX_AVATARS)

  private companion object {
    const val MAX_AVATARS = 2
  }
}

/** Index by QID, resolving legacy pins only if the map match identifies one result. */
private fun List<NearbyLandmark>.recommendations(
    guides: List<Guide>,
    personal: List<ExploreMonument>,
    friends: List<ExploreFriendMonuments>,
    wishes: List<ExploreWishlistPin>,
): List<ExploreNearbyEntry> {
  val resultIds = mapTo(hashSetOf()) { it.id }
  // Modern snapshots only need an ID lookup. Build the legacy index on the first missing QID.
  val candidates by
      lazy(LazyThreadSafetyMode.NONE) {
        groupBy({ normalizedMapName(it.name) }, { it.toExploreMonument() })
      }
  fun ExploreMonument.resultId() =
      if (wikidataId != null) wikidataId.takeIf(resultIds::contains)
      else candidates[normalizedMapName(name)]?.singleOrNull(::matchesMapMonument)?.wikidataId

  val legacy = buildMap {
    for (pin in personal) {
      if (pin.wikidataId == null) pin.resultId()?.let { put(pin.guideId, it) }
    }
  }
  val collected = mutableSetOf<String>()
  val liked = mutableSetOf<String>()
  for (guide in guides) {
    val id = guide.wikidataId ?: legacy[guide.id] ?: continue
    if (id !in resultIds) continue
    collected.add(id)
    if (guide.isFavorite) liked.add(id)
  }
  val saved = wishes.mapNotNullTo(hashSetOf()) { it.monument.resultId() }
  val scans = mutableMapOf<String, MutableList<ExploreFriendMonuments>>()
  val senders = mutableMapOf<String, ExploreFriendMonuments>()
  for (friend in friends) {
    val seen = mutableSetOf<String>()
    for (pin in friend.monuments) {
      val id = pin.resultId() ?: continue
      if (pin.guideId in friend.directShareIds) senders.putIfAbsent(id, friend)
      else if (seen.add(id)) scans.getOrPut(id) { mutableListOf() }.add(friend)
    }
  }
  return map {
    ExploreNearbyEntry(
        it,
        scanned = it.id in collected,
        liked = it.id in liked,
        wishlisted = it.id in saved,
        scanners = scans[it.id].orEmpty(),
        sender = senders[it.id],
    )
  }
}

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
  val landmarks = nearby.shownLandmarks()
  val hasNearby = selection.includes(ExploreFilter.NEARBY) && landmarks.isNotEmpty()
  val allPersonal =
      if (includePersonal || includeWishlist || hasNearby) guides.toExploreMonuments()
      else emptyList()
  val allWishes =
      if (includeWishlist || (hasNearby && wishlist.isNotEmpty()))
          wishlist.resolveExploreWishlistPins(allPersonal, friends, landmarks)
      else emptyList()
  val wishes = if (includeWishlist) allWishes else emptyList()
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
      if (hasNearby) landmarks.recommendations(guides, allPersonal, friends, allWishes)
      else emptyList()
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
