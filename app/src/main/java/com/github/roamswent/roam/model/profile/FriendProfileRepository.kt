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
        isPrivate == other.isPrivate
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
    return result
  }
}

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
