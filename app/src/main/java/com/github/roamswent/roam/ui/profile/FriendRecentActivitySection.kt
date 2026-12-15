// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.profile.FriendActivity
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.collection.formatDiscoveryDate
import com.github.roamswent.roam.ui.components.EmptyState
import com.github.roamswent.roam.ui.components.RoamLoadingIndicator
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.screenBackground
import com.github.roamswent.roam.ui.theme.secondaryText

/**
 * Recent activity section of a friend's profile: a title, then the latest activities or the
 * loading, empty or error state.
 *
 * @param state What the section shows under its title.
 * @param onRetry Called when the user asks to load the activity again after a failure.
 * @param modifier Modifier applied to the section.
 */
@Composable
internal fun FriendRecentActivitySection(
    state: FriendActivityUiState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Column(
      modifier = modifier.fillMaxWidth().semantics { testTag = C.Tag.friend_profile_activity },
      verticalArrangement = Arrangement.spacedBy(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
        text = stringResource(R.string.friend_profile_activity_title),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    )
    when (state) {
      FriendActivityUiState.Loading ->
          RoamLoadingIndicator(
              message = stringResource(R.string.friend_profile_activity_loading),
              testTag = C.Tag.friend_profile_activity_loading,
          )
      FriendActivityUiState.Error ->
          ProfileErrorCard(
              message = stringResource(R.string.friend_profile_activity_error),
              onRetry = onRetry,
              tag = C.Tag.friend_profile_activity_error,
              retryTag = C.Tag.friend_profile_activity_retry,
          )
      is FriendActivityUiState.Loaded ->
          if (state.activities.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.History,
                title = stringResource(R.string.friend_profile_activity_empty_title),
                subtitle = stringResource(R.string.friend_profile_activity_empty_subtitle),
                modifier =
                    Modifier.padding(vertical = 16.dp).semantics {
                      testTag = C.Tag.friend_profile_activity_empty
                    },
            )
          } else {
            ActivityCard(state.activities)
          }
    }
  }
}

/**
 * A failure inside a friend's profile, with a button to try again.
 *
 * @param message What failed.
 * @param onRetry Called when the button is selected.
 * @param tag Test tag of the card.
 * @param retryTag Test tag of the button.
 */
@Composable
internal fun ProfileErrorCard(
    message: String,
    onRetry: () -> Unit,
    tag: String,
    retryTag: String,
) {
  Card(
      modifier = Modifier.fillMaxWidth().semantics { testTag = tag },
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
      )
      OutlinedButton(
          onClick = onRetry,
          modifier = Modifier.heightIn(min = 48.dp).semantics { testTag = retryTag },
          // The default outline has the color of the card in dark mode.
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Text(stringResource(R.string.friend_profile_retry))
      }
    }
  }
}

@Composable
private fun ActivityCard(activities: List<FriendActivity>) {
  Card(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
      activities.forEach { activity -> ActivityRow(activity) }
    }
  }
}

@Composable
private fun ActivityRow(activity: FriendActivity) {
  val icon: ImageVector
  val label: String
  when (activity) {
    is FriendActivity.Scan -> {
      icon = Icons.Outlined.AccountBalance
      label = stringResource(R.string.friend_profile_activity_scanned, activity.monumentName)
    }
    is FriendActivity.Share -> {
      icon = Icons.Outlined.Share
      label = stringResource(R.string.friend_profile_activity_shared, activity.monumentName)
    }
    is FriendActivity.AchievementUnlocked -> {
      icon = Icons.Outlined.EmojiEvents
      label =
          stringResource(
              R.string.friend_profile_activity_unlocked,
              stringResource(activity.achievement.titleRes),
          )
    }
  }
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .padding(horizontal = 16.dp, vertical = 8.dp)
              .semantics(mergeDescendants = true) { testTag = C.Tag.friend_profile_activity_row },
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.accentIcon,
        modifier = Modifier.size(24.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
          text = label,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
          text = formatDiscoveryDate(activity.occurredAtMillis),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.secondaryText,
      )
    }
  }
}

/** Every state of the section, one under the other. */
@Composable
private fun RecentActivityPreview(darkTheme: Boolean) {
  SampleAppTheme(darkTheme = darkTheme, dynamicColor = false) {
    Column(
        modifier = Modifier.background(MaterialTheme.screenBackground).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
      listOf(
              FriendActivityUiState.Loaded(
                  listOf(
                      FriendActivity.Share("Eiffel Tower", 1_796_000_000_000L),
                      FriendActivity.AchievementUnlocked(
                          AchievementCatalog.all.first(),
                          1_795_900_000_000L,
                      ),
                      FriendActivity.Scan("Eiffel Tower", 1_795_900_000_000L),
                  )
              ),
              FriendActivityUiState.Loaded(emptyList()),
              FriendActivityUiState.Loading,
              FriendActivityUiState.Error,
          )
          .forEach { FriendRecentActivitySection(state = it, onRetry = {}) }
    }
  }
}

@Preview(name = "Friend activity - Light", widthDp = 360)
@Composable
internal fun FriendRecentActivityLightPreview() = RecentActivityPreview(darkTheme = false)

@Preview(name = "Friend activity - Dark", widthDp = 360)
@Composable
internal fun FriendRecentActivityDarkPreview() = RecentActivityPreview(darkTheme = true)

@Preview(name = "Friend activity - French", widthDp = 360, locale = "fr")
@Composable
internal fun FriendRecentActivityFrenchPreview() = RecentActivityPreview(darkTheme = false)
