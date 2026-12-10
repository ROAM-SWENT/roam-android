// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.model.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AndroidNetworkStatusTest {
  private val context = mockk<Context>()
  private val manager = mockk<ConnectivityManager>()
  private val network = mockk<Network>()

  @Before
  fun setUp() {
    every { context.applicationContext } returns null
    every { context.getSystemService(Context.CONNECTIVITY_SERVICE) } returns manager
    every { manager.activeNetwork } returns network
  }

  @Test
  fun validatedInternetIsOnline() {
    every { manager.getNetworkCapabilities(network) } returns
        capabilities(internet = true, validated = true)

    assertTrue(AndroidNetworkStatus(context).isOnline())
  }

  @Test
  fun internetThatAndroidHasNotValidatedIsOffline() {
    every { manager.getNetworkCapabilities(network) } returns
        capabilities(internet = true, validated = false)

    assertFalse(AndroidNetworkStatus(context).isOnline())
    // Known capabilities decide, whatever the fallback.
    assertFalse(AndroidNetworkStatus(context, assumeOnlineWhenUnknown = true).isOnline())
  }

  @Test
  fun validatedNetworkWithoutInternetIsOffline() {
    every { manager.getNetworkCapabilities(network) } returns
        capabilities(internet = false, validated = true)

    assertFalse(AndroidNetworkStatus(context).isOnline())
  }

  @Test
  fun noActiveNetworkIsOffline() {
    every { manager.activeNetwork } returns null
    every { manager.getNetworkCapabilities(null) } returns null

    assertFalse(AndroidNetworkStatus(context).isOnline())
    assertFalse(AndroidNetworkStatus(context, assumeOnlineWhenUnknown = true).isOnline())
  }

  @Test
  fun missingConnectivityServiceUsesTheFallback() {
    every { context.getSystemService(Context.CONNECTIVITY_SERVICE) } returns null

    assertFalse(AndroidNetworkStatus(context).isOnline())
    assertTrue(AndroidNetworkStatus(context, assumeOnlineWhenUnknown = true).isOnline())
  }

  @Test
  fun refusedQueryUsesTheFallback() {
    every { manager.getNetworkCapabilities(network) } throws SecurityException("no permission")

    assertFalse(AndroidNetworkStatus(context).isOnline())
    assertTrue(AndroidNetworkStatus(context, assumeOnlineWhenUnknown = true).isOnline())
  }

  @Test
  fun readsTheConnectionAgainOnEveryCall() {
    val status = AndroidNetworkStatus(context)
    every { manager.getNetworkCapabilities(network) } returns
        capabilities(internet = true, validated = true)
    assertTrue(status.isOnline())

    every { manager.getNetworkCapabilities(network) } returns null
    assertFalse(status.isOnline())
  }

  @Test
  fun alwaysOnlineIsOnline() {
    assertTrue(NetworkStatus.AlwaysOnline.isOnline())
  }

  private fun capabilities(internet: Boolean, validated: Boolean): NetworkCapabilities = mockk {
    every { hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } returns internet
    every { hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) } returns validated
  }
}
