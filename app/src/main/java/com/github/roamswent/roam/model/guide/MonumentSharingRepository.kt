// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 3.8 Flash <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.guide

import kotlinx.coroutines.flow.Flow

interface MonumentSharingRepository {
  /**
   * Setting any non-NONE audience records a new guide-wide share time, even on a repeated call or
   * with an empty selected audience. Setting NONE removes it. Times are server-assigned and may
   * temporarily be null until acknowledged; old shares without a time remain null.
   */
  suspend fun setShareAudience(
      guideId: String,
      audience: ShareAudience,
      recipientUids: Set<String> = emptySet(),
  )

  /** A nonempty grant records a new guide-wide share time, including when re-granting access. */
  suspend fun grantAccess(guideId: String, recipientUids: Set<String>)

  /** Revocation and recipient dismissal do not change the guide-wide share time. */
  suspend fun revokeAccess(guideId: String, recipientUids: Set<String>)

  /**
   * Hides a guide shared by [ownerUid] from the current user: the shared-guide reads of this
   * repository then leave it out. Dismissal does not revoke access.
   *
   * Known limitation (issue #305): a user who stays in the owner's [ShareAudience.ALL_FRIENDS] or
   * [ShareAudience.ALL_FOLLOWERS] audience can still get a dismissed guide through a Firestore list
   * query. The rules only deny the direct read, so implementations must filter dismissed guides out
   * of list results. For [ShareAudience.SELECTED_FRIENDS], dismissal also removes the user from the
   * recipients, so the rules enforce it on lists too.
   */
  suspend fun dismissSharedGuide(ownerUid: String, guideId: String)

  /**
   * Reads the signed-in owner's sharing settings for [guideId].
   *
   * @throws MonumentSharingException.GuideNotFound If the guide is missing.
   */
  suspend fun getShareSettings(guideId: String): MonumentShareSettings

  /**
   * Reads one shared guide, or returns null when it is missing, not shared, or dismissed. Owner
   * reads follow the same shared-only filtering as [getSharedGuidesFrom]. A permission-denied read
   * of another user's guide also returns null: Firestore does not distinguish a deleted document
   * from revoked access. Authentication, invalid input, owner permission and other storage failures
   * are reported as exceptions.
   */
  suspend fun getSharedGuideFrom(ownerUid: String, guideId: String): Guide?

  /**
   * Returns the accessible shared guides from [ownerUid], excluding guides dismissed by the current
   * user. The owner also receives only guides with an active sharing audience.
   */
  suspend fun getSharedGuidesFrom(ownerUid: String): List<Guide>

  /** Observes changes to the visible shared guides from [ownerUid] for the current user. */
  fun observeSharedGuidesFrom(ownerUid: String): Flow<List<Guide>>
}

fun interface MonumentSharingProvider {
  fun repository(): MonumentSharingRepository
}
