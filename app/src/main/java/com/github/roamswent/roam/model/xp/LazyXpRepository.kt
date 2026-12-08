// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.xp

import kotlinx.coroutines.flow.Flow

/**
 * [XpRepository] that builds its delegate on first use, so a screen can hold one without touching
 * Firebase until it actually reads XP. A failure to build the delegate surfaces from the read
 * itself, inside the caller's error handling.
 *
 * @param create Builds the real repository, called at most once.
 */
class LazyXpRepository(create: () -> XpRepository) : XpRepository {

  private val delegate by lazy(create)

  override suspend fun getXp(): UserXp = delegate.getXp()

  override suspend fun getXpForUser(userId: String): UserXp = delegate.getXpForUser(userId)

  override fun observeXp(): Flow<UserXp> = delegate.observeXp()
}
