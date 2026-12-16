// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Mistral Vibe <noreply@mistral.ai>

package com.github.roamswent.roam.ui.profile

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.achievement.AchievementActivity
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.AchievementMetric
import com.github.roamswent.roam.model.achievement.AchievementProgress
import com.github.roamswent.roam.model.achievement.CityResolver
import com.github.roamswent.roam.model.achievement.ResolvedCityKeyResolver
import com.github.roamswent.roam.model.follow.FollowRepository
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.model.showcase.ShowcaseRepository
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import java.time.Clock
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Aggregated statistics displayed on the Profile Overview stats card.
 *
 * @property monumentsScanned Total number of saved monument guides.
 * @property citiesVisited Number of distinct cities represented across saved guides.
 * @property wishlistCount Total number of monuments currently in the user's wishlist.
 * @property wishlistVisitedCount Number of wishlisted monuments that also appear in saved guides.
 * @property friendsCount Number of accepted friendships.
 * @property isPublicAccount Whether the user's account is public and exposes follow counters.
 * @property followersCount Number of followers when [isPublicAccount] is `true`.
 * @property followingCount Number of accounts followed when [isPublicAccount] is `true`.
 */
data class ProfileOverviewStats(
    val monumentsScanned: Int = 0,
    val citiesVisited: Int = 0,
    val wishlistCount: Int = 0,
    val wishlistVisitedCount: Int = 0,
    val friendsCount: Int = 0,
    val isPublicAccount: Boolean = false,
    val followersCount: Int = 0,
    val followingCount: Int = 0,
)

/**
 * Immutable UI state for the Profile Overview stats and achievements preview sections.
 *
 * @property isLoading Whether a load or refresh is in progress, including the achievement check
 *   that follows the stats.
 * @property hasLoaded Whether the stats, activity and showcase have loaded at least once. The
 *   [achievements] may still be loading.
 * @property isOffline Whether the latest load attempt ran while the device was offline.
 * @property hasError Whether the latest load attempt failed on a core data source.
 * @property stats Aggregated user activity counters.
 * @property achievements Full achievement progress list returned by [AchievementEvaluator], empty
 *   until the first successful achievement check.
 * @property showcase Monuments the user selected for the profile showcase.
 * @property activity Saved guides grouped by day for the activity graph, or `null` until the first
 *   successful load.
 */
data class ProfileOverviewUiState(
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    val isOffline: Boolean = false,
    val hasError: Boolean = false,
    val stats: ProfileOverviewStats = ProfileOverviewStats(),
    val achievements: List<AchievementProgress> = emptyList(),
    val showcase: List<ShowcaseMonument> = emptyList(),
    val activity: ActivityCalendar? = null,
) {
  /** Number of achievements currently unlocked by the user. */
  val unlockedCount: Int
    get() = achievements.count { it.isUnlocked }

  /** Total number of catalog achievements tracked in [achievements]. */
  val totalCount: Int
    get() = achievements.size

  /**
   * Up to three most recently unlocked achievements, ordered by
   * [AchievementProgress.unlockedAtMillis] descending and then by [AchievementProgress.definition]
   * ID ascending.
   */
  val recentUnlockedAchievements: List<AchievementProgress>
    get() =
        achievements
            .filter { it.isUnlocked }
            .sortedWith(
                compareByDescending<AchievementProgress> { it.unlockedAtMillis ?: Long.MIN_VALUE }
                    .thenBy { it.definition.id }
            )
            .take(RECENT_UNLOCKED_LIMIT)

  private companion object {
    const val RECENT_UNLOCKED_LIMIT = 3
  }
}

/**
 * ViewModel backing the Profile Overview tab's stats summary and achievements preview.
 *
 * Depends solely on repository and evaluator interfaces so it remains decoupled from Firebase.
 *
 * @param achievementEvaluator Evaluator providing progress across the achievement catalog.
 * @param savedGuideRepository Repository providing the signed-in user's saved guides.
 * @param friendRepository Repository providing accepted friendships.
 * @param wishlistRepository Repository providing the user's monument wishlist.
 * @param followRepository Optional repository providing follower and following lists for public
 *   accounts.
 * @param publicProfileRepository Optional repository providing the user's public profile status.
 * @param showcaseRepository Optional repository providing the user's showcase monuments.
 * @param clockProvider Returns the clock whose date and time zone place guides on activity days;
 *   called on every load so a time zone change is picked up.
 * @param cityResolver Counts the visited cities shown while the achievement check is running.
 */
