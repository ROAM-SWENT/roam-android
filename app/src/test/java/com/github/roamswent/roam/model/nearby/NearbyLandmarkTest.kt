// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.nearby

import com.github.roamswent.roam.model.location.Coordinates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyLandmarkTest {

  private val eiffelTower = Coordinates(48.8584, 2.2945)

  @Test
  fun keepsAllFields() {
    val landmark = NearbyLandmark("Q243", "Eiffel Tower", eiffelTower, "tower in Paris")

    assertEquals("Q243", landmark.id)
    assertEquals("Eiffel Tower", landmark.name)
    assertEquals(eiffelTower, landmark.coordinates)
    assertEquals("tower in Paris", landmark.description)
  }

  @Test
  fun descriptionDefaultsToNull() {
    assertNull(NearbyLandmark("Q243", "Eiffel Tower", eiffelTower).description)
  }

  @Test
  fun acceptsWellFormedQids() {
    listOf("Q1", "Q243", "Q138351277").forEach { assertTrue(it, NearbyLandmark.isValidId(it)) }
  }

  @Test
  fun rejectsMalformedQids() {
    listOf("", "Q", "Q0", "Q012", "q243", " Q243", "Q243 ", "P625", "243", "Q24a").forEach {
      assertFalse(it, NearbyLandmark.isValidId(it))
      assertThrows(IllegalArgumentException::class.java) { NearbyLandmark(it, "Name", eiffelTower) }
    }
  }

  @Test
  fun rejectsBlankNames() {
    listOf("", " ", "\n\t").forEach {
      assertThrows(IllegalArgumentException::class.java) { NearbyLandmark("Q243", it, eiffelTower) }
    }
  }

  @Test
  fun exceptionsKeepTheirCause() {
    val cause = RuntimeException("boom")

    assertEquals(cause, NearbyLandmarkException.Network(cause).cause)
    assertEquals(cause, NearbyLandmarkException.ServiceUnavailable("busy", cause).cause)
    assertEquals(cause, NearbyLandmarkException.InvalidResponse("bad", cause).cause)
    assertEquals("busy", NearbyLandmarkException.ServiceUnavailable("busy").message)
  }
}
