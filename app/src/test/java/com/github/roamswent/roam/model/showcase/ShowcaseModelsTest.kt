// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.showcase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ShowcaseModelsTest {
  @Test
  fun equalityIncludesPhotoBytesAndAllFields() {
    val first = ShowcaseMonument("id", "Name", "Location", byteArrayOf(1, 2))
    val same = ShowcaseMonument("id", "Name", "Location", byteArrayOf(1, 2))
    val differentPhoto = ShowcaseMonument("id", "Name", "Location", byteArrayOf(1, 3))

    assertEquals(first, same)
    assertEquals(first.hashCode(), same.hashCode())
    assertNotEquals(first, differentPhoto)
    assertNotEquals(first, "not a monument")
  }

  @Test
  fun defaultLocationAndPhotoAreEmpty() {
    val monument = ShowcaseMonument("id", "Name")

    assertEquals("", monument.location)
    assertEquals(0, monument.photoBytes.size)
  }
}
