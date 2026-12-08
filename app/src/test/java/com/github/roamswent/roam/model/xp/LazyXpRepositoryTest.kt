// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.xp

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LazyXpRepositoryTest {

  private class FakeXpRepository : XpRepository {
    override suspend fun getXp() = UserXp(40)

    override suspend fun getXpForUser(userId: String) = UserXp(if (userId == "ada") 90 else 0)

    override fun observeXp() = flowOf(UserXp(60))
  }

  @Test
  fun delegateIsBuiltOnFirstReadOnly() = runTest {
    var builds = 0
    val repository = LazyXpRepository {
      builds++
      FakeXpRepository()
    }
    assertEquals(0, builds)

    assertEquals(UserXp(40), repository.getXp())
    assertEquals(UserXp(90), repository.getXpForUser("ada"))
    assertEquals(UserXp(60), repository.observeXp().first())
    assertEquals(1, builds)
  }

  @Test
  fun buildFailureSurfacesFromTheRead() = runTest {
    val repository = LazyXpRepository { throw IllegalStateException("no firebase") }

    assertThrows(IllegalStateException::class.java) { repository.observeXp() }
  }
}
