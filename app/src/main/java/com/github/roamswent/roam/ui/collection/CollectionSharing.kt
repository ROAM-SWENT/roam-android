// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Google Antigravity <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.collection

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.components.ProfilePicture
import com.github.roamswent.roam.ui.friends.FriendsSearchField
import com.github.roamswent.roam.ui.friends.filterByUsernameQuery
import com.github.roamswent.roam.ui.theme.accentContainer
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.onAccentContainer
import com.github.roamswent.roam.ui.theme.secondaryText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GuideSharingDialog(
    guideId: String,
    monumentName: String,
    shareSettings: MonumentShareSettings,
    friends: List<CollectionFriend>,
    isLoadingFriends: Boolean,
    friendsError: Exception?,
    isSaving: Boolean,
    onRetryLoadingFriends: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (ShareAudience, Set<String>) -> Unit,
) {
  var audience by remember(guideId) { mutableStateOf(shareSettings.audience) }
  val selectedFriendUids =
      remember(guideId) {
        mutableStateSetOf<String>().apply { addAll(shareSettings.sharedWithUids) }
      }
  var friendsQuery by remember(guideId) { mutableStateOf("") }
  val filteredFriends =
      remember(friends, friendsQuery) {
        filterByUsernameQuery(friends, friendsQuery, CollectionFriend::username)
      }
  val selectedRecipients =
      selectedFriendUids.filter { selectedUid -> friends.any { it.uid == selectedUid } }.toSet()
  val selectedCount =
      if (audience == ShareAudience.ALL_FRIENDS) friends.size else selectedRecipients.size
  val canShare =
      !isSaving &&
          (audience != ShareAudience.SELECTED_FRIENDS ||
              (!isLoadingFriends && friendsError == null && selectedRecipients.isNotEmpty()))
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
      onDismissRequest = onDismiss,
      sheetState = sheetState,
      modifier = Modifier.semantics { testTag = C.Tag.collection_share_dialog },
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
          text = stringResource(R.string.collection_share_new_title),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
      )
      Text(
          text = stringResource(R.string.collection_share_new_message, monumentName),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.secondaryText,
      )
      ShareAudienceOption(
          label = stringResource(R.string.collection_share_new_none),
          icon = { Icon(Icons.Default.Lock, contentDescription = null) },
          selected = audience == ShareAudience.NONE,
          tag = C.Tag.collection_share_audience_none,
          onSelect = {
            audience = ShareAudience.NONE
            selectedFriendUids.clear()
          },
      )
      ShareAudienceOption(
          label = stringResource(R.string.collection_share_new_all_friends),
          icon = { Icon(Icons.Default.Group, contentDescription = null) },
          selected = audience == ShareAudience.ALL_FRIENDS,
          tag = C.Tag.collection_share_audience_all_friends,
          onSelect = {
            audience = ShareAudience.ALL_FRIENDS
            selectedFriendUids.clear()
            selectedFriendUids.addAll(friends.map(CollectionFriend::uid))
          },
      )
      FriendsSearchField(
          query = friendsQuery,
          onQueryChanged = { friendsQuery = it },
          modifier = Modifier.fillMaxWidth(),
      )
      when {
        isLoadingFriends -> {
          CircularProgressIndicator(
              modifier = Modifier.align(Alignment.CenterHorizontally).padding(16.dp)
          )
        }
        friendsError != null -> {
          Column {
            Text(stringResource(R.string.collection_share_friends_error))
            TextButton(onClick = onRetryLoadingFriends) {
              Text(stringResource(R.string.collection_share_retry))
            }
          }
        }
        filteredFriends.isEmpty() -> {
          Text(
              text =
                  if (friends.isEmpty()) {
                    stringResource(R.string.collection_share_no_friends)
                  } else {
                    stringResource(R.string.friends_no_users_found)
                  },
              modifier = Modifier.padding(vertical = 12.dp),
          )
        }
        else -> {
          val friendListState = rememberLazyListState()
          val friendListNestedScrollConnection = remember { friendListNestedScrollConnection() }
          LazyColumn(
              modifier =
                  Modifier.weight(1f, fill = false)
                      .fillMaxWidth()
                      .heightIn(max = 280.dp)
                      .nestedScroll(friendListNestedScrollConnection),
              state = friendListState,
              verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(filteredFriends, key = CollectionFriend::uid) { friend ->
              ShareFriendRow(
                  friend = friend,
                  selected =
                      audience == ShareAudience.ALL_FRIENDS || friend.uid in selectedFriendUids,
                  onSelectedChange = { checked ->
                    if (checked) {
                      selectedFriendUids.add(friend.uid)
                      audience =
                          if (friends.all { it.uid in selectedFriendUids }) {
                            ShareAudience.ALL_FRIENDS
                          } else {
                            ShareAudience.SELECTED_FRIENDS
                          }
                    } else {
                      if (audience == ShareAudience.ALL_FRIENDS) {
                        selectedFriendUids.clear()
                        selectedFriendUids.addAll(friends.map(CollectionFriend::uid))
                      }
                      selectedFriendUids.remove(friend.uid)
                      if (selectedFriendUids.none { uid -> friends.any { it.uid == uid } }) {
                        audience = ShareAudience.NONE
                      } else {
                        audience = ShareAudience.SELECTED_FRIENDS
                      }
                    }
                  },
              )
            }
          }
        }
      }
      Text(
          text =
              pluralStringResource(
                  R.plurals.collection_share_selected_friends,
                  selectedCount,
                  selectedCount,
              ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.secondaryText,
          modifier = Modifier.align(Alignment.End),
      )
      Row(
          modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 24.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Button(
            onClick = onDismiss,
            enabled = !isSaving,
            modifier = Modifier.weight(1f).semantics { testTag = C.Tag.collection_share_cancel },
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.cardContainer,
                    contentColor = MaterialTheme.accentIcon,
                ),
        ) {
          Text(stringResource(R.string.collection_share_cancel))
        }
        Button(
            onClick = {
              onConfirm(
                  audience,
                  if (audience == ShareAudience.SELECTED_FRIENDS) selectedRecipients
                  else emptySet(),
              )
            },
            enabled = canShare,
            modifier = Modifier.weight(1f).semantics { testTag = C.Tag.collection_share_confirm },
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.accentContainer,
                    contentColor = MaterialTheme.onAccentContainer,
                ),
        ) {
          Text(stringResource(R.string.collection_share_new_confirm))
        }
      }
    }
  }
}

