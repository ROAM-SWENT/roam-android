/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.model.showcase

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationName
import com.github.roamswent.roam.model.location.LocationNameResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.kotlin.mock

class FirestoreShowcaseRepositoryTest {
  @Test
  fun mapsSavedGuidesToShowcaseMonumentsWithResolvedLocations() = runTest {
    val photo = byteArrayOf(1, 2, 3)
    val repository =
        FirestoreShowcaseRepository(
            savedGuideRepository =
                FakeSavedGuideRepository(
                    listOf(
                        Guide(
                            id = "guide-1",
                            photoBytes = photo,
                            monumentName = "Tower",
                            confidence = 1.0,
                            history = "",
                            facts = emptyList(),
                            culture = "",
                            location = Coordinates(46.2, 6.1),
                        )
                    )
                ),
            locationNameResolver =
                LocationNameResolver { LocationName(city = "Geneva", country = "Switzerland") },
            firestore = mock(),
            auth = mock(),
        )

    assertEquals(
        listOf(
            ShowcaseMonument(
                id = "guide-1",
                name = "Tower",
                location = "Geneva, Switzerland",
                photoBytes = photo,
            )
        ),
        repository.getAvailableMonuments(),
    )
  }

  private class FakeSavedGuideRepository(private val guides: List<Guide>) : SavedGuideRepository {
    override suspend fun addGuide(guide: Guide): Guide = guide

    override suspend fun removeGuide(guideId: String) = Unit

    override suspend fun setFavorite(guideId: String, isFavorite: Boolean) = Unit

    override suspend fun setLocation(guideId: String, location: Coordinates?) = Unit

    override suspend fun getSavedGuides(): List<Guide> = guides

    override fun observeSavedGuides(): Flow<List<Guide>> = emptyFlow()

    override suspend fun getGuide(guideId: String): Guide? = guides.find { it.id == guideId }
  }
}
