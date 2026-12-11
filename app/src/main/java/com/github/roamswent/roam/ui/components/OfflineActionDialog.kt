// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.tooling.preview.Preview
import com.github.roamswent.roam.R
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme

/**
 * Tells the user that an action needs an internet connection. Every action refused offline shows
 * this same dialog, so the app explains it the same way everywhere.
 *
 * @param onDismiss called when the user closes the dialog.
 */
@Composable
fun OfflineActionDialog(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
  AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(stringResource(R.string.offline_action_required_title)) },
      text = { Text(stringResource(R.string.offline_action_required_message)) },
      confirmButton = {
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.semantics { testTag = C.Tag.offline_action_dialog_dismiss },
        ) {
          Text(stringResource(R.string.offline_action_required_dismiss))
        }
      },
      modifier = modifier.semantics { testTag = C.Tag.offline_action_dialog },
  )
}

@Preview(name = "Offline action dialog · light")
@Composable
fun OfflineActionDialogLightPreview() {
  SampleAppTheme(darkTheme = false, dynamicColor = false) { OfflineActionDialog(onDismiss = {}) }
}

@Preview(name = "Offline action dialog · dark")
@Composable
fun OfflineActionDialogDarkPreview() {
  SampleAppTheme(darkTheme = true, dynamicColor = false) { OfflineActionDialog(onDismiss = {}) }
}
