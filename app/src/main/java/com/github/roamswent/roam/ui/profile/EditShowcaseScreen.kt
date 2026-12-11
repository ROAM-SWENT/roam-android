// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.profile

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.compose.rememberAsyncImagePainter
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.showcase.ShowcaseMonument
import com.github.roamswent.roam.model.showcase.ShowcaseRepository
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.components.OfflineActionDialog
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.accentContainer
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.onAccentContainer
import com.github.roamswent.roam.ui.theme.photoButtonContainer
import com.github.roamswent.roam.ui.theme.screenBackground
import com.github.roamswent.roam.ui.theme.secondaryText
import com.github.roamswent.roam.ui.theme.showcaseCountContainer
import kotlin.math.roundToInt

/**
 * Screen used to choose the monuments displayed on the user's profile.
 *
 * @param viewModel the ViewModel providing showcase state and actions.
 * @param onBackClick called when the user leaves the screen.
 */
@Composable
fun EditShowcaseScreen(
    viewModel: EditShowcaseViewModel,
    onBackClick: () -> Unit,
) {
  EditShowcaseScreen(viewModel, onBackClick, previewImageRes = null)
}

@Composable
internal fun EditShowcaseScreen(
    viewModel: EditShowcaseViewModel,
    onBackClick: () -> Unit,
    @DrawableRes previewImageRes: Int?,
) {
  val state by viewModel.uiState.collectAsState()
  val context = LocalContext.current
  val pendingMessage = stringResource(R.string.offline_change_pending)

  LaunchedEffect(state.saveCompleted) {
    if (state.saveCompleted) {
      // The save is kept on the device and sent once back online: say so, as the screen closes.
      if (state.savePending) Toast.makeText(context, pendingMessage, Toast.LENGTH_LONG).show()
      viewModel.clearSaveCompleted()
      onBackClick()
    }
  }

  if (state.showOfflineDialog) {
    OfflineActionDialog(onDismiss = viewModel::dismissOfflineDialog)
  }

  Scaffold(
      modifier = Modifier.fillMaxSize().testTag(C.Tag.edit_showcase_screen),
      containerColor = MaterialTheme.screenBackground,
  ) { contentPadding ->
    Column(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
    ) {
      EditShowcaseHeader(onBackClick = onBackClick)

      Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
            text = stringResource(R.string.edit_showcase_section_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.edit_showcase_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      when {
        state.isLoading -> ShowcaseLoading(modifier = Modifier.weight(1f))
        state.loadingError != null ->
            ShowcaseError(modifier = Modifier.weight(1f), onRetry = viewModel::load)
        else -> {
          val filteredMonuments =
              remember(state.monuments, state.searchQuery) { state.filteredMonuments }
          val selectedIds =
              remember(state.selectedMonumentIds) { state.selectedMonumentIds.toSet() }
          // One scrolling list, so every section stays reachable with large text.
          LazyColumn(modifier = Modifier.weight(1f).testTag(C.Tag.edit_showcase_content)) {
            item {
              SelectedShowcase(
                  monuments = state.monuments,
                  selectedIds = state.selectedMonumentIds,
                  onRemove = viewModel::toggleSelection,
                  onReorder = viewModel::reorderSelectedMonument,
                  isSaving = state.isSaving,
                  previewImageRes = previewImageRes,
              )
            }
            item {
              ShowcaseGuideSharingCard(
                  shareGuides = state.shareGuides,
                  onShareGuidesChange = viewModel::setShareGuides,
                  enabled = !state.isSaving,
              )
            }
            item {
              Row(
                  modifier =
                      Modifier.fillMaxWidth()
                          .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                    text = stringResource(R.string.edit_showcase_choose_collection),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    // Wraps before the counter, which must stay visible with long translations.
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                )
                Surface(
                    color = MaterialTheme.showcaseCountContainer,
                    shape = RoundedCornerShape(50),
                ) {
                  Text(
                      text =
                          stringResource(
                              R.string.edit_showcase_selected_count,
                              state.selectedMonumentIds.size,
                          ),
                      color = MaterialTheme.accentIcon,
                      style = MaterialTheme.typography.labelLarge,
                      modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                  )
                }
              }
            }
            item {
              EditShowcaseSearchField(
                  query = state.searchQuery,
                  onQueryChanged = viewModel::onSearchQueryChange,
              )
              Spacer(Modifier.height(16.dp))
            }
            when {
              state.monuments.isEmpty() -> item { ShowcaseEmpty() }
              filteredMonuments.isEmpty() -> item { ShowcaseNoSearchResults() }
              else ->
                  items(filteredMonuments, key = ShowcaseMonument::id) { monument ->
                    ShowcaseMonumentRow(
                        monument = monument,
                        selected = monument.id in selectedIds,
                        onClick = { viewModel.toggleSelection(monument.id) },
                        enabled = !state.isSaving,
                        previewImageRes = previewImageRes,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                    )
                  }
            }
          }
        }
      }

      EditShowcaseSaveFooter(
          state = state,
          onSave = viewModel::save,
      )
    }
  }
}

