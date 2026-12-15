// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.profile.FriendActivity
import com.github.roamswent.roam.model.profile.FriendShowcaseEntry
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.collection.formatDiscoveryDate
import com.github.roamswent.roam.ui.components.ProfilePicture
import com.github.roamswent.roam.ui.components.RoamLoadingIndicator
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.guideCalloutContainer
import com.github.roamswent.roam.ui.theme.photoButtonContainer
import com.github.roamswent.roam.ui.theme.secondaryText

/** Optional level information shown below a friend's name. */
data class FriendProfileLevel(
    val number: Int,
    val name: String,
)

/** Summary statistics displayed below a friend's profile header. */
data class FriendProfileStats(
    val monumentsScanned: Int = 0,
    val citiesVisited: Int = 0,
    /** Number of friends, or null while it is unknown. */
    val friendsCount: Int? = 0,
)

/** A selected monument displayed in a friend's profile showcase. */
data class FriendShowcaseItem(
    val id: String,
    val title: String,
    val location: String,
    val photoReference: String? = null,
    val photoBytes: ByteArray? = null,
    val isWishlisted: Boolean = false,
    val isPrivate: Boolean = false,
    val discoveryDate: Long? = null,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is FriendShowcaseItem) return false
    return id == other.id &&
        title == other.title &&
        location == other.location &&
        discoveryDate == other.discoveryDate &&
        photoReference == other.photoReference &&
        (photoBytes?.contentEquals(other.photoBytes ?: return false)
            ?: (other.photoBytes == null)) &&
        isWishlisted == other.isWishlisted &&
        isPrivate == other.isPrivate
  }

  override fun hashCode(): Int {
    var result = id.hashCode()
    result = 31 * result + title.hashCode()
    result = 31 * result + location.hashCode()
    result = 31 * result + (discoveryDate?.hashCode() ?: 0)
    result = 31 * result + (photoReference?.hashCode() ?: 0)
    result = 31 * result + (photoBytes?.contentHashCode() ?: 0)
    result = 31 * result + isWishlisted.hashCode()
    result = 31 * result + isPrivate.hashCode()
    return result
  }
}

/** Maps a loaded showcase to the items the screen displays; the other states are unchanged. */
internal fun ProfileSectionState<List<FriendShowcaseEntry>>.toItems():
    ProfileSectionState<List<FriendShowcaseItem>> =
    when (this) {
      ProfileSectionState.Loading -> ProfileSectionState.Loading
      ProfileSectionState.Error -> ProfileSectionState.Error
      is ProfileSectionState.Loaded ->
          ProfileSectionState.Loaded(
              value.map { entry ->
                FriendShowcaseItem(
                    id = entry.id,
                    title = entry.title,
                    location = entry.location,
                    discoveryDate = entry.discoveryDate,
                    photoReference = entry.photoReference,
                    photoBytes = entry.photoBytes,
                    isWishlisted = entry.isWishlisted,
                    isPrivate = entry.isPrivate,
                )
              }
          )
    }

/**
 * Displays a friend's profile header, summary statistics, and selected discoveries.
 *
 * @param friendName Name displayed in the profile title.
 * @param avatarBytes Optional profile picture bytes.
 * @param level Optional level information; no level text is shown when absent.
 * @param stats Statistics displayed in the three summary cards.
 * @param showcase State of the monument showcase, loaded separately from the profile.
 * @param onReadGuide Called with a showcase item when its guide link is selected.
 * @param onWishlistClick Called with a showcase item when its wishlist button is selected.
 * @param onBackClick Called when the user requests to return to the friends screen.
 * @param onRetryShowcase Called when the user asks to load the showcase again.
 * @param activity State of the recent activity section, loaded separately from the profile.
 * @param onRetryActivity Called when the user asks to load the recent activity again.
 * @param modifier Modifier applied to the screen container.
 */
