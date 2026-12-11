// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.explore

import android.icu.text.RelativeDateTimeFormatter
import android.icu.text.RelativeDateTimeFormatter.RelativeDateTimeUnit
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.location.MonumentLocality
import com.github.roamswent.roam.model.location.resolveMonumentLocality
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.ui.components.ProfilePicture
import com.github.roamswent.roam.ui.theme.OnBrand
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.isDark
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Shows a monument's personal and shared scans, with wishlist actions for shared-only markers. */
@Composable
internal fun ExploreMonumentGroupPreview(
    group: ExploreMonumentPinGroup,
    friends: List<ExploreFriendMonuments>,
    personalProfileName: String,
    personalAvatarBytes: ByteArray?,
    mapArtwork: Map<String?, MarkerAvatarArtwork>,
    viewModel: ExploreViewModel,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onGuideClick: (ExploreMonumentPin) -> Unit,
    modifier: Modifier = Modifier,
) {
  var hasExpanded by rememberSaveable { mutableStateOf(false) }
  val first = group.first
  val monument = first.monument
  val photoMonument =
      remember(group) {
        group.pins.firstOrNull { it.monument.photoBytes.isNotEmpty() }?.monument ?: monument
      }
  val profiles = remember(friends) { friends.associateBy { it.ownerUid } }
  val ownerPositions =
      remember(group) {
        group.ownerUids.filterNotNull().withIndex().associate { it.value to it.index + 1 }
      }
  val context = LocalContext.current
  val locality by
      produceState<MonumentLocality?>(null, monument.coordinates, context) {
        value = resolveMonumentLocality(context, monument.coordinates)
      }
  // Own scans are already in the collection, so mixed stacks need no wishlist lookup.
  val wishlistPin = first as? ExploreSharedPin
  val monumentKey = remember(wishlistPin) { wishlistPin?.wishlistKey() }
  val alternateKeys =
      remember(group, monumentKey) {
        if (monumentKey == null) emptySet() else group.wishlistKeys() - monumentKey
      }
  var wishlistCheckAttempt by remember(monumentKey) { mutableStateOf(0) }
  val wishlistStatus by
      key(monumentKey, wishlistCheckAttempt) {
        produceState(ExploreWishlistStatus.LOADING) {
          if (monumentKey != null) value = viewModel.checkWishlist(monumentKey, alternateKeys)
        }
      }
  val writes by viewModel.wishlistWrites.collectAsStateWithLifecycle()
  val writeStatus = monumentKey?.let { writes[it] }
  // A write waiting for the server is shown as saved: Firestore sends it once online.
  val saved =
      wishlistStatus == ExploreWishlistStatus.SAVED ||
          writeStatus == ExploreWishlistWriteStatus.PENDING ||
          writeStatus == ExploreWishlistWriteStatus.SAVED
  val canAdd = wishlistStatus == ExploreWishlistStatus.NOT_SAVED && !saved
  val wishlistLabel =
      stringResource(
          if (saved) R.string.explore_friend_wishlist_saved
          else R.string.explore_friend_wishlist_add
      )
  val wishlistingFriends by
      produceState(emptyList<PublicProfile>(), monumentKey, hasExpanded) {
        if (hasExpanded && monumentKey != null) {
          value = viewModel.friendsWhoWishlisted(monumentKey, alternateKeys)
        }
      }
  val wishlistFailed = writeStatus == ExploreWishlistWriteStatus.FAILED && !saved
  val friendCount = ownerPositions.size
  val countLabel =
      pluralStringResource(
          if (group.hasPersonal) R.plurals.explore_monument_scanned_by_you_and_friends
          else R.plurals.explore_friend_scanned_count,
          friendCount,
          friendCount,
      )
  val viewGuide = stringResource(R.string.explore_view_guide)
  val onViewGuide = { onGuideClick(first) }
  val onAdd: () -> Unit = { wishlistPin?.let(viewModel::addToWishlist) }

  ExplorePreviewSurface(
      modifier = modifier,
      isExpanded = expanded,
      onExpand = {
        onExpandedChange(true)
        hasExpanded = true
      },
  ) {
    if (expanded) {
      Column(
          modifier =
              Modifier.fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(EXPLORE_PREVIEW_PADDING),
          verticalArrangement = Arrangement.spacedBy(EXPLORE_PREVIEW_GAP),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          PreviewTitle(monument.name, Modifier.weight(1f))
          ExplorePreviewDismissButton(isExpanded = true, onClick = { onExpandedChange(false) })
        }
        ExploreMonumentPhoto(
            photoMonument,
            Modifier.fillMaxWidth().height(EXPLORE_PREVIEW_PHOTO_HEIGHT),
        )
        PreviewLocation(locality)
        Text(countLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        for (pin in group.pins) {
          val owner = pin.ownerUid
          val friend = profiles[owner]
          val avatarName =
              if (owner == null) personalProfileName
              else previewFriendName(friend?.profile, ownerPositions.getValue(owner))
          MonumentScanRow(
              label =
                  if (owner == null) stringResource(R.string.explore_monument_scan_you)
                  else avatarName,
              avatarName = avatarName,
              avatarBytes =
                  if (owner == null) personalAvatarBytes else friend?.profile?.avatarBytes,
              scanDate =
                  if (owner == null) pin.monument.scanDate
                  else friend?.scanDates?.get(pin.monument.guideId),
              action =
                  stringResource(
                      if (owner == null) R.string.explore_monument_read_your_guide
                      else R.string.explore_friend_read_guide
                  ),
          ) {
            onGuideClick(pin)
          }
        }
        HorizontalDivider()
        if (wishlistingFriends.isNotEmpty()) {
          WishlistAttribution(wishlistingFriends, profiles, mapArtwork)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(EXPLORE_PREVIEW_GAP)) {
          OutlinedButton(
              onClick = onViewGuide,
              modifier = Modifier.weight(1f),
              border = BorderStroke(PREVIEW_ACTION_BORDER, MaterialTheme.accentIcon),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.accentIcon),
          ) {
            Text(viewGuide)
          }
          if (wishlistPin != null) {
            Button(
                onClick = onAdd,
                enabled = canAdd,
                modifier = Modifier.weight(1f),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.accentIcon,
                        contentColor =
                            if (MaterialTheme.isDark) MaterialTheme.colorScheme.surface
                            else OnBrand,
                    ),
            ) {
              Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, null)
              Text(wishlistLabel, modifier = Modifier.padding(start = PREVIEW_INLINE_GAP))
            }
          }
        }
        if (wishlistPin != null) {
          WishlistFeedback(wishlistStatus, saved, wishlistFailed) { wishlistCheckAttempt++ }
          Row(horizontalArrangement = Arrangement.spacedBy(PREVIEW_INLINE_GAP)) {
            Icon(
                Icons.Outlined.Info,
                contentDescription = null,
                modifier = Modifier.size(PREVIEW_INLINE_ICON_SIZE),
                tint = MaterialTheme.accentIcon,
            )
            Text(
                stringResource(R.string.explore_friend_collection_info),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    } else {
      Column(Modifier.fillMaxWidth().padding(EXPLORE_PREVIEW_PADDING)) {
        Row(horizontalArrangement = Arrangement.spacedBy(EXPLORE_PREVIEW_GAP)) {
          ExploreMonumentPhoto(photoMonument, Modifier.size(EXPLORE_PREVIEW_THUMBNAIL_SIZE))
          Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(PREVIEW_INLINE_GAP),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              PreviewTitle(monument.name, Modifier.weight(1f))
              ExplorePreviewDismissButton(isExpanded = false, onClick = onDismiss)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PREVIEW_INLINE_GAP),
            ) {
              PreviewAvatarStack(
                  group.visibleOwnerUids.map(mapArtwork::getValue),
                  group.additionalOwnerCount,
              )
              Text(
                  if (!group.hasPersonal && friendCount == 1) {
                    val name = previewFriendName(profiles[first.ownerUid]?.profile, 1)
                    stringResource(R.string.explore_friend_scanned_by, name)
                  } else countLabel,
                  style = MaterialTheme.typography.bodySmall,
              )
            }
            PreviewLocation(locality)
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) { GuideAction(viewGuide, onClick = onViewGuide) }
          if (wishlistPin != null) {
            IconButton(
                onClick = onAdd,
                enabled = canAdd,
                colors =
                    IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.accentIcon),
            ) {
              Icon(
                  if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                  wishlistLabel,
              )
            }
          }
        }
        if (wishlistPin != null) {
          WishlistFeedback(wishlistStatus, saved, wishlistFailed) { wishlistCheckAttempt++ }
        }
      }
    }
  }
}

