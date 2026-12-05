package com.gps.gpscamerastamps.ui.camera

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gps.gpscamerastamps.GpsCameraApp
import com.gps.gpscamerastamps.data.StampConfig
import com.gps.gpscamerastamps.data.StampData
import com.gps.gpscamerastamps.data.StampTemplate
import com.gps.gpscamerastamps.location.LocationRepository
import com.gps.gpscamerastamps.util.GeoUtils
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import java.util.Date

enum class CaptureMode { PHOTO, VIDEO }
enum class FlashMode { AUTO, ON, OFF }

/**
 * Camera screen state: capture mode, flash, lens, stamp configuration and the
 * live stamp payload assembled from the GPS stream plus reverse geocoding.
 */
class CameraViewModel(app: Application) : AndroidViewModel(app) {

    private val locationRepo: LocationRepository =
        (app as GpsCameraApp).locationRepository

    private val _mode = MutableStateFlow(CaptureMode.PHOTO)
    val mode: StateFlow<CaptureMode> = _mode.asStateFlow()

    private val _flash = MutableStateFlow(FlashMode.AUTO)
    val flash: StateFlow<FlashMode> = _flash.asStateFlow()

    private val _lensBack = MutableStateFlow(true)
    val lensBack: StateFlow<Boolean> = _lensBack.asStateFlow()

    private val _stampEnabled = MutableStateFlow(true)
    val stampEnabled: StateFlow<Boolean> = _stampEnabled.asStateFlow()

    private val _stampConfig = MutableStateFlow(StampConfig())
    val stampConfig: StateFlow<StampConfig> = _stampConfig.asStateFlow()

    private val _stampData = MutableStateFlow(StampData(null, null, null, null))
    val stampData: StateFlow<StampData> = _stampData.asStateFlow()

    private val _addressLine = MutableStateFlow<String?>(null)
    val addressLine: StateFlow<String?> = _addressLine.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    init {
        // Coordinates update immediately so the live stamp always shows the
        // current fix; only the reverse-geocoding is debounced so a moving
        // device doesn't hammer the geocoder.
        @OptIn(FlowPreview::class)
        locationRepo.position
            .distinctUntilChanged { old, new ->
                old?.latitude == new?.latitude && old?.longitude == new?.longitude
            }
            .onEach { point ->
                if (point == null) return@onEach
                _stampData.value = StampData(
                    address = _addressLine.value,
                    latitude = point.latitude,
                    longitude = point.longitude,
                    accuracyMeters = point.accuracyMeters,
                    time = Date()
                )
            }
            .launchIn(viewModelScope)

        @OptIn(FlowPreview::class)
        locationRepo.position
            .debounce(1_500L)
            .onEach { point ->
                if (point == null) return@onEach
                val address = GeoUtils.addressOf(getApplication(), point.latitude, point.longitude)
                _addressLine.value = address
                _stampData.value = _stampData.value.copy(address = address)
            }
            .launchIn(viewModelScope)
    }

    fun toggleMode() {
        _mode.value = when (_mode.value) {
            CaptureMode.PHOTO -> CaptureMode.VIDEO
            CaptureMode.VIDEO -> CaptureMode.PHOTO
        }
    }

    fun setMode(mode: CaptureMode) { _mode.value = mode }

    fun cycleFlash() {
        _flash.value = when (_flash.value) {
            FlashMode.AUTO -> FlashMode.ON
            FlashMode.ON -> FlashMode.OFF
            FlashMode.OFF -> FlashMode.AUTO
        }
    }

    fun toggleLens() { _lensBack.value = !_lensBack.value }

    fun toggleStamp() {
        _stampEnabled.value = !_stampEnabled.value
    }

    fun setRecording(value: Boolean) { _isRecording.value = value }

    fun currentStampData(): StampData = _stampData.value

    fun currentStampConfig(): StampConfig = _stampConfig.value

    fun selectTemplate(template: StampTemplate) {
        _stampConfig.value = _stampConfig.value.copy(template = template)
    }

    fun startLocation() = locationRepo.startUpdates()
    fun stopLocation() = locationRepo.stopUpdates()
}
