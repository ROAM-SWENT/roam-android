// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.ui.profile

/** State of one section of a friend's profile, which loads and fails apart from the others. */
sealed interface ProfileSectionState<out T> {
  /** The section is being loaded for the first time. */
  data object Loading : ProfileSectionState<Nothing>

  /** The section could not be loaded. */
  data object Error : ProfileSectionState<Nothing>

  /** The section shows [value], which may be empty. */
  data class Loaded<out T>(val value: T) : ProfileSectionState<T>
}
