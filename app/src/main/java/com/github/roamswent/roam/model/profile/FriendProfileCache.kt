// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.profile

/**
 * The parts of a friend's profile that were loaded last. A part is null when it was never loaded.
 */
data class CachedFriendProfile(
    val profile: PublicProfile? = null,
    val showcase: List<FriendShowcaseEntry>? = null,
    val acceptedFriendCount: Int? = null,
)

/**
 * Keeps the friend profiles opened last, in memory only.
 *
 * Every entry belongs to the user who loaded it. The on-device Firestore cache cannot be used for
 * this: it is shared by the accounts of the device and is read without the security rules, so a
 * user could see what only a previous user had access to.
 *
 * @param maxProfiles Number of profiles kept; the one unused for the longest is dropped first.
 */
internal class FriendProfileCache(private val maxProfiles: Int = DEFAULT_MAX_PROFILES) {
  private data class Key(val viewerUid: String, val friendUid: String)

  private val profiles =
      object : LinkedHashMap<Key, CachedFriendProfile>(maxProfiles, LOAD_FACTOR, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<Key, CachedFriendProfile>
        ): Boolean = size > maxProfiles
      }

  /** Returns what [viewerUid] loaded of [friendUid]'s profile, empty when there is nothing. */
  @Synchronized
  fun get(viewerUid: String, friendUid: String): CachedFriendProfile =
      profiles[Key(viewerUid, friendUid)] ?: CachedFriendProfile()

  /** Replaces what is kept of [friendUid]'s profile for [viewerUid] with the result of [change]. */
  @Synchronized
  fun update(
      viewerUid: String,
      friendUid: String,
      change: (CachedFriendProfile) -> CachedFriendProfile,
  ) {
    profiles[Key(viewerUid, friendUid)] = change(get(viewerUid, friendUid))
  }

  private companion object {
    const val DEFAULT_MAX_PROFILES = 10
    const val LOAD_FACTOR = 0.75f
  }
}