class ProfileOverviewViewModel(
    private val achievementEvaluator: AchievementEvaluator,
    private val savedGuideRepository: SavedGuideRepository,
    private val friendRepository: FriendRepository,
    private val wishlistRepository: WishlistRepository,
    private val followRepository: FollowRepository? = null,
    private val publicProfileRepository: PublicProfileRepository? = null,
    private val showcaseRepository: ShowcaseRepository? = null,
    private val clockProvider: () -> Clock = Clock::systemDefaultZone,
    private val cityResolver: CityResolver = ResolvedCityKeyResolver,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ProfileOverviewUiState())

  /** Reactive stream of [ProfileOverviewUiState] for the Profile Overview tab. */
  val uiState: StateFlow<ProfileOverviewUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null

  /** Everything on the overview except the achievements, which are checked afterwards. */
  private class OverviewData(
      val guides: List<Guide>,
      val stats: ProfileOverviewStats,
      val showcase: List<ShowcaseMonument>,
  )

  /** Visibility and follow counts of the user's account; the counts stay zero when private. */
  private class AccountStats(
      val isPublic: Boolean = false,
      val followersCount: Int = 0,
      val followingCount: Int = 0,
  )

  /**
   * Loads overview statistics and achievement progress from the configured repositories.
   *
   * The stats, activity and showcase are loaded in parallel and shown first. The achievement check,
   * which may call the server several times, then runs on the same guides and friends.
   *
   * Optional secondary sources (wishlist, showcase, public profile, follow counts) degrade
   * gracefully on failure, whereas core failures (guides, friends, achievements) set
   * [ProfileOverviewUiState.hasError] while preserving whatever is already shown.
   *
   * @param isOnline Whether the device currently has network connectivity.
   */
  fun load(isOnline: Boolean = true) {
    loadJob?.cancel()
    loadJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, hasError = false, isOffline = !isOnline) }
      try {
        val overview = loadOverviewData()
        _uiState.update {
          it.copy(
              hasLoaded = true,
              stats = overview.stats,
              showcase = overview.showcase,
              activity = buildActivity(overview.guides),
          )
        }

        val progress =
            loadAchievementProgress(
                isOnline = isOnline,
                activity = AchievementActivity(overview.guides, overview.stats.friendsCount),
            )
        // The check may have resolved more cities on the server.
        val citiesVisited =
            progress
                .firstOrNull { it.definition.condition.metric == AchievementMetric.DISTINCT_CITIES }
                ?.currentCount ?: overview.stats.citiesVisited
        _uiState.update {
          it.copy(
              isLoading = false,
              stats = overview.stats.copy(citiesVisited = citiesVisited),
              achievements = progress,
          )
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (_: Exception) {
        _uiState.update { it.copy(isLoading = false, hasError = true) }
      }
    }
  }

  /** Loads all independent sources in parallel; a failure of the guides or friends is rethrown. */
  private suspend fun loadOverviewData(): OverviewData = coroutineScope {
    val guidesLoad = async { savedGuideRepository.getSavedGuides() }
    val friendsLoad = async { friendRepository.getFriends() }
    val wishlistLoad = async {
      loadOptionalOrDefault(emptyList()) { wishlistRepository.getWishlist() }
    }
    val showcaseIdsLoad = async {
      loadOptionalOrDefault(emptyList()) {
        showcaseRepository?.getSelectedMonumentIds() ?: emptyList()
      }
    }
    val accountLoad = async { loadAccountStats() }

    val guides = guidesLoad.await()
    val wishlist = wishlistLoad.await()
    val account = accountLoad.await()
    OverviewData(
        guides = guides,
        stats =
            ProfileOverviewStats(
                monumentsScanned = guides.size,
                citiesVisited = cityResolver.resolveDistinctCities(guides).size,
                wishlistCount = wishlist.size,
                wishlistVisitedCount = countVisitedWishlistItems(wishlist, guides),
                friendsCount = friendsLoad.await().size,
                isPublicAccount = account.isPublic,
                followersCount = account.followersCount,
                followingCount = account.followingCount,
            ),
        showcase = buildShowcase(showcaseIdsLoad.await(), guides),
    )
  }

  private suspend fun loadAccountStats(): AccountStats = coroutineScope {
    val profile = loadOptionalOrDefault(null) { publicProfileRepository?.getCurrentProfile() }
    if (profile?.isPublic != true) return@coroutineScope AccountStats()
    val followers = async {
      loadOptionalOrDefault(0) { followRepository?.getFollowers()?.size ?: 0 }
    }
    val following = async {
      loadOptionalOrDefault(0) { followRepository?.getFollowing()?.size ?: 0 }
    }
    AccountStats(
        isPublic = true,
        followersCount = followers.await(),
        followingCount = following.await(),
    )
  }

  /**
   * Reloads overview statistics and achievement progress.
   *
   * @param isOnline Whether the device currently has network connectivity.
   */
  fun refresh(isOnline: Boolean = true) {
    load(isOnline = isOnline)
  }

  private fun buildActivity(guides: List<Guide>): ActivityCalendar {
    val clock = clockProvider()
    return ActivityCalendar.from(guides, today = LocalDate.now(clock), zone = clock.zone)
  }

  private suspend fun loadAchievementProgress(
      isOnline: Boolean,
      activity: AchievementActivity,
  ): List<AchievementProgress> {
    if (!isOnline) {
      return achievementEvaluator.getProgress(activity)
    }
    return try {
      achievementEvaluator.evaluateAndUnlock(activity).progress
    } catch (exception: CancellationException) {
      throw exception
    } catch (exception: Exception) {
      Log.w(TAG, "Achievement evaluation failed; falling back to progress.", exception)
      // Read everything again: the failed check may already have changed the guides on the server.
      achievementEvaluator.getProgress()
    }
  }

  private suspend inline fun <T> loadOptionalOrDefault(default: T, block: () -> T): T =
      try {
        block()
      } catch (exception: CancellationException) {
        throw exception
      } catch (_: Exception) {
        default
      }

  /**
   * Builds the showcase from the [guides] already loaded for the stats, so the guides are not read
   * a second time. The card shows only the name and the photo, so no location is resolved here.
   */
  private fun buildShowcase(
      selectedIds: List<String>,
      guides: List<Guide>,
  ): List<ShowcaseMonument> {
    val byId = guides.associateBy(Guide::id)
    return selectedIds.distinct().mapNotNull { id ->
      byId[id]?.let { guide ->
        ShowcaseMonument(
            id = guide.id,
            name = guide.monumentName,
            photoBytes = guide.photoBytes,
            discoveryDate = guide.discoveryDate,
        )
      }
    }
  }

  private fun countVisitedWishlistItems(
      wishlist: List<WishlistItem>,
      guides: List<Guide>,
  ): Int {
    if (wishlist.isEmpty() || guides.isEmpty()) return 0
    val guideCoordKeys =
        guides.mapNotNull { it.location?.let(WishlistMonumentKey::fromCoordinates) }.toSet()
    val allGuideNames =
        guides
            .map { it.monumentName.trim().lowercase(Locale.ROOT) }
            .filter(String::isNotEmpty)
            .toSet()
    val unlocatedGuideNames =
        guides
            .filter { it.location == null }
            .map { it.monumentName.trim().lowercase(Locale.ROOT) }
            .filter(String::isNotEmpty)
            .toSet()
    return wishlist.count { item ->
      val itemCoordKey = item.geographicKey()
      val normalizedName = item.monumentName.trim().lowercase(Locale.ROOT)
      if (itemCoordKey != null) {
        itemCoordKey in guideCoordKeys ||
            (normalizedName.isNotEmpty() && normalizedName in unlocatedGuideNames)
      } else {
        normalizedName.isNotEmpty() && normalizedName in allGuideNames
      }
    }
  }

  private fun WishlistItem.geographicKey(): String? =
      location?.let(WishlistMonumentKey::fromCoordinates)
          ?: monumentKey.takeUnless {
            it.startsWith(FALLBACK_KEY_PREFIX) || it.startsWith(SHARED_GUIDE_KEY_PREFIX)
          }

  private companion object {
    const val TAG = "ProfileOverviewViewModel"
    const val FALLBACK_KEY_PREFIX = "ref_"
    const val SHARED_GUIDE_KEY_PREFIX = "guide_"
  }
}
