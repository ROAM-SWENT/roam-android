/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.friends

import android.icu.text.RelativeDateTimeFormatter
import android.icu.text.RelativeDateTimeFormatter.RelativeDateTimeUnit
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.github.roamswent.roam.R
import com.github.roamswent.roam.ui.components.ProfilePicture
import com.github.roamswent.roam.ui.components.cardBackgroundColor
import com.github.roamswent.roam.ui.components.textPrimaryColor
import com.github.roamswent.roam.ui.theme.CollectionPlaceholder
import com.github.roamswent.roam.ui.theme.CollectionPlaceholderIcon
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.isDark
import com.github.roamswent.roam.ui.theme.linkText
import com.github.roamswent.roam.ui.theme.secondaryText
import java.util.concurrent.TimeUnit

/**
 * A monument a friend shared with the user.
 *
 * @property ownerUid The friend who shared the monument.
 * @property guideId The shared guide, which the "Read the guide" link opens.
 * @property sharedAtMillis When the friend shared it, or null when unknown. Orders a list of cards
 *   from newest to oldest (see [sortedByMostRecentShare]).
 * @property city Where the monument is, or null while unknown.
 * @property country Where the monument is, or null while unknown.
 * @property photoBytes Encoded photo of the monument, or null to show a placeholder.
 */
data class SharedMonumentCardState(
    val ownerUid: String,
    val guideId: String,
    val friendName: String?,
    val friendAvatarBytes: ByteArray? = null,
    val sharedAtMillis: Long? = null,
    val monumentName: String,
    val city: String? = null,
    val country: String? = null,
    val photoBytes: ByteArray? = null,
    val isWishlisted: Boolean = false,
) {
  /** Unique across friends, meant to be the key of the card in a list. */
  val id: String
    get() = "$ownerUid/$guideId"
}

/** Orders cards from the most recent share to the oldest; cards without a date come last. */
fun List<SharedMonumentCardState>.sortedByMostRecentShare(): List<SharedMonumentCardState> =
    sortedByDescending {
      it.sharedAtMillis ?: Long.MIN_VALUE
    }

/** A duration since a share, rounded down to its largest unit. */
internal data class ShareAge(val amount: Long, val unit: ShareAgeUnit)

internal enum class ShareAgeUnit {
  DAY,
  WEEK,
  MONTH,
  YEAR,
}

internal fun shareAge(sharedAtMillis: Long, nowMillis: Long): ShareAge {
  val days = TimeUnit.MILLISECONDS.toDays((nowMillis - sharedAtMillis).coerceAtLeast(0L))
  return when {
    days < DAYS_PER_WEEK -> ShareAge(days, ShareAgeUnit.DAY)
    days < DAYS_PER_MONTH -> ShareAge(days / DAYS_PER_WEEK, ShareAgeUnit.WEEK)
    days < DAYS_PER_YEAR -> ShareAge((days / DAYS_PER_MONTH).coerceAtMost(11), ShareAgeUnit.MONTH)
    else -> ShareAge(days / DAYS_PER_YEAR, ShareAgeUnit.YEAR)
  }
}

private fun ShareAge.format(): String {
  val unit =
      when (unit) {
        ShareAgeUnit.DAY -> RelativeDateTimeUnit.DAY
        ShareAgeUnit.WEEK -> RelativeDateTimeUnit.WEEK
        ShareAgeUnit.MONTH -> RelativeDateTimeUnit.MONTH
        ShareAgeUnit.YEAR -> RelativeDateTimeUnit.YEAR
      }
  // A negative quantity is in the past: "2 days ago", "last week", "yesterday".
  return RelativeDateTimeFormatter.getInstance().format(-amount.toDouble(), unit)
}

/** Card presenting a monument shared by a friend. Stateless: the caller owns [state]. */
@Composable
fun SharedMonumentCard(
    state: SharedMonumentCardState,
    onReadGuide: () -> Unit,
    onToggleWishlist: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Surface(
      modifier = modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      color = cardBackgroundColor(),
  ) {
    BoxWithConstraints {
      // Large text on a narrow screen leaves no room beside the photo, so the actions go below it.
      val actionsBesidePhoto =
          maxWidth - CARD_PADDING * 2 - PHOTO_SIZE - PHOTO_GAP >=
              MIN_ACTIONS_WIDTH * LocalDensity.current.fontScale
      Column(
          modifier = Modifier.padding(CARD_PADDING),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        SharedByRow(state, onToggleWishlist)
        // The photo is as tall as the details, so it ends level with the actions.
        Box {
          Box(modifier = Modifier.matchParentSize()) {
            MonumentPhoto(
                state.photoBytes,
                state.monumentName,
                Modifier.width(PHOTO_SIZE).fillMaxHeight(),
            )
          }
          MonumentDetails(
              state,
              onReadGuide,
              showActions = actionsBesidePhoto,
              modifier =
                  Modifier.padding(start = PHOTO_SIZE + PHOTO_GAP).heightIn(min = PHOTO_SIZE),
          )
        }
        if (!actionsBesidePhoto) MonumentActions(state, onReadGuide)
      }
    }
  }
}

