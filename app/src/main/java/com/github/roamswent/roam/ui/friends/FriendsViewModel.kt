// Co-authored-by: Codex <codex@openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.ui.friends

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.achievement.AchievementDefinition
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.PendingAchievementEvaluationStore
import com.github.roamswent.roam.model.achievement.evaluateSafely
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.leaderboard.LeaderboardEntry
import com.github.roamswent.roam.model.leaderboard.LeaderboardRepository
import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.network.ServerWriteResult
import com.github.roamswent.roam.model.network.runServerWrite
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FriendUser(
    val id: String,
    val username: String,
    val avatarBytes: ByteArray? = null,
)

data class FriendRequest(
    val user: FriendUser,
    val requestedAtMillis: Long = 0L,
    val id: String = "",
)

data class FriendSearchResult(
    val user: FriendUser,
    val outgoingRequestId: String? = null,
    val incomingRequestId: String? = null,
    val isFriend: Boolean = false,
)

/**
 * State of the Friends screen.
 *
 * @property leaderboard The signed-in user and their friends, in the order and with the ranks given
 *   by [LeaderboardRepository.getFriendsLeaderboard]. Kept from the last successful load when a
 *   later load fails.
 * @property leaderboardError Failure of the last leaderboard load, separate from [error] so that
 *   friends and requests stay usable; cleared by the next successful load.
 * @property isLeaderboardLoading Whether a leaderboard load is in progress. Independent of
 *   [isLoading]: friends and requests are published without waiting for the leaderboard.
 * @property hasLoadedLeaderboard Whether a leaderboard load has finished, successfully or not. It
 *   stays `false` until the Leaderboard segment is first shown, as the leaderboard is only loaded
 *   on demand.
 * @property isRefreshing Whether the friends load in progress was started by [refresh], as opposed
 *   to the load on arrival.
 * @property isLeaderboardRefreshing Whether the leaderboard load in progress was started by
 *   [refresh], as opposed to the one run when the leaderboard is shown or after a friend change.
 * @property blockedUsers Users blocked by the signed-in user, who can be unblocked. A blocked user
 *   whose profile cannot be loaded is shown with their UID as username.
 * @property blockedUids Raw UIDs blocked by the signed-in user, used to filter search results.
 * @property message String resource of the confirmation of the last successful change, such as a
 *   sent request, until [FriendsViewModel.clearMessage].
 * @property showOfflineDialog Whether a change was refused because the device is offline, until
 *   [FriendsViewModel.dismissOfflineDialog].
 * @property currentUserUid UID of the signed-in user, used to highlight their leaderboard entry.
 * @property newlyUnlockedAchievements Achievements newly unlocked after accepting a friend request.
 * @property achievementError Failure from the most recent non-blocking achievement evaluation, or
 *   `null`.
 */
data class FriendsUiState(
    val friends: List<FriendUser> = emptyList(),
    val blockedUsers: List<FriendUser> = emptyList(),
    val blockedUids: Set<String> = emptySet(),
    val incomingRequests: List<FriendRequest> = emptyList(),
    val outgoingRequests: List<FriendRequest> = emptyList(),
    val searchResults: List<FriendSearchResult> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasLoaded: Boolean = false,
    val isSearching: Boolean = false,
    val isMutating: Boolean = false,
    val error: Exception? = null,
    @param:StringRes val message: Int? = null,
    val leaderboard: List<LeaderboardEntry> = emptyList(),
    val leaderboardError: Exception? = null,
    val isLeaderboardLoading: Boolean = false,
    val isLeaderboardRefreshing: Boolean = false,
    val hasLoadedLeaderboard: Boolean = false,
    val currentUserUid: String? = null,
    val newlyUnlockedAchievements: List<AchievementDefinition> = emptyList(),
    val achievementError: Exception? = null,
    val showOfflineDialog: Boolean = false,
)

/**
 * Coordinates friends, public-profile and leaderboard repositories for the Friends screen.
 *
 * The leaderboard is loaded on demand, only while the Leaderboard segment is shown, as reported by
 * [setLeaderboardVisible]:
 * - [loadFriends] loads friends and requests only.
 * - Each time the leaderboard goes from hidden to shown it is reloaded, as counts can change
 *   outside this screen, such as after a verified scan. Staying shown loads nothing more, and a
 *   load still running when it is shown again is kept unless a friend changed since it started.
 * - [refresh] reloads what is shown: the friend lists, or the leaderboard alone.
 * - Accepting or removing a friend reloads the leaderboard at once if it is shown, otherwise marks
 *   it stale. Other requests do not change who is on it.
 *
 * The leaderboard loads in its own job: friends, requests and their errors are published as soon as
 * they are ready, whatever the leaderboard is doing. A newer load cancels a pending one, so an
 * older result never overwrites a newer one.
 */
