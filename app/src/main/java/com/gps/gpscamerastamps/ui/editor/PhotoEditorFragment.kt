package com.gps.gpscamerastamps.ui.editor

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.gps.gpscamerastamps.R
import com.gps.gpscamerastamps.data.StampTemplate
import com.gps.gpscamerastamps.databinding.FragmentPhotoEditorBinding
import com.gps.gpscamerastamps.util.Intents
import com.gps.gpscamerastamps.util.Permissions
import kotlinx.coroutines.launch

/**
 * Photo Editor: import a photo, pick a stamp template, toggle stamp parts,
 * preview the live stamp, then save a stamped copy (original untouched) or
 * share it.
 */
class PhotoEditorFragment : Fragment() {

    private var _binding: FragmentPhotoEditorBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PhotoEditorViewModel by viewModels()

    private val pickImage = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            requireContext().contentResolver.takePersistableUriPermission(
                uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            viewModel.load(uri)
        }
    }

    // Registered eagerly: ActivityResultLaunchers must exist before STARTED.
    private val mediaPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            pickImage.launch(arrayOf("image/*"))
        } else {
            Toast.makeText(requireContext(), R.string.permission_rationale, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPhotoEditorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnImport.setOnClickListener { openPicker() }
        binding.btnSaveCopy.setOnClickListener { viewModel.saveCopy() }
        binding.btnShare.setOnClickListener { share() }

        binding.thumbClassic.setOnClickListener { viewModel.selectTemplate(StampTemplate.CLASSIC) }
        binding.thumbSidebar.setOnClickListener { viewModel.selectTemplate(StampTemplate.SIDEBAR) }
        binding.thumbMinimal.setOnClickListener { viewModel.selectTemplate(StampTemplate.MINIMAL) }

        binding.toggleLocation.setOnClickListener { viewModel.toggleLocation() }
        binding.toggleDateTime.setOnClickListener { viewModel.toggleDateTime() }
        binding.toggleMap.setOnClickListener { viewModel.toggleMap() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.bitmap.collect { bmp ->
                        if (bmp != null) binding.photoPreview.setImageBitmap(bmp)
                    }
                }
                launch {
                    viewModel.config.collect { config ->
                        binding.stampOverlay.config = config
                        renderTemplateSelection(config.template)
                        renderToggle(binding.checkLocation, config.showLocation)
                        renderToggle(binding.checkDateTime, config.showDateTime)
                        renderToggle(binding.checkMap, config.showMap)
                    }
                }
                launch {
                    viewModel.stampData.collect { data -> binding.stampOverlay.data = data }
                }
                launch {
                    viewModel.loading.collect { loading ->
                        binding.progress.visibility = if (loading) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    viewModel.message.collect { msg ->
                        msg?.let {
                            Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
                            viewModel.consumeMessage()
                        }
                    }
                }
            }
        }

        // Open with the incoming Uri, or launch the picker when none was passed.
        val uriArg = arguments?.getString("imageUri")
        if (!uriArg.isNullOrBlank()) {
            viewModel.load(Uri.parse(uriArg))
        } else {
            openPicker()
        }
    }

    private fun openPicker() {
        if (Permissions.hasMedia(requireContext())) {
            pickImage.launch(arrayOf("image/*"))
        } else {
            mediaPermission.launch(Permissions.mediaPermissions())
        }
    }

    private fun renderTemplateSelection(template: StampTemplate) {
        val classic = template == StampTemplate.CLASSIC
        val sidebar = template == StampTemplate.SIDEBAR
        val minimal = template == StampTemplate.MINIMAL
        binding.thumbClassic.setBackgroundResource(if (classic) R.drawable.bg_thumb_selected else R.drawable.bg_thumb)
        binding.thumbSidebar.setBackgroundResource(if (sidebar) R.drawable.bg_thumb_selected else R.drawable.bg_thumb)
        binding.thumbMinimal.setBackgroundResource(if (minimal) R.drawable.bg_thumb_selected else R.drawable.bg_thumb)
    }

    private fun renderToggle(view: View, enabled: Boolean) {
        view.visibility = if (enabled) View.VISIBLE else View.INVISIBLE
    }

    private fun share() {
        val file = viewModel.shareFile()
        if (file != null && file.exists()) {
            Intents.shareFile(requireContext(), file, "image/jpeg")
        } else {
            Toast.makeText(requireContext(), R.string.copy_saved, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.stopLocation()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
