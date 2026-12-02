// Co-authored-by: Gemini 4 Neon <noreply@google.com>

package com.github.roamswent.roam.model.achievement

import android.content.Context

/**
 * Persists whether an achievement evaluation should be retried on the next in-app opportunity, such
 * as after a background notification action timed out or failed.
 */
interface PendingAchievementEvaluationStore {
  /**
   * Returns whether an achievement evaluation retry is currently pending.
   *
   * @return `true` if a retry is pending, `false` otherwise.
   */
  fun isPending(): Boolean

  /** Marks an achievement evaluation retry as pending. */
  fun markPending()

  /** Clears any pending achievement evaluation retry flag. */
  fun clearPending()
}

/**
 * [PendingAchievementEvaluationStore] backed by [android.content.SharedPreferences].
 *
 * @param context Android [Context] whose application context provides the backing preferences.
 */
class SharedPreferencesPendingAchievementEvaluationStore(context: Context) :
    PendingAchievementEvaluationStore {
  private val preferences =
      context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun isPending(): Boolean = preferences.getBoolean(KEY_PENDING_EVALUATION, false)

  override fun markPending() {
    preferences.edit().putBoolean(KEY_PENDING_EVALUATION, true).apply()
  }

  override fun clearPending() {
    preferences.edit().putBoolean(KEY_PENDING_EVALUATION, false).apply()
  }

  companion object {
    private const val PREFS_NAME = "roam_pending_achievement_evaluation"
    private const val KEY_PENDING_EVALUATION = "pending_evaluation"
  }
}
