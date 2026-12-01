// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.nearby

import com.github.roamswent.roam.model.location.Coordinates
import java.util.Locale
import kotlinx.coroutines.CancellationException

/**
 * Finds nearby landmarks with the Wikidata Query Service v2 ([ENDPOINT]).
 *
 * Data flow and privacy: each search sends Wikimedia the user's position coarsened to 3 decimals
 * (about 110 m, see [WikidataLandmarkQuery]), the device language, and a User-Agent naming the app
 * and its version. Nothing else is sent: no account, no ROAM data. Wikidata content is public
 * domain (CC0), so the returned names and descriptions need no attribution.
 *
 * Every call makes one request and nothing is cached here: callers decide when a new search is
 * needed, following [NearbySearchPolicy].
 */
class WikidataNearbyLandmarkRepository
internal constructor(
    private val transport: SparqlTransport,
    private val language: () -> String = { Locale.getDefault().language },
) : NearbyLandmarkRepository {

  /** Creates a repository that queries [ENDPOINT], identifying itself as [userAgent]. */
  constructor(userAgent: String) : this(HttpSparqlTransport(userAgent))

  override suspend fun landmarksAround(center: Coordinates): List<NearbyLandmark> {
    val query = WikidataLandmarkQuery.build(center, language())
    val json =
        try {
          transport.query(query)
        } catch (e: NearbyLandmarkException) {
          throw e
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          throw NearbyLandmarkException.ServiceUnavailable("Landmark request failed", e)
        }
    return WikidataLandmarkParser.parse(json)
  }

  companion object {
    /** SPARQL endpoint of the Wikidata Query Service v2. May be renamed when v2 replaces v1. */
    const val ENDPOINT = "https://query-next.wikidata.org/sparql"

    /** Public project page, given in the User-Agent as Wikimedia's policy asks. */
    private const val PROJECT_URL = "https://github.com/ROAM-SWENT/roam-android"

    /**
     * The User-Agent for app version [appVersion], in the format the Wikimedia User-Agent policy
     * recommends: `RoamAndroid/<version> (<project url>)`. A blank or unusual version is written as
     * `unknown`.
     */
    fun userAgent(appVersion: String?): String {
      val version = appVersion?.takeIf { VERSION_REGEX.matches(it) } ?: "unknown"
      return "RoamAndroid/$version ($PROJECT_URL)"
    }

    private val VERSION_REGEX = Regex("^[A-Za-z0-9._-]{1,32}$")
  }
}
