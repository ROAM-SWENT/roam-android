// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.wishlist

import com.github.roamswent.roam.model.location.Coordinates
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class WishlistScanCleanerTest {
  private val repository = mockk<WishlistRepository>(relaxed = true)
  private var created = 0
  private val cleaner = WishlistScanCleaner {
    created++
    repository
  }
  private val eiffel = Coordinates(48.8581, 2.2941)

  private fun item(key: String, location: Coordinates? = null) =
      WishlistItem(key, "owner", "guide-$key", "Name", 0L, location)

  private fun wishlist(vararg items: WishlistItem) {
    coEvery { repository.getWishlist() } returns items.toList()
  }

  @Test
  fun removesTheEntryWithTheScannedQid() = runTest {
    wishlist(item("Q243"), item("Q1"))

    assertEquals(1, cleaner.removeScanned("Q243", null))

    coVerify(exactly = 1) { repository.removeFromWishlist("Q243") }
    coVerify(exactly = 0) { repository.removeFromWishlist("Q1") }
  }

  @Test
  fun removesLegacyEntriesByCoordinateKeyOrStoredLocation() = runTest {
    val cell = WishlistMonumentKey.fromCoordinates(eiffel)
    wishlist(
        item(cell),
        item("ref_alice~g", Coordinates(48.8584, 2.2944)),
        item("ref_alice~other", Coordinates(10.0, 10.0)),
        item("ref_alice~nolocation"),
    )

    assertEquals(2, cleaner.removeScanned("Q243", eiffel))

    coVerify { repository.removeFromWishlist(cell) }
    coVerify { repository.removeFromWishlist("ref_alice~g") }
    coVerify(exactly = 0) { repository.removeFromWishlist("ref_alice~other") }
    coVerify(exactly = 0) { repository.removeFromWishlist("ref_alice~nolocation") }
  }

  @Test
  fun keepsQidEntriesOfOtherMonumentsEvenWhenNearby() = runTest {
    wishlist(item("Q2", eiffel))

    assertEquals(0, cleaner.removeScanned(null, eiffel))
    assertEquals(0, cleaner.removeScanned("Q243", eiffel))

    coVerify(exactly = 0) { repository.removeFromWishlist(any()) }
  }

  @Test
  fun ignoresInvalidQidAndDoesNothingWithoutAnyIdentity() = runTest {
    assertEquals(0, cleaner.removeScanned("not-a-qid", null))
    assertEquals(0, cleaner.removeScanned(null, null))

    assertEquals(0, created)
  }

  @Test
  fun invalidQidFallsBackToTheMonumentLocation() = runTest {
    val cell = WishlistMonumentKey.fromCoordinates(eiffel)
    wishlist(item(cell))

    assertEquals(1, cleaner.removeScanned("bad", eiffel))
  }

  @Test
  fun withoutLocationOnlyTheMatchingQidIsRemoved() = runTest {
    wishlist(item("48858_2294"), item("Q243"), item("Q1"))

    assertEquals(1, cleaner.removeScanned("Q243", null))

    coVerify(exactly = 1) { repository.removeFromWishlist("Q243") }
    coVerify(exactly = 0) { repository.removeFromWishlist("48858_2294") }
  }
}
