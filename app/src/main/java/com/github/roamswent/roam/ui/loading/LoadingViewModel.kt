// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.loading

import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.achievement.AchievementDefinition
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.evaluateSafely
import com.github.roamswent.roam.model.ai.BlockedException
import com.github.roamswent.roam.model.ai.ConfigurationException
import com.github.roamswent.roam.model.ai.DiscoveryRequest
import com.github.roamswent.roam.model.ai.ImagePayload
import com.github.roamswent.roam.model.ai.MonumentGuide
import com.github.roamswent.roam.model.ai.MonumentGuideRepository
import com.github.roamswent.roam.model.ai.MonumentNotIdentifiedException
import com.github.roamswent.roam.model.ai.NetworkUnavailableException
import com.github.roamswent.roam.model.ai.ParseException
import com.github.roamswent.roam.model.ai.RejectedImageException
import com.github.roamswent.roam.model.ai.TransientException
import com.github.roamswent.roam.model.ai.UserPreferences
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.model.guide.SharingEligibility
import com.github.roamswent.roam.model.guide.toSavedGuide
import com.github.roamswent.roam.model.interests.UserInterestsRepository
import com.github.roamswent.roam.model.leaderboard.LeaderboardEntry
import com.github.roamswent.roam.model.leaderboard.LeaderboardRepository
import com.github.roamswent.roam.model.leaderboard.MonumentKey
import com.github.roamswent.roam.model.leaderboard.VerifiedMonumentResult
import com.github.roamswent.roam.model.leaderboard.projectLeaderboard
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.ProximityPolicy
import com.github.roamswent.roam.model.location.ProximityResult
import com.github.roamswent.roam.model.wishlist.WishlistScanCleaner
import com.github.roamswent.roam.model.xp.LeaderboardMove
import com.github.roamswent.roam.model.xp.LevelCalculator
import com.github.roamswent.roam.model.xp.ScanReward
import com.github.roamswent.roam.model.xp.XpRepository
import com.github.roamswent.roam.model.xp.XpRewards
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

sealed interface LoadingUiState {
  data object Loading : LoadingUiState

  data class Error(@StringRes val messageResId: Int) : LoadingUiState
}

/**
 * Explore opt-in for the guide saved by the last discovery, offered only when the observed
 * [scanLocation] is near the monument. [savedLocation] is the location requested for the saved
 * guide (`null` keeps it off Explore); it is rolled back to the last confirmed value if the update
 * fails, with [error]. The pin is always the observed position, never the monument's own one.
 */
data class ExploreOptInUiState(
    val scanLocation: Coordinates,
    val savedLocation: Coordinates? = null,
    val error: Exception? = null,
) {
  val isShownInExplore: Boolean
    get() = savedLocation != null
}

/** Why the saved guide cannot be put on Explore, explained in place of the Explore switch. */
enum class ExploreUnavailableReason {
  /**
   * No observed position: for a camera scan, location permission denied, GPS off, or no fix in
   * time; for a gallery photo, no usable GPS in its metadata.
   */
  NO_OBSERVED_LOCATION,

  /** The AI gave no trustworthy position for the monument. */
  NO_MONUMENT_LOCATION,

  /** The observed position is farther than [ProximityPolicy.MAX_DISTANCE_METERS] from it. */
  TOO_FAR,
}

/** Whether a scan reward is shown before the guide, see [LoadingViewModel.scanReward]. */
sealed interface ScanRewardState {
  /** The reward is still being worked out; the guide waits for it. */
  data object Pending : ScanRewardState

  /** Nothing to celebrate, or already seen: the guide is shown. */
  data object None : ScanRewardState

  /** The scan earned [reward], celebrated before the guide. */
  data class Ready(val reward: ScanReward) : ScanRewardState
}

sealed interface LoadingNavigationEvent {
  data class NavigateToMonumentDetail(val guide: MonumentGuide, val imageUri: String) :
      LoadingNavigationEvent

  data object NavigateHome : LoadingNavigationEvent
}

