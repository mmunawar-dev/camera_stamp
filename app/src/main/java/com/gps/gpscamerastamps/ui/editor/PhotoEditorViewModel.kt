package com.gps.gpscamerastamps.ui.editor

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gps.gpscamerastamps.GpsCameraApp
import com.gps.gpscamerastamps.data.StampConfig
import com.gps.gpscamerastamps.data.StampData
import com.gps.gpscamerastamps.data.StampTemplate
import com.gps.gpscamerastamps.location.LocationRepository
import com.gps.gpscamerastamps.stamp.StampRenderer
import com.gps.gpscamerastamps.util.BitmapUtils
import com.gps.gpscamerastamps.util.GeoUtils
import com.gps.gpscamerastamps.util.MediaUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Date

/**
 * Photo Editor state: loads the imported photo (sampled), keeps the stamp
 * config/data, renders the live preview, and saves a stamped copy to the
 * gallery while leaving the original untouched.
 */
class PhotoEditorViewModel(app: Application) : AndroidViewModel(app) {

    private val locationRepo: LocationRepository = (app as GpsCameraApp).locationRepository

    private val _bitmap = MutableStateFlow<Bitmap?>(null)
    val bitmap: StateFlow<Bitmap?> = _bitmap.asStateFlow()

    private val _config = MutableStateFlow(StampConfig())
    val config: StateFlow<StampConfig> = _config.asStateFlow()

    private val _stampData = MutableStateFlow(StampData(null, null, null, null))
    val stampData: StateFlow<StampData> = _stampData.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _savedFile = MutableStateFlow<File?>(null)
    val savedFile: StateFlow<File?> = _savedFile.asStateFlow()

    private val _message = MutableStateFlow<Int?>(null)
    val message: StateFlow<Int?> = _message.asStateFlow()

    fun consumeMessage() { _message.value = null }

    fun load(uri: Uri) {
        viewModelScope.launch {
            _loading.value = true
            val bmp = BitmapUtils.decodeSampled(getApplication(), uri, 2048)
            _bitmap.value = bmp
            _loading.value = false
        }
        // Feed the stamp from the current GPS fix + reverse-geocoded address.
        val point = locationRepo.position.value
        locationRepo.startUpdates()
        viewModelScope.launch {
            locationRepo.position.collect { fix ->
                val f = fix ?: return@collect
                val address = GeoUtils.addressOf(getApplication(), f.latitude, f.longitude)
                _stampData.value = StampData(
                    address = address,
                    latitude = f.latitude,
                    longitude = f.longitude,
                    accuracyMeters = f.accuracyMeters,
                    time = Date()
                )
            }
        }
        if (point != null) {
            viewModelScope.launch {
                val address = GeoUtils.addressOf(getApplication(), point.latitude, point.longitude)
                _stampData.value = StampData(
                    address = address,
                    latitude = point.latitude,
                    longitude = point.longitude,
                    accuracyMeters = point.accuracyMeters,
                    time = Date()
                )
            }
        }
    }

    fun selectTemplate(template: StampTemplate) {
        _config.value = _config.value.copy(template = template)
    }

    fun toggleLocation() { _config.value = _config.value.copy(showLocation = !_config.value.showLocation) }
    fun toggleDateTime() { _config.value = _config.value.copy(showDateTime = !_config.value.showDateTime) }
    fun toggleMap() { _config.value = _config.value.copy(showMap = !_config.value.showMap) }

    /** Burns the stamp into a copy and publishes it to Pictures/GPSCamera. */
    fun saveCopy() {
        val source = _bitmap.value ?: return
        val config = _config.value
        val data = _stampData.value
        viewModelScope.launch {
            _loading.value = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val stamped = StampRenderer.stampBitmap(getApplication(), source, config, data)
                    val name = "IMG_STAMPED_${com.gps.gpscamerastamps.util.Formatters.fileTimestamp()}"
                    val uri = MediaUtils.saveBitmap(
                        getApplication(), stamped, name,
                        data.latitude, data.longitude
                    )
                    // Keep a shareable copy in cache for the share action.
                    val shareDir = File(getApplication<Application>().cacheDir, "share").apply { mkdirs() }
                    val shareFile = File(shareDir, "$name.jpg")
                    FileOutputStream(shareFile).use { out ->
                        stamped.compress(Bitmap.CompressFormat.JPEG, 95, out)
                    }
                    shareFile to uri
                }.getOrNull()
            }
            _loading.value = false
            if (result != null) {
                _savedFile.value = result.first
                _message.value = com.gps.gpscamerastamps.R.string.copy_saved
            } else {
                _message.value = com.gps.gpscamerastamps.R.string.capture_failed
            }
        }
    }

    fun shareFile(): File? = _savedFile.value

    fun stopLocation() = locationRepo.stopUpdates()
}
