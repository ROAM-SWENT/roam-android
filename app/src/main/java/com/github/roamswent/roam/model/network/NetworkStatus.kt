// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.network

/**
 * Tells whether the device can currently reach the internet. Read on every call, so it always
 * reflects the connection at the time of the action.
 */
fun interface NetworkStatus {
  /** @return true when the device has internet access right now. */
  fun isOnline(): Boolean

  companion object {
    /** Always reports the device online, for previews and tests that do not cover offline use. */
    val AlwaysOnline: NetworkStatus = NetworkStatus { true }
  }
}
