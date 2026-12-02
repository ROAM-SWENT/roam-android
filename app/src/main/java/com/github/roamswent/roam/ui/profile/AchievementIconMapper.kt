// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Share
import androidx.compose.ui.graphics.vector.ImageVector
import com.github.roamswent.roam.model.achievement.AchievementCatalog

/**
 * Maps an [AchievementCatalog] identifier to its corresponding Material Outlined badge icon.
 *
 * @param achievementId Stable achievement identifier from [AchievementCatalog].
 * @return The [ImageVector] representing [achievementId], or [Icons.Outlined.EmojiEvents] as a
 *   fallback for unrecognized identifiers.
 */
fun achievementIconFor(achievementId: String): ImageVector =
    when (achievementId) {
      AchievementCatalog.ID_FIRST_DISCOVERY -> Icons.Outlined.LocationOn
      AchievementCatalog.ID_MONUMENTS_5 -> Icons.Outlined.AccountBalance
      AchievementCatalog.ID_MONUMENTS_10 -> Icons.Outlined.EmojiEvents
      AchievementCatalog.ID_CITIES_3 -> Icons.Outlined.Public
      AchievementCatalog.ID_FIRST_SHARE -> Icons.Outlined.Share
      AchievementCatalog.ID_SHARES_5 -> Icons.Outlined.IosShare
      AchievementCatalog.ID_FIRST_FRIEND -> Icons.Outlined.PersonAdd
      AchievementCatalog.ID_FRIENDS_5 -> Icons.Outlined.Group
      else -> Icons.Outlined.EmojiEvents
    }
