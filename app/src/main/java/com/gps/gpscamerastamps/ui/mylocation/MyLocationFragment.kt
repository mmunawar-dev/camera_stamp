package com.gps.gpscamerastamps.ui.mylocation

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
import com.gps.gpscamerastamps.databinding.FragmentMyLocationBinding
import com.gps.gpscamerastamps.databinding.ViewCoordRowBinding
import com.gps.gpscamerastamps.util.Formatters
import com.gps.gpscamerastamps.util.Permissions
import kotlinx.coroutines.launch

/**
 * My Location: live accuracy ring on the map, scannable address + coordinate
 * rows with copy actions, and a refresh primary action.
 */
class MyLocationFragment : Fragment() {

    private var _binding: FragmentMyLocationBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MyLocationViewModel by viewModels()

    private val locationPermission = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) viewModel.startLocation()
        else Toast.makeText(requireContext(), R.string.permission_rationale, Toast.LENGTH_SHORT).show()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMyLocationBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnRefresh.setOnClickListener { viewModel.refresh() }
        binding.btnRecenter.setOnClickListener { viewModel.refresh() }
        binding.btnCompass.setOnClickListener { viewModel.refresh() }

        if (Permissions.hasLocation(requireContext())) viewModel.startLocation()
        else locationPermission.launch(
            arrayOf(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    val point = state.point
                    binding.addressValue.text = state.address ?: getString(
                        if (point == null) R.string.waiting_gps else R.string.address_unknown
                    )
                    binding.cityValue.text = point?.let {
                        "± ${"%.0f".format(it.accuracyMeters)} m accuracy"
                    } ?: ""

                    binding.mapView.currentPoint = 0.5f to 0.45f
                    binding.mapView.accuracyMeters = point?.accuracyMeters ?: 0f

                    bindRow(
                        binding.rowLat.root, R.drawable.ic_location,
                        getString(R.string.latitude),
                        point?.let { Formatters.formatLat(it.latitude) } ?: "—",
                        raw = point?.latitude?.toString().orEmpty()
                    )
                    bindRow(
                        binding.rowLon.root, R.drawable.ic_location,
                        getString(R.string.longitude),
                        point?.let { Formatters.formatLon(it.longitude) } ?: "—",
                        raw = point?.longitude?.toString().orEmpty()
                    )
                    bindRow(
                        binding.rowAccuracy.root, R.drawable.ic_recenter,
                        getString(R.string.accuracy),
                        point?.let { "± ${"%.0f".format(it.accuracyMeters)} m" } ?: "—",
                        raw = point?.let { "${it.accuracyMeters}" }.orEmpty()
                    )
                }
            }
        }
    }

    private fun bindRow(root: View, icon: Int, label: String, value: String, raw: String) {
        val row = ViewCoordRowBinding.bind(root)
        row.rowIcon.setImageResource(icon)
        row.rowLabel.text = label
        row.rowValue.text = value
        row.btnCopy.setOnClickListener {
            if (raw.isBlank()) return@setOnClickListener
            val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(label, raw))
            Toast.makeText(requireContext(), R.string.copied, Toast.LENGTH_SHORT).show()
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
