// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.navigation.NavBackStackEntry

/**
 * How screens replace each other in the app's navigation: the same fade in every direction.
 *
 * Navigation Compose fades screens in and out by default, but when Android's system Back drives the
 * navigation (predictive back), it shrinks the leaving screen instead, which looked like a small
 * pop. Using one fade for every case keeps the app's own navigation and the system Back the same.
 */
internal object NavigationTransitions {
  /** Length of the fade, the same as Navigation Compose's default one. */
  const val FADE_DURATION_MS = 700

  /** Transition of a screen that appears, going forward or back. */
  val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    fadeIn(tween(FADE_DURATION_MS))
  }

  /** Transition of a screen that disappears, going forward or back. */
  val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    fadeOut(tween(FADE_DURATION_MS))
  }

  /** Transition of the screen that appears when the system Back is used; the edge is ignored. */
  val predictivePopEnter:
      AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition =
      {
        enter()
      }

  /** Transition of the screen that disappears when the system Back is used; the edge is ignored. */
  val predictivePopExit: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition =
      {
        exit()
      }
}
