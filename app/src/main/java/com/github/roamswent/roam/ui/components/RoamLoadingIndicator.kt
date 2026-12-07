// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.ui.theme.accentContainer
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.secondaryText

/**
 * The app's loading state: a brand-accent spinner around a pulsing monument, with an optional
 * [message] saying what is loading, as the Explore map does while it finds you.
 */
@Composable
fun RoamLoadingIndicator(
    modifier: Modifier = Modifier,
    message: String? = null,
    testTag: String? = null,
) {
  Column(
      modifier = modifier.padding(16.dp).semantics { if (testTag != null) this.testTag = testTag },
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    val pulse = rememberInfiniteTransition(label = "roamLoaderPulse")
    val scale by
        pulse.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.1f,
            animationSpec =
                infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "roamLoaderScale",
        )
    Box(contentAlignment = Alignment.Center) {
      CircularProgressIndicator(
          color = MaterialTheme.accentIcon,
          trackColor = MaterialTheme.accentContainer,
          strokeWidth = 4.dp,
          modifier = Modifier.size(56.dp),
      )
      Icon(
          imageVector = Icons.Filled.AccountBalance,
          contentDescription = null,
          tint = MaterialTheme.accentIcon,
          modifier =
              Modifier.size(24.dp).graphicsLayer {
                scaleX = scale
                scaleY = scale
              },
      )
    }
    if (message != null) {
      Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.secondaryText,
          textAlign = TextAlign.Center,
      )
    }
  }
}
