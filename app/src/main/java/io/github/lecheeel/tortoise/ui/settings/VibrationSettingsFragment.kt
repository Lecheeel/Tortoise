package io.github.lecheeel.tortoise.ui.settings

import android.os.Bundle
import android.view.View
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.databinding.FragmentVibrationSettingsBinding
import kotlinx.coroutines.launch

class VibrationSettingsFragment : BaseSettingsFragment() {

    private var _binding: FragmentVibrationSettingsBinding? = null
    private val binding get() = _binding!!
    private val captureSection get() = binding.layoutCaptureVibrationSection
    private val answerSection get() = binding.layoutAnswerVibrationSection
    private val successSection get() = binding.layoutSuccessVibrationSection

    private val viewModel: SettingsViewModel by viewModels()

    override fun onCreateView(
        inflater: android.view.LayoutInflater,
        container: android.view.ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentVibrationSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupSwitches()
        setupSliders()
        setupTestButtons()
        observePreferences()
    }

    private fun setupSwitches() {
        binding.switchVibrationEnabled.setOnCheckedChangeListener { _, isChecked ->
            if (suppressCallbacks) return@setOnCheckedChangeListener
            viewModel.setVibrationEnabled(isChecked)
        }
        captureSection.switchVibrateOnCaptureStart.setOnCheckedChangeListener { _, isChecked ->
            if (suppressCallbacks) return@setOnCheckedChangeListener
            viewModel.setVibrateOnCaptureStart(isChecked)
        }
        successSection.switchVibrateOnAiSuccess.setOnCheckedChangeListener { _, isChecked ->
            if (suppressCallbacks) return@setOnCheckedChangeListener
            viewModel.setVibrateOnAiSuccess(isChecked)
        }
        answerSection.switchVibrateAnswer.setOnCheckedChangeListener { _, isChecked ->
            if (suppressCallbacks) return@setOnCheckedChangeListener
            viewModel.setVibrateAnswerEnabled(isChecked)
        }
    }

    private fun setupSliders() {
        setupSlider(captureSection.sliderCaptureAmplitude, {
            captureSection.textCaptureAmplitudeValue.text =
                getString(R.string.settings_vibration_capture_amplitude_value, it)
        }) { viewModel.setCaptureVibrationAmplitude(it) }
        setupSlider(captureSection.sliderCaptureDuration, {
            captureSection.textCaptureDurationValue.text =
                getString(R.string.settings_vibration_capture_duration_value, it)
        }) { viewModel.setCaptureVibrationDurationMs(it.toLong()) }
        setupSlider(successSection.sliderSuccessAmplitude, {
            successSection.textSuccessAmplitudeValue.text =
                getString(R.string.settings_vibration_success_amplitude_value, it)
        }) { viewModel.setSuccessVibrationAmplitude(it) }
        setupSlider(successSection.sliderSuccessDuration, {
            successSection.textSuccessDurationValue.text =
                getString(R.string.settings_vibration_success_duration_value, it)
        }) { viewModel.setSuccessVibrationDurationMs(it.toLong()) }
        setupSlider(answerSection.sliderAnswerAmplitude, {
            answerSection.textAnswerAmplitudeValue.text =
                getString(R.string.settings_vibration_answer_amplitude_value, it)
        }) { viewModel.setAnswerVibrationAmplitude(it) }
        setupSlider(answerSection.sliderAnswerPulseDuration, {
            answerSection.textAnswerPulseDurationValue.text =
                getString(R.string.settings_vibration_answer_pulse_duration_value, it)
        }) { viewModel.setAnswerPulseDurationMs(it.toLong()) }
        setupSlider(answerSection.sliderAnswerPulseInterval, {
            answerSection.textAnswerPulseIntervalValue.text =
                getString(R.string.settings_vibration_answer_pulse_interval_value, it)
        }) { viewModel.setAnswerPulseIntervalMs(it.toLong()) }
        setupSlider(answerSection.sliderAnswerOptionInterval, {
            answerSection.textAnswerOptionIntervalValue.text =
                getString(R.string.settings_vibration_answer_option_interval_value, it)
        }) { viewModel.setAnswerOptionIntervalMs(it.toLong()) }
        setupSlider(answerSection.sliderAnswerStartDelay, {
            answerSection.textAnswerStartDelayValue.text =
                getString(R.string.settings_vibration_answer_start_delay_value, it)
        }) { viewModel.setAnswerStartDelayMs(it.toLong()) }
    }

    private fun setupTestButtons() {
        captureSection.buttonTestCaptureVibration.setOnClickListener { viewModel.testCaptureVibration() }
        successSection.buttonTestSuccessVibration.setOnClickListener { viewModel.testSuccessVibration() }
        answerSection.buttonTestAnswerVibration.setOnClickListener { viewModel.testAnswerVibration() }
    }

