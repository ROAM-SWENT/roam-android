// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.friends

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.components.RoamLoadingIndicator
import com.github.roamswent.roam.ui.components.cardBackgroundColor
import com.github.roamswent.roam.ui.components.textPrimaryColor
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.secondaryText
import com.github.roamswent.roam.ui.theme.softAccentContainer

/**
 * What the Shared with you tab can ask of its owner.
 *
 * @property onVisibilityChanged Called with whether the tab is shown, so that its content is only
 *   loaded once it is first shown.
 * @property onRefresh Reloads the shared monuments.
 * @property onPageSelected Shows the page at the given zero-based index.
 * @property onToggleWishlist Adds the monument of a card to the wishlist, or removes it.
 * @property onReadGuide Opens the guide of a card.
 */
data class SharedMonumentsActions(
    val onVisibilityChanged: (Boolean) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onPageSelected: (Int) -> Unit = {},
    val onToggleWishlist: (SharedMonumentCardState) -> Unit = {},
    val onReadGuide: (SharedMonumentCardState) -> Unit = {},
)

/**
 * Cards shared with the user, one page at a time, with page controls pinned under the list. Shows a
 * spinner until the first load ends, then the failure or the empty state when there is no card.
 */
@Composable
internal fun SharedMonumentsList(
    state: SharedMonumentsUiState,
    actions: SharedMonumentsActions,
    onAddFriendsClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
  if (state.isLoading && state.cards.isEmpty()) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
      RoamLoadingIndicator(
          message = stringResource(R.string.loading_shared_monuments),
          testTag = C.Tag.friends_initial_loading,
      )
    }
    return
  }
  val listState = rememberLazyListState()
  LaunchedEffect(state.pageIndex) { listState.scrollToItem(0) }
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    // Always a scrollable list, so that pulling down reloads even when it is empty.
    LazyColumn(
        modifier =
            Modifier.fillMaxWidth().weight(1f).semantics { testTag = C.Tag.friends_shared_list },
        state = listState,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (state.cards.isEmpty()) {
        item(key = EMPTY_KEY) {
          if (state.error != null) SharedMonumentsError()
          else SharedMonumentsEmptyState(onAddFriendsClicked)
        }
      }
      items(state.cards, key = SharedMonumentCardState::id) { card ->
        SharedMonumentCard(
            state = card,
            onReadGuide = { actions.onReadGuide(card) },
            onToggleWishlist = { actions.onToggleWishlist(card) },
        )
      }
    }
    if (state.pageCount > 1) {
      SharedMonumentsPager(state = state, onPageSelected = actions.onPageSelected)
    }
  }
}

@Composable
private fun SharedMonumentsEmptyState(onAddFriendsClicked: () -> Unit) {
  Column(
      modifier =
          Modifier.fillMaxWidth().padding(top = 64.dp).semantics {
            testTag = C.Tag.friends_shared_empty
          },
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(shape = CircleShape, color = MaterialTheme.softAccentContainer) {
      Icon(
          imageVector = Icons.Outlined.Group,
          contentDescription = null,
          tint = MaterialTheme.accentIcon,
          modifier = Modifier.padding(40.dp).size(48.dp),
      )
    }
    Text(
        text = stringResource(R.string.friends_shared_empty_title),
        color = textPrimaryColor(),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 12.dp),
    )
    Text(
        text = stringResource(R.string.friends_shared_empty_message),
        color = MaterialTheme.secondaryText,
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
    Button(
        onClick = onAddFriendsClicked,
        modifier = Modifier.semantics { testTag = C.Tag.friends_shared_add_friends },
        colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.softAccentContainer,
                contentColor = textPrimaryColor(),
            ),
    ) {
      Text(
          text = stringResource(R.string.friends_leaderboard_add_friends_action),
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 8.dp),
      )
    }
  }
}

@Composable
private fun SharedMonumentsError() {
  Surface(
      modifier = Modifier.fillMaxWidth().semantics { testTag = C.Tag.friends_shared_error },
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.errorContainer,
      contentColor = MaterialTheme.colorScheme.onErrorContainer,
  ) {
    Text(
        text = stringResource(R.string.friends_shared_error),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        style = MaterialTheme.typography.bodyMedium,
    )
  }
}

/** Previous and next arrows around a window of page numbers that jump straight to a page. */
@Composable
private fun SharedMonumentsPager(
    state: SharedMonumentsUiState,
    onPageSelected: (Int) -> Unit,
) {
  Surface(
      modifier = Modifier.fillMaxWidth().semantics { testTag = C.Tag.friends_shared_pager },
      shape = RoundedCornerShape(24.dp),
      color = cardBackgroundColor(),
  ) {
    Row(
        modifier = Modifier.padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
          onClick = { onPageSelected(state.pageIndex - 1) },
          enabled = state.hasPrevious,
      ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = stringResource(R.string.friends_shared_previous_page),
        )
      }
      for (page in pageWindow(state.pageIndex, state.pageCount)) {
        val description =
            stringResource(R.string.friends_shared_page_description, page + 1, state.pageCount)
        val isCurrent = page == state.pageIndex
        // Weighted, so the arrows always fit however narrow the screen is.
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { onPageSelected(page) }
                    .semantics {
                      contentDescription = description
                      selected = isCurrent
                    },
        ) {
          Text(
              text = stringResource(R.string.friends_shared_page_number, page + 1),
              color = if (isCurrent) MaterialTheme.accentIcon else MaterialTheme.secondaryText,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
          )
        }
      }
      IconButton(onClick = { onPageSelected(state.pageIndex + 1) }, enabled = state.hasNext) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = stringResource(R.string.friends_shared_next_page),
        )
      }
    }
  }
}

/** The zero-based pages to offer as buttons: at most [MAX_PAGE_BUTTONS], around [pageIndex]. */
internal fun pageWindow(pageIndex: Int, pageCount: Int): IntRange {
  val start = (pageIndex - MAX_PAGE_BUTTONS / 2).coerceIn(0, maxOf(0, pageCount - MAX_PAGE_BUTTONS))
  return start until minOf(pageCount, start + MAX_PAGE_BUTTONS)
}

private const val MAX_PAGE_BUTTONS = 5
private const val EMPTY_KEY = "shared_empty"
