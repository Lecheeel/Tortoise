package io.github.lecheeel.tortoise.ui.home

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.databinding.FragmentHomeBinding
import io.github.lecheeel.tortoise.permission.PermissionState
import io.github.lecheeel.tortoise.service.MonitorServiceCommands
import io.github.lecheeel.tortoise.ui.MainSharedViewModel
import io.github.lecheeel.tortoise.ui.PermissionActionHost
import kotlinx.coroutines.launch

/**
 * Home fragment displaying status and service controls.
 *
 * Shows:
 * - Permission status overview
 * - Service control buttons (start/stop/test)
 */
class HomeFragment : Fragment(R.layout.fragment_home) {

    /** ViewBinding for fragment layout */
    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    /** Shared ViewModel with activity and other fragments */
    private val sharedViewModel: MainSharedViewModel by activityViewModels()
    private var permissionHost: PermissionActionHost? = null

    override fun onAttach(context: android.content.Context) {
        super.onAttach(context)
        permissionHost = context as? PermissionActionHost
            ?: throw IllegalStateException("Parent activity must implement PermissionActionHost")
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentHomeBinding.bind(view)

        setupServiceControls()
        setupPermissionActions()
        observePermissionState()
    }

    /**
     * Sets up service control button click listeners.
     */
    private fun setupServiceControls() {
        binding.buttonStartService.setOnClickListener {
            MonitorServiceCommands.startService(requireContext())
            Toast.makeText(
                requireContext(),
                "服务已启动",
                Toast.LENGTH_SHORT
            ).show()
        }

        binding.buttonStopService.setOnClickListener {
            MonitorServiceCommands.stopService(requireContext())
            Toast.makeText(
                requireContext(),
                "服务已停止",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun setupPermissionActions() {
        binding.buttonAutoGrantRoot.setOnClickListener {
            permissionHost?.autoGrantAllPermissions { success ->
                Toast.makeText(
                    requireContext(),
                    if (success) getString(R.string.toast_auto_grant_success)
                    else getString(R.string.toast_auto_grant_failed),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        binding.buttonEnsurePermissions.setOnClickListener {
            permissionHost?.ensureCriticalPermissions()
            Toast.makeText(requireContext(), "正在请求权限...", Toast.LENGTH_SHORT).show()
        }
        binding.buttonRefreshPermissions.setOnClickListener {
            permissionHost?.refreshPermissions()
            Toast.makeText(requireContext(), "权限状态已刷新", Toast.LENGTH_SHORT).show()
        }
        binding.buttonAccessibilitySettings.setOnClickListener {
            permissionHost?.openAccessibilitySettings()
        }
        binding.buttonBatteryOptimization.setOnClickListener {
            permissionHost?.requestBatteryOptimizationExemption()
        }
        binding.buttonFileAccess.setOnClickListener {
            permissionHost?.requestAllFilesAccess()
        }
    }

    /**
     * Observes permission state changes from shared ViewModel.
     */
    private fun observePermissionState() {
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                sharedViewModel.permissionState.collect { state ->
                    updateStatusDisplay(state)
                }
            }
        }
    }

    /**
     * Updates the status display based on current permission state.
     *
     * @param state Current permission state (null if not initialized)
     */
    private fun updateStatusDisplay(state: PermissionState?) {
        if (state == null) {
            binding.textStatusReady.text = ""
            binding.textStatusBody.text = getString(R.string.status_initializing)
            return
        }

        val yes = getString(R.string.value_yes)
        val no = getString(R.string.value_no)

        // Build status text
        binding.textStatusBody.text = buildString {
            appendLine(getString(R.string.status_root_access, if (state.hasRootAccess) yes else no))
            appendLine(getString(R.string.status_permissions_granted, if (state.runtimePermissionsGranted) yes else no))
            appendLine(getString(R.string.status_accessibility_enabled, if (state.accessibilityEnabled) yes else no))
            appendLine(getString(R.string.status_battery_ignored, if (state.ignoringBatteryOptimizations) yes else no))
            append(getString(R.string.status_storage_granted, if (state.manageExternalStorageGranted) yes else no))
        }

        // Set ready status text
        binding.textStatusReady.text = if (state.isReadyForMonitoring) {
            "✓ ${getString(R.string.status_ready)}"
        } else {
            "⚠ ${getString(R.string.status_not_ready)}"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onDetach() {
        permissionHost = null
        super.onDetach()
    }
}
