package io.github.lecheeel.tortoise.ui.settings

import android.os.Bundle
import android.view.View
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.databinding.FragmentOutputSettingsBinding
import kotlinx.coroutines.launch

class OutputSettingsFragment : BaseSettingsFragment() {

    private var _binding: FragmentOutputSettingsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SettingsViewModel by viewModels()

    override fun onCreateView(
        inflater: android.view.LayoutInflater,
        container: android.view.ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentOutputSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.switchClipboard.setOnCheckedChangeListener { _, isChecked ->
            if (suppressCallbacks) return@setOnCheckedChangeListener
            viewModel.setCopyToClipboardEnabled(isChecked)
        }
        binding.switchRootInput.setOnCheckedChangeListener { _, isChecked ->
            if (suppressCallbacks) return@setOnCheckedChangeListener
            viewModel.setRootInputEnabled(isChecked)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.preferences.collect { prefs ->
                    suppressCallbacks = true
                    try {
                        binding.switchClipboard.isChecked = prefs.copyToClipboardEnabled
                        binding.switchRootInput.isChecked = prefs.rootInputEnabled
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