@Composable
private fun WishlistAttribution(
    friends: List<PublicProfile>,
    mapFriends: Map<String, ExploreFriendMonuments>,
    mapArtwork: Map<String?, MarkerAvatarArtwork>,
) {
  val avatars = mutableListOf<MarkerAvatarArtwork>()
  for (friend in friends.take(MAX_STACKED_AVATARS)) {
    key(friend.uid) {
      val mapAvatar = mapArtwork[friend.uid]
      avatars +=
          if (mapAvatar != null && mapFriends[friend.uid]?.profile == friend) mapAvatar
          else rememberMarkerAvatarArtwork(friend.username, friend.avatarBytes)
    }
  }
  Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PREVIEW_INLINE_GAP),
  ) {
    PreviewAvatarStack(avatars, friends.size - avatars.size, useWishlistColors = true)
    Text(
        stringResource(R.string.explore_friend_wishlisted_by, friends.joinToString { it.username }),
        style = MaterialTheme.typography.bodyMedium,
    )
  }
}

@Composable
private fun MonumentScanRow(
    label: String,
    avatarName: String,
    avatarBytes: ByteArray?,
    scanDate: Long?,
    action: String,
    onGuideClick: () -> Unit,
) {
  Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(EXPLORE_PREVIEW_GAP),
  ) {
    ProfilePicture(
        name = avatarName,
        avatarBytes = avatarBytes,
        modifier = Modifier.size(SCAN_AVATAR_SIZE),
        textStyle = MaterialTheme.typography.labelSmall,
    )
    Column(Modifier.weight(1f)) {
      Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
      if (scanDate != null) {
        Text(
            text = remember(scanDate) { relativeScanDate(scanDate) },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    GuideAction(
        action,
        Modifier.weight(1f),
        onGuideClick,
    )
  }
}

/** Formats a scan date relative to today using the largest nonzero calendar unit. */
private fun relativeScanDate(timestamp: Long): String {
  val zone = ZoneId.systemDefault()
  val today = LocalDate.now(zone)
  val scanDay = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
  val formatter = RelativeDateTimeFormatter.getInstance()
  val years = ChronoUnit.YEARS.between(today, scanDay)
  val months = ChronoUnit.MONTHS.between(today, scanDay)
  val weeks = ChronoUnit.WEEKS.between(today, scanDay)
  return when {
    years != 0L -> formatter.format(years.toDouble(), RelativeDateTimeUnit.YEAR)
    months != 0L -> formatter.format(months.toDouble(), RelativeDateTimeUnit.MONTH)
    weeks != 0L -> formatter.format(weeks.toDouble(), RelativeDateTimeUnit.WEEK)
    else ->
        formatter.format(
            ChronoUnit.DAYS.between(today, scanDay).toDouble(),
            RelativeDateTimeUnit.DAY,
        )
  }
}

@Composable
private fun WishlistFeedback(
    status: ExploreWishlistStatus,
    saved: Boolean,
    writeFailed: Boolean,
    onRetry: () -> Unit,
) {
  if (!saved && status == ExploreWishlistStatus.CHECK_FAILED) {
    Column {
      Text(
          stringResource(R.string.explore_friend_wishlist_check_error),
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
      )
      TextButton(
          onClick = onRetry,
          colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.accentIcon),
      ) {
        Text(stringResource(R.string.explore_retry))
      }
    }
  } else if (writeFailed) {
    Text(
        stringResource(R.string.explore_friend_wishlist_error),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
    )
  }
}

@Composable
private fun PreviewTitle(title: String, modifier: Modifier = Modifier) {
  Text(
      title,
      modifier = modifier,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
  )
}

@Composable
private fun PreviewLocation(locality: MonumentLocality?) {
  val city = locality?.city?.takeIf { it.isNotBlank() }
  val country = locality?.country?.takeIf { it.isNotBlank() }
  val label =
      when {
        city != null && country != null ->
            stringResource(R.string.explore_monument_city_country, city, country)
        else -> city ?: country ?: stringResource(R.string.explore_monument_location_unavailable)
      }
  Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PREVIEW_INLINE_GAP),
  ) {
    Icon(
        Icons.Default.LocationOn,
        null,
        modifier = Modifier.size(PREVIEW_INLINE_ICON_SIZE),
        tint = MaterialTheme.accentIcon,
    )
    Text(label, style = MaterialTheme.typography.bodySmall)
  }
}

