package com.gps.gpscamerastamps.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Saving bitmaps/videos into the shared gallery and stamping EXIF GPS. */
object MediaUtils {

    /** Writes [bitmap] into Pictures/GPSCamera and returns the content Uri. */
    suspend fun saveBitmap(
        context: Context,
        bitmap: Bitmap,
        displayName: String,
        latitude: Double?,
        longitude: Double?
    ): Uri = withContext(Dispatchers.IO) {
        val name = "$displayName.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/GPSCamera")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val itemUri = resolver.insert(collection, values) ?: error("insert failed")
        resolver.openOutputStream(itemUri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
        } ?: error("openOutputStream failed")

        // EXIF GPS on the saved copy so gallery apps can read coordinates too.
        if (latitude != null && longitude != null) {
            runCatching {
                resolver.openFileDescriptor(itemUri, "rw")?.use { pfd ->
                    ExifInterface(FileInputStreamCompat(pfd.fileDescriptor)).apply {
                        setLatLong(latitude, longitude)
                        saveAttributes()
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
        }
        itemUri
    }

    /** Registers an already-written media file (e.g. a CameraX video) into the gallery. */
    suspend fun publishFile(
        context: Context,
        file: File,
        mimeType: String,
        displayName: String,
        isVideo: Boolean,
        latitude: Double?,
        longitude: Double?
    ): Uri = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(if (isVideo) MediaStore.Video.Media.DISPLAY_NAME else MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(if (isVideo) MediaStore.Video.Media.MIME_TYPE else MediaStore.Images.Media.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rel = if (isVideo) "Movies/GPSCamera" else "Pictures/GPSCamera"
                put(if (isVideo) MediaStore.Video.Media.RELATIVE_PATH else MediaStore.Images.Media.RELATIVE_PATH, rel)
                put(if (isVideo) MediaStore.Video.Media.IS_PENDING else MediaStore.Images.Media.IS_PENDING, 1)
            }
            if (latitude != null && longitude != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.LATITUDE, latitude)
                put(MediaStore.Video.Media.LONGITUDE, longitude)
            }
        }
        val collection = when {
            isVideo && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            isVideo -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val itemUri = context.contentResolver.insert(collection, values) ?: error("insert failed")
        context.contentResolver.openOutputStream(itemUri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        } ?: error("openOutputStream failed")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            val pendingKey = if (isVideo) MediaStore.Video.Media.IS_PENDING else MediaStore.Images.Media.IS_PENDING
            values.put(pendingKey, 0)
            context.contentResolver.update(itemUri, values, null, null)
        }
        itemUri
    }
}

/** Minimal FileInputStream over a FileDescriptor to keep ExifInterface happy. */
private class FileInputStreamCompat(fd: java.io.FileDescriptor) : java.io.FileInputStream(fd)
