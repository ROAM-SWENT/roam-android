/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.profile

import com.github.roamswent.roam.model.guide.Guide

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
    /** Scan time as Unix epoch milliseconds; null when the scan date is unavailable. */
    val discoveryDate: Long? = null,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is FriendShowcaseEntry) return false
    return id == other.id &&
        title == other.title &&
        location == other.location &&
        photoReference == other.photoReference &&
        (photoBytes?.contentEquals(other.photoBytes ?: return false)
            ?: (other.photoBytes == null)) &&
        wishlistKey == other.wishlistKey &&
        isWishlisted == other.isWishlisted &&
        isPrivate == other.isPrivate &&
        discoveryDate == other.discoveryDate
  }

  override fun hashCode(): Int {
    var result = id.hashCode()
    result = 31 * result + title.hashCode()
    result = 31 * result + location.hashCode()
    result = 31 * result + (photoReference?.hashCode() ?: 0)
    result = 31 * result + (photoBytes?.contentHashCode() ?: 0)
    result = 31 * result + wishlistKey.hashCode()
    result = 31 * result + isWishlisted.hashCode()
    result = 31 * result + isPrivate.hashCode()
    result = 31 * result + (discoveryDate?.hashCode() ?: 0)
    return result
  }
}

/**
 * Loads the profile data that a signed-in user is allowed to see for a friend. Each part is loaded
 * on its own, so a slow or failing one does not hold back the others.
 */
interface FriendProfileRepository {
  /**
   * Returns at once what the signed-in user last loaded of [friendUid]'s profile since the app
   * started. It may be out of date, so it must only be shown until the fresh parts are loaded.
   */
  fun getCachedProfile(friendUid: String): CachedFriendProfile = CachedFriendProfile()

  /** Loads [friendUid]'s public profile, or null when they have none. */
  suspend fun getProfile(friendUid: String): PublicProfile?

  /**
   * Loads the showcase entries of [friendUid], empty when the signed-in user may not see them.
   *
   * Entries whose guide [friendUid] does not show remain visible as private entries.
   */
  suspend fun getShowcase(friendUid: String): List<FriendShowcaseEntry>

  /** Counts the accepted friends of [friendUid]. */
  suspend fun getAcceptedFriendCount(friendUid: String): Int

  /**
   * Loads the guide [guideId] that [friendUid] shows in their showcase, whether or not it is shared
   * with the signed-in user.
   *
   * @return The guide, or null when the showcase does not show it.
   */
  suspend fun getShowcasedGuide(friendUid: String, guideId: String): Guide?
}