/** Supplies a localized, numbered label when a shared pin has no readable profile name. */
@Composable
internal fun previewFriendName(profile: PublicProfile?, position: Int): String =
    profile?.username?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.explore_friend_pin_unknown_owner, position)

/** Draws the map's avatar stack at the compact size used by Explore cards. */
@Composable
internal fun PreviewAvatarStack(
    avatars: List<MarkerAvatarArtwork>,
    extra: Int,
    useWishlistColors: Boolean = false,
) {
  val bitmap =
      rememberMarkerAvatarStack(avatars, extra, COMPACT_AVATAR_SIZE, useWishlistColors) ?: return
  val image = remember(bitmap) { bitmap.asImageBitmap() }
  val width = with(LocalDensity.current) { bitmap.width.toDp() }
  Image(
      bitmap = image,
      contentDescription = null,
      modifier = Modifier.size(width, COMPACT_AVATAR_SIZE),
  )
}

@Composable
private fun GuideAction(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
  TextButton(
      onClick = onClick,
      modifier = modifier,
      colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.accentIcon),
  ) {
    Text(label, modifier = Modifier.weight(1f, fill = false))
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
  }
}

private val PREVIEW_INLINE_GAP = 4.dp
private val COMPACT_AVATAR_SIZE = 24.dp
private val SCAN_AVATAR_SIZE = 36.dp
private val PREVIEW_INLINE_ICON_SIZE = 16.dp
private val PREVIEW_ACTION_BORDER = 1.dp
