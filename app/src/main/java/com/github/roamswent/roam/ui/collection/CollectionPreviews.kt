// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
// Co-authored-by: Google Antigravity <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.collection

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.ui.guide.SavedGuidesUiState
import com.github.roamswent.roam.ui.theme.SampleAppTheme

private val previewGuides: List<Guide> =
    listOf("Eiffel Tower", "Colosseum", "Sagrada Família", "Big Ben").mapIndexed { index, name ->
      Guide(
          id = "preview-$index",
          photoBytes = ByteArray(0),
          monumentName = name,
          confidence = 0.9,
          history = "",
          facts = emptyList(),
          culture = "",
          discoveryDate = PREVIEW_LATEST_DISCOVERY - index * DAY_MILLIS,
      )
    }

/** 12 Oct 2026, 12:00 UTC. */
private const val PREVIEW_LATEST_DISCOVERY = 1_791_806_400_000L
private const val DAY_MILLIS = 24L * 60 * 60 * 1000

private val previewSelectedSharing =
    MonumentShareSettings(audience = ShareAudience.SELECTED_FRIENDS)

private val previewSharingFriends =
    listOf(
        CollectionFriend("preview-alice", "Alice"),
        CollectionFriend("preview-bob", "Bob"),
        CollectionFriend("preview-charlie", "Charlie"),
    )

@Preview(showBackground = true)
@Composable
fun PreviewCollectionScreen() {
  MaterialTheme { CollectionScreen(state = SavedGuidesUiState(guides = previewGuides)) }
}

@Preview(showBackground = true)
@Composable
fun PreviewCollectionScreenEmpty() {
  MaterialTheme { CollectionScreen(state = SavedGuidesUiState()) }
}

@Preview(name = "Collection - Dark", showBackground = true)
@Composable
fun PreviewCollectionScreenDark() {
  SampleAppTheme(darkTheme = true, dynamicColor = false) {
    CollectionScreen(state = SavedGuidesUiState(guides = previewGuides))
  }
}

@Preview(name = "Collection Empty - Dark", showBackground = true)
@Composable
fun PreviewCollectionScreenEmptyDark() {
  SampleAppTheme(darkTheme = true, dynamicColor = false) {
    CollectionScreen(state = SavedGuidesUiState())
  }
}

@Preview(name = "Sharing - Select friends", showBackground = true)
@Composable
fun PreviewCollectionSharingSelection() {
  SampleAppTheme {
    GuideSharingDialog(
        guideId = previewGuides.first().id,
        monumentName = previewGuides.first().monumentName,
        shareSettings =
            MonumentShareSettings(
                audience = ShareAudience.SELECTED_FRIENDS,
                sharedWithUids = setOf("preview-alice"),
            ),
        friends = previewSharingFriends,
        isLoadingFriends = false,
        friendsError = null,
        isSaving = false,
        onRetryLoadingFriends = {},
        onDismiss = {},
        onConfirm = { _, _ -> },
    )
  }
}

@Preview(name = "Sharing - Loading friends", showBackground = true)
@Composable
fun PreviewCollectionSharingLoading() {
  SampleAppTheme {
    GuideSharingDialog(
        guideId = previewGuides.first().id,
        monumentName = previewGuides.first().monumentName,
        shareSettings = previewSelectedSharing,
        friends = emptyList(),
        isLoadingFriends = true,
        friendsError = null,
        isSaving = false,
        onRetryLoadingFriends = {},
        onDismiss = {},
        onConfirm = { _, _ -> },
    )
  }
}

@Preview(name = "Sharing - Friends unavailable", showBackground = true)
@Composable
fun PreviewCollectionSharingFriendsError() {
  SampleAppTheme {
    GuideSharingDialog(
        guideId = previewGuides.first().id,
        monumentName = previewGuides.first().monumentName,
        shareSettings = previewSelectedSharing,
        friends = emptyList(),
        isLoadingFriends = false,
        friendsError = IllegalStateException(),
        isSaving = false,
        onRetryLoadingFriends = {},
        onDismiss = {},
        onConfirm = { _, _ -> },
    )
  }
}

@Preview(name = "Sharing - No friends", showBackground = true)
@Composable
fun PreviewCollectionSharingNoFriends() {
  SampleAppTheme {
    GuideSharingDialog(
        guideId = previewGuides.first().id,
        monumentName = previewGuides.first().monumentName,
        shareSettings = previewSelectedSharing,
        friends = emptyList(),
        isLoadingFriends = false,
        friendsError = null,
        isSaving = false,
        onRetryLoadingFriends = {},
        onDismiss = {},
        onConfirm = { _, _ -> },
    )
  }
}

@Preview(name = "Sharing - Saved", showBackground = true)
@Composable
fun PreviewCollectionSharingSaved() {
  SampleAppTheme {
    CollectionScreen(
        state =
            SavedGuidesUiState(
                guides =
                    listOf(
                        previewGuides
                            .first()
                            .copy(
                                shareSettings =
                                    MonumentShareSettings(
                                        audience = ShareAudience.SELECTED_FRIENDS,
                                        sharedWithUids = setOf("preview-alice", "preview-bob"),
                                    )
                            )
                    )
            )
    )
  }
}
