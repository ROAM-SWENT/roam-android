// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * [NetworkStatus] read from Android's connectivity service. The device is online when its default
 * network has internet access that Android has validated, the rule the whole app uses to decide it
 * is offline.
 *
 * @param context any context; only its application context is kept.
 * @param assumeOnlineWhenUnknown the answer when Android cannot tell, because the connectivity
 *   service is missing or refuses the query.
 */
class AndroidNetworkStatus(
    context: Context,
    private val assumeOnlineWhenUnknown: Boolean = false,
) : NetworkStatus {
  private val appContext: Context = context.applicationContext ?: context

  override fun isOnline(): Boolean = runCatching {
    val manager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return assumeOnlineWhenUnknown
    manager.getNetworkCapabilities(manager.activeNetwork)?.hasValidatedInternet() == true
  }
      .getOrDefault(assumeOnlineWhenUnknown)
}

/** Whether these capabilities give internet access that Android has checked actually works. */
internal fun NetworkCapabilities.hasValidatedInternet(): Boolean =
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
