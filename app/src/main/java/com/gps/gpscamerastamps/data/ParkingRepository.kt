package com.gps.gpscamerastamps.data

import android.content.Context
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "parking")

/** Persists the single saved parking spot using Preferences DataStore. */
class ParkingRepository(private val context: Context) {

    private object Keys {
        val LAT = doublePreferencesKey("parking_lat")
        val LON = doublePreferencesKey("parking_lon")
        val ADDRESS = stringPreferencesKey("parking_address")
        val NOTE = stringPreferencesKey("parking_note")
        val PHOTO = stringPreferencesKey("parking_photo")
        val SAVED_AT = longPreferencesKey("parking_saved_at")
    }

    val spot: Flow<ParkingSpot?> = context.dataStore.data.map { prefs ->
        val lat = prefs[Keys.LAT] ?: return@map null
        val lon = prefs[Keys.LON] ?: return@map null
        val savedAt = prefs[Keys.SAVED_AT] ?: return@map null
        ParkingSpot(
            latitude = lat,
            longitude = lon,
            address = prefs[Keys.ADDRESS].orEmpty(),
            note = prefs[Keys.NOTE].orEmpty(),
            photoUri = prefs[Keys.PHOTO],
            savedAt = savedAt
        )
    }

    suspend fun save(point: GeoPoint, address: String, note: String = "", photoUri: String? = null) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAT] = point.latitude
            prefs[Keys.LON] = point.longitude
            prefs[Keys.ADDRESS] = address
            prefs[Keys.NOTE] = note
            if (photoUri != null) prefs[Keys.PHOTO] = photoUri else prefs.remove(Keys.PHOTO)
            prefs[Keys.SAVED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun updateNote(note: String) {
        context.dataStore.edit { prefs -> prefs[Keys.NOTE] = note }
    }

    suspend fun clear() {
        context.dataStore.edit { it.clear() }
    }
}
