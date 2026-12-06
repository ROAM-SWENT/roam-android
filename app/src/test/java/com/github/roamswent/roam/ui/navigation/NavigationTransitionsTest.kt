// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.navigation.NavBackStackEntry
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NavigationTransitionsTest {
  // The transitions ignore their scope, so any instance will do.
  private val scope = mockk<AnimatedContentTransitionScope<NavBackStackEntry>>()
  private val fadeIn = fadeIn(tween(NavigationTransitions.FADE_DURATION_MS))
  private val fadeOut = fadeOut(tween(NavigationTransitions.FADE_DURATION_MS))

  @Test
  fun appNavigationFadesScreensInAndOut() {
    assertEquals(fadeIn, NavigationTransitions.enter(scope))
    assertEquals(fadeOut, NavigationTransitions.exit(scope))
  }

  @Test
  fun systemBackFadesLikeTheAppNavigationFromEitherEdge() {
    listOf(LEFT_EDGE, RIGHT_EDGE).forEach { edge ->
      assertEquals(fadeIn, NavigationTransitions.predictivePopEnter(scope, edge))
      assertEquals(fadeOut, NavigationTransitions.predictivePopExit(scope, edge))
    }
  }

  @Test
  fun systemBackNoLongerShrinksTheLeavingScreen() {
    // Navigation Compose's default for the system Back, which looked like a pop.
    val defaultPredictiveExit = scaleOut(targetScale = 0.7f)

    assertNotEquals(
        defaultPredictiveExit,
        NavigationTransitions.predictivePopExit(scope, LEFT_EDGE),
    )
  }

  private companion object {
    // BackEventCompat.EDGE_LEFT and EDGE_RIGHT.
    const val LEFT_EDGE = 0
    const val RIGHT_EDGE = 1
  }
}
