package io.github.lecheeel.tortoise.ui.permissions

import android.content.Context
import android.os.Bundle
import android.view.View
import com.google.android.material.snackbar.Snackbar
import androidx.fragment.app.Fragment
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.databinding.FragmentPermissionsBinding
import io.github.lecheeel.tortoise.ui.PermissionActionHost

/**
 * Fragment for managing permissions.
 *
 * Provides buttons to:
 * - Auto-grant all permissions via root
 * - Request runtime permissions
 * - Refresh permission state
 * - Open accessibility settings
 * - Request battery optimization exemption
 * - Request all files access
 *
 * Delegates actual permission operations to PermissionActionHost (MainActivity).
 */
class PermissionsFragment : Fragment(R.layout.fragment_permissions) {

    /** ViewBinding for fragment layout */
    private var _binding: FragmentPermissionsBinding? = null
    private val binding get() = _binding!!

    /** Host activity implementing PermissionActionHost */
    private var permissionHost: PermissionActionHost? = null

    override fun onAttach(context: Context) {
        super.onAttach(context)
        permissionHost = context as? PermissionActionHost
            ?: throw IllegalStateException("Parent activity must implement PermissionActionHost")
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentPermissionsBinding.bind(view)

        setupPermissionActions()
    }

    /**
     * Sets up permission action button click listeners.
     */
    private fun setupPermissionActions() {
        binding.buttonAutoGrantRoot.setOnClickListener {
            permissionHost?.autoGrantAllPermissions { success ->
                val message = if (success) {
                    getString(R.string.toast_auto_grant_success)
                } else {
                    getString(R.string.toast_auto_grant_failed)
                }
                Snackbar.make(binding.root, message, Snackbar.LENGTH_SHORT).show()
            }
        }

        binding.buttonEnsurePermissions.setOnClickListener {
            permissionHost?.ensureCriticalPermissions()
            Snackbar.make(
                binding.root,
                "正在请求权限...",
                Snackbar.LENGTH_SHORT
            ).show()
        }

        binding.buttonRefreshPermissions.setOnClickListener {
            permissionHost?.refreshPermissions()
            Snackbar.make(
                binding.root,
                "权限状态已刷新",
                Snackbar.LENGTH_SHORT
            ).show()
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

    override fun onDetach() {
        permissionHost = null
        super.onDetach()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