@Composable
private fun SharedByRow(state: SharedMonumentCardState, onToggleWishlist: () -> Unit) {
  val friendName =
      state.friendName?.takeIf(String::isNotBlank)
          ?: stringResource(R.string.friends_shared_monument_unknown_friend)
  val sharedAgo =
      remember(state.sharedAtMillis) { state.sharedAtMillis?.let { shareAge(it, now()).format() } }
  Row(verticalAlignment = Alignment.CenterVertically) {
    ProfilePicture(
        name = friendName,
        avatarBytes = state.friendAvatarBytes,
        modifier = Modifier.size(40.dp),
    )
    Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
      Text(
          text = friendName,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = textPrimaryColor(),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
      Text(
          text =
              if (sharedAgo == null) stringResource(R.string.friends_shared_monument_shared_unknown)
              else stringResource(R.string.friends_shared_monument_shared, sharedAgo),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.secondaryText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
    }
    IconButton(onClick = onToggleWishlist) {
      Icon(
          imageVector =
              if (state.isWishlisted) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
          contentDescription =
              stringResource(
                  if (state.isWishlisted) R.string.collection_wishlist_remove
                  else R.string.collection_wishlist_add
              ),
          tint = MaterialTheme.accentIcon,
      )
    }
  }
}

@Composable
private fun MonumentPhoto(photoBytes: ByteArray?, monumentName: String, modifier: Modifier) {
  Box(
      contentAlignment = Alignment.Center,
      modifier =
          modifier
              .clip(RoundedCornerShape(16.dp))
              .background(
                  if (MaterialTheme.isDark) MaterialTheme.colorScheme.surface
                  else CollectionPlaceholder
              ),
  ) {
    Icon(
        imageVector = Icons.Filled.AccountBalance,
        contentDescription = null,
        tint =
            if (MaterialTheme.isDark) MaterialTheme.colorScheme.onSurfaceVariant
            else CollectionPlaceholderIcon,
        modifier = Modifier.size(40.dp),
    )
    if (photoBytes != null && photoBytes.isNotEmpty()) {
      AsyncImage(
          model = ImageRequest.Builder(LocalContext.current).data(photoBytes).build(),
          contentDescription =
              stringResource(R.string.explore_monument_photo_description, monumentName),
          contentScale = ContentScale.Crop,
          modifier = Modifier.matchParentSize(),
      )
    }
  }
}

@Composable
private fun MonumentDetails(
    state: SharedMonumentCardState,
    onReadGuide: () -> Unit,
    showActions: Boolean,
    modifier: Modifier,
) {
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
        text = state.monumentName,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = textPrimaryColor(),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    val city = state.city?.trim().orEmpty()
    val country = state.country?.trim().orEmpty()
    val location =
        when {
          city.isNotEmpty() && country.isNotEmpty() ->
              stringResource(R.string.explore_monument_city_country, city, country)
          city.isNotEmpty() -> city
          else -> country
        }
    if (location.isNotEmpty()) {
      Row(
          modifier = Modifier.testTag("shared_monument_location"),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
            imageVector = Icons.Filled.LocationOn,
            contentDescription = null,
            tint = MaterialTheme.secondaryText,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = location,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp),
        )
      }
    }
    if (showActions) MonumentActions(state, onReadGuide)
  }
}

@Composable
private fun MonumentActions(state: SharedMonumentCardState, onReadGuide: () -> Unit) {
  // Side by side when they fit; otherwise the status wraps below instead of squeezing the link.
  FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalArrangement = Arrangement.Center,
      itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
        modifier =
            Modifier.widthIn(min = 48.dp)
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onReadGuide),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
          text = stringResource(R.string.friends_shared_monument_read_guide),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.linkText,
      )
      Icon(
          imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
          contentDescription = null,
          tint = MaterialTheme.linkText,
          modifier = Modifier.size(20.dp),
      )
    }
    Text(
        text =
            stringResource(
                if (state.isWishlisted) R.string.explore_friend_wishlist_saved
                else R.string.explore_friend_wishlist_add
            ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.secondaryText,
    )
  }
}

private fun now() = System.currentTimeMillis()

private val PHOTO_SIZE = 96.dp
private val PHOTO_GAP = 16.dp
private val CARD_PADDING = 16.dp
private val MIN_ACTIONS_WIDTH = 150.dp
private const val DAYS_PER_WEEK = 7L
private const val DAYS_PER_MONTH = 30L
private const val DAYS_PER_YEAR = 365L

private val previewCards =
    listOf(
        SharedMonumentCardState(
            ownerUid = "friend1",
            guideId = "guide",
            friendName = "Ada Lovelace",
            sharedAtMillis = now() - TimeUnit.DAYS.toMillis(2),
            monumentName = "Panthéon",
            city = "Paris",
            country = "France",
        ),
        SharedMonumentCardState(
            ownerUid = "friend2",
            guideId = "guide",
            friendName = "Grace Hopper",
            sharedAtMillis = now() - TimeUnit.DAYS.toMillis(9),
            monumentName = "Cathédrale Notre-Dame de l'Assomption de Clermont-Ferrand",
            city = "Clermont-Ferrand",
            country = "France",
            isWishlisted = true,
        ),
        SharedMonumentCardState(
            ownerUid = "friend3",
            guideId = "guide",
            friendName = "Alan Turing",
            sharedAtMillis = now() - TimeUnit.DAYS.toMillis(400),
            monumentName = "Colosseum",
            city = "Rome",
            country = "Italy",
        ),
    )

@Composable
private fun SharedMonumentCardsPreviewContent() {
  Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    previewCards.forEach { SharedMonumentCard(it, onReadGuide = {}, onToggleWishlist = {}) }
  }
}

@Preview(showBackground = true, widthDp = 380, name = "Shared monument cards")
@Composable
internal fun SharedMonumentCardsLightPreview() {
  SampleAppTheme(darkTheme = false, dynamicColor = false) { SharedMonumentCardsPreviewContent() }
}

@Preview(showBackground = true, widthDp = 380, name = "Shared monument cards (dark)")
@Composable
internal fun SharedMonumentCardsDarkPreview() {
  SampleAppTheme(darkTheme = true, dynamicColor = false) { SharedMonumentCardsPreviewContent() }
}
