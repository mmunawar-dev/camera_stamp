package com.gps.gpscamerastamps.ui.moretools

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.gps.gpscamerastamps.R
import com.gps.gpscamerastamps.databinding.FragmentMoreToolsBinding
import kotlinx.coroutines.launch

/**
 * Hub screen: hero Parking Location card plus the 2x2 grid of tools, mirroring
 * the design board's More Tools mockup.
 */
class MoreToolsFragment : Fragment() {

    private var _binding: FragmentMoreToolsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MoreToolsViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMoreToolsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        bindCard(binding.cardMyLocation.root, R.drawable.ic_pin, R.string.my_location, R.string.my_location_subtitle) {
            findNavController().navigate(R.id.action_moreTools_to_myLocation)
        }
        bindCard(binding.cardTracking.root, R.drawable.ic_route, R.string.live_tracking, R.string.live_tracking_subtitle) {
            findNavController().navigate(R.id.action_moreTools_to_tracking)
        }
        bindCard(binding.cardMeasure.root, R.drawable.ic_measure, R.string.measure_area, R.string.measure_area_subtitle) {
            findNavController().navigate(R.id.action_moreTools_to_measure)
        }
        bindCard(binding.cardEditor.root, R.drawable.ic_photo_stamp, R.string.photo_editor, R.string.photo_editor_subtitle) {
            findNavController().navigate(R.id.action_moreTools_to_editor, android.os.Bundle().apply {
                putString("imageUri", "")
            })
        }

        binding.heroParking.setOnClickListener { openParking() }
        binding.btnSaveParking.setOnClickListener {
            viewModel.saveParkingSpot()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.events.collect { event ->
                    when (event) {
                        is MoreToolsViewModel.Event.ParkingSaved -> {
                            Toast.makeText(requireContext(), R.string.parking_saved, Toast.LENGTH_SHORT).show()
                            openParking()
                        }
                        is MoreToolsViewModel.Event.NoLocation -> {
                            Toast.makeText(requireContext(), R.string.location_unavailable, Toast.LENGTH_SHORT).show()
                            openParking()
                        }
                    }
                }
            }
        }
    }

    private fun openParking() {
        findNavController().navigate(R.id.action_moreTools_to_parking)
    }

    private fun bindCard(
        root: View,
        iconRes: Int,
        titleRes: Int,
        subtitleRes: Int,
        onClick: () -> Unit
    ) {
        root.findViewById<ImageView>(R.id.cardIconView).setImageResource(iconRes)
        root.findViewById<TextView>(R.id.cardTitleView).setText(titleRes)
        root.findViewById<TextView>(R.id.cardSubtitleView).setText(subtitleRes)
        root.setOnClickListener { onClick() }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
