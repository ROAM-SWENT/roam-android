// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 3.8 Flash <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.model.guide

enum class ShareAudience {
  NONE,
  SELECTED_FRIENDS,
  ALL_FRIENDS,
  ALL_FOLLOWERS,
}

/** Whether a saved guide may be shared with friends. */
enum class SharingEligibility {
  /** The discovery was close enough to the monument to permit sharing. */
  ALLOWED,

  /** The discovery was too far from the monument to permit sharing. */
  TOO_FAR,

  /** Eligibility is unavailable, as for guides saved before this field existed. */
  UNKNOWN,
}

enum class RelationshipKind {
  BIDIRECTIONAL_FRIEND,
  UNIDIRECTIONAL_FOLLOWER,
}

/** A guide is private until its owner picks an audience. */
val DEFAULT_SHARE_AUDIENCE = ShareAudience.NONE

/**
 * [sharedAtMillis] is the server time of the latest explicit share for the entire guide, not a
 * per-recipient date. It is null for legacy shares or while a server timestamp is unresolved.
 */
data class MonumentShareSettings(
    val audience: ShareAudience = DEFAULT_SHARE_AUDIENCE,
    val sharedWithUids: Set<String> = emptySet(),
    val dismissedByUids: Set<String> = emptySet(),
    val sharedAtMillis: Long? = null,
) {
  fun effectiveRecipientUids(
      friendUids: Set<String>,
      followerUids: Set<String> = emptySet(),
  ): Set<String> =
      when (audience) {
        ShareAudience.NONE -> emptySet()
        ShareAudience.SELECTED_FRIENDS -> (sharedWithUids intersect friendUids) - dismissedByUids
        ShareAudience.ALL_FRIENDS -> friendUids - dismissedByUids
        ShareAudience.ALL_FOLLOWERS -> (friendUids + followerUids) - dismissedByUids
      }

  companion object {
    val DEFAULT_SHARE_AUDIENCE = com.github.roamswent.roam.model.guide.DEFAULT_SHARE_AUDIENCE
  }
}

/**
 * Privacy configuration and follow graph snapshot for a user's account.
 *
 * @property isPublic Whether the account is public and can be followed unidirectionally.
 * @property followedUids UIDs of public accounts that this user follows.
 * @property followerUids UIDs of users following this account.
 * @property allowFriendRequests Whether other users are permitted to send friend requests.
 */
data class AccountPrivacyState(
    val isPublic: Boolean = false,
    val followedUids: Set<String> = emptySet(),
    val followerUids: Set<String> = emptySet(),
    val allowFriendRequests: Boolean = true,
) {
  fun availableAudiences(): List<ShareAudience> =
      if (isPublic) {
        listOf(
            ShareAudience.NONE,
            ShareAudience.ALL_FOLLOWERS,
            ShareAudience.ALL_FRIENDS,
            ShareAudience.SELECTED_FRIENDS,
        )
      } else {
        listOf(
            ShareAudience.NONE,
            ShareAudience.ALL_FRIENDS,
            ShareAudience.SELECTED_FRIENDS,
        )
      }
}

sealed class MonumentSharingException(message: String, cause: Throwable? = null) :
    Exception(message, cause) {
  class UnauthenticatedUser(
      message: String = "A signed-in user is required for this operation.",
      cause: Throwable? = null,
  ) : MonumentSharingException(message, cause)

  class InvalidUid(
      message: String = "The user ID is not a valid UID.",
      cause: Throwable? = null,
  ) : MonumentSharingException(message, cause)

  class GuideNotFound(
      message: String = "The guide was not found.",
      cause: Throwable? = null,
  ) : MonumentSharingException(message, cause)

  class GuideTooFar(
      message: String = "This guide cannot be shared because it was discovered too far away.",
      cause: Throwable? = null,
  ) : MonumentSharingException(message, cause)

  class NotGuideOwner(
      message: String = "Only the guide owner can perform this operation.",
      cause: Throwable? = null,
  ) : MonumentSharingException(message, cause)

  class UnauthorizedRecipient(
      message: String = "The recipient is not authorized to access this guide.",
      cause: Throwable? = null,
  ) : MonumentSharingException(message, cause)

  class FirestoreFailure(cause: Throwable) :
      MonumentSharingException(cause.message ?: "The sharing operation failed in Firestore.", cause)
}
