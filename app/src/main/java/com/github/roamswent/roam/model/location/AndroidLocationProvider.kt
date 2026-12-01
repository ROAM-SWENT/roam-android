// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Fetches the device's position through Google Play Services, once with [currentCoordinates] or
 * continuously with [locationUpdates].
 */
class AndroidLocationProvider(
    private val context: Context,
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context),
) : LocationProvider {

  override suspend fun currentCoordinates(): Coordinates? {
    if (!hasLocationPermission()) return null
    return withTimeoutOrNull(LOCATION_TIMEOUT_MS) { fetchLocation() }
  }

  @SuppressLint("MissingPermission") // Guarded by hasLocationPermission() above.
  private suspend fun fetchLocation(): Coordinates? {
    val cancellationSource = CancellationTokenSource()
    return suspendCancellableCoroutine { continuation ->
      continuation.invokeOnCancellation { cancellationSource.cancel() }
      fusedLocationClient
          .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cancellationSource.token)
          .addOnSuccessListener { location ->
            if (continuation.isActive) {
              continuation.resume(
                  location?.let { Coordinates(it.latitude, it.longitude) },
                  onCancellation = null,
              )
            }
          }
          .addOnFailureListener {
            if (continuation.isActive) continuation.resume(null, onCancellation = null)
          }
          .addOnCanceledListener {
            if (continuation.isActive) continuation.resume(null, onCancellation = null)
          }
    }
  }

  /**
   * Emits null once and completes without permission. Otherwise emits the current position, then
   * follows the user with balanced power accuracy, about every [UPDATE_INTERVAL_MS] and only after
   * a move of at least [UPDATE_MIN_DISTANCE_METERS]. Updates stop when collection stops, and the
   * flow completes if Play Services cannot deliver updates, for example after permission is
   * revoked.
   */
  override fun locationUpdates(): Flow<Coordinates?> = flow {
    if (!hasLocationPermission()) {
      emit(null)
      return@flow
    }
    emit(currentCoordinates())
    emitAll(fusedLocationUpdates())
  }

  @SuppressLint("MissingPermission") // Checked by locationUpdates(); a revocation is caught below.
  private fun fusedLocationUpdates(): Flow<Coordinates?> = callbackFlow {
    val callback =
        object : LocationCallback() {
          override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.toCoordinatesOrNull()?.let { trySend(it) }
          }
        }
    val request =
        LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, UPDATE_INTERVAL_MS)
            .setMinUpdateDistanceMeters(UPDATE_MIN_DISTANCE_METERS)
            .build()
    try {
      fusedLocationClient
          .requestLocationUpdates(request, callback, Looper.getMainLooper())
          .addOnFailureListener { close() }
    } catch (e: SecurityException) {
      close()
    }
    awaitClose { fusedLocationClient.removeLocationUpdates(callback) }
  }

  private fun Location.toCoordinatesOrNull(): Coordinates? =
      try {
        Coordinates(latitude, longitude)
      } catch (e: IllegalArgumentException) {
        null
      }

  private fun hasLocationPermission(): Boolean =
      hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ||
          hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)

  private fun hasPermission(permission: String): Boolean =
      ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

  private companion object {
    const val LOCATION_TIMEOUT_MS = 5_000L

    /** Desired time between two location updates, in milliseconds. */
    const val UPDATE_INTERVAL_MS = 30_000L

    /** Smallest move, in metres, that produces a location update. */
    const val UPDATE_MIN_DISTANCE_METERS = 100f
  }
}
