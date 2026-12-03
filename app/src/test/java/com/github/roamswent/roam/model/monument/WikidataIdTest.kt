// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.monument

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WikidataIdTest {

  private val invalidStrings =
      listOf(
          "Q0",
          "Q012",
          "q243",
          "243",
          "Q",
          "Q24a",
          " Q243",
          "Q243 ",
          "\tQ243\n",
          "https://www.wikidata.org/wiki/Q243",
          "http://www.wikidata.org/entity/Q243",
          "",
          "Q-243",
          "Q 243",
          "QQ243",
          "Q243Q",
          "Q２４３",
      )

  @Test
  fun acceptsWellFormedQids() {
    listOf("Q1", "Q243", "Q10", "Q123456789012345").forEach {
      assertTrue("expected $it to be valid", WikidataId.isValid(it))
      assertEquals(it, WikidataId.parseOrNull(it))
    }
  }

  @Test
  fun rejectsMalformedQids() {
    invalidStrings.forEach {
      assertFalse("expected '$it' to be invalid", WikidataId.isValid(it))
      assertNull("expected '$it' to parse to null", WikidataId.parseOrNull(it))
    }
  }

  @Test
  fun parseOrNullReturnsNullForNull() {
    assertNull(WikidataId.parseOrNull(null))
  }

  @Test
  fun parseOrNullReturnsNullForNonStrings() {
    listOf<Any>(243, 243L, 243.0, true, 'Q', listOf("Q243"), mapOf("id" to "Q243")).forEach {
      assertNull("expected $it to parse to null", WikidataId.parseOrNull(it))
    }
  }

  @Test
  fun parseOrNullReturnsTheInputUnchanged() {
    val raw = "Q243"
    assertTrue(raw === WikidataId.parseOrNull(raw))
  }
}
