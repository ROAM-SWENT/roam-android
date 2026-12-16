// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.ui.theme.CollectionPlaceholderIcon
import com.github.roamswent.roam.ui.theme.LoadingTextPrimary
import com.github.roamswent.roam.ui.theme.LoadingTextSecondary
import com.github.roamswent.roam.ui.theme.isDark

/**
 * The app's empty state: an icon above a short title and a hint, all centered.
 *
 * @param icon Decorative icon naming the kind of content that is missing.
 * @param title What is empty.
 * @param subtitle Hint saying how content gets here.
 * @param modifier Modifier applied to the whole block.
 * @param iconModifier Modifier applied to the icon, for example to tag it.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    iconModifier: Modifier = Modifier,
) {
  Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint =
            if (MaterialTheme.isDark) MaterialTheme.colorScheme.onSurfaceVariant
            else CollectionPlaceholderIcon,
        modifier = iconModifier.size(56.dp),
    )
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color =
            if (MaterialTheme.isDark) MaterialTheme.colorScheme.onBackground
            else LoadingTextPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 16.dp),
    )
    Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color =
            if (MaterialTheme.isDark) MaterialTheme.colorScheme.onSurfaceVariant
            else LoadingTextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 4.dp),
    )
  }
}
