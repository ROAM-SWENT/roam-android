// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Google Antigravity <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.collection

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.components.ProfileBubble
import com.github.roamswent.roam.ui.theme.LoadingTextPrimary
import com.github.roamswent.roam.ui.theme.LoadingTextSecondary
import com.github.roamswent.roam.ui.theme.accentContainer
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.isDark
import com.github.roamswent.roam.ui.theme.onAccentContainer

/** Renders the collection title, search, filters, and gallery action. */
@Composable
internal fun CollectionHeader(
    title: String?,
    profileName: String,
    profileAvatarBytes: ByteArray?,
    onProfileClicked: () -> Unit,
    onBackClick: (() -> Unit)?,
    query: String,
    hasGuides: Boolean,
    onQueryChange: (String) -> Unit,
    readOnly: Boolean,
    showWishlist: Boolean,
    showFavoritesOnly: Boolean,
    onShowFavoritesOnlyChange: (Boolean) -> Unit,
    onShowWishlist: (Boolean) -> Unit,
    onPickFromGallery: () -> Unit,
) {
  Row(
      modifier =
          Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    if (onBackClick != null) {
      IconButton(
          onClick = onBackClick,
          modifier = Modifier.semantics { testTag = C.Tag.collection_back_button },
      ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.collection_back_description),
            tint =
                if (MaterialTheme.isDark) MaterialTheme.colorScheme.onBackground
                else LoadingTextPrimary,
        )
      }
    }
    Text(
        text = title ?: stringResource(R.string.collection_title),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color =
            if (MaterialTheme.isDark) MaterialTheme.colorScheme.onBackground
            else LoadingTextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier.weight(1f).padding(vertical = 8.dp).semantics {
              testTag = C.Tag.collection_title
            },
    )
    ProfileBubble(
        name = profileName,
        avatarBytes = profileAvatarBytes,
        onClick = onProfileClicked,
        testTag = C.Tag.collection_profile_button,
    )
  }
  if (!readOnly || hasGuides) {
    CollectionSearchBar(
        query = query,
        onQueryChange = onQueryChange,
        hint =
            stringResource(
                when {
                  readOnly -> R.string.friend_collection_search_hint
                  showWishlist -> R.string.collection_search_hint_wishlist
                  showFavoritesOnly -> R.string.collection_search_hint_favorites
                  else -> R.string.collection_search_hint
                }
            ),
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
    )
  }
  if (!readOnly) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
    ) {
      CollectionFilterChips(
          favoritesOnly = showFavoritesOnly,
          showWishlist = showWishlist,
          onChange = {
            onShowWishlist(false)
            onShowFavoritesOnlyChange(it)
          },
          onWishlist = { onShowWishlist(true) },
          modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
      )
      CollectionGalleryButton(onPickFromGallery)
    }
    if (showFavoritesOnly && !showWishlist) {
      CollectionInfoBanner(
          text = stringResource(R.string.collection_favorites_info),
          tag = C.Tag.collection_favorites_info,
          modifier = Modifier.padding(bottom = 12.dp),
      )
    }
  }
}

@Composable
private fun CollectionSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
) {
  val isDark = MaterialTheme.isDark
  val containerColor = MaterialTheme.cardContainer
  val textColor = if (isDark) MaterialTheme.colorScheme.onSurface else LoadingTextPrimary
  val hintColor = if (isDark) MaterialTheme.colorScheme.onSurfaceVariant else LoadingTextSecondary

  TextField(
      value = query,
      onValueChange = { if (it.length <= 40) onQueryChange(it) },
      modifier = modifier.fillMaxWidth().semantics { testTag = C.Tag.collection_search_bar },
      singleLine = true,
      textStyle = MaterialTheme.typography.bodyMedium,
      placeholder = { Text(text = hint, style = MaterialTheme.typography.bodyMedium) },
      leadingIcon = {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
        )
      },
      trailingIcon =
          if (query.isNotEmpty()) {
            {
              IconButton(
                  onClick = { onQueryChange("") },
                  modifier = Modifier.semantics { testTag = C.Tag.collection_search_clear_button },
              ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription =
                        stringResource(R.string.collection_search_clear_description),
                )
              }
            }
          } else {
            null
          },
      shape = RoundedCornerShape(16.dp),
      colors =
          TextFieldDefaults.colors(
              focusedContainerColor = containerColor,
              unfocusedContainerColor = containerColor,
              disabledContainerColor = containerColor,
              focusedTextColor = textColor,
              unfocusedTextColor = textColor,
              focusedLeadingIconColor = hintColor,
              unfocusedLeadingIconColor = hintColor,
              focusedTrailingIconColor = hintColor,
              unfocusedTrailingIconColor = hintColor,
              focusedPlaceholderColor = hintColor,
              unfocusedPlaceholderColor = hintColor,
              focusedIndicatorColor = Color.Transparent,
              unfocusedIndicatorColor = Color.Transparent,
              disabledIndicatorColor = Color.Transparent,
          ),
  )
}

/** The collection filters, including the separate wishlist. */
@Composable
private fun CollectionFilterChips(
    favoritesOnly: Boolean,
    showWishlist: Boolean,
    onChange: (Boolean) -> Unit,
    onWishlist: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Row(
      modifier = modifier,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    CollectionFilterChip(
        label = stringResource(R.string.collection_filter_all),
        selected = !favoritesOnly && !showWishlist,
        onClick = { onChange(false) },
        tag = C.Tag.collection_filter_all,
    )
    CollectionFilterChip(
        label = stringResource(R.string.collection_filter_favorites),
        selected = favoritesOnly && !showWishlist,
        onClick = { onChange(true) },
        tag = C.Tag.collection_filter_favorites,
        icon = Icons.Outlined.FavoriteBorder,
    )
    CollectionFilterChip(
        label = stringResource(R.string.collection_filter_wishlist),
        selected = showWishlist,
        onClick = onWishlist,
        tag = C.Tag.collection_filter_wishlist,
        icon = Icons.Outlined.BookmarkBorder,
    )
  }
}

@Composable
private fun CollectionGalleryButton(onPickFromGallery: () -> Unit) {
  IconButton(
      onClick = onPickFromGallery,
      modifier = Modifier.semantics { testTag = C.Tag.collection_gallery_button },
  ) {
    Icon(
        imageVector = Icons.Rounded.AddPhotoAlternate,
        contentDescription = stringResource(R.string.scan_gallery_description),
        tint = MaterialTheme.accentIcon,
    )
  }
}

@Composable
private fun CollectionFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    icon: ImageVector? = null,
) {
  val isDark = MaterialTheme.isDark
  val selectedContainer = MaterialTheme.accentContainer
  val selectedContent = MaterialTheme.onAccentContainer
  val container = MaterialTheme.cardContainer
  val content = if (isDark) MaterialTheme.colorScheme.onSurfaceVariant else LoadingTextSecondary
  FilterChip(
      selected = selected,
      onClick = onClick,
      label = {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
      },
      leadingIcon =
          if (icon != null) {
            {
              Icon(
                  imageVector = icon,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
              )
            }
          } else {
            null
          },
      shape = RoundedCornerShape(50),
      colors =
          FilterChipDefaults.filterChipColors(
              containerColor = container,
              labelColor = content,
              iconColor = content,
              selectedContainerColor = selectedContainer,
              selectedLabelColor = selectedContent,
              selectedLeadingIconColor = selectedContent,
          ),
      border = null,
      modifier = Modifier.semantics { testTag = tag },
  )
}
