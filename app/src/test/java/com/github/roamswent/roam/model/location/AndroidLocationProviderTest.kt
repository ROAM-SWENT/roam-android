// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.location

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.Location
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationToken
import com.google.android.gms.tasks.OnFailureListener
import com.google.android.gms.tasks.OnSuccessListener
import com.google.android.gms.tasks.Task
import io.mockk.CapturingSlot
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AndroidLocationProviderTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Test
  fun returnsNullWhenPermissionIsNotGranted() = runTest {
    val fusedClient: FusedLocationProviderClient = mockk()
    val provider = AndroidLocationProvider(context, fusedClient)

    assertNull(provider.currentCoordinates())
  }

  @Test
  fun returnsCoordinatesWhenPermissionGrantedAndFixSucceeds() = runTest {
    grantLocationPermission()
    val location = fakeLocation(latitude = 48.8584, longitude = 2.2945)
    val fusedClient = fusedClientReturning(success = location)
    val provider = AndroidLocationProvider(context, fusedClient)

    assertEquals(Coordinates(48.8584, 2.2945), provider.currentCoordinates())
  }

  @Test
  fun returnsNullWhenPermissionGrantedButFixFails() = runTest {
    grantLocationPermission()
    val fusedClient = fusedClientReturning(failure = Exception("no fix"))
    val provider = AndroidLocationProvider(context, fusedClient)

    assertNull(provider.currentCoordinates())
  }

  @Test
  fun returnsNullWhenPermissionGrantedButLocationIsNull() = runTest {
    grantLocationPermission()
    val fusedClient = fusedClientReturning(success = null)
    val provider = AndroidLocationProvider(context, fusedClient)

    assertNull(provider.currentCoordinates())
  }

  @Test
  fun returnsNullAndCancelsTheFetchWhenTheFixNeverCompletes() = runTest {
    grantLocationPermission()
    val tokenSlot = slot<CancellationToken>()
    val fusedClient = fusedClientThatNeverCompletes(tokenSlot)
    val provider = AndroidLocationProvider(context, fusedClient)

    assertNull(provider.currentCoordinates())
    assertTrue(tokenSlot.captured.isCancellationRequested)
  }

  @Test
  fun locationUpdatesEmitNullAndCompleteWithoutPermission() = runTest {
    val fusedClient: FusedLocationProviderClient = mockk()
    val provider = AndroidLocationProvider(context, fusedClient)

    assertEquals(listOf<Coordinates?>(null), provider.locationUpdates().toList())
    verify(exactly = 0) {
      fusedClient.requestLocationUpdates(any(), any<LocationCallback>(), any())
    }
  }

  @Test
  fun locationUpdatesEmitTheCurrentPositionThenEachUpdate() = runTest {
    grantLocationPermission()
    val updates = FakeUpdates(fusedClientReturning(success = fakeLocation(46.5191, 6.6323)))
    val provider = AndroidLocationProvider(context, updates.client)
    val received = mutableListOf<Coordinates?>()

    val collection = backgroundScope.launch { provider.locationUpdates().toList(received) }
    runCurrent()
    updates.deliver(fakeLocation(46.5200, 6.6330))
    updates.deliver(fakeLocation(46.5300, 6.6400))
    runCurrent()

    assertEquals(
        listOf(
            Coordinates(46.5191, 6.6323),
            Coordinates(46.5200, 6.6330),
            Coordinates(46.5300, 6.64),
        ),
        received,
    )
    collection.cancel()
  }

  @Test
  fun locationUpdatesUseBalancedAccuracyEveryThirtySecondsOrHundredMetres() = runTest {
    grantLocationPermission()
    val updates = FakeUpdates(fusedClientReturning(success = fakeLocation(46.5191, 6.6323)))
    val provider = AndroidLocationProvider(context, updates.client)

    val collection = backgroundScope.launch { provider.locationUpdates().collect {} }
    runCurrent()

    val request = updates.request.captured
    assertEquals(Priority.PRIORITY_BALANCED_POWER_ACCURACY, request.priority)
    assertEquals(30_000L, request.intervalMillis)
    assertEquals(100f, request.minUpdateDistanceMeters, 0f)
    collection.cancel()
  }

  @Test
  fun locationUpdatesStopWhenCollectionStops() = runTest {
    grantLocationPermission()
    val updates = FakeUpdates(fusedClientReturning(success = fakeLocation(46.5191, 6.6323)))
    val provider = AndroidLocationProvider(context, updates.client)

    val collection = backgroundScope.launch { provider.locationUpdates().collect {} }
    runCurrent()
    collection.cancel()
    runCurrent()

    verify { updates.client.removeLocationUpdates(updates.callback.captured) }
  }

  @Test
  fun locationUpdatesSkipInvalidPositions() = runTest {
    grantLocationPermission()
    val updates = FakeUpdates(fusedClientReturning(success = fakeLocation(46.5191, 6.6323)))
    val provider = AndroidLocationProvider(context, updates.client)
    val received = mutableListOf<Coordinates?>()

    val collection = backgroundScope.launch { provider.locationUpdates().toList(received) }
    runCurrent()
    updates.deliver(fakeLocation(Double.NaN, 6.6330))
    runCurrent()

    assertEquals(listOf<Coordinates?>(Coordinates(46.5191, 6.6323)), received)
    collection.cancel()
  }

  @Test
  fun locationUpdatesCompleteWhenUpdatesCannotBeRequested() = runTest {
    grantLocationPermission()
    val updates =
        FakeUpdates(
            fusedClientReturning(success = fakeLocation(46.5191, 6.6323)),
            failure = Exception("unavailable"),
        )
    val provider = AndroidLocationProvider(context, updates.client)

    assertEquals(
        listOf<Coordinates?>(Coordinates(46.5191, 6.6323)),
        provider.locationUpdates().toList(),
    )
  }

  @Test
  fun locationUpdatesCompleteWhenPermissionIsRevokedBeforeRequesting() = runTest {
    grantLocationPermission()
    val fusedClient = fusedClientReturning(success = null)
    every { fusedClient.requestLocationUpdates(any(), any<LocationCallback>(), any()) } throws
        SecurityException("revoked")
    every { fusedClient.removeLocationUpdates(any<LocationCallback>()) } returns mockk()
    val provider = AndroidLocationProvider(context, fusedClient)

    assertEquals(listOf<Coordinates?>(null), provider.locationUpdates().toList())
  }

  @Test
  fun locationUpdatesDoNotCloseOnASuccessfulRequest() = runTest {
    grantLocationPermission()
    val updates = FakeUpdates(fusedClientReturning(success = null))
    val provider = AndroidLocationProvider(context, updates.client)
    var completed = false

    val collection = backgroundScope.launch {
      provider.locationUpdates().collect {}
      completed = true
    }
    runCurrent()

    assertFalse(completed)
    collection.cancel()
  }

  /** Stubs location updates on [client], capturing the request and the callback. */
  private class FakeUpdates(
      val client: FusedLocationProviderClient,
      failure: Exception? = null,
  ) {
    val request = slot<LocationRequest>()
    val callback = slot<LocationCallback>()

    init {
      val task: Task<Void> = mockk()
      every { task.addOnFailureListener(any()) } answers
          {
            if (failure != null) firstArg<OnFailureListener>().onFailure(failure)
            task
          }
      every {
        client.requestLocationUpdates(capture(request), capture(callback), any<Looper>())
      } returns task
      every { client.removeLocationUpdates(any<LocationCallback>()) } returns mockk()
    }

    fun deliver(location: Location) {
      callback.captured.onLocationResult(LocationResult.create(listOf(location)))
    }
  }

  private fun grantLocationPermission() {
    shadowOf(context as Application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
  }

  private fun fakeLocation(latitude: Double, longitude: Double): Location =
      Location("test").apply {
        this.latitude = latitude
        this.longitude = longitude
      }

  private fun fusedClientReturning(
      success: Location? = null,
      failure: Exception? = null,
  ): FusedLocationProviderClient {
    val task: Task<Location> = mockk()
    every { task.addOnSuccessListener(any()) } answers
        {
          if (failure == null) firstArg<OnSuccessListener<Location>>().onSuccess(success)
          task
        }
    every { task.addOnFailureListener(any()) } answers
        {
          if (failure != null) firstArg<OnFailureListener>().onFailure(failure)
          task
        }
    every { task.addOnCanceledListener(any()) } returns task

    val fusedClient: FusedLocationProviderClient = mockk()
    every { fusedClient.getCurrentLocation(any<Int>(), any()) } returns task
    return fusedClient
  }

  /** Registers listeners but never invokes any of them, as if the fix never arrives. */
  private fun fusedClientThatNeverCompletes(
      tokenSlot: CapturingSlot<CancellationToken>
  ): FusedLocationProviderClient {
    val task: Task<Location> = mockk()
    every { task.addOnSuccessListener(any()) } returns task
    every { task.addOnFailureListener(any()) } returns task
    every { task.addOnCanceledListener(any()) } returns task

    val fusedClient: FusedLocationProviderClient = mockk()
    every { fusedClient.getCurrentLocation(any<Int>(), capture(tokenSlot)) } returns task
    return fusedClient
  }
}
