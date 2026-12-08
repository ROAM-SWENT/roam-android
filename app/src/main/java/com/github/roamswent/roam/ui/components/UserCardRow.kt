// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.ui.theme.LoadingTextPrimary
import com.github.roamswent.roam.ui.theme.isDark

/**
 * Avatar and username of a user card, between optional [leading] and [trailing] content. The avatar
 * spans the username and the optional [subtitle] shown below it.
 */
@Composable
internal fun UserCardRow(
    username: String,
    avatarBytes: ByteArray?,
    leading: @Composable RowScope.() -> Unit = {},
    subtitle: (@Composable ColumnScope.() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
  Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    leading()
    ProfilePicture(
        name = username,
        avatarBytes = avatarBytes,
        modifier = Modifier.size(52.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
          text = username,
          color = textPrimaryColor(),
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
      subtitle?.invoke(this)
    }
    trailing()
  }
}

@Composable
internal fun cardBackgroundColor() =
    if (MaterialTheme.isDark) MaterialTheme.colorScheme.surfaceVariant
    else MaterialTheme.colorScheme.surface

@Composable
internal fun textPrimaryColor() =
    if (MaterialTheme.isDark) MaterialTheme.colorScheme.onSurface else LoadingTextPrimary