internal fun consumeFriendListPostScroll(
    available: Offset,
): Offset = Offset(x = 0f, y = available.y)

internal fun consumeFriendListPostFling(
    available: Velocity,
): Velocity = Velocity(x = 0f, y = available.y)

internal fun friendListNestedScrollConnection(): NestedScrollConnection =
    object : NestedScrollConnection {
      override fun onPostScroll(
          consumed: Offset,
          available: Offset,
          source: NestedScrollSource,
      ): Offset = consumeFriendListPostScroll(available)

      override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
          consumeFriendListPostFling(available)
    }

@Composable
private fun ShareAudienceOption(
    label: String,
    icon: @Composable () -> Unit,
    selected: Boolean,
    tag: String,
    onSelect: () -> Unit,
) {
  Surface(
      modifier =
          Modifier.fillMaxWidth()
              .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
              .semantics { testTag = tag },
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.cardContainer,
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      icon()
      Text(
          text = label,
          style = MaterialTheme.typography.bodyLarge,
          modifier = Modifier.weight(1f).padding(start = 12.dp),
      )
      RadioButton(selected = selected, onClick = null)
    }
  }
}

@Composable
private fun ShareFriendRow(
    friend: CollectionFriend,
    selected: Boolean,
    onSelectedChange: (Boolean) -> Unit,
) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .toggleable(
                  value = selected,
                  role = Role.Checkbox,
                  onValueChange = onSelectedChange,
              )
              .semantics { testTag = C.Tag.collection_share_friend },
      verticalAlignment = Alignment.CenterVertically,
  ) {
    ProfilePicture(
        name = friend.username,
        avatarBytes = friend.avatarBytes,
        modifier = Modifier.size(48.dp),
    )
    Text(
        text = friend.username,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.weight(1f).padding(start = 12.dp),
    )
    Surface(
        modifier = Modifier.size(24.dp),
        shape = CircleShape,
        color = if (selected) MaterialTheme.accentContainer else MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.onAccentContainer,
        border =
            if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      if (selected) {
        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
      }
    }
  }
}