@Composable
fun FriendProfileScreen(
    friendName: String,
    avatarBytes: ByteArray? = null,
    level: FriendProfileLevel? = null,
    stats: FriendProfileStats = FriendProfileStats(),
    showcase: ProfileSectionState<List<FriendShowcaseItem>> =
        ProfileSectionState.Loaded(emptyList()),
    onReadGuide: (FriendShowcaseItem) -> Unit = {},
    onWishlistClick: (FriendShowcaseItem) -> Unit = {},
    onBackClick: () -> Unit,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    wishlistErrorMessage: String? = null,
    onRetry: () -> Unit = {},
    onRetryShowcase: () -> Unit = {},
    activity: ProfileSectionState<List<FriendActivity>> = ProfileSectionState.Loaded(emptyList()),
    onRetryActivity: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
  Column(
      modifier =
          modifier
              .fillMaxSize()
              .verticalScroll(rememberScrollState())
              // The docked scaffold leaves the top inset to the screen: keep the header clear
              // of the status bar and of a camera cutout that reaches below it (#396).
              .windowInsetsPadding(
                  WindowInsets.statusBars
                      .union(WindowInsets.displayCutout)
                      .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
              )
              .padding(horizontal = 20.dp)
              .semantics { testTag = C.Tag.friend_profile_screen },
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
          onClick = onBackClick,
          modifier = Modifier.semantics { testTag = C.Tag.friend_profile_back_button },
      ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.collection_back_description),
            tint = MaterialTheme.colorScheme.onBackground,
        )
      }
      Text(
          text = stringResource(R.string.friend_profile_title, friendName),
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onBackground,
          modifier = Modifier.semantics { testTag = C.Tag.friend_profile_title },
      )
    }
    when {
      isLoading -> {
        Box(
            modifier =
                Modifier.fillMaxWidth().heightIn(min = 180.dp).semantics {
                  testTag = C.Tag.friend_profile_loading
                },
            contentAlignment = Alignment.Center,
        ) {
          RoamLoadingIndicator(message = stringResource(R.string.loading_profile))
        }
      }
      errorMessage != null ->
          ProfileErrorCard(
              message = errorMessage,
              onRetry = onRetry,
              tag = C.Tag.friend_profile_error,
              retryTag = C.Tag.friend_profile_retry,
          )
      else -> {
        if (wishlistErrorMessage != null) {
          Card(
              modifier =
                  Modifier.fillMaxWidth().padding(bottom = 12.dp).semantics {
                    testTag = C.Tag.friend_profile_wishlist_error
                  },
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
          ) {
            Text(
                text = wishlistErrorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(18.dp),
            )
          }
        }
        ProfileContent(
            friendName = friendName,
            avatarBytes = avatarBytes,
            level = level,
            stats = stats,
            showcase = showcase,
            onReadGuide = onReadGuide,
            onWishlistClick = onWishlistClick,
            onRetryShowcase = onRetryShowcase,
        )
        FriendRecentActivitySection(
            state = activity,
            onRetry = onRetryActivity,
            modifier = Modifier.padding(top = 28.dp, bottom = 20.dp),
        )
      }
    }
  }
}

