// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.wishlist

import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.monument.WikidataId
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

/**
 * A monument name a friend exposes, with the id of the document behind it and the monument's
 * Wikidata QID when there are some.
 */
internal data class FriendMonumentRef(
    val name: String,
    val id: String? = null,
    val wikidataId: String? = null,
)

/**
 * Groups the monument names that accepted friends expose (shared guides, wishlist entries, ...) by
 * Wikidata QID, or by normalized name for those without one. A name without QID joins the QID group
 * of the same name when that name belongs to exactly one QID, so legacy entries are not lost. So
 * each source only decides where the names come from.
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
   * @param build Builds a result from the key (QID or normalized name), the display name as first
   *   seen, the QID when there is one and the friends who have it, ordered by UID.
   */
  fun <T> observe(
      namesOf: (String) -> Flow<List<FriendMonumentRef>>,
      build:
          (
              key: String,
              displayName: String,
              wikidataId: String?,
              friends: List<FriendProfile>,
          ) -> T,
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
          val qidsByName = qidsByName(namesByFriend.asList().flatten())
          namesByFriend.forEachIndexed { index, refs ->
            val uid = friendUids[index]
            for (ref in refs) {
              val name = ref.name.collapse()
              if (name.isEmpty()) continue
              val normalized = normalizeSharedMonumentName(name)
              val groupKey = ref.wikidataId ?: qidsByName[normalized] ?: normalized
              val ids =
                  groups
                      .getOrPut(groupKey) { name to linkedMapOf() }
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
                key.takeIf(WikidataId::isValid),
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

  /** Maps a normalized name to its QID when every QID-backed ref with that name shares one. */
  private fun qidsByName(refs: List<FriendMonumentRef>): Map<String, String> =
      refs
          .filter { it.wikidataId != null && it.name.isNotBlank() }
          .groupBy({ normalizeSharedMonumentName(it.name) }, { checkNotNull(it.wikidataId) })
          .mapValues { it.value.distinct() }
          .filterValues { it.size == 1 }
          .mapValues { it.value.single() }

  private fun String.collapse(): String = trim().replace(WHITESPACE, " ")

  private companion object {
    val WHITESPACE = Regex("\\s+")
  }
}
