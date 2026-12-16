/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam

import android.net.Uri
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.guide.MonumentSharingProvider
import com.github.roamswent.roam.model.guide.MonumentSharingRepository
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.leaderboard.LeaderboardRepository
import com.github.roamswent.roam.model.location.LocationProvider
import com.github.roamswent.roam.model.nearby.NearbyLandmarkRepository
import com.github.roamswent.roam.model.notification.NotificationInstallationRepository
import com.github.roamswent.roam.model.profile.FriendActivityRepository
import com.github.roamswent.roam.model.profile.FriendProfileRepository
import com.github.roamswent.roam.model.profile.ProfileRepository
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.showcase.ShowcaseRepository
import com.github.roamswent.roam.model.wishlist.FriendWishlistRepository
import com.github.roamswent.roam.model.wishlist.WishlistRepository
import com.github.roamswent.roam.repository.CaptureSender
import com.github.roamswent.roam.ui.permission.LocationPermissionController
import com.github.roamswent.roam.ui.profile.ProfileOverviewViewModel
import com.github.roamswent.roam.ui.settings.SettingsViewModel

/** Optional dependencies and callbacks used to isolate app journeys from external services. */
internal data class RoamAppTestOverrides(
    val captureSender: CaptureSender? = null,
    val galleryImageUri: Uri? = null,
    val onSignInClick: ((() -> Unit) -> Unit)? = null,
    val onSignedIn: ((LocationPermissionController) -> Unit)? = null,
    val settingsViewModel: SettingsViewModel? = null,
    val profileOverviewViewModel: ProfileOverviewViewModel? = null,
    val isOnline: Boolean? = null,
    val savedGuideRepository: SavedGuideRepository? = null,
    val publicProfileRepository: PublicProfileRepository? = null,
    val friendProfileRepository: FriendProfileRepository? = null,
    val friendRepository: FriendRepository? = null,
    val monumentSharingRepository: MonumentSharingRepository? = null,
    val monumentSharingProvider: MonumentSharingProvider? = null,
    val wishlistRepository: WishlistRepository? = null,
    val exploreLocationProvider: LocationProvider? = null,
    val exploreLocationPermissionController: LocationPermissionController? = null,
    val nearbyLandmarkRepository: NearbyLandmarkRepository? = null,
    val notificationInstallationRepository: NotificationInstallationRepository? = null,
    val privateProfileRepository: ProfileRepository? = null,
    val authRepository: AuthRepository? = null,
    val leaderboardRepository: LeaderboardRepository? = null,
    val achievementEvaluator: AchievementEvaluator? = null,
    val friendWishlistRepository: FriendWishlistRepository? = null,
    val showcaseRepository: ShowcaseRepository? = null,
    val friendActivityRepository: FriendActivityRepository? = null,
)
