// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.wishlist

import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** A friend and their public profile, which is null when it cannot be loaded. */
internal data class FriendProfile(
    val uid: String,
    val profile: PublicProfile?,
    val ids: Set<String> = emptySet(),
)

/** A monument name a friend exposes, with the id of the document behind it when there is one. */
internal data class FriendMonumentRef(val name: String, val id: String? = null)

/**
 * Groups the monument names that accepted friends expose (shared guides, wishlist entries, ...) by
 * normalized name, so each source only decides where the names come from.
 */
internal class FriendMonumentAggregator(
    private val friendRepository: FriendRepository,
    private val publicProfileRepository: PublicProfileRepository,
) {
  /**
   * Emits the grouped monuments whenever the names of any friend change, or an empty list when
   * there are no friends. A friend whose names cannot be observed counts as having none, and a
   * failing profile counts as missing; only a failure to load the friend list or to start observing
   * the names of a friend is propagated to the collector. Profiles are loaded once per friend, only
   * when that friend has a named monument.
   *
   * @param namesOf Observes the monuments of the friend with the given UID.
   * @param build Builds a result from the normalized key, the display name as first seen and the
   *   friends who have it, ordered by UID.
   */
  fun <T> observe(
      namesOf: (String) -> Flow<List<FriendMonumentRef>>,
      build: (key: String, displayName: String, friends: List<FriendProfile>) -> T,
  ): Flow<List<T>> = flow {
    val friendUids = friendRepository.getFriends().map { it.friendUid }.distinct().sorted()
    if (friendUids.isEmpty()) {
      emit(emptyList())
      return@flow
    }
    val perFriendNames = friendUids.map { uid -> namesOf(uid).catch { emit(emptyList()) } }
    emitAll(
        combine(perFriendNames) { namesByFriend ->
          val groups = linkedMapOf<String, Pair<String, MutableMap<String, MutableSet<String>>>>()
          namesByFriend.forEachIndexed { index, refs ->
            val uid = friendUids[index]
            for (ref in refs) {
              val name = ref.name.collapse()
              if (name.isEmpty()) continue
              val ids =
                  groups
                      .getOrPut(normalizeSharedMonumentName(name)) { name to linkedMapOf() }
                      .second
                      .getOrPut(uid) { linkedSetOf() }
              ref.id?.let(ids::add)
            }
          }
          groups.map { (key, entry) ->
            val (displayName, idsByUid) = entry
            build(
                key,
                displayName,
                idsByUid.map { (uid, ids) -> FriendProfile(uid, profileOrNull(uid), ids) },
            )
          }
        }
    )
  }
      .distinctUntilChanged()

  // Kept across observations so reopening the wishlist does not reload every profile.
  private val profiles = mutableMapOf<String, PublicProfile?>()

  private suspend fun profileOrNull(uid: String): PublicProfile? =
      if (uid in profiles) profiles[uid]
      else
          try {
            publicProfileRepository.getProfile(uid).also { profiles[uid] = it }
          } catch (exception: CancellationException) {
            throw exception
          } catch (_: Exception) {
            null
          }

  private fun String.collapse(): String = trim().replace(WHITESPACE, " ")

  private companion object {
    val WHITESPACE = Regex("\\s+")
  }
}
