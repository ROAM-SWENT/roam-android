/*
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.model.authentication

/**
 * Domain representation of an authenticated user, decoupled from Firebase Auth SDK types.
 *
 * @property uid Unique identifier for the authenticated account.
 * @property displayName Optional human-readable display name provided by the auth provider.
 * @property email Optional email address associated with the account.
 * @property isEmailVerified Whether the user's email address has been verified.
 * @property hasEmailPasswordProvider Whether an email/password provider is linked to the account.
 */
data class AuthenticatedUser(
    val uid: String,
    val displayName: String?,
    val email: String?,
    val isEmailVerified: Boolean,
    val hasEmailPasswordProvider: Boolean,
)
