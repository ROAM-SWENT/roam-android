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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.github.roamswent.roam.R
import com.github.roamswent.roam.ui.components.ProfilePicture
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
 * @property id Stable identifier, meant to be the key of the item in a list.
 * @property sharedAtMillis When the friend shared it, to order a list of cards from newest to
 *   oldest (see [sortedByMostRecentShare]).
 */
data class SharedMonumentCardState(
    val id: String,
    val friendName: String,
    val friendAvatarBytes: ByteArray? = null,
    val sharedAtMillis: Long,
    val monumentName: String,
    val city: String,
    val country: String,
    val photoUrl: String? = null,
    val isWishlisted: Boolean = false,
)

fun List<SharedMonumentCardState>.sortedByMostRecentShare(): List<SharedMonumentCardState> =
    sortedByDescending {
      it.sharedAtMillis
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
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      SharedByRow(state, onToggleWishlist)
      Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        MonumentPhoto(state.photoUrl)
        MonumentDetails(state, onReadGuide)
      }
    }
  }
}

@Composable
private fun SharedByRow(state: SharedMonumentCardState, onToggleWishlist: () -> Unit) {
  val sharedAgo = remember(state.sharedAtMillis) { shareAge(state.sharedAtMillis, now()).format() }
  Row(verticalAlignment = Alignment.CenterVertically) {
    ProfilePicture(
        name = state.friendName,
        avatarBytes = state.friendAvatarBytes,
        modifier = Modifier.size(40.dp),
    )
    Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
      Text(
          text = state.friendName,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = textPrimaryColor(),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
      Text(
          text = stringResource(R.string.friends_shared_monument_shared, sharedAgo),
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
private fun MonumentPhoto(photoUrl: String?) {
  Box(
      contentAlignment = Alignment.Center,
      modifier =
          Modifier.size(96.dp)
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
    if (photoUrl != null) {
      AsyncImage(
          model = photoUrl,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.matchParentSize(),
      )
    }
  }
}

@Composable
private fun RowScope.MonumentDetails(state: SharedMonumentCardState, onReadGuide: () -> Unit) {
  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
        text = state.monumentName,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = textPrimaryColor(),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
          imageVector = Icons.Filled.LocationOn,
          contentDescription = null,
          tint = MaterialTheme.secondaryText,
          modifier = Modifier.size(16.dp),
      )
      Text(
          text = stringResource(R.string.explore_friend_city_country, state.city, state.country),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.secondaryText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(start = 4.dp),
      )
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
          modifier = Modifier.clickable(onClick = onReadGuide).weight(1f, fill = false),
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
          modifier = Modifier.padding(start = 8.dp),
      )
    }
  }
}

private fun now() = System.currentTimeMillis()

private const val DAYS_PER_WEEK = 7L
private const val DAYS_PER_MONTH = 30L
private const val DAYS_PER_YEAR = 365L

private val previewCards =
    listOf(
        SharedMonumentCardState(
            id = "1",
            friendName = "Ada Lovelace",
            sharedAtMillis = now() - TimeUnit.DAYS.toMillis(2),
            monumentName = "Panthéon",
            city = "Paris",
            country = "France",
        ),
        SharedMonumentCardState(
            id = "2",
            friendName = "Grace Hopper",
            sharedAtMillis = now() - TimeUnit.DAYS.toMillis(9),
            monumentName = "Cathédrale Notre-Dame de l'Assomption de Clermont-Ferrand",
            city = "Clermont-Ferrand",
            country = "France",
            isWishlisted = true,
        ),
        SharedMonumentCardState(
            id = "3",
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
