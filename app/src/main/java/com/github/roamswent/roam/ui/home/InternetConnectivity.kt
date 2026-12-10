// Co-authored-by: Codex <codex@openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 */

package com.github.roamswent.roam.ui.home

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.github.roamswent.roam.model.network.AndroidNetworkStatus
import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.network.hasValidatedInternet

/**
 * Reports whether Android has validated internet access on the default network. Initializes from
 * current capabilities and unregisters the network callback when this leaves composition.
 */
@Composable
internal fun rememberInternetConnectivity(): Boolean {
  val context = LocalContext.current
  val connectivityManager =
      remember(context) {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
      }
  var isConnected by
      remember(connectivityManager) { mutableStateOf(AndroidNetworkStatus(context).isOnline()) }

  DisposableEffect(connectivityManager) {
    val callback =
        object : ConnectivityManager.NetworkCallback() {
          override fun onCapabilitiesChanged(
              network: Network,
              networkCapabilities: NetworkCapabilities,
          ) {
            isConnected = networkCapabilities.hasValidatedInternet()
          }

          override fun onLost(network: Network) {
            isConnected = false
          }
        }

    connectivityManager.registerDefaultNetworkCallback(callback)
    onDispose { connectivityManager.unregisterNetworkCallback(callback) }
  }

  return isConnected
}

/**
 * The [NetworkStatus] ViewModels check before an action that needs the server. It reads Android's
 * connectivity on every call rather than this composition's state, so a ViewModel that outlives the
 * screen never reads a stale value.
 *
 * @param isOnlineOverride the connection tests force on the app, or null to read the device's.
 */
@Composable
internal fun rememberNetworkStatus(isOnlineOverride: Boolean? = null): NetworkStatus {
  val context = LocalContext.current
  return remember(context, isOnlineOverride) {
    isOnlineOverride?.let { isOnline -> NetworkStatus { isOnline } }
        ?: AndroidNetworkStatus(context)
  }
}
