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
    val differentDate = ShowcaseMonument("id", "Name", "Location", "thumb-a", discoveryDate = 1L)
    val dated = ShowcaseMonument("id", "Name", "Location", "thumb-a", discoveryDate = 1L)
    val sameDated = ShowcaseMonument("id", "Name", "Location", "thumb-a", discoveryDate = 1L)

    assertEquals(first, same)
    assertEquals(first.hashCode(), same.hashCode())
    assertNotEquals(first, differentPhoto)
    assertNotEquals(first, differentDate)
    assertEquals(dated, sameDated)
    assertEquals(dated.hashCode(), sameDated.hashCode())
    assertNotEquals(first, "not a monument")
  }

  @Test
  fun defaultLocationAndPhotoReferenceIsAbsent() {
    val monument = ShowcaseMonument("id", "Name")

    assertEquals("", monument.location)
    assertEquals(null, monument.photoReference)
    assertEquals(null, monument.discoveryDate)
  }

  @Test
  fun equalityUsesPhotoByteContents() {
    val first = ShowcaseMonument("id", "Name", photoBytes = byteArrayOf(1, 2, 3))
    val same = ShowcaseMonument("id", "Name", photoBytes = byteArrayOf(1, 2, 3))
    val different = ShowcaseMonument("id", "Name", photoBytes = byteArrayOf(1, 2, 4))

    assertEquals(first, same)
    assertEquals(first.hashCode(), same.hashCode())
    assertNotEquals(first, different)
  }
}