@Composable
private fun EditShowcaseHeader(onBackClick: () -> Unit) {
  Row(
      modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    IconButton(
        onClick = onBackClick,
        modifier = Modifier.testTag(C.Tag.edit_showcase_back_button),
    ) {
      Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = stringResource(R.string.edit_showcase_back),
      )
    }
    Spacer(Modifier.width(8.dp))
    Text(
        text = stringResource(R.string.edit_showcase_title),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.testTag(C.Tag.edit_showcase_title),
    )
  }
}

@Composable
private fun EditShowcaseSearchField(
    query: String,
    onQueryChanged: (String) -> Unit,
) {
  Surface(
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 24.dp),
      color = MaterialTheme.cardContainer,
      shape = RoundedCornerShape(12.dp),
  ) {
    BasicTextField(
        value = query,
        onValueChange = onQueryChanged,
        singleLine = true,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        textStyle =
            MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        modifier =
            Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag(C.Tag.edit_showcase_search),
        decorationBox = { innerTextField ->
          Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(imageVector = Icons.Default.Search, contentDescription = null)
            Box(modifier = Modifier.weight(1f)) {
              if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.edit_showcase_search_collection),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              innerTextField()
            }
          }
        },
    )
  }
}

@Composable
private fun EditShowcaseSaveFooter(
    state: EditShowcaseUiState,
    onSave: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
    if (state.saveError != null) {
      Text(
          text = stringResource(R.string.edit_showcase_save_error),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.error,
          modifier =
              Modifier.fillMaxWidth()
                  .padding(bottom = 8.dp)
                  .testTag(C.Tag.edit_showcase_save_error),
      )
    }
    Button(
        onClick = onSave,
        enabled = !state.isLoading && !state.isSaving && state.loadingError == null,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.accentContainer,
                contentColor = MaterialTheme.onAccentContainer,
            ),
        modifier =
            Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag(C.Tag.edit_showcase_save_button),
    ) {
      if (state.isSaving) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp).testTag(C.Tag.edit_showcase_saving),
            strokeWidth = 2.dp,
        )
      } else {
        Text(
            text = stringResource(R.string.edit_showcase_save),
            style = MaterialTheme.typography.titleSmall,
        )
      }
    }
    Text(
        text =
            stringResource(
                R.string.edit_showcase_selection_footer,
                state.selectedMonumentIds.size,
            ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
    )
  }
}

@Composable
private fun SelectedShowcase(
    monuments: List<ShowcaseMonument>,
    selectedIds: List<String>,
    onRemove: (String) -> Unit,
    onReorder: (Int, Int) -> Unit,
    isSaving: Boolean,
    @DrawableRes previewImageRes: Int?,
) {
  val selectedMonuments =
      remember(monuments, selectedIds) {
        selectedIds.mapNotNull { selectedId -> monuments.find { it.id == selectedId } }
      }
  if (selectedMonuments.isEmpty()) {
    Box(
        modifier = Modifier.fillMaxWidth().heightIn(min = 148.dp),
        contentAlignment = Alignment.Center,
    ) {
      Text(
          text = stringResource(R.string.edit_showcase_no_selected_monuments),
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 24.dp),
      )
    }
    return
  }

  Column(modifier = Modifier.fillMaxWidth()) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
      val spacing = 12.dp
      val cardWidth = (maxWidth - spacing * 2) / 3
      val cardStepPx = with(LocalDensity.current) { (cardWidth + spacing).toPx() }

      Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally),
      ) {
        selectedMonuments.forEachIndexed { index, monument ->
          key(monument.id) {
            var dragOffset by remember { mutableStateOf(0f) }
            val dragModifier =
                Modifier.width(cardWidth)
                    .graphicsLayer { translationX = dragOffset }
                    .then(
                        if (isSaving) {
                          Modifier
                        } else {
                          Modifier.pointerInput(
                              monument.id,
                              index,
                              selectedMonuments.size,
                              cardStepPx,
                          ) {
                            detectDragGestures(
                                onDrag = { change, dragAmount ->
                                  change.consume()
                                  dragOffset += dragAmount.x
                                },
                                onDragEnd = {
                                  val targetIndex =
                                      (index + (dragOffset / cardStepPx).roundToInt()).coerceIn(
                                          0,
                                          selectedMonuments.lastIndex,
                                      )
                                  onReorder(index, targetIndex)
                                  dragOffset = 0f
                                },
                                onDragCancel = { dragOffset = 0f },
                            )
                          }
                        }
                    )
            SelectedShowcaseCard(
                monument = monument,
                position = index + 1,
                onRemove = { onRemove(monument.id) },
                isSaving = isSaving,
                previewImageRes = previewImageRes,
                modifier = dragModifier,
            )
          }
        }
      }
    }
    Text(
        text = stringResource(R.string.edit_showcase_drag_to_reorder),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.secondaryText,
        textAlign = TextAlign.Center,
        modifier =
            Modifier.align(Alignment.CenterHorizontally)
                .padding(start = 24.dp, end = 24.dp, top = 8.dp),
    )
  }
}

