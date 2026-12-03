/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.model.location

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeocoderLocalityResolverTest {
  @Test
  fun resolvesNothingWhenNoGeocoderIsAvailable() = runTest {
    val resolver = geocoderLocalityResolver(ApplicationProvider.getApplicationContext<Context>())

    assertNull(resolver.resolve(Coordinates(48.8, 2.3)))
  }
}
