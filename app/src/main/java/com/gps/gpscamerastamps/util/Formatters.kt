package com.gps.gpscamerastamps.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Formatting helpers shared by stamps, panels and metrics. */
object Formatters {

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val fullDateTime = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.getDefault())
    private val fileStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    fun formatLat(latitude: Double): String =
        String.format(Locale.US, "%.4f° %s", kotlin.math.abs(latitude), if (latitude >= 0) "N" else "S")

    fun formatLon(longitude: Double): String =
        String.format(Locale.US, "%.4f° %s", kotlin.math.abs(longitude), if (longitude >= 0) "E" else "W")

    fun formatDateTime(date: Date): String = fullDateTime.format(date)

    fun formatTime(date: Date): String = timeFormat.format(date)

    fun fileTimestamp(): String = fileStamp.format(Date())

    /** Relative "24 min ago" style label for saved metadata. */
    fun relativePast(timestamp: Long, now: Long = System.currentTimeMillis()): String {
        val delta = (now - timestamp).coerceAtLeast(0L)
        val minutes = delta / 60_000L
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 24 * 60 -> "${minutes / 60} h ago"
            else -> "${minutes / (24 * 60)} d ago"
        }
    }

    fun formatDuration(millis: Long): String {
        val totalSeconds = millis / 1000L
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun formatDistance(meters: Double): String =
        if (meters >= 1000.0) String.format(Locale.US, "%.2f km", meters / 1000.0)
        else String.format(Locale.US, "%.0f m", meters)

    fun formatSpeed(kmh: Double): String = String.format(Locale.US, "%.0f km/h", kmh)

    fun formatArea(squareMeters: Double): String =
        if (squareMeters >= 10_000.0) String.format(Locale.US, "%.2f ha", squareMeters / 10_000.0)
        else String.format(Locale.US, "%.2f m²", squareMeters)

    /** Great-circle distance in meters. */
    fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    /**
     * Shoelace area in m². Projects lon to meters with the cos(lat) factor,
     * so results stay accurate enough for land estimates.
     */
    fun polygonArea(points: List<Pair<Double, Double>>): Double {
        if (points.size < 3) return 0.0
        val refLat = points.map { it.first }.average()
        val mPerLat = 110_574.0
        val mPerLon = 111_320.0 * cos(Math.toRadians(refLat))
        var sum = 0.0
        for (i in points.indices) {
            val (lat1, lon1) = points[i]
            val (lat2, lon2) = points[(i + 1) % points.size]
            val x1 = lon1 * mPerLon
            val y1 = lat1 * mPerLat
            val x2 = lon2 * mPerLon
            val y2 = lat2 * mPerLat
            sum += x1 * y2 - x2 * y1
        }
        return kotlin.math.abs(sum) / 2.0
    }

    /** Perimeter/track length in meters along a lon/lat polyline. */
    fun polylineLength(points: List<Pair<Double, Double>>): Double {
        var total = 0.0
        for (i in 0 until points.size - 1) {
            total += haversine(points[i].first, points[i].second, points[i + 1].first, points[i + 1].second)
        }
        return total
    }
}
