// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.model.achievement

import com.github.roamswent.roam.R

/** Static catalog of starter achievements supported by the application. */
object AchievementCatalog {
  /** Achievement ID for scanning and saving the first monument. */
  const val ID_FIRST_DISCOVERY = "first_discovery"

  /** Achievement ID for discovering 5 unique monuments. */
  const val ID_MONUMENTS_5 = "monuments_5"

  /** Achievement ID for discovering 10 unique monuments. */
  const val ID_MONUMENTS_10 = "monuments_10"

  /** Achievement ID for discovering monuments in 3 different cities. */
  const val ID_CITIES_3 = "cities_3"

  /** Achievement ID for sharing the first monument with friends. */
  const val ID_FIRST_SHARE = "first_share"

  /** Achievement ID for sharing 5 monuments with friends. */
  const val ID_SHARES_5 = "shares_5"

  /** Achievement ID for adding the first friend on Roam. */
  const val ID_FIRST_FRIEND = "first_friend"

  /** Achievement ID for connecting with 5 friends on Roam. */
  const val ID_FRIENDS_5 = "friends_5"

  /** Ordered list of all starter [AchievementDefinition] entries. */
  val all: List<AchievementDefinition> =
      listOf(
          AchievementDefinition(
              id = ID_FIRST_DISCOVERY,
              titleRes = R.string.achievement_first_discovery_title,
              descriptionRes = R.string.achievement_first_discovery_description,
              condition = AchievementCondition(AchievementMetric.SAVED_SCANS, 1),
          ),
          AchievementDefinition(
              id = ID_MONUMENTS_5,
              titleRes = R.string.achievement_monuments_5_title,
              descriptionRes = R.string.achievement_monuments_5_description,
              condition = AchievementCondition(AchievementMetric.UNIQUE_MONUMENTS, 5),
          ),
          AchievementDefinition(
              id = ID_MONUMENTS_10,
              titleRes = R.string.achievement_monuments_10_title,
              descriptionRes = R.string.achievement_monuments_10_description,
              condition = AchievementCondition(AchievementMetric.UNIQUE_MONUMENTS, 10),
          ),
          AchievementDefinition(
              id = ID_CITIES_3,
              titleRes = R.string.achievement_cities_3_title,
              descriptionRes = R.string.achievement_cities_3_description,
              condition = AchievementCondition(AchievementMetric.DISTINCT_CITIES, 3),
          ),
          AchievementDefinition(
              id = ID_FIRST_SHARE,
              titleRes = R.string.achievement_first_share_title,
              descriptionRes = R.string.achievement_first_share_description,
              condition = AchievementCondition(AchievementMetric.SHARED_MONUMENTS, 1),
          ),
          AchievementDefinition(
              id = ID_SHARES_5,
              titleRes = R.string.achievement_shares_5_title,
              descriptionRes = R.string.achievement_shares_5_description,
              condition = AchievementCondition(AchievementMetric.SHARED_MONUMENTS, 5),
          ),
          AchievementDefinition(
              id = ID_FIRST_FRIEND,
              titleRes = R.string.achievement_first_friend_title,
              descriptionRes = R.string.achievement_first_friend_description,
              condition = AchievementCondition(AchievementMetric.ACCEPTED_FRIENDS, 1),
          ),
          AchievementDefinition(
              id = ID_FRIENDS_5,
              titleRes = R.string.achievement_friends_5_title,
              descriptionRes = R.string.achievement_friends_5_description,
              condition = AchievementCondition(AchievementMetric.ACCEPTED_FRIENDS, 5),
          ),
      )

  private val byId: Map<String, AchievementDefinition> = all.associateBy { it.id }

  /** Set of all valid achievement IDs in the catalog. */
  val ids: Set<String> = byId.keys

  /**
   * Returns the [AchievementDefinition] matching [id], or `null` if [id] is not in the catalog.
   *
   * @param id The achievement identifier to look up.
   * @return The matching [AchievementDefinition], or `null`.
   */
  fun findById(id: String): AchievementDefinition? = byId[id]

  /**
   * Returns `true` if [id] is a valid catalog achievement identifier.
   *
   * @param id The achievement identifier to validate.
   * @return `true` if [id] exists in [all], `false` otherwise.
   */
  fun isValidId(id: String): Boolean = id in byId
}
