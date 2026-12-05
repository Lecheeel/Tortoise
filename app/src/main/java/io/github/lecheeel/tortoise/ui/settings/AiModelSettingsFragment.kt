package io.github.lecheeel.tortoise.ui.settings

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.lecheeel.tortoise.databinding.FragmentAiModelSettingsBinding
import kotlinx.coroutines.launch

class AiModelSettingsFragment : BaseSettingsFragment() {

    private var _binding: FragmentAiModelSettingsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SettingsViewModel by viewModels()

    override fun onCreateView(
        inflater: android.view.LayoutInflater,
        container: android.view.ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAiModelSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.dropdownVisionModel.setAdapter(
            ArrayAdapter(
                requireContext(),
                android.R.layout.simple_list_item_1,
                visionModelOptions.map { it.label }
            )
        )
        configureDropdown(binding.dropdownVisionModel)
        binding.dropdownVisionModel.setOnItemClickListener { _, _, position, _ ->
            if (suppressCallbacks) return@setOnItemClickListener
            viewModel.setVisionModel(visionModelOptions[position].modelId)
        }
        binding.switchMaxStage.setOnCheckedChangeListener { _, isChecked ->
            if (suppressCallbacks) return@setOnCheckedChangeListener
            viewModel.setUseMaxStage(isChecked)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.preferences.collect { prefs ->
                    suppressCallbacks = true
                    try {
                        binding.dropdownVisionModel.setText(
                            findVisionModelLabel(prefs.visionModel),
                            false
                        )
                        binding.switchMaxStage.isChecked = prefs.useMaxStage
                    } finally {
                        suppressCallbacks = false
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
