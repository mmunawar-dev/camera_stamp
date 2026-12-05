package com.gps.gpscamerastamps.util

import android.content.Context
import android.location.Geocoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** Reverse geocoding to a human-readable address line. */
object GeoUtils {

    @Suppress("DEPRECATION") // Geocoder is still the platform reverse-geocoder
    suspend fun addressOf(context: Context, latitude: Double, longitude: Double): String =
        withContext(Dispatchers.IO) {
            runCatching {
                val geocoder = Geocoder(context, Locale.getDefault())
                val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    var result: String? = null
                    geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()?.let { a ->
                        result = listOfNotNull(
                            a.thoroughfare ?: a.featureName,
                            a.subAdminArea ?: a.locality
                        ).joinToString(", ").ifBlank { null } ?: a.getAddressLine(0)
                    }
                    result
                } else {
                    geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()?.let { a ->
                        listOfNotNull(
                            a.thoroughfare ?: a.featureName,
                            a.subAdminArea ?: a.locality
                        ).joinToString(", ").ifBlank { null } ?: a.getAddressLine(0)
                    }
                }
                address ?: fallback(latitude, longitude)
            }.getOrDefault(fallback(latitude, longitude))
        }

    fun fallback(latitude: Double, longitude: Double): String =
        "${Formatters.formatLat(latitude)}, ${Formatters.formatLon(longitude)}"
}