class FriendsViewModel(
    private val friendRepository: FriendRepository,
    private val publicProfileRepository: PublicProfileRepository,
    private val leaderboardRepository: LeaderboardRepository,
    private val achievementEvaluator: AchievementEvaluator? = null,
    private val pendingAchievementEvaluationStore: PendingAchievementEvaluationStore? = null,
    private val networkStatus: NetworkStatus = NetworkStatus.AlwaysOnline,
    private val cacheClockMillis: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
) : ViewModel() {
  private val _uiState = MutableStateFlow(FriendsUiState())
  val uiState: StateFlow<FriendsUiState> = _uiState.asStateFlow()

  private var selfUid: String? = null
  private var searchJob: Job? = null
  private var loadJob: Job? = null
  private var leaderboardJob: Job? = null
  private var isLeaderboardVisible = false
  // Cleared when a load starts and set by a later friend change or a failure, so a load still
  // running is only kept when shown again if its result will be up to date.
  private var isLeaderboardStale = true
  private val profileCache = mutableMapOf<String, CachedProfile>()

  fun loadFriends() {
    startLoading(forceRefresh = false)
    if (pendingAchievementEvaluationStore?.isPending() == true) {
      launchAchievementEvaluation()
    }
  }

  /** Reloads what is shown: the leaderboard alone while it is visible, otherwise the friends. */
  fun refresh() {
    if (_uiState.value.isMutating) return
    if (isLeaderboardVisible) startLeaderboardLoad(isRefresh = true)
    else startLoading(forceRefresh = true)
  }

  /**
   * Called by the screen when the Leaderboard segment is shown or hidden, including when the screen
   * leaves the composition. Going from hidden to shown reloads the leaderboard, so changes made
   * while it was hidden, such as a newly verified monument, are shown. A repeated call while it
   * stays shown does nothing, and neither does showing it during a load that is still up to date.
   */
  fun setLeaderboardVisible(visible: Boolean) {
    val becameVisible = visible && !isLeaderboardVisible
    isLeaderboardVisible = visible
    if (!becameVisible) return
    if (leaderboardJob?.isActive == true && !isLeaderboardStale) return
    startLeaderboardLoad()
  }

  private fun startLoading(forceRefresh: Boolean) {
    if (loadJob?.isActive == true || _uiState.value.isLoading) return
    if (forceRefresh) profileCache.clear()
    _uiState.update { it.copy(isLoading = true, isRefreshing = forceRefresh, error = null) }
    loadJob = viewModelScope.launch { refreshFriendLists() }
  }

  /**
   * Cancels the previous search and debounces lookup of the trimmed [prefix]. A blank prefix clears
   * the results immediately.
   */
  fun searchUsers(prefix: String) {
    searchJob?.cancel()
    if (prefix.isBlank()) {
      _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
      return
    }

    _uiState.update { it.copy(isSearching = true, error = null) }
    searchJob = viewModelScope.launch {
      delay(SEARCH_DEBOUNCE_MILLIS)
      try {
        val profiles = publicProfileRepository.searchProfiles(prefix.trim())
        val state = _uiState.value
        val friendIds = state.friends.mapTo(mutableSetOf(), FriendUser::id)
        val blockedIds = state.blockedUids
        val outgoingByUid = state.outgoingRequests.associateBy { it.user.id }
        val incomingByUid = state.incomingRequests.associateBy { it.user.id }
        _uiState.update {
          it.copy(
              searchResults =
                  profiles
                      .filterNot { profile -> profile.uid == selfUid || profile.uid in blockedIds }
                      .map { profile ->
                        FriendSearchResult(
                            user = FriendUser(profile.uid, profile.username, profile.avatarBytes),
                            outgoingRequestId = outgoingByUid[profile.uid]?.id,
                            incomingRequestId = incomingByUid[profile.uid]?.id,
                            isFriend = profile.uid in friendIds,
                        )
                      },
              isSearching = false,
          )
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update {
          it.copy(isSearching = false, searchResults = emptyList(), error = exception)
        }
      }
    }
  }

  fun sendRequest(user: FriendUser) {
    mutate(R.string.friends_request_sent, changesFriends = false) {
      friendRepository.sendFriendRequest(user.id)
    }
  }

  fun acceptRequest(request: FriendRequest) {
    mutate(R.string.friends_request_accepted, changesFriends = true) {
      friendRepository.acceptFriendRequest(request.id)
      launchAchievementEvaluation()
    }
  }

  fun rejectRequest(request: FriendRequest) {
    mutate(R.string.friends_request_declined, changesFriends = false) {
      friendRepository.rejectFriendRequest(request.id)
    }
  }

  fun cancelRequest(request: FriendRequest) {
    mutate(R.string.friends_request_cancelled, changesFriends = false) {
      friendRepository.cancelFriendRequest(request.id)
    }
  }

  fun removeFriend(friend: FriendUser) {
    mutate(R.string.friends_friend_removed, changesFriends = true) {
      friendRepository.removeFriend(friend.id)
    }
  }

  /** Blocks [user], which removes any friendship and follow and hides them from the lists. */
  fun blockUser(user: FriendUser) {
    mutate(R.string.friends_user_blocked, changesFriends = true) {
      friendRepository.blockUser(user.id)
    }
  }

  /** Removes [user] from the blocklist. */
  fun unblockUser(user: FriendUser) {
    mutate(R.string.friends_user_unblocked, changesFriends = false) {
      friendRepository.unblockUser(user.id)
    }
  }

  fun clearMessage() {
    _uiState.update { it.copy(message = null) }
  }

  fun clearError() {
    _uiState.update { it.copy(error = null) }
  }

  /** Closes the dialog shown when a change was refused offline. */
  fun dismissOfflineDialog() {
    _uiState.update { it.copy(showOfflineDialog = false) }
  }

  /**
   * Clears [FriendsUiState.achievementError] once the UI has shown it, keeping
   * [FriendsUiState.newlyUnlockedAchievements].
   */
  fun clearAchievementError() {
    _uiState.update { it.copy(achievementError = null) }
  }

  /**
   * Clears [FriendsUiState.newlyUnlockedAchievements] and [FriendsUiState.achievementError] once
   * handled by the UI.
   */
  fun clearAchievementFeedback() {
    _uiState.update { it.copy(newlyUnlockedAchievements = emptyList(), achievementError = null) }
  }

  private fun launchAchievementEvaluation() {
    viewModelScope.launch { evaluateAchievements() }
  }

  private suspend fun evaluateAchievements() {
    achievementEvaluator.evaluateSafely(
        onStart = { _uiState.update { it.copy(achievementError = null) } },
        onUnlocked = { unlocked ->
          _uiState.update { state ->
            state.copy(
                newlyUnlockedAchievements =
                    (state.newlyUnlockedAchievements + unlocked).distinctBy { it.id }
            )
          }
        },
        onError = { exception -> _uiState.update { it.copy(achievementError = exception) } },
        onSuccess = { pendingAchievementEvaluationStore?.clearPending() },
    )
  }

  /**
   * Runs [operation], then reloads the friend lists. When [changesFriends], who is on the
   * leaderboard changed: it is reloaded if shown, otherwise marked stale so that a load still
   * running is not kept on its next showing.
   *
   * Offline, [operation] does not run and [FriendsUiState.showOfflineDialog] is set. A change the
   * server does not confirm in time is shown as made, with a message that it is sent once back
   * online instead of [message].
   */
  private fun mutate(
      @StringRes message: Int,
      changesFriends: Boolean,
      operation: suspend () -> Unit,
  ) {
    if (_uiState.value.isMutating) return
    _uiState.update { it.copy(isMutating = true, error = null, message = null) }
    viewModelScope.launch {
      try {
        when (val result = networkStatus.runServerWrite(operation)) {
          is ServerWriteResult.Done -> afterChange(changesFriends, message)
          ServerWriteResult.NotConfirmed ->
              afterChange(changesFriends, R.string.offline_change_pending)
          ServerWriteResult.Offline -> _uiState.update { it.copy(showOfflineDialog = true) }
          is ServerWriteResult.Failed -> _uiState.update { it.copy(error = result.error) }
        }
      } finally {
        _uiState.update { it.copy(isMutating = false) }
      }
    }
  }

  /** Reloads what a change affects, then shows [message] unless the reload failed. */
  private suspend fun afterChange(changesFriends: Boolean, @StringRes message: Int) {
    if (changesFriends) {
      if (isLeaderboardVisible) startLeaderboardLoad() else isLeaderboardStale = true
    }
    refreshFriendLists()
    if (_uiState.value.error == null) {
      _uiState.update { it.copy(message = message) }
    }
  }

  /**
   * Loads the leaderboard in its own job, replacing any pending load. A failure keeps the previous
   * entries, is exposed as [FriendsUiState.leaderboardError] and leaves the leaderboard stale; it
   * is retried on its next showing like any other. A cancelled load changes nothing.
   */
  private fun startLeaderboardLoad(isRefresh: Boolean = false) {
    leaderboardJob?.cancel()
    isLeaderboardStale = false
    _uiState.update { it.copy(isLeaderboardLoading = true, isLeaderboardRefreshing = isRefresh) }
    leaderboardJob = viewModelScope.launch {
      try {
        val entries = leaderboardRepository.getFriendsLeaderboard()
        _uiState.update {
          it.copy(
              leaderboard = entries,
              leaderboardError = null,
              isLeaderboardLoading = false,
              isLeaderboardRefreshing = false,
              hasLoadedLeaderboard = true,
          )
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        isLeaderboardStale = true
        _uiState.update {
          it.copy(
              leaderboardError = exception,
              isLeaderboardLoading = false,
              isLeaderboardRefreshing = false,
              hasLoadedLeaderboard = true,
          )
        }
      }
    }
  }

  private suspend fun refreshFriendLists() {
    try {
      val currentProfile = publicProfileRepository.getCurrentProfile()
      selfUid = currentProfile?.uid
      val (friendships, allIncoming, outgoing, blockedUids) =
          kotlinx.coroutines.coroutineScope {
            val friendsDeferred = async { friendRepository.getFriends() }
            val incomingDeferred = async { friendRepository.getIncomingRequests() }
            val outgoingDeferred = async { friendRepository.getOutgoingRequests() }
            val blockedDeferred = async { friendRepository.getBlockedUids() }
            Lists(
                friendsDeferred.await(),
                incomingDeferred.await(),
                outgoingDeferred.await(),
                blockedDeferred.await(),
            )
          }
      val incoming = allIncoming.filterNot { it.requesterUid in blockedUids }
      val uids =
          (friendships.map { it.friendUid } +
                  blockedUids +
                  incoming.map { it.requesterUid } +
                  outgoing.map { it.recipientUid })
              .distinct()
      profileCache.keys.retainAll(uids.toSet())
      val cacheTimestamp = cacheClockMillis()
      val usersByUid =
          kotlinx.coroutines.coroutineScope {
            uids
                .map { uid ->
                  async {
                    val profile = getCachedProfile(uid, cacheTimestamp)
                    uid to
                        FriendUser(
                            uid,
                            profile?.username ?: uid,
                            profile?.avatarBytes,
                        )
                  }
                }
                .map { it.await() }
                .toMap()
          }

      val mappedBlocked = blockedUids.sorted().map { usersByUid[it] ?: FriendUser(it, it) }
      val mappedFriends = friendships.mapNotNull { usersByUid[it.friendUid] }
      val mappedIncoming = incoming.mapNotNull { request ->
        usersByUid[request.requesterUid]?.let { user ->
          FriendRequest(user = user, id = request.id)
        }
      }
      val mappedOutgoing = outgoing.mapNotNull { request ->
        usersByUid[request.recipientUid]?.let { user ->
          FriendRequest(user = user, id = request.id)
        }
      }
      _uiState.update { current ->
        val friendIds = mappedFriends.mapTo(mutableSetOf(), FriendUser::id)
        val outgoingByUid = mappedOutgoing.associateBy { it.user.id }
        val incomingByUid = mappedIncoming.associateBy { it.user.id }
        current.copy(
            friends = mappedFriends,
            blockedUsers = mappedBlocked,
            blockedUids = blockedUids,
            incomingRequests = mappedIncoming,
            outgoingRequests = mappedOutgoing,
            searchResults =
                current.searchResults
                    .filterNot { it.user.id in blockedUids }
                    .map { result ->
                      result.copy(
                          outgoingRequestId = outgoingByUid[result.user.id]?.id,
                          incomingRequestId = incomingByUid[result.user.id]?.id,
                          isFriend = result.user.id in friendIds,
                      )
                    },
            isLoading = false,
            isRefreshing = false,
            hasLoaded = true,
            error = null,
            currentUserUid = selfUid,
        )
      }
    } catch (exception: CancellationException) {
      throw exception
    } catch (exception: Exception) {
      _uiState.update {
        it.copy(
            isLoading = false,
            isRefreshing = false,
            hasLoaded = true,
            error = exception,
            currentUserUid = selfUid,
        )
      }
    }
  }

  private suspend fun getCachedProfile(uid: String, nowMillis: Long): PublicProfile? {
    val cached = profileCache[uid]
    if (cached != null && nowMillis - cached.cachedAtMillis < PROFILE_CACHE_TTL_MILLIS) {
      return cached.profile
    }

    return publicProfileRepository.getProfile(uid).also { profile ->
      profileCache[uid] = CachedProfile(profile, nowMillis)
    }
  }

  private data class Lists(
      val friendships: List<com.github.roamswent.roam.model.friend.Friendship>,
      val incoming: List<com.github.roamswent.roam.model.friend.FriendRequest>,
      val outgoing: List<com.github.roamswent.roam.model.friend.FriendRequest>,
      val blockedUids: Set<String>,
  )

  private data class CachedProfile(
      val profile: PublicProfile?,
      val cachedAtMillis: Long,
  )

  private companion object {
    const val SEARCH_DEBOUNCE_MILLIS = 300L
    const val PROFILE_CACHE_TTL_MILLIS = 5 * 60 * 1000L
    const val NANOS_PER_MILLI = 1_000_000L
  }
}
