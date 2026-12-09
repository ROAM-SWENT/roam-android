// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini 3.8 Flash <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Mistral Vibe <vibe@mistral.ai>

package com.github.roamswent.roam.model.guide

import com.github.roamswent.roam.model.ai.GuideMilestone
import com.github.roamswent.roam.model.ai.GuideSection
import com.github.roamswent.roam.model.location.Coordinates
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideFirestoreMapperTest {
  private val guide =
      Guide(
          id = "guide-id",
          photoBytes = byteArrayOf(1, 2, 3),
          monumentName = "Eiffel Tower",
          confidence = 0.92,
          history = "Built in 1889.",
          facts = listOf("330 meters tall"),
          culture = "A symbol of Paris.",
          sections = listOf(GuideSection("Architecture", "A detailed paragraph.")),
          interestCount = 1,
          overview = "An iron landmark.",
          timeline = listOf(GuideMilestone(1889, "Opened.")),
          location = Coordinates(48.8584, 2.2945),
          discoveryDate = 1_798_000_000_000,
      )

  @Test
  fun fieldsRoundTripAllGuideInformationAndPhotoBytes() {
    val fields = GuideFirestoreMapper.toFields(guide)
    val restored = GuideFirestoreMapper.fromFields(guide.id, fields)

    assertEquals(guide, restored)
    assertEquals(guide.hashCode(), restored.hashCode())
    assertTrue((fields.getValue("photo") as Blob).toBytes().contentEquals(guide.photoBytes))
  }

  @Test
  fun fromFieldsRejectsMissingGuideInformation() {
    val fields = GuideFirestoreMapper.toFields(guide).toMutableMap()
    fields.remove("history")

    assertThrows(IllegalStateException::class.java) {
      GuideFirestoreMapper.fromFields(guide.id, fields)
    }
  }

  @Test
  fun monumentLocationRoundTripsIndependentlyOfTheScanLocation() {
    val withLandmark = guide.copy(location = null, monumentLocation = Coordinates(48.85826, 2.2945))

    val restored =
        GuideFirestoreMapper.fromFields(guide.id, GuideFirestoreMapper.toFields(withLandmark))

    assertEquals(withLandmark, restored)
    assertEquals(withLandmark.hashCode(), restored.hashCode())
    assertNull(restored.location)
    assertNotEquals(withLandmark, withLandmark.copy(monumentLocation = null))
  }

  @Test
  fun missingOrMalformedMonumentLocationIsReadAsNullWithoutFailingTheGuide() {
    val fields = GuideFirestoreMapper.toFields(guide.copy(monumentLocation = Coordinates(1.0, 2.0)))
    val key = GuideFirestoreMapper.MONUMENT_LOCATION_FIELD

    for (legacy in listOf(fields - key, fields + (key to mapOf("latitude" to 91)))) {
      val restored = GuideFirestoreMapper.fromFields(guide.id, legacy)
      assertNull(restored.monumentLocation)
      assertEquals(guide.location, restored.location)
    }
  }

  @Test
  fun fromFieldsSupportsLegacyGuidesWithoutLocationOrDiscoveryDate() {
    val fields = GuideFirestoreMapper.toFields(guide).toMutableMap()
    fields.remove("location")
    fields.remove("discoveryDate")

    val restored = GuideFirestoreMapper.fromFields(guide.id, fields)

    assertEquals(null, restored.location)
    assertEquals(null, restored.discoveryDate)
  }

  @Test
  fun oldGuidesStillLoadWithTheirInterestContentAndWithoutNewFields() {
    val legacy = guide.copy(overview = null, timeline = emptyList())

    val fields = GuideFirestoreMapper.toFields(legacy)

    assertFalse(fields.containsKey("overview"))
    assertFalse(fields.containsKey("timeline"))
    assertEquals(legacy, GuideFirestoreMapper.fromFields(guide.id, fields))
  }

  @Test
  fun wikidataIdRoundTripsExactly() {
    val withQid = guide.copy(wikidataId = "Q243")

    val fields = GuideFirestoreMapper.toFields(withQid)
    val restored = GuideFirestoreMapper.fromFields(guide.id, fields)

    assertEquals("Q243", fields[GuideFirestoreMapper.WIKIDATA_ID_FIELD])
    assertEquals(withQid, restored)
    assertEquals(withQid.hashCode(), restored.hashCode())
  }

  @Test
  fun missingWikidataIdIsNotWrittenAndReadsAsNull() {
    val fields = GuideFirestoreMapper.toFields(guide)

    assertFalse(fields.containsKey(GuideFirestoreMapper.WIKIDATA_ID_FIELD))
    assertNull(GuideFirestoreMapper.fromFields(guide.id, fields).wikidataId)
  }

  @Test
  fun languageRoundTripsAndIsTrimmed() {
    val withLanguage = guide.copy(language = "fr")

    val fields = GuideFirestoreMapper.toFields(withLanguage)
    assertEquals("fr", fields[GuideFirestoreMapper.LANGUAGE_FIELD])
    assertEquals(withLanguage, GuideFirestoreMapper.fromFields(guide.id, fields))
    assertEquals(
        withLanguage.hashCode(),
        GuideFirestoreMapper.fromFields(guide.id, fields).hashCode(),
    )

    val padded = GuideFirestoreMapper.toFields(guide.copy(language = " fr "))
    assertEquals("fr", padded[GuideFirestoreMapper.LANGUAGE_FIELD])
    assertEquals("fr", GuideFirestoreMapper.fromFields(guide.id, padded).language)
  }

  @Test
  fun nullOrBlankLanguageIsOmittedFromTheStoredFields() {
    assertFalse(
        GuideFirestoreMapper.toFields(guide).containsKey(GuideFirestoreMapper.LANGUAGE_FIELD)
    )
    assertFalse(
        GuideFirestoreMapper.toFields(guide.copy(language = ""))
            .containsKey(GuideFirestoreMapper.LANGUAGE_FIELD)
    )
    assertFalse(
        GuideFirestoreMapper.toFields(guide.copy(language = " \t "))
            .containsKey(GuideFirestoreMapper.LANGUAGE_FIELD)
    )
  }

  @Test
  fun legacyBlankOrNonStringLanguageReadsAsNullAndKeepsTheGuide() {
    val legacyFields = GuideFirestoreMapper.toFields(guide).toMutableMap()
    legacyFields.remove(GuideFirestoreMapper.LANGUAGE_FIELD)
    assertNull(GuideFirestoreMapper.fromFields(guide.id, legacyFields).language)
    assertEquals(guide, GuideFirestoreMapper.fromFields(guide.id, legacyFields))

    listOf<Any>("", " \t ", 123, 1.5, true, listOf("fr"), mapOf("tag" to "fr")).forEach { stored ->
      val fields =
          GuideFirestoreMapper.toFields(guide) + (GuideFirestoreMapper.LANGUAGE_FIELD to stored)

      val restored = GuideFirestoreMapper.fromFields(guide.id, fields)
      assertNull("expected null language for $stored", restored.language)
      assertEquals("guide changed for $stored", guide, restored)
    }
  }

  @Test
  fun legacyGuideWithOnlyTheOriginalFieldsLoadsWithoutWikidataId() {
    val legacyFields =
        mapOf<String, Any>(
            "photo" to Blob.fromBytes(byteArrayOf(1, 2, 3)),
            "monumentName" to "Eiffel Tower",
            "confidence" to 0.92,
            "history" to "Built in 1889.",
            "facts" to listOf("330 meters tall"),
            "culture" to "A symbol of Paris.",
        )

    val restored = GuideFirestoreMapper.fromFields(guide.id, legacyFields)

    assertEquals("Eiffel Tower", restored.monumentName)
    assertNull(restored.wikidataId)
  }

  @Test
  fun unusableStoredWikidataIdReadsAsNullAndKeepsTheGuide() {
    listOf<Any>("", "Q0", "Q012", "q243", " Q243 ", "Q24a", "https://www.wikidata.org/wiki/Q243")
        .plus(listOf(243L, 243.0, true, listOf("Q243"), mapOf("id" to "Q243")))
        .forEach { stored ->
          val fields =
              GuideFirestoreMapper.toFields(guide) +
                  (GuideFirestoreMapper.WIKIDATA_ID_FIELD to stored)

          val restored = GuideFirestoreMapper.fromFields(guide.id, fields)

          assertNull("expected null for $stored", restored.wikidataId)
          assertEquals("guide changed for $stored", guide, restored)
        }
  }

  @Test
  fun timelineReadsFirestoreIntegersAndSkipsInvalidOptionalRows() {
    val fields =
        GuideFirestoreMapper.toFields(guide) +
            ("timeline" to
                listOf(
                    mapOf("year" to 1889L, "event" to "Opened."),
                    5,
                    mapOf("year" to 0L, "event" to "Invalid."),
                    mapOf(
                        "year" to Int.MIN_VALUE.toLong(),
                        "event" to "Outside the supported range.",
                    ),
                    mapOf("year" to Long.MAX_VALUE, "event" to "Outside the supported range."),
                    mapOf("year" to "1900", "event" to "Invalid."),
                    mapOf("year" to 1900L, "event" to 5),
                    mapOf("year" to 1900L, "event" to ""),
                ))

    assertEquals(guide.timeline, GuideFirestoreMapper.fromFields(guide.id, fields).timeline)
  }

  @Test
  fun overviewAndTimelineChangesAffectSavedGuideEquality() {
    assertNotEquals(guide, guide.copy(overview = "A revised introduction."))
    assertNotEquals(guide, guide.copy(timeline = emptyList()))
  }

  @Test
  fun favoriteStateRoundTrips() {
    val favorite = guide.copy(isFavorite = true)

    val fields = GuideFirestoreMapper.toFields(favorite)

    assertEquals(true, fields.getValue(GuideFirestoreMapper.FAVORITE_FIELD))
    assertEquals(favorite, GuideFirestoreMapper.fromFields(guide.id, fields))
  }

  @Test
  fun fromFieldsTreatsLegacyGuidesWithoutFavoriteFlagAsNotFavorite() {
    val fields = GuideFirestoreMapper.toFields(guide.copy(isFavorite = true)).toMutableMap()
    fields.remove(GuideFirestoreMapper.FAVORITE_FIELD)

    assertEquals(false, GuideFirestoreMapper.fromFields(guide.id, fields).isFavorite)
  }

  @Test
  fun sharingSettingsRoundTripWithExplicitRecipientsAndDismissals() {
    val customSharingGuide =
        guide.copy(
            shareSettings =
                MonumentShareSettings(
                    audience = ShareAudience.SELECTED_FRIENDS,
                    sharedWithUids = setOf("uid-b", "uid-a"),
                    dismissedByUids = setOf("uid-z", "uid-y"),
                    sharedAtMillis = 1_800_000_000_123,
                ),
        )

    val fields = GuideFirestoreMapper.toFields(customSharingGuide)

    assertEquals(
        ShareAudience.SELECTED_FRIENDS.name,
        fields[GuideFirestoreMapper.SHARE_AUDIENCE_FIELD],
    )
    assertEquals(listOf("uid-a", "uid-b"), fields[GuideFirestoreMapper.SHARED_WITH_UIDS_FIELD])
    assertEquals(listOf("uid-y", "uid-z"), fields[GuideFirestoreMapper.DISMISSED_BY_UIDS_FIELD])
    assertEquals(Timestamp(Date(1_800_000_000_123)), fields[GuideFirestoreMapper.SHARED_AT_FIELD])

    val restored = GuideFirestoreMapper.fromFields(customSharingGuide.id, fields)
    assertEquals(customSharingGuide, restored)
  }

  @Test
  fun toFieldsAlwaysWritesAudienceAndOmitsEmptyRecipientSets() {
    val fields = GuideFirestoreMapper.toFields(guide)

    assertEquals(ShareAudience.NONE.name, fields[GuideFirestoreMapper.SHARE_AUDIENCE_FIELD])
    assertFalse(fields.containsKey(GuideFirestoreMapper.SHARED_WITH_UIDS_FIELD))
    assertFalse(fields.containsKey(GuideFirestoreMapper.DISMISSED_BY_UIDS_FIELD))
    assertFalse(fields.containsKey(GuideFirestoreMapper.SHARED_AT_FIELD))
  }

  @Test
  fun legacyOrInvalidShareDatesAreNullEvenWhenDiscoveryDateIsPresent() {
    val fields =
        GuideFirestoreMapper.toFields(
                guide.copy(
                    shareSettings = MonumentShareSettings(audience = ShareAudience.ALL_FRIENDS)
                )
            )
            .toMutableMap()
    assertEquals(
        null,
        GuideFirestoreMapper.fromFields(guide.id, fields).shareSettings.sharedAtMillis,
    )
    fields[GuideFirestoreMapper.SHARED_AT_FIELD] = "invalid"
    assertEquals(
        null,
        GuideFirestoreMapper.fromFields(guide.id, fields).shareSettings.sharedAtMillis,
    )
  }

  @Test
  fun fromFieldsTreatsLegacyDocumentWithoutAudienceAsPrivate() {
    val fields = GuideFirestoreMapper.toFields(guide).toMutableMap()
    fields.remove(GuideFirestoreMapper.SHARE_AUDIENCE_FIELD)

    val restored = GuideFirestoreMapper.fromFields(guide.id, fields)
    assertEquals(ShareAudience.NONE, restored.shareSettings.audience)
  }

  @Test
  fun fromFieldsTreatsLegacyExploreGuidesAsAllowed() {
    val fields = GuideFirestoreMapper.toFields(guide).toMutableMap()
    fields.remove(GuideFirestoreMapper.SHARING_ELIGIBILITY_FIELD)

    assertEquals(
        SharingEligibility.ALLOWED,
        GuideFirestoreMapper.fromFields(guide.id, fields).sharingEligibility,
    )
  }

  @Test
  fun fromFieldsTreatsLegacyGuidesWithoutLocationAsUnknownEligibility() {
    val fields = GuideFirestoreMapper.toFields(guide).toMutableMap()
    fields.remove(GuideFirestoreMapper.SHARING_ELIGIBILITY_FIELD)
    fields.remove(GuideFirestoreMapper.LOCATION_FIELD)

    assertEquals(
        SharingEligibility.UNKNOWN,
        GuideFirestoreMapper.fromFields(guide.id, fields).sharingEligibility,
    )
  }

  @Test
  fun sharingEligibilityRoundTrips() {
    val tooFar = guide.copy(sharingEligibility = SharingEligibility.TOO_FAR)

    assertEquals(
        tooFar,
        GuideFirestoreMapper.fromFields(tooFar.id, GuideFirestoreMapper.toFields(tooFar)),
    )
  }

  @Test
  fun fromFieldsFallsBackToUnknownForUnrecognizedOrInvalidEligibilityType() {
    val unknownFields = GuideFirestoreMapper.toFields(guide).toMutableMap()
    unknownFields[GuideFirestoreMapper.SHARING_ELIGIBILITY_FIELD] =
        "FUTURE_UNRECOGNIZED_ELIGIBILITY"

    val restoredUnknown = GuideFirestoreMapper.fromFields(guide.id, unknownFields)
    assertEquals(SharingEligibility.UNKNOWN, restoredUnknown.sharingEligibility)

    val invalidTypeFields = GuideFirestoreMapper.toFields(guide).toMutableMap()
    invalidTypeFields[GuideFirestoreMapper.SHARING_ELIGIBILITY_FIELD] = 12345

    val restoredInvalidType = GuideFirestoreMapper.fromFields(guide.id, invalidTypeFields)
    assertEquals(SharingEligibility.UNKNOWN, restoredInvalidType.sharingEligibility)
  }

  @Test
  fun fromFieldsFallsBackToNoneForUnrecognizedOrInvalidAudienceType() {
    val unknownFields = GuideFirestoreMapper.toFields(guide).toMutableMap()
    unknownFields[GuideFirestoreMapper.SHARE_AUDIENCE_FIELD] = "FUTURE_UNRECOGNIZED_AUDIENCE"

    val restoredUnknown = GuideFirestoreMapper.fromFields(guide.id, unknownFields)
    assertEquals(ShareAudience.NONE, restoredUnknown.shareSettings.audience)

    val invalidTypeFields = GuideFirestoreMapper.toFields(guide).toMutableMap()
    invalidTypeFields[GuideFirestoreMapper.SHARE_AUDIENCE_FIELD] = 12345

    val restoredInvalidType = GuideFirestoreMapper.fromFields(guide.id, invalidTypeFields)
    assertEquals(ShareAudience.NONE, restoredInvalidType.shareSettings.audience)
  }

  @Test
  fun fromFieldsSkipsUnusableSectionRowsButKeepsTheValidOnes() {
    val fields =
        GuideFirestoreMapper.toFields(guide) +
            ("sections" to
                listOf(
                    mapOf("title" to "Architecture", "content" to "A detailed paragraph."),
                    "not a map",
                    emptyMap<String, Any>(),
                    mapOf("content" to "Content without a title"),
                    mapOf("title" to 5, "content" to "Non-string title"),
                    mapOf("title" to "Title without content"),
                    mapOf("title" to "Valid", "content" to "Valid content"),
                ))

    val restored = GuideFirestoreMapper.fromFields(guide.id, fields)

    assertEquals(
        listOf(
            GuideSection("Architecture", "A detailed paragraph."),
            GuideSection("Valid", "Valid content"),
        ),
        restored.sections,
    )

    // A sections field that is not a list at all reads as no sections.
    val notAList = GuideFirestoreMapper.toFields(guide) + ("sections" to "not a list")
    assertEquals(
        emptyList<GuideSection>(),
        GuideFirestoreMapper.fromFields(guide.id, notAList).sections,
    )
  }

  @Test
  fun fromFieldsRejectsInvalidLocationFields() {
    listOf<Any>(
            "not a map",
            mapOf("latitude" to "north", "longitude" to 2.2945),
            mapOf("latitude" to 48.8584, "longitude" to "east"),
            mapOf("latitude" to 48.8584),
            emptyMap<String, Any>(),
        )
        .forEach { location ->
          val fields =
              GuideFirestoreMapper.toFields(guide) +
                  (GuideFirestoreMapper.LOCATION_FIELD to location)

          assertThrows("expected failure for $location", IllegalStateException::class.java) {
            GuideFirestoreMapper.fromFields(guide.id, fields)
          }
        }
  }
}
