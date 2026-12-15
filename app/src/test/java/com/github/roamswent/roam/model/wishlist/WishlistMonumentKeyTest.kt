// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.wishlist

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.location.Coordinates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WishlistMonumentKeyTest {

  @Test
  fun sharedGuideKeysDistinguishOwnersAndSupportFirestoreIds() {
    val first = WishlistMonumentKey.forSharedGuide("alice", "guide.with spaces")
    assertTrue(WishlistMonumentKey.isValidKey(first))
    assertEquals(first, WishlistMonumentKey.forSharedGuide("alice", "guide.with spaces"))
    assertNotEquals(first, WishlistMonumentKey.forSharedGuide("bob", "guide.with spaces"))
    assertNotEquals(first, WishlistMonumentKey.forSharedGuide("alice", "guide.with space"))
    assertEquals("ref_alice~guide", WishlistMonumentKey.forSharedGuide("alice", "guide"))
    assertThrowsIllegalArgument("slash") { WishlistMonumentKey.forSharedGuide("alice", "a/b") }
    assertThrowsIllegalArgument("owner") { WishlistMonumentKey.forSharedGuide("a/b", "guide") }
    assertThrowsIllegalArgument("blank") { WishlistMonumentKey.forSharedGuide("alice", " ") }
    assertThrowsIllegalArgument("long") {
      WishlistMonumentKey.forSharedGuide("alice", "g".repeat(129))
    }
  }

  @Test
  fun sharedGuideKeyErrorsNameTheInvalidId() {
    val ownerError =
        assertThrows(IllegalArgumentException::class.java) {
          WishlistMonumentKey.forSharedGuide("a/b", "guide")
        }
    assertTrue(ownerError.message.orEmpty().contains("sourceOwnerUid"))
    assertTrue(ownerError.message.orEmpty().contains("a/b"))

    val guideError =
        assertThrows(IllegalArgumentException::class.java) {
          WishlistMonumentKey.forSharedGuide("alice", "x/y")
        }
    assertTrue(guideError.message.orEmpty().contains("sourceGuideId"))
    assertTrue(guideError.message.orEmpty().contains("x/y"))
  }

  @Test
  fun fromCoordinates_coarsensWithinSameCellAndDistinguishesDistinctCells() {
    val firstScan = Coordinates(48.8581, 2.2941)
    val nearbyScan = Coordinates(48.8584, 2.2944)
    val distinctCellScan = Coordinates(48.8594, 2.2954)

    val firstKey = WishlistMonumentKey.fromCoordinates(firstScan)
    val nearbyKey = WishlistMonumentKey.fromCoordinates(nearbyScan)
    val distinctKey = WishlistMonumentKey.fromCoordinates(distinctCellScan)

    assertEquals(firstKey, nearbyKey)
    assertNotEquals(firstKey, distinctKey)
  }

  @Test
  fun fromCoordinates_matchesWireCompatibleMonumentKeyFormat() {
    assertEquals("48858_2294", WishlistMonumentKey.fromCoordinates(Coordinates(48.8584, 2.2945)))
    assertEquals(
        "-33857_151215",
        WishlistMonumentKey.fromCoordinates(Coordinates(-33.8568, 151.2153)),
    )
    assertEquals("90000_0", WishlistMonumentKey.fromCoordinates(Coordinates(90.0, 0.0)))
    assertEquals("-90000_0", WishlistMonumentKey.fromCoordinates(Coordinates(-90.0, 0.0)))
  }

  @Test
  fun fromCoordinates_wrapsAntimeridianConsistently() {
    assertEquals("0_-180000", WishlistMonumentKey.fromCoordinates(Coordinates(0.0, 180.0)))
    assertEquals("0_-180000", WishlistMonumentKey.fromCoordinates(Coordinates(0.0, -180.0)))
  }

  @Test
  fun forGuide_usesCoordinateKeyWhenLocationPresentAndFallbackWhenAbsent() {
    val location = Coordinates(48.8584, 2.2945)
    val guideA = sampleGuide(id = "guide-alpha", location = location)
    val guideB = sampleGuide(id = "guide-beta", location = location)
    val unlocatedGuide = sampleGuide(id = "guide-no-loc", location = null)

    assertEquals("48858_2294", WishlistMonumentKey.forGuide("owner-1", guideA))
    assertEquals(
        WishlistMonumentKey.forGuide("owner-1", guideA),
        WishlistMonumentKey.forGuide("owner-2", guideB),
    )
    assertEquals(
        "ref_owner-1~guide-no-loc",
        WishlistMonumentKey.forGuide("owner-1", unlocatedGuide),
    )
  }

  @Test
  fun sharedGuideKeysArePerOwnerAndGuideAndMatchTheSharedGuideFormat() {
    assertEquals("ref_owner-1~guide-1", WishlistMonumentKey.forSharedGuide("owner-1", "guide-1"))
    assertNotEquals(
        WishlistMonumentKey.forSharedGuide("owner-1", "guide-1"),
        WishlistMonumentKey.forSharedGuide("owner-1", "guide-2"),
    )
    assertNotEquals(
        WishlistMonumentKey.forSharedGuide("owner-1", "guide-1"),
        WishlistMonumentKey.forSharedGuide("owner-2", "guide-1"),
    )
    assertEquals(
        "guide_5cad7c3fd275c9ff703e891e232f231fe4d4886cf766afa123682b18e20365e5",
        WishlistMonumentKey.forSharedGuide("owner-1", "guide.with spaces"),
    )
    for (invalid in listOf("", " ", "a/b", "x".repeat(129))) {
      assertThrowsIllegalArgument(invalid) {
        WishlistMonumentKey.forSharedGuide("owner-1", invalid)
      }
    }
    assertThrowsIllegalArgument("invalid owner") {
      WishlistMonumentKey.forSharedGuide("bad owner", "guide")
    }
  }

  @Test
  fun fromFallback_acceptsMaxLengthSegmentsAndRejectsInvalidInputs() {
    val maxSegment = "a".repeat(128)
    assertEquals(
        "ref_${maxSegment}~$maxSegment",
        WishlistMonumentKey.fromFallback(maxSegment, maxSegment),
    )

    val invalidSegments =
        listOf(
            "",
            "   ",
            "a/b",
            "../x",
            "a b",
            "a~b",
            "a.b",
            "a".repeat(129),
        )

    for (invalid in invalidSegments) {
      assertThrowsIllegalArgument("owner='$invalid'") {
        WishlistMonumentKey.fromFallback(invalid, "valid-guide")
      }
      assertThrowsIllegalArgument("guide='$invalid'") {
        WishlistMonumentKey.fromFallback("valid-owner", invalid)
      }
    }
  }

  @Test
  fun fromFallback_generatedKeyShouldBeValid() {
    val ownerUid = "a".repeat(128)
    val guideId = "b".repeat(128)

    val key = WishlistMonumentKey.fromFallback(ownerUid, guideId)

    assertEquals(WishlistMonumentKey.MAX_KEY_LENGTH, key.length)
    assertTrue(WishlistMonumentKey.isValidKey(key))
  }

  @Test
  fun isValidKey_enforcesCharacterSetAndLengthBoundaries() {
    assertTrue(WishlistMonumentKey.isValidKey("48858_2294"))
    assertTrue(WishlistMonumentKey.isValidKey("-33857_151215"))
    assertTrue(WishlistMonumentKey.isValidKey("ref_owner-1~guide_2"))
    assertTrue(WishlistMonumentKey.isValidKey("k".repeat(WishlistMonumentKey.MAX_KEY_LENGTH)))

    val invalidKeys =
        listOf(
            "",
            "   ",
            "k".repeat(WishlistMonumentKey.MAX_KEY_LENGTH + 1),
            "48858 2294",
            "48858/2294",
            "48858.2294",
        )
    for (invalid in invalidKeys) {
      assertFalse("Expected invalid key: '$invalid'", WishlistMonumentKey.isValidKey(invalid))
    }
  }

  @Test
  fun wishlistModelsAndExceptionsPreserveFieldsAndMessages() {
    val defaultLocationItem =
        WishlistItem(
            monumentKey = "ref_owner-1~guide-1",
            sourceOwnerUid = "owner-1",
            sourceGuideId = "guide-1",
            monumentName = "Eiffel Tower",
            addedAt = 1_700_000_000_000L,
        )
    assertNull(defaultLocationItem.location)
    assertEquals("ref_owner-1~guide-1", defaultLocationItem.monumentKey)
    assertEquals("owner-1", defaultLocationItem.sourceOwnerUid)
    assertEquals("guide-1", defaultLocationItem.sourceGuideId)
    assertEquals("Eiffel Tower", defaultLocationItem.monumentName)
    assertEquals(1_700_000_000_000L, defaultLocationItem.addedAt)

    val locatedItem = defaultLocationItem.copy(location = Coordinates(48.8584, 2.2945))
    assertEquals(Coordinates(48.8584, 2.2945), locatedItem.location)

    val guide = sampleGuide(id = "guide-1", location = locatedItem.location)
    val available: ResolvedWishlistItem = ResolvedWishlistItem.Available(locatedItem, guide)
    assertEquals(locatedItem, available.item)
    assertEquals(guide, (available as ResolvedWishlistItem.Available).guide)

    assertEquals(
        listOf(
            WishlistUnavailableReason.ACCESS_REVOKED,
            WishlistUnavailableReason.GUIDE_DELETED,
            WishlistUnavailableReason.UNKNOWN,
        ),
        WishlistUnavailableReason.entries,
    )
    for (reason in WishlistUnavailableReason.entries) {
      val unavailable: ResolvedWishlistItem = ResolvedWishlistItem.Unavailable(locatedItem, reason)
      assertEquals(locatedItem, unavailable.item)
      assertEquals(reason, (unavailable as ResolvedWishlistItem.Unavailable).reason)
    }

    val cause = RuntimeException("firestore boom")
    val exceptions =
        listOf(
            WishlistRepositoryException.UnauthenticatedUser(),
            WishlistRepositoryException.InvalidUid(),
            WishlistRepositoryException.InvalidMonumentKey(),
            WishlistRepositoryException.InvalidGuideId(),
            WishlistRepositoryException.InvalidMonumentName(),
            WishlistRepositoryException.FirestoreFailure(cause),
        )
    for (exception in exceptions) {
      assertTrue(exception.message?.isNotBlank() == true)
    }
    assertSame(cause, exceptions.last().cause)
  }

  private fun sampleGuide(id: String, location: Coordinates?): Guide =
      Guide(
          id = id,
          photoBytes = byteArrayOf(1, 2, 3),
          monumentName = "Eiffel Tower",
          confidence = 0.95,
          history = "Built in 1889.",
          facts = listOf("330m tall"),
          culture = "Icon of Paris.",
          location = location,
      )

  private fun assertThrowsIllegalArgument(label: String, action: () -> Unit) {
    try {
      action()
    } catch (_: IllegalArgumentException) {
      return
    }
    throw AssertionError("Expected IllegalArgumentException for $label")
  }

  private fun guideWith(wikidataId: String?, location: Coordinates?) =
      Guide(
          photoBytes = ByteArray(0),
          monumentName = "Eiffel Tower",
          confidence = 1.0,
          history = "",
          facts = emptyList(),
          culture = "",
          location = location,
          wikidataId = wikidataId,
      )

  @Test
  fun forGuide_prefersQidOverCoordinatesAndSharesItAcrossScanSpots() {
    val first = guideWith("Q243", Coordinates(48.8581, 2.2941))
    val farAway = guideWith("Q243", Coordinates(48.9, 2.4))

    assertEquals("Q243", WishlistMonumentKey.forGuide("alice", first))
    assertEquals(
        WishlistMonumentKey.forGuide("alice", first),
        WishlistMonumentKey.forGuide("bob", farAway),
    )
    assertEquals("Q243", WishlistMonumentKey.forGuide("alice", guideWith("Q243", null)))
  }

  @Test
  fun forGuide_keepsLegacyKeysWithoutValidQid() {
    val location = Coordinates(48.8581, 2.2941)
    val expected = WishlistMonumentKey.fromCoordinates(location)

    assertEquals(expected, WishlistMonumentKey.forGuide("alice", guideWith(null, location)))
    assertEquals(expected, WishlistMonumentKey.forGuide("alice", guideWith("q243", location)))
    assertEquals(
        WishlistMonumentKey.fromFallback("alice", "id"),
        WishlistMonumentKey.forGuide("alice", guideWith(null, null).copy(id = "id")),
    )
  }

  @Test
  fun forSharedGuide_withGuideUsesQidOrFallsBackToGuideKey() {
    assertEquals("Q243", WishlistMonumentKey.forSharedGuide("alice", guideWith("Q243", null)))
    assertEquals(
        "ref_alice~g1",
        WishlistMonumentKey.forSharedGuide("alice", guideWith(null, null).copy(id = "g1")),
    )
  }

  @Test
  fun qidKeysAreValidAndRecognised() {
    assertEquals("Q1", WishlistMonumentKey.fromWikidataId("Q1"))
    assertTrue(WishlistMonumentKey.isValidKey("Q243"))
    assertEquals("Q243", WishlistMonumentKey.wikidataIdOf("Q243"))
    assertNull(WishlistMonumentKey.wikidataIdOf("48858_2294"))
    assertNull(WishlistMonumentKey.wikidataIdOf("ref_alice~Q243"))
    assertThrowsIllegalArgument("qid") { WishlistMonumentKey.fromWikidataId("243") }
  }

  @Test
  fun savedForSharedGuideMatchesTheMonumentKeyAndEntriesSavedFromThatGuide() {
    val bobEiffel = guideWith("Q243", Coordinates(48.85, 2.29)).copy(id = "bob-eiffel")
    val fromAlice = WishlistItem("Q243", "alice", "alice-eiffel", "Eiffel Tower", 1)
    val legacyFromBob = WishlistItem("48850_2290", "bob", "bob-eiffel", "Eiffel Tower", 1)
    val otherMonument = WishlistItem("Q19675", "bob", "louvre", "Louvre", 1)
    val wishlist = listOf(fromAlice, legacyFromBob, otherMonument)

    assertEquals(
        listOf(fromAlice, legacyFromBob),
        WishlistMonumentKey.savedForSharedGuide(wishlist, "bob", bobEiffel),
    )
    assertEquals(
        listOf(legacyFromBob),
        WishlistMonumentKey.savedForSharedGuide(wishlist, "bob", bobEiffel.copy(wikidataId = null)),
    )
    val withoutQid = bobEiffel.copy(wikidataId = null)
    assertNull(WishlistMonumentKey.forSharedGuideOrNull("a/b", withoutQid))
    assertTrue(WishlistMonumentKey.savedForSharedGuide(wishlist, "a/b", withoutQid).isEmpty())
  }
}
