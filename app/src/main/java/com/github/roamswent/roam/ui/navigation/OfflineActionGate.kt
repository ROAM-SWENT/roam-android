// Co-authored-by: Codex <codex@openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.github.roamswent.roam.ui.components.OfflineActionDialog

enum class OfflineAction {
  OPEN_SCAN,
  START_DISCOVERY,
  OPEN_EXPLORE,
  OPEN_FRIENDS,
  OPEN_PROFILE,
  RETURN_HOME,
  OPEN_COLLECTION,
}

// Keep the actions requiring network access in one place so offline behavior is easy to adjust.
// Explore stays available offline: saved monuments come from the Firestore cache.
internal fun OfflineAction.requiresInternet(): Boolean =
    this == OfflineAction.OPEN_SCAN ||
        this == OfflineAction.START_DISCOVERY ||
        this == OfflineAction.OPEN_FRIENDS

/**
 * Returns a handler that runs the supplied action callback immediately when allowed. A blocked
 * action shows a dismissible dialog. The callback is discarded, so reconnection requires a new
 * attempt.
 */
@Composable
internal fun rememberOfflineActionGate(isOnline: Boolean): (OfflineAction, () -> Unit) -> Unit {
  var blockedAction by remember { mutableStateOf<OfflineAction?>(null) }

  val runAction: (OfflineAction, () -> Unit) -> Unit = { action, proceed ->
    if (isOnline || !action.requiresInternet()) {
      proceed()
    } else {
      blockedAction = action
    }
  }

  if (blockedAction != null) {
    OfflineActionDialog(onDismiss = { blockedAction = null })
  }

  return runAction
}
