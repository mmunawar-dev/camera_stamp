package com.gps.gpscamerastamps.ui.mylocation

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gps.gpscamerastamps.GpsCameraApp
import com.gps.gpscamerastamps.data.GeoPoint
import com.gps.gpscamerastamps.util.GeoUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * My Location state: the latest fix plus its reverse-geocoded address lines.
 */
class MyLocationViewModel(app: Application) : AndroidViewModel(app) {

    val locationRepo = (app as GpsCameraApp).locationRepository

    data class LocationUiState(
        val point: GeoPoint? = null,
        val address: String? = null,
        val locality: String? = null,
        val refreshing: Boolean = false
    )

    private val _uiState = MutableStateFlow(LocationUiState())
    val uiState: StateFlow<LocationUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            locationRepo.position.collect { point ->
                if (point != null) {
                    _uiState.value = _uiState.value.copy(point = point, refreshing = false)
                    geocode(point)
                }
            }
        }
    }

    private fun geocode(point: GeoPoint) {
        viewModelScope.launch {
            val full = GeoUtils.addressOf(getApplication(), point.latitude, point.longitude)
            _uiState.value = _uiState.value.copy(address = full)
        }
    }

    fun refresh() {
        _uiState.value = _uiState.value.copy(refreshing = true)
        locationRepo.refresh { point ->
            if (point != null) {
                _uiState.value = _uiState.value.copy(point = point, refreshing = false)
                geocode(point)
            } else {
                _uiState.value = _uiState.value.copy(refreshing = false)
            }
        }
    }

    fun startLocation() = locationRepo.startUpdates()
    fun stopLocation() = locationRepo.stopUpdates()
}
