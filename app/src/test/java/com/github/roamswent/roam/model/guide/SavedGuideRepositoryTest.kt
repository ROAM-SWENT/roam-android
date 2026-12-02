/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.model.guide

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Tests the default [SavedGuideRepository.observeRecentGuides], used by in-memory repositories. */
class SavedGuideRepositoryTest {

  @Test
  fun observeRecentGuides_ordersNewestFirstWithUndatedGuidesLast() = runTest {
    val repository =
        FakeSavedGuideRepository(
            listOf(guide("old", 1_000), guide("undated", null), guide("new", 3_000))
        )

    val guides = repository.observeRecentGuides(10).first()

    assertEquals(listOf("new", "old", "undated"), guides.map { it.id })
  }

  @Test
  fun observeRecentGuides_keepsOnlyTheLimit() = runTest {
    val repository = FakeSavedGuideRepository((1..15).map { guide("g$it", it.toLong()) })

    val guides = repository.observeRecentGuides(3).first()

    assertEquals(listOf("g15", "g14", "g13"), guides.map { it.id })
  }

  private fun guide(id: String, discoveryDate: Long?) =
      Guide(
          id = id,
          photoBytes = ByteArray(0),
          monumentName = id,
          confidence = 0.9,
          history = "",
          facts = emptyList(),
          culture = "",
          discoveryDate = discoveryDate,
      )
}
