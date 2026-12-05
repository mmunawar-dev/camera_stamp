package com.gps.gpscamerastamps.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.gps.gpscamerastamps.data.GeoPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Date

/**
 * Single source of truth for GPS fixes. Screens observe [position]; the
 * camera screen consumes it directly for live stamp overlays.
 */
class LocationRepository(context: Context) {

    private val appContext = context.applicationContext
    private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)

    private val _position = MutableStateFlow<GeoPoint?>(null)
    val position: StateFlow<GeoPoint?> = _position.asStateFlow()

    private val _lastFixTime = MutableStateFlow<Long?>(null)
    val lastFixTime: StateFlow<Long?> = _lastFixTime.asStateFlow()

    private var updatesRequested = false

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            _position.value = location.toGeoPoint()
            _lastFixTime.value = System.currentTimeMillis()
        }
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

    /** Starts continuous updates at ~2s cadence, good enough for stamps and tracking. */
    @SuppressLint("MissingPermission") // callers gate on hasPermission()
    fun startUpdates() {
        if (updatesRequested || !hasPermission()) return
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2_000L)
            .setMinUpdateIntervalMillis(1_000L)
            .setWaitForAccurateLocation(false)
            .build()
        fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        updatesRequested = true
        // Seed with the last known fix so stamps aren't empty on a cold start.
        fusedClient.lastLocation.addOnSuccessListener { location ->
            if (location != null && _position.value == null) {
                _position.value = location.toGeoPoint()
                _lastFixTime.value = System.currentTimeMillis()
            }
        }
    }

    fun stopUpdates() {
        if (!updatesRequested) return
        fusedClient.removeLocationUpdates(callback)
        updatesRequested = false
    }

    /** One-shot refresh for "Refresh Location" style actions. */
    @SuppressLint("MissingPermission")
    fun refresh(onResult: (GeoPoint?) -> Unit) {
        if (!hasPermission()) {
            onResult(null)
            return
        }
        fusedClient.lastLocation.addOnSuccessListener { location ->
            val point = location?.toGeoPoint()
            if (point != null) {
                _position.value = point
                _lastFixTime.value = System.currentTimeMillis()
            }
            onResult(point)
        }.addOnFailureListener {
            onResult(null)
        }
    }

    private fun Location.toGeoPoint() = GeoPoint(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = if (hasAccuracy()) accuracy else 0f,
        altitudeMeters = if (isFromMockProvider) null else altitude.takeIf { it != 0.0 },
        speedMps = speed.takeIf { hasSpeed() },
        time = Date(time)
    )
}
