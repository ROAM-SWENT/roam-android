// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.explore

import android.content.SharedPreferences
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.nearby.NearbyLandmark

/** Selects which source of monument pins Explore displays. */
enum class ExploreFilter {
  ALL,
  MINE,
  FRIENDS,
  NEARBY,
}

/** Stores the category and the last friend chosen, with null representing Everyone. */
data class ExploreFilterSelection(
    val category: ExploreFilter = ExploreFilter.ALL,
    val friendUid: String? = null,
)

/** Saves Explore selections independently for each signed-in account. */
internal class ExploreFilterPreferences(
    private val preferences: SharedPreferences,
    private val accountUid: String,
) {
  /** Restores a saved selection, including defaults for missing or obsolete values. */
  fun load(): ExploreFilterSelection =
      ExploreFilterSelection(
          ExploreFilter.entries.firstOrNull {
            it.name == preferences.getString("category_$accountUid", null)
          } ?: ExploreFilter.ALL,
          preferences.getString("friend_$accountUid", null),
      )

  /** Writes both selections together so they are restored as one preference. */
  fun save(selection: ExploreFilterSelection) {
    preferences
        .edit()
        .putString("category_$accountUid", selection.category.name)
        .putString("friend_$accountUid", selection.friendUid)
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
)

/** Applies category and friend selections without changing data subscriptions or map framing. */
internal fun filterExploreMap(
    selection: ExploreFilterSelection,
    guides: List<Guide>,
    friends: List<ExploreFriendMonuments>,
    nearby: NearbyLandmarksState,
    friendsStatus: ExploreFriendsStatus = ExploreFriendsStatus.LOADED,
): ExploreFilteredMap {
  val category = selection.category
  val effectiveFriend =
      selection.friendUid?.takeIf { uid ->
        friendsStatus != ExploreFriendsStatus.LOADED || friends.any { it.ownerUid == uid }
      }
  val visibleFriends =
      when (category) {
        ExploreFilter.ALL -> friends
        ExploreFilter.FRIENDS ->
            friends.filter { effectiveFriend == null || it.ownerUid == effectiveFriend }
        else -> emptyList()
      }
  val personal =
      if (category == ExploreFilter.ALL || category == ExploreFilter.MINE)
          guides.toExploreMonuments()
      else emptyList()
  val groups =
      if (visibleFriends.none { it.monuments.isNotEmpty() }) emptyList()
      else visibleFriends.groupMonumentPins(personal).filter { it.sharedPins.isNotEmpty() }
  val stackedPersonalIds =
      groups
          .flatMap { it.pins.filterIsInstance<ExplorePersonalPin>() }
          .mapTo(hashSetOf()) { it.monument.guideId }
  val showSummary = category == ExploreFilter.FRIENDS
  val recommendations =
      if (category == ExploreFilter.ALL || category == ExploreFilter.NEARBY) {
        val collectedIds = guides.mapNotNull { it.wikidataId }.toSet()
        nearby.shownLandmarks().map { ExploreNearbyEntry(it, it.id in collectedIds) }
      } else emptyList()
  return ExploreFilteredMap(
      selection = selection.copy(friendUid = effectiveFriend),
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
  )
}

/** Returns the last successful payload, including after a failed refresh. */
private fun NearbyLandmarksState.shownLandmarks(): List<NearbyLandmark> =
    when (this) {
      is NearbyLandmarksState.Loaded -> landmarks
      is NearbyLandmarksState.Failed -> landmarks
      else -> emptyList()
    }
