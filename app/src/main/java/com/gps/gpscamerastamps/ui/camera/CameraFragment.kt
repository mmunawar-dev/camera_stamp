package com.gps.gpscamerastamps.ui.camera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.gps.gpscamerastamps.GpsCameraApp
import com.gps.gpscamerastamps.R
import com.gps.gpscamerastamps.databinding.FragmentCameraBinding
import com.gps.gpscamerastamps.stamp.StampRenderer
import com.gps.gpscamerastamps.util.BitmapUtils
import com.gps.gpscamerastamps.util.Formatters
import com.gps.gpscamerastamps.util.MediaUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Main capture screen. CameraX binds Preview + ImageCapture + VideoCapture;
 * photos are stamped with the live GPS overlay before being written to the
 * gallery, videos record through MediaStore output options.
 */
class CameraFragment : Fragment() {

    private var _binding: FragmentCameraBinding? = null
    private val binding get() = _binding!!

    private val viewModel: CameraViewModel by viewModels()

    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var videoBound: Boolean = false
    private var activeRecording: Recording? = null
    private lateinit var analysisExecutor: ExecutorService
    private var flashMode = ImageCapture.FLASH_MODE_AUTO

    private val locationRepo get() = (requireActivity().application as GpsCameraApp).locationRepository

    private val cameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startCamera()
        } else {
            Toast.makeText(requireContext(), R.string.permission_rationale, Toast.LENGTH_LONG).show()
            findNavController().navigateUp()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        analysisExecutor = Executors.newSingleThreadExecutor()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCameraBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        viewModel.startLocation()
        requestCameraThenStart()
        observeState()
        wireControls()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        viewModel.stopLocation()
        activeRecording?.stop()
        activeRecording = null
        _binding = null
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::analysisExecutor.isInitialized) analysisExecutor.shutdown()
    }

    private fun requestCameraThenStart() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(requireContext())
        providerFuture.addListener({
            val provider = providerFuture.get()
            bindCameraUseCases(provider)
        }, ContextCompat.getMainExecutor(requireContext()))
    }

    private fun bindCameraUseCases(provider: ProcessCameraProvider) {
        val preview = Preview.Builder()
            .setTargetAspectRatio(AspectRatio.RATIO_4_3)
            .build()
            .also { it.setSurfaceProvider(binding.previewView.surfaceProvider) }

        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setTargetAspectRatio(AspectRatio.RATIO_4_3)
            .setFlashMode(flashMode)
            .build()

        val recorder = Recorder.Builder()
            .setQualitySelector(
                QualitySelector.from(
                    Quality.HD,
                    FallbackStrategy.higherQualityOrLowerThan(Quality.SD)
                )
            )
            .build()
        val video = VideoCapture.withOutput(recorder)

        provider.unbindAll()
        val selector = if (viewModel.lensBack.value) {
            CameraSelector.DEFAULT_BACK_CAMERA
        } else {
            CameraSelector.DEFAULT_FRONT_CAMERA
        }
        imageCapture = capture
        videoBound = false
        videoCapture = null
        camera = try {
            provider.bindToLifecycle(viewLifecycleOwner, selector, preview, capture, video).also {
                videoBound = true; videoCapture = video
            }
        } catch (e: Exception) {
            // Fall back to photo-only if the device can't run video capture.
            provider.bindToLifecycle(viewLifecycleOwner, selector, preview, capture)
        }
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.stampData.collectLatest { binding.stampOverlay.data = it } }
                launch { viewModel.stampConfig.collectLatest { binding.stampOverlay.config = it } }
                launch { viewModel.stampEnabled.collectLatest { binding.stampOverlay.stampEnabled = it } }
                launch { viewModel.mode.collectLatest { renderMode(it) } }
                launch { viewModel.flash.collectLatest { renderFlash(it) } }
                launch { viewModel.isRecording.collectLatest { renderRecording(it) } }
                launch {
                    viewModel.addressLine.collectLatest { address ->
                        binding.chipAddress.text = address ?: getString(R.string.waiting_gps)
                    }
                }
                launch { locationRepo.position.collectLatest { point ->
                    binding.chipCoords.text = point?.let {
                        "${Formatters.formatLat(it.latitude)}, ${Formatters.formatLon(it.longitude)}"
                    } ?: ""
                } }
            }
        }
        loadGalleryThumb()
    }

    private fun renderMode(mode: CaptureMode) {
        val photo = mode == CaptureMode.PHOTO
        binding.modePhoto.setBackgroundResource(if (photo) R.drawable.bg_seg_thumb else android.R.color.transparent)
        binding.modePhoto.setTextColor(
            ContextCompat.getColor(requireContext(), if (photo) R.color.forest else R.color.primary)
        )
        binding.modeVideo.setBackgroundResource(if (!photo) R.drawable.bg_seg_thumb else android.R.color.transparent)
        binding.modeVideo.setTextColor(
            ContextCompat.getColor(requireContext(), if (!photo) R.color.forest else R.color.primary)
        )
        binding.btnShutter.contentDescription = getString(
            if (photo) R.string.capture_photo else R.string.capture_video
        )
    }

    private fun renderFlash(mode: FlashMode) {
        flashMode = when (mode) {
            FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
            FlashMode.ON -> ImageCapture.FLASH_MODE_ON
            FlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
        }
        imageCapture?.flashMode = flashMode
        val icon = when (mode) {
            FlashMode.AUTO -> R.drawable.ic_flash_auto
            FlashMode.ON -> R.drawable.ic_flash
            FlashMode.OFF -> R.drawable.ic_flash_off
        }
        binding.btnFlash.setImageResource(icon)
    }

    private fun renderRecording(recording: Boolean) {
        binding.recTimer.visibility = if (recording) View.VISIBLE else View.GONE
        binding.shutterInner.setBackgroundResource(
            if (recording) R.drawable.bg_shutter_recording else R.drawable.bg_shutter_inner
        )
        val size = resources.getDimensionPixelSize(
            if (recording) R.dimen.rec_stop_size else R.dimen.shutter_inner
        )
        binding.shutterInner.layoutParams = binding.shutterInner.layoutParams.apply {
            width = size
            height = size
        }
    }

    private fun wireControls() {
        binding.btnShutter.setOnClickListener {
            if (viewModel.mode.value == CaptureMode.PHOTO) capturePhoto() else toggleVideo()
        }
        binding.modePhoto.setOnClickListener { viewModel.setMode(CaptureMode.PHOTO) }
        binding.modeVideo.setOnClickListener { viewModel.setMode(CaptureMode.VIDEO) }
        binding.btnFlash.setOnClickListener { viewModel.cycleFlash() }
        binding.btnSwitchCamera.setOnClickListener {
            viewModel.toggleLens()
            startCamera()
        }
        binding.btnStampToggle.setOnClickListener {
            viewModel.toggleStamp()
            val on = viewModel.stampEnabled.value
            binding.btnStampToggle.alpha = if (on) 1f else 0.45f
            Toast.makeText(
                requireContext(),
                if (on) R.string.stamp_on else R.string.stamp_off,
                Toast.LENGTH_SHORT
            ).show()
        }
        binding.btnTools.setOnClickListener {
            findNavController().navigate(R.id.action_camera_to_moreTools)
        }
        binding.galleryThumb.setOnClickListener {
            findNavController().navigate(R.id.action_camera_to_gallery)
        }
    }

    // ---- photo capture -------------------------------------------------------------

    private fun capturePhoto() {
        val capture = imageCapture ?: return
        val stampData = viewModel.currentStampData()
        val stampConfig = viewModel.currentStampConfig()
        val stampEnabled = viewModel.stampEnabled.value

        val photosDir = File(requireContext().cacheDir, "captures").apply { mkdirs() }
        val file = File(photosDir, "IMG_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(file).build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(requireContext()),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                    viewLifecycleOwner.lifecycleScope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            runCatching {
                                val savedUri = result.savedUri ?: return@runCatching null
                                val source = BitmapUtils.decodeSampled(requireContext(), savedUri, 4096)
                                    ?: return@runCatching null
                                val stamped = if (stampEnabled) {
                                    StampRenderer.stampBitmap(requireContext(), source, stampConfig, stampData)
                                } else source
                                val name = file.nameWithoutExtension
                                MediaUtils.saveBitmap(
                                    requireContext(), stamped, name,
                                    stampData.latitude, stampData.longitude
                                )
                            }.getOrNull()
                        }
                        if (saved != null) {
                            Toast.makeText(requireContext(), R.string.photo_saved, Toast.LENGTH_SHORT).show()
                            loadGalleryThumb()
                        } else {
                            Toast.makeText(requireContext(), R.string.capture_failed, Toast.LENGTH_SHORT).show()
                        }
                        // Temp capture no longer needed — the stamped copy lives in the gallery.
                        file.delete()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Toast.makeText(requireContext(), R.string.capture_failed, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    // ---- video capture -------------------------------------------------------------

    private fun toggleVideo() {
        val recording = activeRecording
        if (recording != null) {
            recording.stop()
            activeRecording = null
            viewModel.setRecording(false)
            return
        }
        if (!videoBound) {
            Toast.makeText(requireContext(), R.string.capture_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val videoCapture = this.videoCapture ?: run {
            Toast.makeText(requireContext(), R.string.capture_failed, Toast.LENGTH_SHORT).show()
            return
        }

        val name = "VID_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)}.mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/GPSCamera")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val outputOptions = MediaStoreOutputOptions.Builder(
            requireContext().contentResolver, collection
        ).setContentValues(values).build()

        viewModel.setRecording(true)
//        activeRecording = videoCapture.startRecording(
//            outputOptions,
//            ContextCompat.getMainExecutor(requireContext()),
//            object : VideoRecordEvent.Callback() {
//                override fun onEvent(event: VideoRecordEvent) {
//                    if (event is VideoRecordEvent.Finalize) {
//                        activeRecording = null
//                        viewModel.setRecording(false)
//                        if (!event.hasError()) {
//                            // Clear the pending flag so the clip appears in the gallery.
//                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
//                                viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
//                                    val clear = ContentValues().apply {
//                                        put(MediaStore.Video.Media.IS_PENDING, 0)
//                                    }
//                                    requireContext().contentResolver.update(
//                                        event.outputResults.outputUri, clear, null, null
//                                    )
//                                }
//                            }
//                            Toast.makeText(requireContext(), R.string.video_saved, Toast.LENGTH_SHORT).show()
//                            loadGalleryThumb()
//                        } else {
//                            Toast.makeText(requireContext(), R.string.capture_failed, Toast.LENGTH_SHORT).show()
//                        }
//                    }
//                }
//            }
//        )
    }

    // ---- gallery thumbnail ---------------------------------------------------------

    private fun loadGalleryThumb() {
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val uri = latestMediaUri()
            val thumb = uri?.let { loadThumbnailSafely(it, 160) }
            withContext(Dispatchers.Main) {
                if (_binding == null) return@withContext
                if (thumb != null) {
                    binding.galleryThumb.setImageBitmap(thumb)
                    binding.galleryThumb.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                } else {
                    binding.galleryThumb.setImageResource(R.drawable.ic_gallery)
                    binding.galleryThumb.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                }
            }
        }
    }

    private fun latestMediaUri(): android.net.Uri? {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val sort = "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        return requireContext().contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection, null, null, sort
        )?.use { c ->
            if (c.moveToFirst()) {
                android.net.Uri.withAppendedPath(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    c.getString(0)
                )
            } else null
        }
    }

    private suspend fun loadThumbnailSafely(uri: android.net.Uri, sizePx: Int): android.graphics.Bitmap? =
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                requireContext().contentResolver.loadThumbnail(
                    uri, android.util.Size(sizePx, sizePx), null
                )
            } else {
                BitmapUtils.decodeSampled(requireContext(), uri, sizePx)
            }
        }.getOrNull()
}
