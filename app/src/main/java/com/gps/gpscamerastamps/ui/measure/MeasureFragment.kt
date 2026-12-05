package com.gps.gpscamerastamps.ui.measure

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
import com.gps.gpscamerastamps.data.MeasureMode
import com.gps.gpscamerastamps.databinding.FragmentMeasureBinding
import kotlinx.coroutines.launch

/**
 * Area Measurement screen: tap-to-add points on a satellite-style map, an
 * Area/Distance segmented control, and live results with a clear action.
 */
class MeasureFragment : Fragment() {

    private var _binding: FragmentMeasureBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MeasureViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMeasureBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnClear.setOnClickListener { viewModel.clearPoints() }
        binding.btnUndo.setOnClickListener { viewModel.undoPoint() }
        binding.btnRecenter.setOnClickListener { viewModel.clearPoints() }

        binding.segArea.setOnClickListener { viewModel.setMode(MeasureMode.AREA) }
        binding.segDistance.setOnClickListener { viewModel.setMode(MeasureMode.DISTANCE) }

        // Satellite-style parcel view, matching the design board's measure screen.
        binding.mapView.style = com.gps.gpscamerastamps.map.MapRenderer.Style.SATELLITE
        binding.mapView.mapSeed = 12
        binding.mapView.polygonMode = true
        binding.mapView.onMapTap = { x, y -> viewModel.addPoint(x, y) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.points.collect { points ->
                        binding.mapView.routePoints = points
                        binding.pointsCount.text = getString(R.string.points_count, points.size)
                    }
                }
                launch {
                    viewModel.result.collect { result ->
                        binding.resultValue.text = result.primary
                        binding.perimeterValue.text = result.perimeter
                    }
                }
                launch {
                    viewModel.mode.collect { mode ->
                        val area = mode == MeasureMode.AREA
                        binding.segArea.setBackgroundResource(
                            if (area) R.drawable.bg_seg_thumb else android.R.color.transparent
                        )
                        binding.segArea.setTextColor(
                            requireContext().getColor(if (area) R.color.forest else R.color.primary)
                        )
                        binding.segDistance.setBackgroundResource(
                            if (!area) R.drawable.bg_seg_thumb else android.R.color.transparent
                        )
                        binding.segDistance.setTextColor(
                            requireContext().getColor(if (!area) R.color.forest else R.color.primary)
                        )
                        binding.resultLabel.setText(
                            if (area) R.string.measured_area else R.string.measured_distance
                        )
                        binding.helperText.setText(
                            if (area) R.string.need_three_points else R.string.need_two_points
                        )
                    }
                }
            }
        }

        // Seed the demo polygon so first launch mirrors the design board.
        if (viewModel.points.value.isEmpty()) {
            listOf(
                0.18f to 0.28f, 0.60f to 0.22f, 0.84f to 0.50f, 0.53f to 0.80f, 0.20f to 0.66f
            ).forEach { (x, y) -> viewModel.addPoint(x, y) }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
