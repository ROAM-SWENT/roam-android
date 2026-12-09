// Co-authored-by: Codex <codex@openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.model.theme

enum class ThemeMode {
  AUTO,
  LIGHT,
  DARK;

  companion object {
    /** Decodes the stored enum name, defaulting to [AUTO] for missing or unrecognized values. */
    fun fromStorageValue(value: String?): ThemeMode =
        entries.firstOrNull { it.name == value } ?: AUTO
  }
}
