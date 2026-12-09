// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.leaderboard

/**
 * One user on a leaderboard.
 *
 * @property uid Firebase Authentication UID of the user.
 * @property username Public username of the user.
 * @property verifiedMonumentCount Number of distinct monuments the user has verified by scanning
 *   them in person.
 * @property rank 1-based position; users with the same level and count share a rank and the next
 *   rank is skipped (1, 1, 3).
 * @property level Level derived from the user's XP, at least 1; users are ordered by it first.
 * @property avatarBytes Optional encoded profile picture bytes.
 */
data class LeaderboardEntry(
    val uid: String,
    val username: String,
    val verifiedMonumentCount: Int,
    val rank: Int,
    val level: Int = 1,
    val avatarBytes: ByteArray? = null,
) {
  override fun equals(other: Any?): Boolean =
      other is LeaderboardEntry &&
          uid == other.uid &&
          username == other.username &&
          verifiedMonumentCount == other.verifiedMonumentCount &&
          rank == other.rank &&
          level == other.level &&
          ((avatarBytes == null && other.avatarBytes == null) ||
              (avatarBytes != null &&
                  other.avatarBytes != null &&
                  avatarBytes.contentEquals(other.avatarBytes)))

  override fun hashCode(): Int {
    var result = uid.hashCode()
    result = 31 * result + username.hashCode()
    result = 31 * result + verifiedMonumentCount
    result = 31 * result + rank
    result = 31 * result + level
    result = 31 * result + (avatarBytes?.contentHashCode() ?: 0)
    return result
  }
}

/** Outcome of [LeaderboardRepository.recordVerifiedMonument]. */
sealed interface VerifiedMonumentResult {
  /** The total after recording, in both cases. */
  val verifiedMonumentCount: Int

  /** The monument had not been counted yet, so the total went up by one. */
  data class Counted(override val verifiedMonumentCount: Int) : VerifiedMonumentResult

  /** The same monument was already counted, so the total is unchanged. */
  data class AlreadyCounted(override val verifiedMonumentCount: Int) : VerifiedMonumentResult
}

/** A distinguishable failure from a leaderboard operation. */
sealed class LeaderboardException(message: String, cause: Throwable? = null) :
    Exception(message, cause) {
  /** No user is signed in. */
  class UnauthenticatedUser :
      LeaderboardException("A signed-in user is required for this operation.")

  /** The signed-in user has no public profile, which holds their count. */
  class ProfileNotRegistered :
      LeaderboardException("The signed-in user does not have a registered username.")

  /** The underlying Firestore operation failed. */
  class FirestoreFailure(cause: Throwable) :
      LeaderboardException("The leaderboard operation failed in Firestore.", cause)
}
