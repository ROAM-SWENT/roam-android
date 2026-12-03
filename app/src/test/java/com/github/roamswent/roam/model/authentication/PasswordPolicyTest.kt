/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.model.authentication

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordPolicyTest {
  @Test
  fun isValidRequiresAtLeastSixCharacters() {
    assertFalse(PasswordPolicy.isValid("12345"))
    assertTrue(PasswordPolicy.isValid("123456"))
  }
}
