package com.gps.gpscamerastamps.ui.tracking

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.gps.gpscamerastamps.R
import com.gps.gpscamerastamps.data.TrackingState
import com.gps.gpscamerastamps.databinding.FragmentTrackingBinding
import com.gps.gpscamerastamps.databinding.ViewMetricTileBinding
import com.gps.gpscamerastamps.util.Formatters
import com.gps.gpscamerastamps.util.Permissions
import kotlinx.coroutines.launch

/**
 * Live Tracking screen: ready-to-start state with zeroed metrics, then live
 * duration/distance/speed and a drawn route while tracking.
 */
class TrackingFragment : Fragment() {

    private var _binding: FragmentTrackingBinding? = null
    private val binding get() = _binding!!

    private val viewModel: TrackingViewModel by viewModels()

    private val locationPermission = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) viewModel.startLocation()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTrackingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnToggleTracking.setOnClickListener { viewModel.toggleTracking() }
        binding.btnRecenter.setOnClickListener { renderMap(viewModel.state.value) }
        binding.btnCompass.setOnClickListener { renderMap(viewModel.state.value) }

        // Seed metric tile icons/labels once.
        bindTile(binding.metricDuration.root, R.drawable.ic_clock, R.string.duration)
        bindTile(binding.metricDistance.root, R.drawable.ic_measure, R.string.distance)
        bindTile(binding.metricSpeed.root, R.drawable.ic_recenter, R.string.avg_speed)

        if (Permissions.hasLocation(requireContext())) viewModel.startLocation()
        else locationPermission.launch(
            arrayOf(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state -> render(state) }
            }
        }
    }

    private fun render(state: TrackingState) {
        ViewMetricTileBinding.bind(binding.metricDuration.root).metricValue.text =
            Formatters.formatDuration(state.durationMillis)
        ViewMetricTileBinding.bind(binding.metricDistance.root).metricValue.text =
            Formatters.formatDistance(state.distanceMeters)
        ViewMetricTileBinding.bind(binding.metricSpeed.root).metricValue.text =
            Formatters.formatSpeed(state.averageSpeedKmh)

        binding.statusChip.setText(if (state.isTracking) R.string.tracking else R.string.ready_to_track)
        binding.btnToggleTracking.setText(
            if (state.isTracking) R.string.stop_tracking else R.string.start_tracking
        )
        binding.btnToggleTracking.setCompoundDrawablesWithIntrinsicBounds(
            if (state.isTracking) R.drawable.ic_stop else R.drawable.ic_play, 0, 0, 0
        )
        state.accuracyMeters?.let {
            binding.gpsStatus.text = getString(R.string.gps_ready, it)
        }

        renderMap(state)
    }

    private fun renderMap(state: TrackingState) {
        val map = binding.mapView
        val path = viewModel.normalizedPath()
        map.routePoints = path
        map.startPoint = path.firstOrNull()
        map.currentPoint = path.lastOrNull()
        // Demo route when idle so the ready screen mirrors the design board.
        if (!state.isTracking && path.isEmpty()) {
            map.routePoints = listOf(
                0.15f to 0.88f, 0.28f to 0.74f, 0.40f to 0.62f,
                0.55f to 0.48f, 0.68f to 0.36f, 0.82f to 0.24f
            )
            map.startPoint = 0.15f to 0.88f
            map.endPoint = 0.82f to 0.24f
            map.currentPoint = null
        } else {
            map.endPoint = null
        }
        map.mapSeed = 33
    }

    private fun bindTile(root: View, icon: Int, label: Int) {
        val tile = ViewMetricTileBinding.bind(root)
        tile.metricIcon.setImageResource(icon)
        tile.metricLabel.setText(label)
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
