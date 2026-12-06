// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.xp

import kotlinx.coroutines.flow.Flow

/** Reads the XP balance. */
interface XpRepository {
  /** Loads the signed-in user's XP, treating a missing XP document as zero. */
  suspend fun getXp(): UserXp

  /** Loads another user's XP when the signed-in user is permitted to read it. */
  suspend fun getXpForUser(userId: String): UserXp

  /** Observes the signed-in user's XP balance in real time. */
  fun observeXp(): Flow<UserXp>
}

/** A distinguishable failure from an XP repository operation. */
sealed class XpRepositoryException(message: String, cause: Throwable? = null) :
    Exception(message, cause) {
  class UnauthenticatedUser : XpRepositoryException("A signed-in user is required.")

  class InvalidUid : XpRepositoryException("The requested user ID is invalid.")

  class PermissionDenied :
      XpRepositoryException("Permission denied while reading another user's XP.")

  class FirestoreFailure(cause: Throwable) :
      XpRepositoryException("The XP balance could not be loaded from Firestore.", cause)
}
