/*
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.roamswent.roam.R
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.accentContainer
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.guideCalloutContainer
import com.github.roamswent.roam.ui.theme.guideEyebrow
import com.github.roamswent.roam.ui.theme.onAccentContainer
import com.github.roamswent.roam.ui.theme.screenBackground
import com.github.roamswent.roam.ui.theme.secondaryText

/** One onboarding slide, presenting a main feature of Roam. */
enum class OnboardingPage(
    val icon: ImageVector,
    @StringRes val eyebrow: Int,
    @StringRes val title: Int,
    @StringRes val body: Int,
) {
  SCAN(
      Icons.Outlined.PhotoCamera,
      R.string.onboarding_scan_eyebrow,
      R.string.onboarding_scan_title,
      R.string.onboarding_scan_body,
  ),
  GUIDE(
      Icons.Outlined.AutoAwesome,
      R.string.onboarding_guide_eyebrow,
      R.string.onboarding_guide_title,
      R.string.onboarding_guide_body,
  ),
  COLLECTION(
      Icons.Outlined.CollectionsBookmark,
      R.string.onboarding_collection_eyebrow,
      R.string.onboarding_collection_title,
      R.string.onboarding_collection_body,
  ),
  EXPLORE(
      Icons.Outlined.Map,
      R.string.onboarding_explore_eyebrow,
      R.string.onboarding_explore_title,
      R.string.onboarding_explore_body,
  ),
  FRIENDS(
      Icons.Outlined.Groups,
      R.string.onboarding_friends_eyebrow,
      R.string.onboarding_friends_title,
      R.string.onboarding_friends_body,
  ),
}

/** Connects [OnboardingScreen] to [viewModel] and calls [onFinished] once onboarding is done. */
@Composable
fun OnboardingRoute(viewModel: OnboardingViewModel, onFinished: () -> Unit) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val currentOnFinished by rememberUpdatedState(onFinished)
  LaunchedEffect(uiState.isFinished) {
    if (uiState.isFinished) {
      viewModel.onFinishHandled()
      currentOnFinished()
    }
  }
  BackHandler(enabled = uiState.page > 0) { viewModel.previous() }
  OnboardingScreen(
      uiState = uiState,
      onPageChanged = viewModel::onPageChanged,
      onNext = viewModel::next,
      onSkip = viewModel::finish,
  )
}

/**
 * Horizontal slideshow of Roam's main features. The pager follows [OnboardingUiState.page] and
 * reports swipes through [onPageChanged].
 */
@Composable
fun OnboardingScreen(
    uiState: OnboardingUiState,
    onPageChanged: (Int) -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val pages = OnboardingPage.entries
  val pagerState = rememberPagerState(initialPage = uiState.page) { pages.size }
  val currentOnPageChanged by rememberUpdatedState(onPageChanged)
  LaunchedEffect(uiState.page) {
    if (pagerState.currentPage != uiState.page) pagerState.animateScrollToPage(uiState.page)
  }
  LaunchedEffect(pagerState) {
    snapshotFlow { pagerState.settledPage }.collect { currentOnPageChanged(it) }
  }

  Column(
      modifier =
          modifier
              .fillMaxSize()
              .background(MaterialTheme.screenBackground)
              .safeDrawingPadding()
              .padding(horizontal = 24.dp, vertical = 16.dp)
              .testTag(C.Tag.onboarding_screen),
  ) {
    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
      if (!uiState.isLastPage) {
        TextButton(
            onClick = onSkip,
            modifier = Modifier.align(Alignment.CenterEnd).testTag(C.Tag.onboarding_skip),
        ) {
          Text(
              text = stringResource(R.string.onboarding_skip),
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.accentIcon,
          )
        }
      }
    }
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.weight(1f).fillMaxWidth().testTag(C.Tag.onboarding_pager),
        pageSpacing = 24.dp,
    ) { index ->
      OnboardingSlide(pages[index])
    }
    Spacer(Modifier.height(24.dp))
    PageIndicator(
        current = uiState.page,
        count = pages.size,
        modifier = Modifier.align(Alignment.CenterHorizontally),
    )
    Spacer(Modifier.height(24.dp))
    Button(
        onClick = onNext,
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag(C.Tag.onboarding_next),
        shape = RoundedCornerShape(25.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.accentContainer,
                contentColor = MaterialTheme.onAccentContainer,
            ),
    ) {
      Text(
          text =
              stringResource(
                  if (uiState.isLastPage) R.string.onboarding_get_started
                  else R.string.onboarding_next
              ),
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
private fun OnboardingSlide(page: OnboardingPage) {
  Column(
      modifier = Modifier.fillMaxSize(),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
        modifier =
            Modifier.weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(32.dp))
                .background(MaterialTheme.guideCalloutContainer),
        contentAlignment = Alignment.Center,
    ) {
      Box(
          modifier =
              Modifier.size(128.dp).clip(CircleShape).background(MaterialTheme.screenBackground),
          contentAlignment = Alignment.Center,
      ) {
        Icon(
            imageVector = page.icon,
            contentDescription = null,
            tint = MaterialTheme.accentIcon,
            modifier = Modifier.size(64.dp),
        )
      }
    }
    Spacer(Modifier.height(28.dp))
    Text(
        text = stringResource(page.eyebrow),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.guideEyebrow,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(10.dp))
    Text(
        text = stringResource(page.title),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(10.dp))
    Text(
        text = stringResource(page.body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.secondaryText,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
  }
}

@Composable
private fun PageIndicator(current: Int, count: Int, modifier: Modifier = Modifier) {
  val description = stringResource(R.string.onboarding_page_indicator, current + 1, count)
  Row(
      modifier =
          modifier.testTag(C.Tag.onboarding_page_indicator).semantics {
            contentDescription = description
          },
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    repeat(count) { index ->
      Box(
          modifier =
              Modifier.animateContentSize()
                  .height(8.dp)
                  .width(if (index == current) 24.dp else 8.dp)
                  .clip(CircleShape)
                  .background(
                      if (index == current) MaterialTheme.accentContainer
                      else MaterialTheme.colorScheme.outlineVariant
                  ),
      )
    }
  }
}
