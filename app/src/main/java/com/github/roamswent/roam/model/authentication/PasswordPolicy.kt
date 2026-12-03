/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.model.authentication

object PasswordPolicy {
  const val MIN_LENGTH = 6

  fun isValid(password: String): Boolean = password.length >= MIN_LENGTH
}