/**
 * Runs the discovery for [imageUri]. Every successful discovery is also saved to
 * [savedGuideRepository] under an id from [newGuideId], with the photo the pipeline sent to the AI
 * and [clock] as discovery date. It is saved without location, so it is not on Explore until the
 * user opts in with [setShownInExplore]. It can also be added to favourites with [toggleFavorite].
 *
 * Once the save succeeds, a verified visit, one whose observed position is near the monument's own,
 * is recorded in [leaderboardRepository], which counts each monument only once.
 *
 * With an [xpRepository], the XP and the friends leaderboard are read when the discovery starts,
 * and once the save, the verified visit and the achievements are known, [scanReward] says what the
 * scan earned, as the Cloud Functions will award it. [currentUserUid] finds the user on the
 * leaderboard.
 */
class LoadingViewModel(
    private val repository: MonumentGuideRepository,
    private val readImage: suspend (Uri) -> ImagePayload,
    private val imageUri: Uri,
    private val language: String,
    private val userInterestsRepository: UserInterestsRepository,
    private val savedGuideRepository: SavedGuideRepository,
    private val leaderboardRepository: LeaderboardRepository,
    private val sharingRepository: MonumentSharingRepository? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newGuideId: () -> String = { UUID.randomUUID().toString() },
    private val achievementEvaluator: AchievementEvaluator? = null,
    private val wishlistScanCleaner: WishlistScanCleaner? = null,
    private val xpRepository: XpRepository? = null,
    private val currentUserUid: suspend () -> String? = { null },
) : ViewModel() {
  private val _showLoading = MutableStateFlow(false)
  val showLoading: StateFlow<Boolean> = _showLoading.asStateFlow()

  private val _showInterestsPrompt = MutableStateFlow(false)
  val showInterestsPrompt: StateFlow<Boolean> = _showInterestsPrompt.asStateFlow()

  private val _discoveredGuide = MutableStateFlow<MonumentGuide?>(null)
  val discoveredGuide: StateFlow<MonumentGuide?> = _discoveredGuide.asStateFlow()

  private val _saveError = MutableStateFlow<Exception?>(null)
  /** Failure from the most recent attempt to save a discovered guide to the collection. */
  val saveError: StateFlow<Exception?> = _saveError.asStateFlow()

  private val _showSaveError = MutableStateFlow(false)
  /**
   * Whether the user still has to be told that the guide was not saved. Unlike [saveError], which
   * keeps the favourite heart hidden, this is cleared by [clearSaveErrorMessage] once shown.
   */
  val showSaveError: StateFlow<Boolean> = _showSaveError.asStateFlow()

  private val _verifiedMonumentError = MutableStateFlow<Exception?>(null)
  /**
   * Failure from recording the verified visit of the saved guide on the leaderboard, or `null`. The
   * guide stays saved and the rest of the screen is unaffected; the UI tells the user, then calls
   * [clearVerifiedMonumentError].
   */
  val verifiedMonumentError: StateFlow<Exception?> = _verifiedMonumentError.asStateFlow()

  private val _isFavorite = MutableStateFlow(false)
  /** Whether the guide saved from this discovery is a favourite, updated optimistically. */
  val isFavorite: StateFlow<Boolean> = _isFavorite.asStateFlow()

  private val _favoriteError = MutableStateFlow<Exception?>(null)
  /** Failure from the latest favourite change, cleared by [clearFavoriteError]. */
  val favoriteError: StateFlow<Exception?> = _favoriteError.asStateFlow()

  private val _exploreOptIn = MutableStateFlow<ExploreOptInUiState?>(null)
  /** Explore opt-in of the saved guide, or `null` when it is not offered. */
  val exploreOptIn: StateFlow<ExploreOptInUiState?> = _exploreOptIn.asStateFlow()

  private val _exploreUnavailableReason = MutableStateFlow<ExploreUnavailableReason?>(null)
  /**
   * Why Explore is not offered for the saved guide, or `null`. At most one of this and
   * [exploreOptIn] is set at any time.
   */
  val exploreUnavailableReason: StateFlow<ExploreUnavailableReason?> =
      _exploreUnavailableReason.asStateFlow()

  private val _shareSettings = MutableStateFlow(MonumentShareSettings())
  /** Sharing settings for the guide generated by the current discovery. */
  val shareSettings: StateFlow<MonumentShareSettings> = _shareSettings.asStateFlow()

  private val _sharingEligibility = MutableStateFlow(SharingEligibility.UNKNOWN)
  /** Sharing eligibility for the guide generated by the current discovery. */
  val sharingEligibility: StateFlow<SharingEligibility> = _sharingEligibility.asStateFlow()

  private val _sharingError = MutableStateFlow<Exception?>(null)
  /** Failure from the latest sharing update. */
  val sharingError: StateFlow<Exception?> = _sharingError.asStateFlow()

  private val _isSharing = MutableStateFlow(false)
  /** Whether a sharing update is currently being sent. */
  val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

  private val _savedGuideId = MutableStateFlow<String?>(null)
  /** ID of the guide saved from this discovery, or null while there is none to update. */
  val savedGuideId: StateFlow<String?> = _savedGuideId.asStateFlow()

  private val _newlyUnlockedAchievements =
      MutableStateFlow<List<AchievementDefinition>>(emptyList())
  /** Achievements newly unlocked during this discovery or sharing session. */
  val newlyUnlockedAchievements: StateFlow<List<AchievementDefinition>> =
      _newlyUnlockedAchievements.asStateFlow()

  private val _achievementError = MutableStateFlow<Exception?>(null)
  /** Failure from the most recent non-blocking achievement evaluation, or `null`. */
  val achievementError: StateFlow<Exception?> = _achievementError.asStateFlow()

  private val _scanReward = MutableStateFlow<ScanRewardState>(ScanRewardState.None)
  /**
   * The reward of the latest discovery: [ScanRewardState.Pending] from the moment it is saved until
   * its reward is known, for at most [REWARD_TIMEOUT_MILLIS], then [ScanRewardState.Ready] or
   * [ScanRewardState.None]. Without an [xpRepository] it is always [ScanRewardState.None].
   */
  val scanReward: StateFlow<ScanRewardState> = _scanReward.asStateFlow()

  private val _rewardUnavailable = MutableStateFlow(false)
  /**
   * Whether the reward of the latest scan could not be computed, because it took longer than
   * [REWARD_TIMEOUT_MILLIS] or the XP before the scan could not be read. The guide then says so
   * rather than leaving the user to find XP they cannot explain. Cleared by
   * [clearRewardUnavailable].
   */
  val rewardUnavailable: StateFlow<Boolean> = _rewardUnavailable.asStateFlow()

  /** XP and leaderboard read when the latest discovery started, before it could earn anything. */
  private var rewardSnapshot: Deferred<RewardSnapshot>? = null
  private var rewardTimeoutJob: Job? = null
  /** Identifies the latest reward wait, so a slower earlier scan cannot end the current one. */
  private var rewardWaitId = 0

  private var activeGuideId: String? = null
  /** Favourite value the repository last confirmed, restored when the latest write fails. */
  private var confirmedFavorite = false
  /** Increases with every favourite request so only the latest one may roll back or report. */
  private var lastFavoriteRequest = 0L
  private var confirmedLocation: Coordinates? = null
  private var lastLocationRequest = 0L
  /**
   * Request that set [confirmedLocation]; an older request finishing later must not override it.
   */
  private var confirmedLocationRequest = 0L
  /**
   * Whether the latest request failed, so the switch shows [confirmedLocation]. An older request
   * still in flight can then succeed and become the stored value, which the switch must follow.
   */
  private var latestLocationRequestFailed = false

  /** Updates sharing for the guide generated by this discovery. */
  fun setShareAudience(audience: ShareAudience, friendUids: Set<String> = emptySet()) {
    val guideId = activeGuideId ?: return
    val sharing = sharingRepository ?: return
    if (_sharingEligibility.value == SharingEligibility.TOO_FAR) return
    val previous = _shareSettings.value
    val requested =
        previous.copy(
            audience = audience,
            sharedWithUids =
                if (audience == ShareAudience.SELECTED_FRIENDS) friendUids else emptySet(),
        )
    _shareSettings.value = requested
    _sharingError.value = null
    _isSharing.value = true
    viewModelScope.launch {
      try {
        sharing.setShareAudience(guideId, audience, friendUids)
        if (audience != ShareAudience.NONE) {
          launchAchievementEvaluation()
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        if (activeGuideId == guideId) {
          _shareSettings.value = previous
          _sharingError.value = exception
        }
      } finally {
        if (activeGuideId == guideId) {
          _isSharing.value = false
        }
      }
    }
  }

  /** Clears the latest sharing error after it has been displayed. */
  fun clearSharingError() {
    _sharingError.value = null
  }

  /** Clears [achievementError] once the UI has shown it, keeping [newlyUnlockedAchievements]. */
  fun clearAchievementError() {
    _achievementError.value = null
  }

  /** Clears [verifiedMonumentError] once the UI has shown it. */
  fun clearVerifiedMonumentError() {
    _verifiedMonumentError.value = null
  }

  /** Clears [newlyUnlockedAchievements] and [achievementError] once handled by the UI. */
  fun clearAchievementFeedback() {
    _newlyUnlockedAchievements.value = emptyList()
    _achievementError.value = null
  }

  private val _uiState = MutableStateFlow<LoadingUiState>(LoadingUiState.Loading)
  val uiState: StateFlow<LoadingUiState> = _uiState.asStateFlow()

  private val _navigationEvents = Channel<LoadingNavigationEvent>(Channel.BUFFERED)
  val navigationEvents: Flow<LoadingNavigationEvent> = _navigationEvents.receiveAsFlow()
  private val navigationClaimed = AtomicBoolean(false)
  private var discoveryStarted = false
  private var navigationFinished = false
  private var discoveryJob: Job? = null

  fun beginLoading() {
    if (_showInterestsPrompt.value) {
      return
    }
    if (userInterestsRepository.getUserInterests().hasBeenAsked) {
      continueLoading()
    } else {
      _showInterestsPrompt.value = true
    }
  }

  fun onSaveInterests(interests: List<String>) {
    if (!_showInterestsPrompt.value) {
      return
    }
    userInterestsRepository.saveInterests(interests)
    _showInterestsPrompt.value = false
    continueLoading()
  }

  fun onSkipInterests() {
    if (!_showInterestsPrompt.value) {
      return
    }
    userInterestsRepository.skipInterests()
    _showInterestsPrompt.value = false
    continueLoading()
  }

  private fun continueLoading() {
    _showLoading.value = true
  }

  fun onDiscoverySuccess(guide: MonumentGuide) {
    _discoveredGuide.value = guide
    _showLoading.value = false
    navigationFinished = true
    resetDiscovery()
  }

  fun startDiscovery() {
    discoveryJob?.cancel()
    resetDiscovery()
    rewardSnapshot = xpRepository?.let { xp -> viewModelScope.async { readRewardSnapshot(xp) } }
    warmUpAchievements()
    navigationFinished = false
    discoveryStarted = true
    discoveryJob = viewModelScope.launch {
      try {
        val image = readImage(imageUri)
        val guide =
            withTimeout(DISCOVERY_TIMEOUT_MILLIS) {
              repository.guideFor(
                  DiscoveryRequest(
                      image = image,
                      location = null,
                      preferences = UserPreferences(language),
                  )
              )
            }
        if (navigationClaimed.compareAndSet(false, true)) {
          saveToCollection(guide)
          _navigationEvents.trySend(
              LoadingNavigationEvent.NavigateToMonumentDetail(guide, imageUri.toString())
          )
          navigationFinished = true
          resetDiscovery()
        }
      } catch (exception: TimeoutCancellationException) {
        _uiState.value = LoadingUiState.Error(R.string.loading_error_timeout)
        resetDiscovery()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.value = LoadingUiState.Error(userMessageResId(exception))
        resetDiscovery()
      }
    }
  }

  /**
   * Saves [guide] in its own coroutine: [discoveryJob] is cancelled as soon as the guide is shown,
   * and a failed save must not prevent showing it. The coroutine starts undispatched, so the write
   * is issued before the guide is shown: leaving the screen then only cancels waiting for the
   * repository's confirmation, not the write itself.
   *
   * The id is generated here rather than by the repository, so the guide can be added to favourites
   * before the save is confirmed, which only happens once back online.
   *
   * A verified visit is recorded only after the save is confirmed, in the same coroutine, so a
   * failed save never counts. It is recorded while the achievements are evaluated, and the wishlist
   * is cleaned up alongside, so neither delays the reward. If the user leaves the screen before
   * that confirmation, the guide is still saved but the visit is not counted: briefly online, while
   * Firestore acknowledges the write, and for as long as the device stays offline, as the
   * confirmation waits for the connection.
   */
  private fun saveToCollection(guide: MonumentGuide) {
    val discoveryDate = clock()
    // The id is chosen here, not by the repository, so later favourite and location updates target
    // this guide without waiting for the save to be acknowledged, which never happens while
    // offline.
    val guideId = newGuideId()
    activeGuideId = guideId
    _savedGuideId.value = guideId
    _shareSettings.value = MonumentShareSettings()
    _sharingEligibility.value = SharingEligibility.UNKNOWN
    _sharingError.value = null
    confirmedFavorite = false
    _isFavorite.value = false
    _favoriteError.value = null
    confirmedLocation = null
    // Results of requests made for a previous guide are now stale.
    confirmedLocationRequest = ++lastLocationRequest
    latestLocationRequestFailed = false
    val snapshot = rewardSnapshot
    val rewardId = startRewardWait(snapshot)
    // One proximity check decides both the Explore offer and whether the visit is verified.
    val proximity = ProximityPolicy.check(guide.location, guide.monumentLocation)
    offerExplore(guide, proximity)
    // The key comes from the monument's own position, never from where the user was. Near is only
    // returned for a known monument position.
    val verifiedMonument =
        if (proximity == ProximityResult.Near) MonumentKey.of(checkNotNull(guide.monumentLocation))
        else null
    viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
      val saved =
          try {
            _saveError.value = null
            _showSaveError.value = false
            _verifiedMonumentError.value = null
            val photo = checkNotNull(guide.photo) { "The discovery returned no photo to save" }
            savedGuideRepository.addGuide(
                guide.toSavedGuide(
                    guideId,
                    photo.bytes,
                    discoveryDate,
                    location = null,
                    sharingEligibility = _sharingEligibility.value,
                )
            )
            true
          } catch (exception: CancellationException) {
            throw exception
          } catch (exception: Exception) {
            _saveError.value = exception
            _showSaveError.value = true
            if (activeGuideId == guideId) {
              // Without a saved guide there is nothing to favourite or put on Explore.
              activeGuideId = null
              _savedGuideId.value = null
              _exploreOptIn.value = null
              _exploreUnavailableReason.value = null
            }
            false
          }
      if (saved) {
        // The wishlist plays no part in the reward, so the reward does not wait for it.
        launch { removeFromWishlist(guide) }
        // The visit and the achievements do not depend on each other, so both run at once.
        val verified = async { verifiedMonument?.let { recordVerifiedMonument(it) } }
        val unlocked = evaluateAchievements()
        publishReward(rewardId, snapshot, verified.await(), unlocked)
      } else if (rewardId == rewardWaitId) {
        endRewardWait(ScanRewardState.None)
      }
    }
  }

  /** Marks the reward as seen, so the guide is shown. */
  fun onRewardContinue() {
    endRewardWait(ScanRewardState.None)
  }

  /**
   * Starts waiting for the reward of a new scan and returns its id. [snapshot] is the state read
   * before the scan, `null` without an [xpRepository], in which case there is no reward to wait
   * for.
   */
  private fun startRewardWait(snapshot: Deferred<RewardSnapshot>?): Int {
    rewardTimeoutJob?.cancel()
    val id = ++rewardWaitId
    _rewardUnavailable.value = false
    if (snapshot == null) {
      _scanReward.value = ScanRewardState.None
      return id
    }
    _scanReward.value = ScanRewardState.Pending
    rewardTimeoutJob = viewModelScope.launch {
      // Without the XP before the scan there is no level to show, so do not wait for the rest.
      launch { if (snapshot.await().xp == null) endRewardWait(unavailable = true) }
      // Offline, the save is never confirmed: the guide must not wait for it.
      delay(REWARD_TIMEOUT_MILLIS)
      endRewardWait(unavailable = true)
    }
    return id
  }

  /** Ends the reward wait with [state]; [unavailable] when the reward could not be computed. */
  private fun endRewardWait(
      state: ScanRewardState = ScanRewardState.None,
      unavailable: Boolean = false,
  ) {
    rewardTimeoutJob?.cancel()
    rewardTimeoutJob = null
    _scanReward.value = state
    if (unavailable) _rewardUnavailable.value = true
  }

  /** Clears [rewardUnavailable] once the guide has shown it. */
  fun clearRewardUnavailable() {
    _rewardUnavailable.value = false
  }

  /**
   * Turns what the scan earned into [scanReward], unless the wait already ended. A scan whose XP
   * before is unknown is not celebrated, as its level cannot be shown.
   */
  private suspend fun publishReward(
      rewardId: Int,
      rewardSnapshot: Deferred<RewardSnapshot>?,
      verified: VerifiedMonumentResult?,
      unlocked: List<AchievementDefinition>,
  ) {
    fun superseded() = rewardId != rewardWaitId || _scanReward.value != ScanRewardState.Pending
    if (superseded()) return
    val snapshot = rewardSnapshot?.await()
    if (superseded()) return
    val xpBefore = snapshot?.xp
    if (xpBefore == null) {
      endRewardWait(unavailable = true)
      return
    }
    val gained = XpRewards.predictedGain(verified, unlocked.size)
    val reward =
        ScanReward(
            xpBefore = xpBefore,
            xpGained = gained,
            newAchievements = unlocked,
            leaderboard =
                leaderboardMove(snapshot.uid, snapshot.leaderboard, xpBefore + gained, verified),
        )
    endRewardWait(
        if (reward.isWorthCelebrating) ScanRewardState.Ready(reward) else ScanRewardState.None
    )
  }

  /**
   * Where the user moves among friends with [xpAfter] and the count in [verified], or `null` when
   * they have no friends, are not on [before], or do not move up.
   */
  private fun leaderboardMove(
      uid: String?,
      before: List<LeaderboardEntry>?,
      xpAfter: Long,
      verified: VerifiedMonumentResult?,
  ): LeaderboardMove? {
    if (uid == null || before == null || before.size < 2) return null
    val self = before.firstOrNull { it.uid == uid } ?: return null
    val after =
        projectLeaderboard(
            before,
            uid,
            level = LevelCalculator.getLevel(xpAfter),
            verifiedMonumentCount = verified?.verifiedMonumentCount ?: self.verifiedMonumentCount,
        )
    return LeaderboardMove(uid, before, after).takeIf { it.placesGained > 0 }
  }

  /** A scanned monument leaves the wishlist; a failure here must never affect the saved guide. */
  private suspend fun removeFromWishlist(guide: MonumentGuide) {
    val cleaner = wishlistScanCleaner ?: return
    try {
      cleaner.removeScanned(guide.wikidataId, guide.monumentLocation)
    } catch (exception: CancellationException) {
      throw exception
    } catch (_: Exception) {
      // The entry stays in the wishlist, where the user can remove it by hand.
    }
  }

  /**
   * Records [monument] on the leaderboard. A failure is kept in [verifiedMonumentError] and logged,
   * but never undoes the save nor changes the Explore or navigation state.
   */
  private suspend fun recordVerifiedMonument(monument: MonumentKey): VerifiedMonumentResult? {
    return try {
      leaderboardRepository.recordVerifiedMonument(monument)
    } catch (exception: CancellationException) {
      throw exception
    } catch (exception: Exception) {
      Log.w(TAG, "The verified monument could not be recorded on the leaderboard.", exception)
      _verifiedMonumentError.value = exception
      null
    }
  }

  /**
   * Unlocking an achievement after the save calls a Cloud Function that can take seconds to start.
   * Starting it now, while the guide is generated, keeps that out of the reward wait. A failure
   * only means the unlock may be slower, so it is logged and otherwise ignored.
   */
  private fun warmUpAchievements() {
    val evaluator = achievementEvaluator ?: return
    viewModelScope.launch {
      try {
        evaluator.warmUp()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Log.w(TAG, "Could not warm up achievement unlocks.", exception)
      }
    }
  }

  private fun launchAchievementEvaluation() {
    viewModelScope.launch { evaluateAchievements() }
  }

  /** Evaluates the achievements and returns the ones this evaluation unlocked. */
  private suspend fun evaluateAchievements(): List<AchievementDefinition> {
    var newlyUnlocked = emptyList<AchievementDefinition>()
    achievementEvaluator.evaluateSafely(
        onStart = { _achievementError.value = null },
        onUnlocked = { unlocked ->
          newlyUnlocked = unlocked
          _newlyUnlockedAchievements.value =
              (_newlyUnlockedAchievements.value + unlocked).distinctBy { it.id }
        },
        onError = { exception ->
          Log.w(TAG, "Achievement evaluation failed.", exception)
          _achievementError.value = exception
        },
    )
    return newlyUnlocked
  }

  /**
   * Offers the Explore switch for [guide] only when its observed position is near the monument's
   * own position, as [proximity] says, otherwise exposes why not. It does not affect saving to the
   * collection. The state being replaced is cleared first, so the switch and the reason are never
   * both set.
   */
  private fun offerExplore(guide: MonumentGuide, proximity: ProximityResult) {
    val observed = guide.location
    when (proximity) {
      ProximityResult.Near -> {
        _sharingEligibility.value = SharingEligibility.ALLOWED
        _exploreUnavailableReason.value = null
        // Near is only returned for a known observed position.
        _exploreOptIn.value = ExploreOptInUiState(scanLocation = checkNotNull(observed))
      }
      ProximityResult.ObservedLocationMissing -> {
        _sharingEligibility.value = SharingEligibility.UNKNOWN
        showExploreUnavailable(ExploreUnavailableReason.NO_OBSERVED_LOCATION)
      }
      ProximityResult.MonumentLocationMissing -> {
        _sharingEligibility.value = SharingEligibility.UNKNOWN
        showExploreUnavailable(ExploreUnavailableReason.NO_MONUMENT_LOCATION)
      }
      is ProximityResult.TooFar -> {
        _sharingEligibility.value = SharingEligibility.TOO_FAR
        showExploreUnavailable(ExploreUnavailableReason.TOO_FAR)
      }
    }
  }

  private fun showExploreUnavailable(reason: ExploreUnavailableReason) {
    _exploreOptIn.value = null
    _exploreUnavailableReason.value = reason
  }

  /**
   * Puts the saved guide on Explore at the scan location, or takes it off, by updating only its
   * location. The switch reflects the request at once; a failure restores the last confirmed value.
   * Like the save, the update starts undispatched so it is issued even if the user leaves at once.
   */
  fun setShownInExplore(shown: Boolean) {
    val guideId = activeGuideId ?: return
    val current = _exploreOptIn.value ?: return
    val location = if (shown) current.scanLocation else null
    if (current.savedLocation == location) return
    val request = ++lastLocationRequest
    latestLocationRequestFailed = false
    _exploreOptIn.value = current.copy(savedLocation = location, error = null)
    // Every update is issued at once rather than queued behind the previous one: a queued update
    // would be lost if the user left meanwhile, and offline the previous one never completes.
    viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
      try {
        savedGuideRepository.setLocation(guideId, location)
        if (request > confirmedLocationRequest) {
          confirmedLocationRequest = request
          confirmedLocation = location
          // The latest request failed, so this one is what stays stored: show it.
          if (latestLocationRequestFailed) {
            _exploreOptIn.value = _exploreOptIn.value?.copy(savedLocation = location)
          }
        }
        if (location != null && request == lastLocationRequest) {
          launchAchievementEvaluation()
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        // A newer request decides the final value, so only the latest one reports an error.
        if (request == lastLocationRequest) {
          latestLocationRequestFailed = true
          _exploreOptIn.value =
              _exploreOptIn.value?.copy(savedLocation = confirmedLocation, error = exception)
        }
      }
    }
  }

  /**
   * Adds the saved guide to favourites, or removes it, immediately in the UI while the repository
   * synchronizes the change. Does nothing while no guide is saved. Like [saveToCollection], the
   * write starts undispatched so leaving the screen right after the tap does not drop it.
   */
  fun toggleFavorite() {
    val guideId = activeGuideId ?: return
    val isFavorite = !_isFavorite.value
    val request = ++lastFavoriteRequest
    _isFavorite.value = isFavorite
    _favoriteError.value = null
    viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
      try {
        savedGuideRepository.setFavorite(guideId, isFavorite)
        // Writes to the same guide are applied in order, so this value is now the stored one.
        if (activeGuideId == guideId) confirmedFavorite = isFavorite
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        // A newer request decides the final value, so only the latest one rolls back and reports.
        if (request == lastFavoriteRequest && activeGuideId == guideId) {
          _isFavorite.value = confirmedFavorite
          _favoriteError.value = exception
        }
      }
    }
  }

  /** Records that the UI has told the user the guide was not saved. */
  fun clearSaveErrorMessage() {
    _showSaveError.value = false
  }

  /** Clears [favoriteError] once the UI has shown it. */
  fun clearFavoriteError() {
    _favoriteError.value = null
  }

  fun onCancel() {
    if (navigationFinished || !navigationClaimed.compareAndSet(false, true)) {
      return
    }
    navigationFinished = true
    _showLoading.value = false
    resetDiscovery()
    _navigationEvents.trySend(LoadingNavigationEvent.NavigateHome)
  }

  private fun resetDiscovery() {
    discoveryStarted = false
    navigationClaimed.set(false)
    discoveryJob?.cancel()
  }

  /** The user's XP and friends leaderboard, each `null` when it could not be read. */
  private data class RewardSnapshot(
      val xp: Long?,
      val leaderboard: List<LeaderboardEntry>?,
      val uid: String?,
  )

  private suspend fun readRewardSnapshot(xp: XpRepository): RewardSnapshot =
      RewardSnapshot(
          xp = readOrNull { xp.getXp().totalXp },
          leaderboard = readOrNull { leaderboardRepository.getFriendsLeaderboard() },
          uid = readOrNull { currentUserUid() },
      )

  private suspend fun <T> readOrNull(read: suspend () -> T): T? =
      try {
        read()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Log.w(TAG, "Could not read the state before the scan for its reward.", exception)
        null
      }

  companion object {
    /** Longest the guide waits for the reward of its scan, counted from when the save starts. */
    const val REWARD_TIMEOUT_MILLIS = 5_000L
    private const val DISCOVERY_TIMEOUT_MILLIS = 60_000L
    private const val TAG = "LoadingViewModel"
  }

  private fun userMessageResId(exception: Exception): Int =
      when (exception) {
        is NetworkUnavailableException -> R.string.loading_error_network
        is RejectedImageException -> R.string.loading_error_rejected_image
        is MonumentNotIdentifiedException -> R.string.loading_error_not_identified
        is BlockedException -> R.string.loading_error_blocked
        is ParseException -> R.string.loading_error_parse
        is TransientException -> R.string.loading_error_transient
        is ConfigurationException -> R.string.loading_error_configuration
        is IOException -> R.string.loading_error_read_image
        else -> R.string.loading_error_generic
      }
}
