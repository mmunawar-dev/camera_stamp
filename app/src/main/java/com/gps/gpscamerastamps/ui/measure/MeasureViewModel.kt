package com.gps.gpscamerastamps.ui.measure

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.gps.gpscamerastamps.GpsCameraApp
import com.gps.gpscamerastamps.data.MeasureMode
import com.gps.gpscamerastamps.util.Formatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Area Measurement state. Taps arrive in normalized view coordinates; they are
 * projected into lon/lat around the current GPS fix so the math is realistic,
 * then area (shoelace) and perimeter are computed with the geo helpers.
 */
class MeasureViewModel(app: Application) : AndroidViewModel(app) {

    private val locationRepo = (app as GpsCameraApp).locationRepository

    private val _mode = MutableStateFlow(MeasureMode.AREA)
    val mode: StateFlow<MeasureMode> = _mode.asStateFlow()

    /** Normalized view points as tapped. */
    private val _points = MutableStateFlow<List<Pair<Float, Float>>>(emptyList())
    val points: StateFlow<List<Pair<Float, Float>>> = _points.asStateFlow()

    data class Result(
        val primary: String,
        val perimeter: String,
        val pointCount: Int
    )

    private val _result = MutableStateFlow(Result("0.00 m²", "Perimeter 0.0 m", 0))
    val result: StateFlow<Result> = _result.asStateFlow()

    fun setMode(mode: MeasureMode) {
        _mode.value = mode
        recompute()
    }

    fun addPoint(x: Float, y: Float) {
        _points.value = _points.value + (x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f))
        recompute()
    }

    fun undoPoint() {
        _points.value = _points.value.dropLast(1)
        recompute()
    }

    fun clearPoints() {
        _points.value = emptyList()
        _result.value = Result("0.00 m²", "Perimeter 0.0 m", 0)
    }

    /** Projects view points to lon/lat around the device fix (or a default). */
    private fun toGeo(): List<Pair<Double, Double>> {
        val fix = locationRepo.position.value
        val centerLat = fix?.latitude ?: 12.9716
        val centerLon = fix?.longitude ?: 77.5946
        // Span ~120 m across the viewport for a believable parcel scale.
        val spanDegLat = 120.0 / 110_574.0
        val spanDegLon = 120.0 / (111_320.0 * kotlin.math.cos(Math.toRadians(centerLat)))
        return _points.value.map { (x, y) ->
            val lon = centerLon + (x - 0.5) * spanDegLon
            val lat = centerLat - (y - 0.5) * spanDegLat
            lat to lon
        }
    }

    private fun recompute() {
        val geo = toGeo()
        val perimeter = Formatters.polylineLength(geo) +
            if (_mode.value == MeasureMode.AREA && geo.size >= 3) {
                // close the loop for perimeter display
                Formatters.haversine(
                    geo.last().first, geo.last().second,
                    geo.first().first, geo.first().second
                )
            } else 0.0

        val primary = when (_mode.value) {
            MeasureMode.AREA -> if (geo.size >= 3) {
                Formatters.formatArea(Formatters.polygonArea(geo))
            } else "0.00 m²"
            MeasureMode.DISTANCE -> Formatters.formatDistance(
                Formatters.polylineLength(geo)
            )
        }
        _result.value = Result(
            primary = primary,
            perimeter = "Perimeter ${Formatters.formatDistance(perimeter)}",
            pointCount = _points.value.size
        )
    }
}
