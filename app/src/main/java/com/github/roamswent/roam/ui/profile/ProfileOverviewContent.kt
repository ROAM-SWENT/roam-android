// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.components.ProfilePicture
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.guideCalloutContainer
import com.github.roamswent.roam.ui.theme.profileTabActiveContainer
import com.github.roamswent.roam.ui.theme.profileTabActiveContent
import com.github.roamswent.roam.ui.theme.profileTabInactiveContent
import com.github.roamswent.roam.ui.theme.profileTabTrackContainer
import com.github.roamswent.roam.ui.theme.secondaryText

/** Top-level tabs displayed on the Profile screen. */
enum class ProfileTab {
  /** Summary view showing the user's profile header, stats, and achievements. */
  Overview,

  /** Account management and application preferences. */
  Settings,
}

/**
 * Display model for the compact header card on the Profile Overview tab.
 *
 * @property initial Fallback initial rendered when [avatarBytes] is absent.
 * @property displayName Primary display name (username or email fallback).
 * @property email User's email address, hidden when blank.
 * @property provider Sign-in provider label, hidden when blank.
 * @property avatarBytes Optional encoded profile picture bytes.
 */
data class ProfileOverviewHeader(
    val initial: String,
    val displayName: String,
    val email: String,
    val provider: String,
    val avatarBytes: ByteArray?,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is ProfileOverviewHeader) return false
    return initial == other.initial &&
        displayName == other.displayName &&
        email == other.email &&
        provider == other.provider &&
        avatarBytes.contentEquals(other.avatarBytes)
  }

  override fun hashCode(): Int {
    var result = initial.hashCode()
    result = 31 * result + displayName.hashCode()
    result = 31 * result + email.hashCode()
    result = 31 * result + provider.hashCode()
    result = 31 * result + (avatarBytes?.contentHashCode() ?: 0)
    return result
  }
}

/**
 * Pill-inside-pill switcher allowing the user to switch between [ProfileTab.Overview] and
 * [ProfileTab.Settings].
 *
 * @param selectedTab Currently active [ProfileTab].
 * @param onTabSelected Callback invoked when a tab is selected.
 * @param modifier Modifier applied to the outer tab track container.
 */
@Composable
fun ProfileTabSelector(
    selectedTab: ProfileTab,
    onTabSelected: (ProfileTab) -> Unit,
    modifier: Modifier = Modifier,
) {
  val tabs =
      listOf(
          Triple(ProfileTab.Overview, R.string.profile_tab_overview, C.Tag.profile_tab_overview),
          Triple(ProfileTab.Settings, R.string.profile_tab_settings, C.Tag.profile_tab_settings),
      )
  Surface(
      modifier = modifier.fillMaxWidth(),
      shape = CircleShape,
      color = MaterialTheme.profileTabTrackContainer,
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup().padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      tabs.forEach { (tab, labelRes, tag) ->
        val isSelected = selectedTab == tab
        Surface(
            modifier =
                Modifier.weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(CircleShape)
                    .selectable(
                        selected = isSelected,
                        role = Role.Tab,
                        onClick = { onTabSelected(tab) },
                    )
                    .testTag(tag),
            shape = CircleShape,
            color = if (isSelected) MaterialTheme.profileTabActiveContainer else Color.Transparent,
        ) {
          Box(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              contentAlignment = Alignment.Center,
          ) {
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color =
                    if (isSelected) {
                      MaterialTheme.profileTabActiveContent
                    } else {
                      MaterialTheme.profileTabInactiveContent
                    },
                textAlign = TextAlign.Center,
            )
          }
        }
      }
    }
  }
}

/**
 * Overview tab body displaying a compact profile header card followed by optional stats and
 * achievements slots.
 *
 * @param header Profile summary displayed in the header card.
 * @param modifier Modifier applied to the overview column container.
 * @param statsSection Optional slot rendered below the header card for user statistics.
 * @param activitySection Optional slot rendered below [statsSection] for the activity graph.
 * @param achievementsSection Optional slot rendered below [activitySection] for achievements.
 * @param showcaseSection Optional slot rendered at the end of the overview.
 */
@Composable
fun ProfileOverviewContent(
    header: ProfileOverviewHeader,
    modifier: Modifier = Modifier,
    statsSection: @Composable () -> Unit = {},
    activitySection: @Composable () -> Unit = {},
    achievementsSection: @Composable () -> Unit = {},
    showcaseSection: @Composable () -> Unit = {},
) {
  Column(
      modifier = modifier.fillMaxWidth().testTag(C.Tag.profile_overview_container),
      verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag(C.Tag.profile_overview_header_card),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
    ) {
      Row(
          modifier = Modifier.fillMaxWidth().padding(18.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        ProfilePicture(
            name = header.initial,
            avatarBytes = header.avatarBytes,
            modifier = Modifier.size(56.dp),
            textStyle = MaterialTheme.typography.headlineSmall,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
              text = header.displayName,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
          )
          if (header.email.isNotBlank()) {
            Text(
                text = header.email,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.secondaryText,
            )
          }
          if (header.provider.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.guideCalloutContainer,
            ) {
              Text(
                  text = header.provider,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }
      }
    }
    statsSection()
    activitySection()
    achievementsSection()
    showcaseSection()
  }
}
