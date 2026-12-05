package io.github.lecheeel.tortoise.ui.settings

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import io.github.lecheeel.tortoise.BuildConfig
import io.github.lecheeel.tortoise.databinding.FragmentAboutSettingsBinding

class AboutSettingsFragment : Fragment() {

    private var _binding: FragmentAboutSettingsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: android.view.LayoutInflater,
        container: android.view.ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAboutSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.textVersion.text = "版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
