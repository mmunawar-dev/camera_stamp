package com.gps.gpscamerastamps.data

import java.util.Date

/** A single GPS fix shared by every screen. */
data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val altitudeMeters: Double? = null,
    val speedMps: Float? = null,
    val time: Date = Date()
)

/** A saved parking spot, persisted with Preferences DataStore. */
data class ParkingSpot(
    val latitude: Double,
    val longitude: Double,
    val address: String,
    val note: String,
    val photoUri: String?,
    val savedAt: Long
)

/** Stamp template styles offered by the photo editor. */
enum class StampTemplate { CLASSIC, SIDEBAR, MINIMAL }

/** Toggleable content inside a stamp. */
data class StampConfig(
    val template: StampTemplate = StampTemplate.CLASSIC,
    val showLocation: Boolean = true,
    val showCoordinates: Boolean = true,
    val showDateTime: Boolean = true,
    val showMap: Boolean = true
)

/** Everything the stamp renderer needs to draw a stamp. */
data class StampData(
    val address: String?,
    val latitude: Double?,
    val longitude: Double?,
    val accuracyMeters: Float?,
    val time: Date = Date()
)

/** Live tracking session metrics. */
data class TrackingState(
    val isTracking: Boolean = false,
    val durationMillis: Long = 0L,
    val distanceMeters: Double = 0.0,
    val path: List<GeoPoint> = emptyList(),
    val accuracyMeters: Float? = null
) {
    val averageSpeedKmh: Double
        get() = if (durationMillis <= 0L) 0.0 else distanceMeters / (durationMillis / 3600000.0)
}

/** Area measurement mode. */
enum class MeasureMode { AREA, DISTANCE }