/**
 * Lets the user choose whether the people who see the showcase can read all its guides, and
 * explains what they see in either case. The text wraps, so it stays readable at large font sizes.
 */
@Composable
private fun ShowcaseGuideSharingCard(
    shareGuides: Boolean,
    onShareGuidesChange: (Boolean) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
  Card(
      modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = shareGuides,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onShareGuidesChange,
                )
                .testTag(C.Tag.edit_showcase_share_guides)
                .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
          modifier = Modifier.weight(1f).padding(end = 16.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
            text = stringResource(R.string.edit_showcase_share_guides_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text =
                stringResource(
                    if (shareGuides) R.string.edit_showcase_share_guides_on
                    else R.string.edit_showcase_share_guides_off
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(C.Tag.edit_showcase_share_guides_note),
        )
      }
      // The row handles the toggle, so the switch is only its visual state.
      Switch(checked = shareGuides, onCheckedChange = null, enabled = enabled)
    }
  }
}

@Composable
private fun SelectedShowcaseCard(
    monument: ShowcaseMonument,
    position: Int,
    onRemove: () -> Unit,
    isSaving: Boolean,
    @DrawableRes previewImageRes: Int?,
    modifier: Modifier = Modifier,
) {
  Card(
      modifier = modifier.testTag("${C.Tag.edit_showcase_selected_monument_prefix}${monument.id}"),
      shape = RoundedCornerShape(12.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
      elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(modifier = Modifier.padding(8.dp)) {
      Box {
        MonumentPhoto(
            monument = monument,
            previewImageRes = previewImageRes,
            modifier = Modifier.fillMaxWidth().height(92.dp),
        )
        IconButton(
            onClick = onRemove,
            enabled = !isSaving,
            modifier = Modifier.align(Alignment.TopEnd).size(32.dp),
        ) {
          Surface(
              color = MaterialTheme.photoButtonContainer,
              shape = RoundedCornerShape(50),
          ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.edit_showcase_remove),
                tint = MaterialTheme.accentIcon,
                modifier = Modifier.padding(6.dp),
            )
          }
        }
        Surface(
            color = MaterialTheme.accentContainer,
            shape = RoundedCornerShape(50),
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
        ) {
          Text(
              text = position.toString(),
              color = MaterialTheme.onAccentContainer,
              style = MaterialTheme.typography.labelLarge,
              modifier =
                  Modifier.testTag("${C.Tag.edit_showcase_position_prefix}${monument.id}")
                      .padding(horizontal = 8.dp, vertical = 5.dp),
          )
        }
      }
      Text(
          text = monument.name,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          maxLines = 2,
          modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(top = 6.dp),
      )
    }
  }
}

@Composable
private fun ShowcaseMonumentRow(
    monument: ShowcaseMonument,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean,
    @DrawableRes previewImageRes: Int?,
    modifier: Modifier = Modifier,
) {
  Card(
      modifier =
          modifier
              .fillMaxWidth()
              .clickable(enabled = enabled, onClick = onClick)
              .semantics { role = Role.Checkbox }
              .testTag("${C.Tag.edit_showcase_monument_prefix}${monument.id}"),
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.cardContainer),
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      MonumentPhoto(
          monument = monument,
          previewImageRes = previewImageRes,
          modifier = Modifier.size(48.dp),
      )
      Column(
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
            text = monument.name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
        if (monument.location.isNotBlank()) {
          Text(
              text = monument.location,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        if (selected) {
          Surface(
              color = MaterialTheme.accentContainer,
              shape = RoundedCornerShape(50),
          ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = stringResource(R.string.edit_showcase_selected),
                tint = MaterialTheme.onAccentContainer,
                modifier = Modifier.padding(5.dp),
            )
          }
        } else {
          Surface(
              color = MaterialTheme.colorScheme.surface,
              shape = RoundedCornerShape(50),
              tonalElevation = 2.dp,
          ) {
            Box(modifier = Modifier.size(22.dp))
          }
        }
      }
    }
  }
}

