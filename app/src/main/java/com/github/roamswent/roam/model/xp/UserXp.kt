// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.model.xp

/** The private XP balance for a user. */
data class UserXp(val totalXp: Long) {
  init {
    require(totalXp >= 0L) { "totalXp must not be negative" }
  }
}
