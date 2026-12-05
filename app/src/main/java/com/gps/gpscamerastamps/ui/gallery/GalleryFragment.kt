package com.gps.gpscamerastamps.ui.gallery

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.GridLayoutManager
import com.gps.gpscamerastamps.R
import com.gps.gpscamerastamps.databinding.FragmentGalleryBinding
import com.gps.gpscamerastamps.util.Permissions
import kotlinx.coroutines.launch

/**
 * Gallery grid of device images. Requires the version-appropriate media
 * permission (READ_MEDIA_IMAGES on 33+, READ_EXTERNAL_STORAGE below).
 * Tapping an image opens the Photo Editor with that Uri.
 */
class GalleryFragment : Fragment() {

    private var _binding: FragmentGalleryBinding? = null
    private val binding get() = _binding!!

    private val viewModel: GalleryViewModel by viewModels()
    private lateinit var adapter: ImagesAdapter

    private val mediaPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            viewModel.load()
        } else {
            Toast.makeText(requireContext(), R.string.permission_rationale, Toast.LENGTH_LONG).show()
            findNavController().navigateUp()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentGalleryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnOpenCamera.setOnClickListener { findNavController().navigateUp() }

        adapter = ImagesAdapter { image ->
            val bundle = bundleOf("imageUri" to image.uri.toString())
            findNavController().navigate(R.id.action_gallery_to_editor, bundle)
        }
        binding.recyclerImages.layoutManager = GridLayoutManager(requireContext(), 3)
        binding.recyclerImages.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    adapter.submit(state.images)
                    binding.imageCount.text = getString(R.string.images_in_folder, state.images.size)
                    binding.emptyState.visibility =
                        if (!state.loading && state.images.isEmpty()) View.VISIBLE else View.GONE
                    binding.recyclerImages.visibility =
                        if (state.images.isEmpty()) View.INVISIBLE else View.VISIBLE
                }
            }
        }

        if (Permissions.hasMedia(requireContext())) {
            viewModel.load()
        } else {
            mediaPermission.launch(Permissions.mediaPermissions())
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
