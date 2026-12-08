// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.model.achievement

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementCatalogTest {

  @Test
  fun catalogAll_hasExpectedEightEntriesInOrderWithUniqueFieldsAndPositiveTargets() {
    val expectedOrder =
        listOf(
            "first_discovery",
            "monuments_5",
            "monuments_10",
            "cities_3",
            "first_share",
            "shares_5",
            "first_friend",
            "friends_5",
        )

    assertEquals(8, AchievementCatalog.all.size)
    assertEquals(expectedOrder, AchievementCatalog.all.map { it.id })
    assertEquals(expectedOrder.toSet(), AchievementCatalog.ids)
    assertEquals(8, AchievementCatalog.all.map { it.titleRes }.toSet().size)
    assertEquals(8, AchievementCatalog.all.map { it.descriptionRes }.toSet().size)
    assertTrue(AchievementCatalog.all.all { it.condition.targetCount > 0 })
  }

  @Test
  fun lookupHelpers_matchValidIdsAndRejectInvalidInputs() {
    for (definition in AchievementCatalog.all) {
      assertTrue("${definition.id} should be valid", AchievementCatalog.isValidId(definition.id))
      assertEquals(definition, AchievementCatalog.findById(definition.id))
    }

    val invalidIds =
        listOf(
            "",
            " ",
            "   ",
            " first_discovery",
            "first_discovery ",
            "unknown_achievement",
            "FIRST_DISCOVERY",
            "Monuments_5",
            "friends_10",
        )
    for (invalid in invalidIds) {
      assertFalse("'$invalid' should not be valid", AchievementCatalog.isValidId(invalid))
      assertNull("'$invalid' should not resolve", AchievementCatalog.findById(invalid))
    }
  }

  @Test
  fun achievementCondition_enforcesPositiveTargetCount() {
    for (invalidTarget in listOf(0, -1, Int.MIN_VALUE)) {
      val exception =
          try {
            AchievementCondition(AchievementMetric.SAVED_SCANS, invalidTarget)
            null
          } catch (e: IllegalArgumentException) {
            e
          }
      assertNotNull("Expected IllegalArgumentException for targetCount=$invalidTarget", exception)
    }

    val boundary = AchievementCondition(AchievementMetric.SAVED_SCANS, 1)
    assertEquals(AchievementMetric.SAVED_SCANS, boundary.metric)
    assertEquals(1, boundary.targetCount)
  }

  @Test
  fun achievementProgress_computesUnlockedStateAndClampsCount() {
    val definition = requireNotNull(AchievementCatalog.findById(AchievementCatalog.ID_MONUMENTS_5))

    val lockedNegative = AchievementProgress(definition, currentCount = -3, unlockedAtMillis = null)
    assertFalse(lockedNegative.isUnlocked)
    assertEquals(5, lockedNegative.targetCount)
    assertEquals(0, lockedNegative.clampedCount)

    val lockedZero = AchievementProgress(definition, currentCount = 0, unlockedAtMillis = null)
    assertFalse(lockedZero.isUnlocked)
    assertEquals(0, lockedZero.clampedCount)

    val lockedInRange = AchievementProgress(definition, currentCount = 3, unlockedAtMillis = null)
    assertFalse(lockedInRange.isUnlocked)
    assertEquals(3, lockedInRange.clampedCount)

    val unlockedAtTarget =
        AchievementProgress(definition, currentCount = 5, unlockedAtMillis = 1_700_000_000_000L)
    assertTrue(unlockedAtTarget.isUnlocked)
    assertEquals(5, unlockedAtTarget.clampedCount)

    val unlockedOverTarget =
        AchievementProgress(definition, currentCount = 12, unlockedAtMillis = 1_700_000_000_000L)
    assertTrue(unlockedOverTarget.isUnlocked)
    assertEquals(5, unlockedOverTarget.clampedCount)
  }

  @Test
  fun achievementRepositoryExceptions_preserveMessageCauseAndAchievementId() {
    val unauth = AchievementRepositoryException.UnauthenticatedUser()
    assertEquals("User must be signed in", unauth.message)
    assertNull(unauth.cause)

    val invalidUid = AchievementRepositoryException.InvalidUid()
    assertEquals("Invalid user UID", invalidUid.message)
    assertNull(invalidUid.cause)

    val unknown = AchievementRepositoryException.UnknownAchievementId("bad_id")
    assertEquals("bad_id", unknown.achievementId)
    assertTrue(unknown.message.orEmpty().contains("bad_id"))
    assertNull(unknown.cause)

    val denied = AchievementRepositoryException.PermissionDenied()
    assertEquals("Permission denied while reading achievements", denied.message)
    assertNull(denied.cause)

    val rootCause = IllegalStateException("boom")
    val failure = AchievementRepositoryException.FirestoreFailure(rootCause)
    assertEquals("Firestore achievement operation failed", failure.message)
    assertSame(rootCause, failure.cause)
  }

  @Test
  fun catalogEntries_matchServerAchievementCatalogInCloudFunctionsExactly() {
    val serverFile = locateServerAchievementsFile()
    val serverContent = serverFile.readText()
    val catalogBlockMatch =
        Regex("""export\s+const\s+ACHIEVEMENT_CATALOG[^=]*=\s*\{([\s\S]*?)\};""")
            .find(serverContent)
            ?: error("Could not find ACHIEVEMENT_CATALOG in ${serverFile.path}")

    val entryMatches =
        Regex("""(\w+)\s*:\s*\{\s*metric\s*:\s*"([A-Z_]+)"\s*,\s*target\s*:\s*(\d+)\s*,?\s*\}""")
            .findAll(catalogBlockMatch.groupValues[1])
            .toList()

    val parsedIds = entryMatches.map { it.groupValues[1] }
    assertEquals(
        "Duplicate IDs found in server ACHIEVEMENT_CATALOG",
        parsedIds.size,
        parsedIds.toSet().size,
    )

    val serverCatalog = entryMatches.associate { match ->
      val id = match.groupValues[1]
      val metric = match.groupValues[2]
      val target = match.groupValues[3].toInt()
      id to (metric to target)
    }
    val clientCatalog =
        AchievementCatalog.all.associate { definition ->
          definition.id to (definition.condition.metric.name to definition.condition.targetCount)
        }

    assertEquals(clientCatalog, serverCatalog)
  }

  private fun locateServerAchievementsFile(): File {
    val candidates =
        listOf(
            File("functions/src/achievements.ts"),
            File("../functions/src/achievements.ts"),
        )
    return candidates.firstOrNull { it.isFile }
        ?: error("Could not locate functions/src/achievements.ts from ${File(".").absolutePath}")
  }
}
