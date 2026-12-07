/*
 * Portions of this code were generated with the help of GitHub Copilot.
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.model.profile

data class UserProfile(
    val displayName: String,
    val email: String,
    val provider: String,
) {
  /** Standard display labels for the authentication provider associated with a [UserProfile]. */
  companion object {
    /** Provider label for accounts linked with Google Sign-In. */
    const val PROVIDER_GOOGLE = "Google"

    /** Provider label for accounts using email/password authentication. */
    const val PROVIDER_EMAIL = "Email"

    /** Fallback provider label when no specific provider matches. */
    const val PROVIDER_ACCOUNT = "Account"
  }
}
