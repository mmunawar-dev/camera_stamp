package com.gps.gpscamerastamps.ui.moretools

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gps.gpscamerastamps.GpsCameraApp
import com.gps.gpscamerastamps.data.GeoPoint
import com.gps.gpscamerastamps.util.GeoUtils
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * More Tools hub. The hero CTA saves the current GPS fix as the parking spot
 * (with a reverse-geocoded address) and then hands control back to the screen
 * so it can navigate to the parking destination.
 */
class MoreToolsViewModel(app: Application) : AndroidViewModel(app) {

    private val parkingRepo = (app as GpsCameraApp).parkingRepository
    private val locationRepo = (app as GpsCameraApp).locationRepository

    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 1)
    val events: SharedFlow<Event> = _events.asSharedFlow()

    sealed class Event {
        data class ParkingSaved(val address: String) : Event()
        object NoLocation : Event()
    }

    /** Saves the parking spot from the current fix; emits when complete. */
    fun saveParkingSpot() {
        val point: GeoPoint? = locationRepo.position.value
        if (point == null) {
            // Try one last one-shot fetch before giving up.
            locationRepo.refresh { refreshed ->
                if (refreshed != null) {
                    viewModelScope.launch { persist(refreshed) }
                } else {
                    _events.tryEmit(Event.NoLocation)
                }
            }
            return
        }
        viewModelScope.launch { persist(point) }
    }

    private suspend fun persist(point: GeoPoint) {
        val address = GeoUtils.addressOf(getApplication(), point.latitude, point.longitude)
        parkingRepo.save(point, address)
        _events.tryEmit(Event.ParkingSaved(address))
    }
}
