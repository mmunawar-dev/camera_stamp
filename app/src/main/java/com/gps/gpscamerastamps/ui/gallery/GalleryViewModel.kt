package com.gps.gpscamerastamps.ui.gallery

import android.app.Application
import android.net.Uri
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Gallery state: images from MediaStore (all directories), newest first.
 * The list feeds the grid; selecting one hands its Uri to the editor.
 */
class GalleryViewModel(app: Application) : AndroidViewModel(app) {

    data class GalleryImage(
        val id: Long,
        val uri: Uri,
        val displayName: String,
        val dateAdded: Long,
        val bucket: String?
    )

    data class GalleryState(
        val images: List<GalleryImage> = emptyList(),
        val loading: Boolean = true
    )

    private val _state = MutableStateFlow(GalleryState())
    val state: StateFlow<GalleryState> = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _state.value = GalleryState(loading = true)
            val images = withContext(Dispatchers.IO) { queryImages() }
            _state.value = GalleryState(images = images, loading = false)
        }
    }

    private fun queryImages(): List<GalleryImage> {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        )
        val sort = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        val result = mutableListOf<GalleryImage>()
        getApplication<Application>().contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection, null, null, sort
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                result += GalleryImage(
                    id = id,
                    uri = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString()),
                    displayName = cursor.getString(nameCol) ?: "",
                    dateAdded = cursor.getLong(dateCol),
                    bucket = if (cursor.isNull(bucketCol)) null else cursor.getString(bucketCol)
                )
            }
        }
        return result
    }
}
