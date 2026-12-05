package com.gps.gpscamerastamps.ui.tracking

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gps.gpscamerastamps.GpsCameraApp
import com.gps.gpscamerastamps.data.GeoPoint
import com.gps.gpscamerastamps.data.TrackingState
import com.gps.gpscamerastamps.util.Formatters
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Live Tracking state machine. While tracking, GPS fixes extend the path and
 * accumulate distance; a ticker drives the duration metric. The ready state
 * shows zeros — matching the design board's "Ready to track" screen.
 */
class TrackingViewModel(app: Application) : AndroidViewModel(app) {

    private val locationRepo = (app as GpsCameraApp).locationRepository

    private val _state = MutableStateFlow(TrackingState())
    val state: StateFlow<TrackingState> = _state.asStateFlow()

    private var tickerJob: Job? = null
    private var startedAt: Long = 0L
    private var lastFix: GeoPoint? = null

    fun toggleTracking() {
        if (_state.value.isTracking) stopTracking() else startTracking()
    }

    fun startTracking() {
        if (_state.value.isTracking) return
        startedAt = System.currentTimeMillis()
        lastFix = null
        _state.value = TrackingState(isTracking = true)
        locationRepo.startUpdates()

        // Collect GPS fixes into the path.
        viewModelScope.launch {
            while (isActive && _state.value.isTracking) {
                val fix = locationRepo.position.value
                if (fix != null && fix != lastFix) {
                    val previous = lastFix
                    val gained = previous?.let {
                        Formatters.haversine(it.latitude, it.longitude, fix.latitude, fix.longitude)
                    } ?: 0.0
                    // Ignore implausible jumps (> 60 m between 2 s fixes).
                    val distance = if (gained < 60.0) gained else 0.0
                    _state.value = _state.value.copy(
                        path = _state.value.path + fix,
                        distanceMeters = _state.value.distanceMeters + distance,
                        accuracyMeters = fix.accuracyMeters
                    )
                    lastFix = fix
                }
                delay(2_000L)
            }
        }

        // Duration ticker.
        tickerJob = viewModelScope.launch {
            while (isActive && _state.value.isTracking) {
                _state.value = _state.value.copy(
                    durationMillis = System.currentTimeMillis() - startedAt
                )
                delay(1_000L)
            }
        }
    }

    fun stopTracking() {
        if (!_state.value.isTracking) return
        tickerJob?.cancel()
        tickerJob = null
        _state.value = _state.value.copy(isTracking = false)
    }

    /** Recenters the map on the current fix (normalized 0..1 view coords). */
    fun currentNormalizedPoint(): Pair<Float, Float>? {
        val path = _state.value.path
        val fix = path.lastOrNull() ?: locationRepo.position.value ?: return null
        return normalize(fix, path)
    }

    /** Maps a fix into view coordinates using the whole path's bounding box. */
    private fun normalize(fix: GeoPoint, path: List<GeoPoint>): Pair<Float, Float> {
        if (path.size < 2) return 0.5f to 0.5f
        val lats = path.map { it.latitude }
        val lons = path.map { it.longitude }
        val minLat = lats.min(); val maxLat = lats.max()
        val minLon = lons.min(); val maxLon = lons.max()
        val spanLat = (maxLat - minLat).coerceAtLeast(1e-5)
        val spanLon = (maxLon - minLon).coerceAtLeast(1e-5)
        // Keep the route comfortably inside the viewport.
        val x = 0.15f + 0.7f * ((fix.longitude - minLon) / spanLon).toFloat()
        val y = 0.85f - 0.7f * ((fix.latitude - minLat) / spanLat).toFloat()
        return x.coerceIn(0.05f, 0.95f) to y.coerceIn(0.05f, 0.95f)
    }

    /** The whole recorded path projected into view coordinates, ready to draw. */
    fun normalizedPath(): List<Pair<Float, Float>> {
        val path = _state.value.path
        if (path.isEmpty()) return emptyList()
        return path.map { normalize(it, path) }
    }

    fun startLocation() = locationRepo.startUpdates()
    fun stopLocation() {
        // Keep collecting while a session runs; otherwise release GPS.
        if (!_state.value.isTracking) locationRepo.stopUpdates()
    }

    override fun onCleared() {
        super.onCleared()
        tickerJob?.cancel()
    }
}
