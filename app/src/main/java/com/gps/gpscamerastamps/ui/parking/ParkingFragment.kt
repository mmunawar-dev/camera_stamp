package com.gps.gpscamerastamps.ui.parking

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.gps.gpscamerastamps.R
import com.gps.gpscamerastamps.data.ParkingSpot
import com.gps.gpscamerastamps.databinding.FragmentParkingBinding
import com.gps.gpscamerastamps.util.Intents
import com.gps.gpscamerastamps.util.Permissions
import com.gps.gpscamerastamps.util.Formatters
import kotlinx.coroutines.launch

/**
 * Parking Location: map with the saved car marker, info panel, copy-able
 * coordinates and navigate/update actions.
 */
class ParkingFragment : Fragment() {

    private var _binding: FragmentParkingBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ParkingViewModel by viewModels()

    private val locationPermission = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            viewModel.startLocation()
            renderMapMarker(viewModel.spot.value)
        } else {
            Toast.makeText(requireContext(), R.string.permission_rationale, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentParkingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnNavigate.setOnClickListener { viewModel.navigateToCar() }
        binding.btnUpdate.setOnClickListener { viewModel.updateLocation() }
        binding.btnRecenter.setOnClickListener { viewModel.updateLocation() }
        binding.btnCompass.setOnClickListener { viewModel.updateLocation() }
        binding.savedChip.visibility = View.GONE

        if (Permissions.hasLocation(requireContext())) {
            viewModel.startLocation()
        } else {
            locationPermission.launch(
                arrayOf(
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.spot.collect { spot -> renderSpot(spot) }
                }
                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            ParkingViewModel.Event.Saved ->
                                Toast.makeText(requireContext(), R.string.parking_saved, Toast.LENGTH_SHORT).show()
                            ParkingViewModel.Event.Updated ->
                                Toast.makeText(requireContext(), R.string.parking_updated, Toast.LENGTH_SHORT).show()
                            ParkingViewModel.Event.NoLocation ->
                                Toast.makeText(requireContext(), R.string.location_unavailable, Toast.LENGTH_SHORT).show()
                            is ParkingViewModel.Event.Navigate -> {
                                if (!Intents.navigateTo(requireContext(), event.lat, event.lon)) {
                                    Toast.makeText(requireContext(), R.string.no_navigation_app, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun renderSpot(spot: ParkingSpot?) {
        if (spot == null) {
            binding.addressValue.setText(R.string.no_parking_saved)
            binding.noteValue.text = ""
            binding.savedChip.visibility = View.GONE
            binding.mapView.parkingPoint = 0.5f to 0.45f
            binding.btnNavigate.alpha = 0.5f
            binding.btnNavigate.isEnabled = false
            return
        }
        binding.btnNavigate.alpha = 1f
        binding.btnNavigate.isEnabled = true
        binding.addressValue.text = spot.address.ifBlank {
            com.gps.gpscamerastamps.util.GeoUtils.fallback(spot.latitude, spot.longitude)
        }
        binding.noteValue.text = spot.note.ifBlank { getString(R.string.parking_notes_hint) }
        binding.savedChip.visibility = View.VISIBLE
        binding.savedChip.text = getString(
            R.string.parking_saved_at,
            Formatters.relativePast(spot.savedAt)
        )
        bindCoordTile(
            binding.rowLat.root,
            getString(R.string.latitude),
            Formatters.formatLat(spot.latitude),
            spot.latitude.toString()
        )
        bindCoordTile(
            binding.rowLon.root,
            getString(R.string.longitude),
            Formatters.formatLon(spot.longitude),
            spot.longitude.toString()
        )
        renderMapMarker(spot)
    }

    private fun renderMapMarker(spot: ParkingSpot?) {
        binding.mapView.parkingPoint = 0.5f to 0.42f
        binding.mapView.mapSeed = 7
    }

    private fun bindCoordTile(root: View, label: String, value: String, raw: String) {
        val tile = com.gps.gpscamerastamps.databinding.ViewCoordTileBinding.bind(root)
        tile.coordLabel.text = label
        tile.coordValue.text = value
        tile.btnCopy.setOnClickListener {
            val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(label, raw))
            Toast.makeText(requireContext(), R.string.copied, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStart() {
        super.onStart()
        if (Permissions.hasLocation(requireContext())) viewModel.startLocation()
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