    private fun observePreferences() {
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.preferences.collect { prefs ->
                    suppressCallbacks = true
                    try {
                        binding.switchVibrationEnabled.isChecked = prefs.vibrationEnabled
                        captureSection.switchVibrateOnCaptureStart.isChecked = prefs.vibrateOnCaptureStart
                        successSection.switchVibrateOnAiSuccess.isChecked = prefs.vibrateOnAiSuccess
                        answerSection.switchVibrateAnswer.isChecked = prefs.vibrateAnswerEnabled
                        bindVibrationValues(prefs)
                    } finally {
                        suppressCallbacks = false
                    }
                }
            }
        }
    }

    private fun bindVibrationValues(prefs: UserPreferences) {
        setSliderValue(captureSection.sliderCaptureAmplitude, prefs.captureVibrationAmplitude.toFloat())
        setSliderValue(captureSection.sliderCaptureDuration, prefs.captureVibrationDurationMs.toFloat())
        setSliderValue(successSection.sliderSuccessAmplitude, prefs.successVibrationAmplitude.toFloat())
        setSliderValue(successSection.sliderSuccessDuration, prefs.successVibrationDurationMs.toFloat())
        setSliderValue(answerSection.sliderAnswerAmplitude, prefs.answerVibrationAmplitude.toFloat())
        setSliderValue(answerSection.sliderAnswerPulseDuration, prefs.answerPulseDurationMs.toFloat())
        setSliderValue(answerSection.sliderAnswerPulseInterval, prefs.answerPulseIntervalMs.toFloat())
        setSliderValue(answerSection.sliderAnswerOptionInterval, prefs.answerOptionIntervalMs.toFloat())
        setSliderValue(answerSection.sliderAnswerStartDelay, prefs.answerStartDelayMs.toFloat())

        captureSection.textCaptureAmplitudeValue.text = getString(
            R.string.settings_vibration_capture_amplitude_value,
            prefs.captureVibrationAmplitude
        )
        captureSection.textCaptureDurationValue.text = getString(
            R.string.settings_vibration_capture_duration_value,
            prefs.captureVibrationDurationMs.toInt()
        )
        successSection.textSuccessAmplitudeValue.text = getString(
            R.string.settings_vibration_success_amplitude_value,
            prefs.successVibrationAmplitude
        )
        successSection.textSuccessDurationValue.text = getString(
            R.string.settings_vibration_success_duration_value,
            prefs.successVibrationDurationMs.toInt()
        )
        answerSection.textAnswerAmplitudeValue.text = getString(
            R.string.settings_vibration_answer_amplitude_value,
            prefs.answerVibrationAmplitude
        )
        answerSection.textAnswerPulseDurationValue.text = getString(
            R.string.settings_vibration_answer_pulse_duration_value,
            prefs.answerPulseDurationMs.toInt()
        )
        answerSection.textAnswerPulseIntervalValue.text = getString(
            R.string.settings_vibration_answer_pulse_interval_value,
            prefs.answerPulseIntervalMs.toInt()
        )
        answerSection.textAnswerOptionIntervalValue.text = getString(
            R.string.settings_vibration_answer_option_interval_value,
            prefs.answerOptionIntervalMs.toInt()
        )
        answerSection.textAnswerStartDelayValue.text = getString(
            R.string.settings_vibration_answer_start_delay_value,
            prefs.answerStartDelayMs.toInt()
        )
        updateControlsEnabledState(prefs)
    }

    private fun updateControlsEnabledState(prefs: UserPreferences) {
        val vibrationEnabled = prefs.vibrationEnabled
        val captureEnabled = vibrationEnabled && prefs.vibrateOnCaptureStart
        val successEnabled = vibrationEnabled && prefs.vibrateOnAiSuccess
        val answerEnabled = vibrationEnabled && prefs.vibrateAnswerEnabled

        captureSection.root.alpha = if (vibrationEnabled) 1f else 0.5f
        successSection.root.alpha = if (vibrationEnabled) 1f else 0.5f
        answerSection.root.alpha = if (vibrationEnabled) 1f else 0.5f

        captureSection.switchVibrateOnCaptureStart.isEnabled = vibrationEnabled
        successSection.switchVibrateOnAiSuccess.isEnabled = vibrationEnabled
        answerSection.switchVibrateAnswer.isEnabled = vibrationEnabled

        captureSection.layoutCaptureVibrationControls.isEnabled = captureEnabled
        captureSection.sliderCaptureAmplitude.isEnabled = captureEnabled
        captureSection.sliderCaptureDuration.isEnabled = captureEnabled
        captureSection.buttonTestCaptureVibration.isEnabled = captureEnabled
        captureSection.textCaptureAmplitudeValue.isEnabled = captureEnabled
        captureSection.textCaptureDurationValue.isEnabled = captureEnabled

        successSection.layoutSuccessVibrationControls.isEnabled = successEnabled
        successSection.sliderSuccessAmplitude.isEnabled = successEnabled
        successSection.sliderSuccessDuration.isEnabled = successEnabled
        successSection.buttonTestSuccessVibration.isEnabled = successEnabled
        successSection.textSuccessAmplitudeValue.isEnabled = successEnabled
        successSection.textSuccessDurationValue.isEnabled = successEnabled

        answerSection.layoutAnswerVibrationControls.isEnabled = answerEnabled
        answerSection.sliderAnswerAmplitude.isEnabled = answerEnabled
        answerSection.sliderAnswerPulseDuration.isEnabled = answerEnabled
        answerSection.sliderAnswerPulseInterval.isEnabled = answerEnabled
        answerSection.sliderAnswerOptionInterval.isEnabled = answerEnabled
        answerSection.sliderAnswerStartDelay.isEnabled = answerEnabled
        answerSection.buttonTestAnswerVibration.isEnabled = answerEnabled
        answerSection.textAnswerAmplitudeValue.isEnabled = answerEnabled
        answerSection.textAnswerPulseDurationValue.isEnabled = answerEnabled
        answerSection.textAnswerPulseIntervalValue.isEnabled = answerEnabled
        answerSection.textAnswerOptionIntervalValue.isEnabled = answerEnabled
        answerSection.textAnswerStartDelayValue.isEnabled = answerEnabled
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