@Composable
private fun ProfileContent(
    friendName: String,
    avatarBytes: ByteArray?,
    level: FriendProfileLevel?,
    stats: FriendProfileStats,
    showcase: ProfileSectionState<List<FriendShowcaseItem>>,
    onReadGuide: (FriendShowcaseItem) -> Unit,
    onWishlistClick: (FriendShowcaseItem) -> Unit,
    onRetryShowcase: () -> Unit,
) {
  Card(
      modifier = Modifier.fillMaxWidth().semantics { testTag = C.Tag.friend_profile_content },
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
      Row(
          modifier =
              Modifier.fillMaxWidth().semantics { testTag = C.Tag.friend_profile_header_card },
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        ProfilePicture(
            name = friendName,
            avatarBytes = avatarBytes,
            modifier = Modifier.size(64.dp),
            textStyle = MaterialTheme.typography.headlineSmall,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
              text = friendName,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
          )
          level?.let {
            Text(
                text = stringResource(R.string.friend_profile_level, it.number, it.name),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.secondaryText,
                modifier = Modifier.semantics { testTag = C.Tag.friend_profile_level },
            )
          }
        }
      }
      Row(
          modifier =
              Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 16.dp).semantics {
                testTag = C.Tag.friend_profile_stats
              },
          horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FriendStatCard(
            value = stats.monumentsScanned,
            label = stringResource(R.string.friend_profile_scanned),
            icon = Icons.Outlined.AccountBalance,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        FriendStatCard(
            value = stats.citiesVisited,
            label = stringResource(R.string.friend_profile_cities_visited),
            icon = Icons.Outlined.LocationOn,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        FriendStatCard(
            value = stats.friendsCount,
            label = stringResource(R.string.friend_profile_friends_count),
            icon = Icons.Outlined.Groups,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
      }
    }
  }
  Text(
      text = stringResource(R.string.friend_profile_showcase_title),
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onSurface,
      modifier =
          Modifier.padding(top = 28.dp).semantics { testTag = C.Tag.friend_profile_showcase_title },
  )
  Text(
      text = stringResource(R.string.friend_profile_showcase_subtitle, friendName),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.secondaryText,
      modifier = Modifier.padding(top = 4.dp),
  )
  when (showcase) {
    ProfileSectionState.Loading ->
        Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).padding(top = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
          RoamLoadingIndicator(
              message = stringResource(R.string.friend_profile_showcase_loading),
              testTag = C.Tag.friend_profile_showcase_loading,
          )
        }
    ProfileSectionState.Error ->
        Box(modifier = Modifier.padding(top = 12.dp)) {
          ProfileErrorCard(
              message = stringResource(R.string.friend_profile_showcase_error),
              onRetry = onRetryShowcase,
              tag = C.Tag.friend_profile_showcase_error,
              retryTag = C.Tag.friend_profile_showcase_retry,
          )
        }
    is ProfileSectionState.Loaded ->
        ShowcaseEntries(
            showcase.value,
            onReadGuide = onReadGuide,
            onWishlistClick = onWishlistClick,
        )
  }
}

@Composable
private fun ShowcaseEntries(
    showcase: List<FriendShowcaseItem>,
    onReadGuide: (FriendShowcaseItem) -> Unit,
    onWishlistClick: (FriendShowcaseItem) -> Unit,
) {
  if (showcase.isEmpty()) {
    Column(
        modifier =
            Modifier.fillMaxWidth().heightIn(min = 120.dp).padding(top = 12.dp).semantics {
              testTag = C.Tag.friend_profile_showcase
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
      Text(
          text = stringResource(R.string.friend_profile_showcase_empty),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.secondaryText,
          modifier = Modifier.semantics { testTag = C.Tag.friend_profile_showcase_empty },
      )
    }
  } else {
    Column(
        modifier =
            Modifier.fillMaxWidth().padding(top = 12.dp).semantics {
              testTag = C.Tag.friend_profile_showcase
            },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      showcase.forEach { item ->
        FriendShowcaseCard(
            item = item,
            onReadGuide = { onReadGuide(item) },
            onWishlistClick = { onWishlistClick(item) },
        )
      }
    }
  }
}

@Composable
private fun FriendStatCard(
    value: Int?,
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
  Card(
      modifier = modifier.heightIn(min = 72.dp),
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.guideCalloutContainer),
  ) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
      Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.accentIcon,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = value?.toString() ?: stringResource(R.string.friend_profile_stat_unknown),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.secondaryText,
      )
    }
  }
}

