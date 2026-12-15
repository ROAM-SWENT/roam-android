// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.wishlist

import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.monument.WikidataId
import java.security.MessageDigest
import kotlin.math.roundToInt

/**
 * Deterministic canonical monument key generator and validator for wishlist entries.
 *
 * A monument with a Wikidata QID is keyed by that QID (`Q243`), so every user who scans it shares
 * one key wherever they stood. Entries saved before QIDs existed keep their coordinate or reference
 * keys and stay valid; [wikidataIdOf] tells the two formats apart.
 *
 * Coordinate-backed keys match the coarsened grid cell representation used across monument records,
 * while guides without coordinates fall back to a reference key derived from their owner UID and
 * guide ID.
 *
 * Shared guides use [forSharedGuide], which yields either the `ref_<owner>~<guide>` key or, when
 * the guide ID is not a valid key segment, a `guide_<sha256>` key. These keys identify one guide,
 * not one monument, so they do not match coordinate keys: Explore therefore recognises the QID, the
 * per-guide and the coordinate key of a monument, and writes the QID key when it has one.
 */
object WishlistMonumentKey {
  /**
   * Maximum length permitted for a wishlist monument key document ID, accommodating the maximum
   * `ref_<128>~<128>` fallback key (4 + 128 + 1 + 128 = 261).
   */
  const val MAX_KEY_LENGTH: Int = 261

  private const val HALF_TURN_E3 = 180_000
  private const val FULL_TURN_E3 = 360_000
  private val SEGMENT_REGEX = Regex("^[A-Za-z0-9_-]{1,128}$")
  private val VALID_KEY_REGEX = Regex("^[A-Za-z0-9_~-]{1,$MAX_KEY_LENGTH}$")

  /**
   * Computes the canonical monument key of a Wikidata [wikidataId], which is the QID itself.
   *
   * @throws IllegalArgumentException if [wikidataId] is not a well-formed QID.
   */
  fun fromWikidataId(wikidataId: String): String {
    require(WikidataId.isValid(wikidataId)) { "Invalid Wikidata QID for monument key: $wikidataId" }
    return wikidataId
  }

  /** Returns the QID that [key] stands for, or null for coordinate, reference and guide keys. */
  fun wikidataIdOf(key: String): String? = key.takeIf(WikidataId::isValid)

  /**
   * Computes a canonical coordinate-based monument key from [location].
   *
   * @param location The monument's GPS coordinates.
   * @return A deterministic key in the form `"${latitudeE3}_$longitudeE3"`.
   */
  fun fromCoordinates(location: Coordinates): String {
    val cell = location.coarsened()
    val latitudeE3 = (cell.latitude * 1000).roundToInt()
    val longitudeE3 = wrapLongitude((cell.longitude * 1000).roundToInt())
    return "${latitudeE3}_$longitudeE3"
  }

  /**
   * Computes a fallback monument key when coordinates are unavailable.
   *
   * @param sourceOwnerUid The UID of the user who owns the referenced guide.
   * @param sourceGuideId The Firestore document ID of the referenced guide.
   * @return A deterministic fallback key in the form `"ref_${sourceOwnerUid}~$sourceGuideId"`.
   */
  fun fromFallback(sourceOwnerUid: String, sourceGuideId: String): String {
    require(SEGMENT_REGEX.matches(sourceOwnerUid)) {
      "Invalid sourceOwnerUid for fallback monument key: $sourceOwnerUid"
    }

    require(SEGMENT_REGEX.matches(sourceGuideId)) {
      "Invalid sourceGuideId for fallback monument key: $sourceGuideId"
    }
    return "ref_${sourceOwnerUid}~$sourceGuideId"
  }

  /**
   * Identifies one shared guide independently of its monument's coordinates. Unlike Explore's
   * coordinate keys, these keys distinguish nearby guides and different owners.
   */
  fun forSharedGuide(sourceOwnerUid: String, sourceGuideId: String): String {
    require(SEGMENT_REGEX.matches(sourceOwnerUid)) {
      "Invalid sourceOwnerUid for shared guide key: $sourceOwnerUid"
    }
    require(sourceGuideId.isNotBlank() && sourceGuideId.length <= 128 && '/' !in sourceGuideId) {
      "Invalid sourceGuideId for shared guide key: $sourceGuideId"
    }
    if (SEGMENT_REGEX.matches(sourceGuideId)) return fromFallback(sourceOwnerUid, sourceGuideId)
    val digest =
        MessageDigest.getInstance("SHA-256")
            .digest("$sourceOwnerUid\u0000$sourceGuideId".toByteArray(Charsets.UTF_8))
    return "guide_" + digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
  }

  /**
   * Identifies the monument of a guide shared by [sourceOwnerUid]: its QID when [guide] has one,
   * otherwise the per-guide key of [forSharedGuide].
   */
  fun forSharedGuide(sourceOwnerUid: String, guide: Guide): String =
      WikidataId.parseOrNull(guide.wikidataId)?.let(::fromWikidataId)
          ?: forSharedGuide(sourceOwnerUid, guide.id)

  /** [forSharedGuide], or null when [sourceOwnerUid] or the guide's id is not a valid key part. */
  fun forSharedGuideOrNull(sourceOwnerUid: String, guide: Guide): String? =
      try {
        forSharedGuide(sourceOwnerUid, guide)
      } catch (_: IllegalArgumentException) {
        null
      }

  /**
   * The entries of [wishlist] that save the monument of [guide] shared by [sourceOwnerUid]: the
   * entry under its monument key, whichever friend's guide it was saved from, and any entry saved
   * from this very guide under an older key, such as a coordinate key.
   */
  fun savedForSharedGuide(
      wishlist: Iterable<WishlistItem>,
      sourceOwnerUid: String,
      guide: Guide,
  ): List<WishlistItem> {
    val key = forSharedGuideOrNull(sourceOwnerUid, guide)
    return wishlist.filter {
      it.monumentKey == key || (it.sourceOwnerUid == sourceOwnerUid && it.sourceGuideId == guide.id)
    }
  }

  /**
   * Derives the canonical monument key for [guide]: its QID when it has one, else [fromCoordinates]
   * when [Guide.location] is present, else [fromFallback].
   *
   * @param sourceOwnerUid The UID of the user who owns [guide].
   * @param guide The guide being wishlisted.
   * @return The canonical monument key for [guide].
   */
  fun forGuide(sourceOwnerUid: String, guide: Guide): String =
      if (WikidataId.parseOrNull(guide.wikidataId) != null) {
        fromWikidataId(checkNotNull(guide.wikidataId))
      } else if (guide.location != null) {
        fromCoordinates(guide.location)
      } else {
        fromFallback(sourceOwnerUid, guide.id)
      }

  /**
   * Checks whether [key] conforms to the wishlist monument key format enforced by Firestore rules.
   *
   * @param key The candidate monument key string.
   * @return `true` if [key] is a valid monument key, `false` otherwise.
   */
  fun isValidKey(key: String): Boolean = key.matches(VALID_KEY_REGEX)

  private fun wrapLongitude(longitudeE3: Int): Int =
      Math.floorMod(longitudeE3 + HALF_TURN_E3, FULL_TURN_E3) - HALF_TURN_E3
}
