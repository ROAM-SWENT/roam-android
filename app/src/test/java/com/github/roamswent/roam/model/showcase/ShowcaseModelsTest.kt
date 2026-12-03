// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.showcase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ShowcaseModelsTest {
  @Test
  fun equalityIncludesPhotoReferenceAndAllFields() {
    val first = ShowcaseMonument("id", "Name", "Location", "thumb-a")
    val same = ShowcaseMonument("id", "Name", "Location", "thumb-a")
    val differentPhoto = ShowcaseMonument("id", "Name", "Location", "thumb-b")

    assertEquals(first, same)
    assertEquals(first.hashCode(), same.hashCode())
    assertNotEquals(first, differentPhoto)
    assertNotEquals(first, "not a monument")
  }

  @Test
  fun defaultLocationAndPhotoReferenceIsAbsent() {
    val monument = ShowcaseMonument("id", "Name")

    assertEquals("", monument.location)
    assertEquals(null, monument.photoReference)
  }
}