@Composable
private fun FriendShowcaseCard(
    item: FriendShowcaseItem,
    onReadGuide: () -> Unit,
    onWishlistClick: () -> Unit,
) {
  Card(
      modifier = Modifier.fillMaxWidth().semantics { testTag = C.Tag.friend_profile_showcase_card },
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ShowcasePhoto(item)
      Column(
          modifier = Modifier.weight(1f).heightIn(min = 96.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
        )
        item.location
            .split(',')
            .map(String::trim)
            .filter(String::isNotEmpty)
            .joinToString(", ")
            .takeIf(String::isNotEmpty)
            ?.let { location ->
              Text(
                  text = location,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.secondaryText,
              )
            }
        item.discoveryDate?.let { date ->
          Text(
              text = formatDiscoveryDate(date),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.secondaryText,
          )
        }
        Spacer(Modifier.weight(1f))
        if (item.isPrivate) {
          Text(
              text = stringResource(R.string.friend_profile_private_guide),
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.secondaryText,
          )
        } else {
          Text(
              text = stringResource(R.string.friend_profile_read_guide),
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.accentIcon,
              modifier =
                  Modifier.padding(bottom = 8.dp).clickable(onClick = onReadGuide).semantics {
                    testTag = C.Tag.friend_profile_read_guide
                  },
          )
        }
      }
      IconButton(
          onClick = onWishlistClick,
          modifier =
              Modifier.align(Alignment.Bottom)
                  .size(36.dp)
                  .background(MaterialTheme.photoButtonContainer, CircleShape)
                  .semantics { testTag = C.Tag.friend_profile_wishlist_button },
      ) {
        Icon(
            imageVector =
                if (item.isWishlisted) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
            contentDescription =
                stringResource(
                    if (item.isWishlisted) {
                      R.string.collection_wishlist_remove
                    } else {
                      R.string.collection_wishlist_add
                    }
                ),
            tint = MaterialTheme.accentIcon,
        )
      }
    }
  }
}

@Composable
private fun ShowcasePhoto(item: FriendShowcaseItem) {
  Box(
      modifier =
          Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).semantics {
            testTag = C.Tag.friend_profile_showcase_photo
          },
      contentAlignment = Alignment.Center,
  ) {
    val model =
        item.photoBytes?.takeIf { it.isNotEmpty() }
            ?: item.photoReference?.takeIf(String::isNotBlank)
    if (model != null) {
      SubcomposeAsyncImage(
          model = model,
          contentDescription =
              stringResource(R.string.friend_profile_photo_description, item.title),
          contentScale = ContentScale.Crop,
          modifier =
              Modifier.fillMaxSize().semantics {
                testTag = C.Tag.friend_profile_showcase_rendered_photo
              },
      ) {
        when (painter.state) {
          is AsyncImagePainter.State.Success ->
              SubcomposeAsyncImageContent(
                  modifier =
                      Modifier.semantics { testTag = C.Tag.friend_profile_showcase_loaded_photo }
              )
          is AsyncImagePainter.State.Error ->
              Box(
                  modifier =
                      Modifier.fillMaxSize().semantics {
                        testTag = C.Tag.friend_profile_showcase_photo_error
                      }
              ) {
                MissingShowcasePhoto()
              }
          else -> MissingShowcasePhoto()
        }
      }
    } else {
      MissingShowcasePhoto()
    }
  }
}

@Composable
private fun MissingShowcasePhoto() {
  Box(
      modifier =
          Modifier.fillMaxSize()
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.guideCalloutContainer)
              .semantics { testTag = C.Tag.friend_profile_showcase_missing_photo }
  )
}

/** Preview of a populated friend profile with all profile sections visible. */
@Preview(name = "Friend profile", showBackground = true, widthDp = 400, heightDp = 900)
@Composable
internal fun FriendProfileScreenPreview() {
  SampleAppTheme {
    FriendProfileScreen(
        friendName = "Alice",
        level = FriendProfileLevel(number = 3, name = "Explorer"),
        stats = FriendProfileStats(monumentsScanned = 24, citiesVisited = 8, friendsCount = 12),
        showcase =
            ProfileSectionState.Loaded(
                listOf(
                    FriendShowcaseItem(
                        "eiffel",
                        "Eiffel Tower",
                        "Paris, France",
                        isWishlisted = true,
                    ),
                    FriendShowcaseItem("colosseum", "Colosseum", "Rome, Italy"),
                    FriendShowcaseItem("big-ben", "Big Ben", "London, United Kingdom"),
                )
            ),
        onBackClick = {},
    )
  }
}
