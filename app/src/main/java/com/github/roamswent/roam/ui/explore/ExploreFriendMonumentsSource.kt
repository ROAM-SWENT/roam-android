// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.explore

import android.util.Log
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEmpty
import kotlinx.coroutines.withContext

/**
 * Supplies the monuments friends share with the signed-in user, as Explore pins them.
 *
 * @property mapComputationContext Context in which guides are turned into pins; [ExploreViewModel]
 *   uses it for its own map computations too.
 */
internal class ExploreFriendMonumentsSource(
    private val friendRepository: FriendRepository,
    private val monumentSharingRepository: MonumentSharingRepository,
    private val publicProfileRepository: PublicProfileRepository,
    val mapComputationContext: CoroutineContext = EmptyCoroutineContext,
) {
  /**
   * Combines live shares for the current friends. A friend whose shares cannot be observed is left
   * out and makes the status [ExploreFriendsStatus.FAILED]; only a failure to load the friend list
   * is propagated to the collector.
   */
  fun observe(): Flow<ExploreFriendsState> = flow {
    val friendUids = friendRepository.getFriends().map { it.friendUid }.distinct()
    if (friendUids.isNotEmpty()) {
      emitAll(
          combine(friendUids.map(::observeFriendMonuments)) { friends ->
            ExploreFriendsState(
                friends =
                    friends.mapNotNull { it.getOrNull() }.filter { it.monuments.isNotEmpty() },
                status =
                    if (friends.any { it.isFailure }) ExploreFriendsStatus.FAILED
                    else ExploreFriendsStatus.LOADED,
            )
          }
      )
    } else emit(ExploreFriendsState(status = ExploreFriendsStatus.LOADED))
  }

  /** Observes one owner's guides and loads their profile after the first mappable share. */
  private fun observeFriendMonuments(ownerUid: String): Flow<Result<ExploreFriendMonuments>> =
      flow {
        var profile: PublicProfile? = null
        var profileLoaded = false
        monumentSharingRepository.observeSharedGuidesFrom(ownerUid).collect { guides ->
          val monuments = withContext(mapComputationContext) { guides.toExploreMonuments() }
          val directShareIds = mutableSetOf<String>()
          val scanDates = buildMap {
            for (guide in guides) {
              if (guide.location == null) continue
              guide.discoveryDate?.let { put(guide.id, it) }
              if (guide.shareSettings.audience == ShareAudience.SELECTED_FRIENDS)
                  directShareIds.add(guide.id)
            }
          }
          val snapshot =
              ExploreFriendMonuments(ownerUid, profile, monuments, scanDates, directShareIds)
          emit(Result.success(snapshot))
          if (!profileLoaded && monuments.isNotEmpty()) {
            profileLoaded = true
            profile = loadFriendProfile(ownerUid)
            emit(Result.success(snapshot.copy(profile = profile)))
          }
        }
      }
      .onEmpty { error("Shared guides completed without a snapshot") }
      .catch { exception ->
        if (exception is CancellationException) throw exception
        Log.w(TAG, "Failed to observe shared monuments from $ownerUid", exception)
        emit(Result.failure(exception))
      }

  private suspend fun loadFriendProfile(ownerUid: String): PublicProfile? =
      try {
        publicProfileRepository.getProfile(ownerUid)
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Log.w(TAG, "Failed to load Explore avatar for $ownerUid", exception)
        null
      }

  private companion object {
    const val TAG = "ExploreFriendMonuments"
  }
}
