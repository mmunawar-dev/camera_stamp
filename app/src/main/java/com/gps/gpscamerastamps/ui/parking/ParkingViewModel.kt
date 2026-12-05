package com.gps.gpscamerastamps.ui.parking

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gps.gpscamerastamps.GpsCameraApp
import com.gps.gpscamerastamps.data.GeoPoint
import com.gps.gpscamerastamps.data.ParkingSpot
import com.gps.gpscamerastamps.util.GeoUtils
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Parking Location screen state: observes the persisted spot, saves/updates
 * from the live GPS fix, and reverse-geocodes addresses off the main thread.
 */
class ParkingViewModel(app: Application) : AndroidViewModel(app) {

    private val parkingRepo = (app as GpsCameraApp).parkingRepository
    val locationRepo = (app as GpsCameraApp).locationRepository

    val spot = parkingRepo.spot
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null as ParkingSpot?)

    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 4)
    val events: SharedFlow<Event> = _events.asSharedFlow()

    sealed class Event {
        object Saved : Event()
        object Updated : Event()
        object NoLocation : Event()
        data class Navigate(val lat: Double, val lon: Double) : Event()
    }

    fun saveCurrentSpot() {
        val point = locationRepo.position.value
        if (point == null) {
            locationRepo.refresh { refreshed ->
                if (refreshed != null) viewModelScope.launch { persist(refreshed, isNew = true) }
                else _events.tryEmit(Event.NoLocation)
            }
            return
        }
        viewModelScope.launch { persist(point, isNew = true) }
    }

    fun updateLocation() {
        locationRepo.refresh { refreshed ->
            if (refreshed == null) {
                _events.tryEmit(Event.NoLocation)
                return@refresh
            }
            viewModelScope.launch { persist(refreshed, isNew = false) }
        }
    }

    fun navigateToCar() {
        val current = spot.value ?: return
        _events.tryEmit(Event.Navigate(current.latitude, current.longitude))
    }

    private suspend fun persist(point: GeoPoint, isNew: Boolean) {
        val previous = spot.value
        val address = GeoUtils.addressOf(getApplication(), point.latitude, point.longitude)
        parkingRepo.save(
            point = point,
            address = address,
            note = previous?.note.orEmpty(),
            photoUri = previous?.photoUri
        )
        _events.tryEmit(if (isNew) Event.Saved else Event.Updated)
    }

    fun startLocation() = locationRepo.startUpdates()
    fun stopLocation() = locationRepo.stopUpdates()
}