@Composable
private fun MonumentPhoto(
    monument: ShowcaseMonument,
    @DrawableRes previewImageRes: Int?,
    modifier: Modifier = Modifier,
) {
  if (previewImageRes != null) {
    Image(
        painter = painterResource(previewImageRes),
        contentDescription = monument.name,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(12.dp)),
    )
  } else if (monument.photoBytes?.isNotEmpty() == true) {
    SubcomposeAsyncImage(
        model = monument.photoBytes,
        contentDescription = monument.name,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(12.dp)),
        error = { MissingMonumentPhoto(Modifier.fillMaxSize()) },
    )
  } else if (!monument.photoReference.isNullOrBlank()) {
    Image(
        painter = rememberAsyncImagePainter(monument.photoReference),
        contentDescription = monument.name,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(12.dp)),
    )
  } else {
    MissingMonumentPhoto(modifier)
  }
}

@Composable
private fun MissingMonumentPhoto(modifier: Modifier) {
  Box(
      modifier =
          modifier.clip(RoundedCornerShape(12.dp)).testTag(C.Tag.edit_showcase_missing_image),
      contentAlignment = Alignment.Center,
  ) {
    Icon(
        imageVector = Icons.Default.Image,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun ShowcaseLoading(modifier: Modifier = Modifier) {
  Box(
      modifier = modifier.fillMaxWidth().testTag(C.Tag.edit_showcase_loading),
      contentAlignment = Alignment.Center,
  ) {
    CircularProgressIndicator()
  }
}

@Composable
private fun ShowcaseEmpty(modifier: Modifier = Modifier) {
  Box(
      modifier = modifier.fillMaxWidth().heightIn(min = 148.dp).testTag(C.Tag.edit_showcase_empty),
      contentAlignment = Alignment.Center,
  ) {
    Text(
        text = stringResource(R.string.edit_showcase_empty),
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
  }
}

@Composable
private fun ShowcaseNoSearchResults(modifier: Modifier = Modifier) {
  Box(
      modifier = modifier.fillMaxWidth().heightIn(min = 148.dp),
      contentAlignment = Alignment.Center,
  ) {
    Text(
        text = stringResource(R.string.edit_showcase_no_search_results),
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
  }
}

@Composable
private fun ShowcaseError(
    modifier: Modifier = Modifier,
    onRetry: () -> Unit,
) {
  Column(
      modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
  ) {
    Text(
        text = stringResource(R.string.edit_showcase_error),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(12.dp))
    Button(
        onClick = onRetry,
        modifier = Modifier.testTag(C.Tag.edit_showcase_retry_button),
    ) {
      Text(stringResource(R.string.edit_showcase_retry))
    }
  }
}

@Preview(name = "Edit showcase", showBackground = true, widthDp = 400, heightDp = 900)
@Composable
internal fun EditShowcaseScreenPreview() {
  SampleAppTheme(darkTheme = false, dynamicColor = false) {
    val viewModel = remember {
      EditShowcaseViewModel(
          repository =
              object : ShowcaseRepository {
                private val monuments =
                    listOf(
                        ShowcaseMonument("1", "Eiffel Tower", "Paris, France"),
                        ShowcaseMonument("2", "Colosseum", "Rome, Italy"),
                        ShowcaseMonument("3", "Big Ben", "London, United Kingdom"),
                        ShowcaseMonument("4", "Sagrada Família", "Barcelona, Spain"),
                        ShowcaseMonument("5", "Atomium", "Brussels, Belgium"),
                    )

                override suspend fun getAvailableMonuments(): List<ShowcaseMonument> = monuments

                override suspend fun getSelectedMonumentIds(): List<String> = listOf("1", "2", "3")

                override suspend fun isSharingGuides(): Boolean = true

                override suspend fun saveSelectedMonumentIds(
                    monumentIds: List<String>,
                    shareGuides: Boolean,
                ) = Unit
              },
      )
    }
    EditShowcaseScreen(
        viewModel = viewModel,
        onBackClick = {},
        previewImageRes = R.drawable.roam_logo,
    )
  }
}

@Preview(name = "Guide sharing card, light", showBackground = true, widthDp = 400)
@Composable
internal fun ShowcaseGuideSharingCardLightPreview() {
  SampleAppTheme(darkTheme = false, dynamicColor = false) {
    ShowcaseGuideSharingCard(shareGuides = true, onShareGuidesChange = {}, enabled = true)
  }
}

@Preview(name = "Guide sharing card, dark", showBackground = true, widthDp = 400)
@Composable
internal fun ShowcaseGuideSharingCardDarkPreview() {
  SampleAppTheme(darkTheme = true, dynamicColor = false) {
    ShowcaseGuideSharingCard(shareGuides = false, onShareGuidesChange = {}, enabled = true)
  }
}
