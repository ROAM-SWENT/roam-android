/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.model.profile

/** A showcase entry that is safe to render on a friend's profile. */
data class FriendShowcaseEntry(
    val id: String,
    val title: String,
    val location: String,
    val photoReference: String? = null,
    /**
     * Image bytes already returned by an authorized shared-guide read, not persisted in the
     * profile.
     */
    val photoBytes: ByteArray? = null,
    /** Canonical key used by the signed-in user's wishlist. */
    val wishlistKey: String = "",
    val isWishlisted: Boolean = false,
    val isPrivate: Boolean = false,
)

/** Public profile data available to the signed-in viewer. */
data class FriendProfileData(
    val profile: PublicProfile,
    val showcase: List<FriendShowcaseEntry> = emptyList(),
)

/** Loads the profile data that a signed-in user is allowed to see for a friend. */
interface FriendProfileRepository {
  /**
   * Loads [friendUid]'s public profile and accessible showcase entries.
   *
   * Showcase entries whose guide access has been revoked remain visible as private entries.
   */
  suspend fun getFriendProfile(friendUid: String): FriendProfileData?
}
