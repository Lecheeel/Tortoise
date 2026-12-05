package io.github.lecheeel.tortoise.ui.settings

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.databinding.FragmentVolumeShortcutSettingsBinding
import kotlinx.coroutines.launch

class VolumeShortcutSettingsFragment : BaseSettingsFragment() {

    private var _binding: FragmentVolumeShortcutSettingsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SettingsViewModel by viewModels()

    override fun onCreateView(
        inflater: android.view.LayoutInflater,
        container: android.view.ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentVolumeShortcutSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupVolumeActionDropdown(binding.dropdownVolumeDownClickAction) {
            viewModel.setVolumeDownClickAction(it)
        }
        setupVolumeActionDropdown(binding.dropdownVolumeUpClickAction) {
            viewModel.setVolumeUpClickAction(it)
        }
        setupVolumeActionDropdown(binding.dropdownVolumeDownLongPressAction) {
            viewModel.setVolumeDownLongPressAction(it)
        }
        setupVolumeActionDropdown(binding.dropdownVolumeUpLongPressAction) {
            viewModel.setVolumeUpLongPressAction(it)
        }
        setupSlider(
            slider = binding.sliderVolumeLongPressThreshold,
            onValueChanged = { value ->
                binding.textVolumeLongPressThresholdValue.text =
                    getString(R.string.settings_volume_long_press_threshold_value, value)
            },
            onValueCommitted = { value ->
                viewModel.setVolumeLongPressThresholdMs(value.toLong())
            }
        )

        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.preferences.collect { prefs ->
                    suppressCallbacks = true
                    try {
                        binding.dropdownVolumeDownClickAction.setText(
                            findVolumeActionLabel(prefs.volumeDownClickAction),
                            false
                        )
                        binding.dropdownVolumeUpClickAction.setText(
                            findVolumeActionLabel(prefs.volumeUpClickAction),
                            false
                        )
                        binding.dropdownVolumeDownLongPressAction.setText(
                            findVolumeActionLabel(prefs.volumeDownLongPressAction),
                            false
                        )
                        binding.dropdownVolumeUpLongPressAction.setText(
                            findVolumeActionLabel(prefs.volumeUpLongPressAction),
                            false
                        )
                        setSliderValue(
                            binding.sliderVolumeLongPressThreshold,
                            prefs.volumeLongPressThresholdMs.toFloat()
                        )
                        binding.textVolumeLongPressThresholdValue.text = getString(
                            R.string.settings_volume_long_press_threshold_value,
                            prefs.volumeLongPressThresholdMs.toInt()
                        )
                    } finally {
                        suppressCallbacks = false
                    }
                }
            }
        }
    }

    private fun setupVolumeActionDropdown(
        dropdown: MaterialAutoCompleteTextView,
        onActionSelected: (String) -> Unit
    ) {
        dropdown.setAdapter(
            ArrayAdapter(
                requireContext(),
                android.R.layout.simple_list_item_1,
                volumeActionOptions.map { it.label }
            )
        )
        configureDropdown(dropdown)
        dropdown.setOnItemClickListener { _, _, position, _ ->
            if (suppressCallbacks) return@setOnItemClickListener
            onActionSelected(volumeActionOptions[position].action)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
