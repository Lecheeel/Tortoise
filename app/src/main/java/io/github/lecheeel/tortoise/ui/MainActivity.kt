package io.github.lecheeel.tortoise.ui

import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewpager2.widget.ViewPager2
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.databinding.ActivityMainBinding
import io.github.lecheeel.tortoise.permission.PermissionManager
import io.github.lecheeel.tortoise.permission.PermissionState
import io.github.lecheeel.tortoise.service.MonitorServiceCommands
import kotlinx.coroutines.launch

/**
 * Main activity for the Tortoise application.
 *
 * This activity provides a three-page navigation interface:
 * - Home: Status display and service controls
 * - Permissions: Permission management
 * - AI Results: Latest result and history
 *
 * Uses ViewPager2 with BottomNavigationView for navigation.
 * Implements PermissionActionHost to handle permission operations for fragments.
 */
class MainActivity : AppCompatActivity(), PermissionActionHost {

    /** ViewBinding for activity layout */
    private lateinit var binding: ActivityMainBinding

    /** Permission manager for handling all permission-related operations */
    private lateinit var permissionManager: PermissionManager

    /** Shared ViewModel for state management across fragments */
    private val sharedViewModel: MainSharedViewModel by viewModels()

    /** ViewPager adapter */
    private lateinit var pagerAdapter: MainPagerAdapter

    /** SharedPreferences for tracking auto-grant status */
    private val autoGrantPrefs by lazy {
        getSharedPreferences("auto_grant_status", Context.MODE_PRIVATE)
    }

    /** Flag to prevent multiple auto-starts of the service */
    private var hasAutoStartedService = false

    /**
     * Callback for ViewPager2 page changes.
     * Synchronizes BottomNavigationView selection with current page.
     */
    private val pageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageSelected(position: Int) {
            super.onPageSelected(position)

            val menuId = when (position) {
                0 -> R.id.nav_home
                1 -> R.id.nav_permissions
                2 -> R.id.nav_ai
                else -> R.id.nav_home
            }

            // Only update if different to avoid infinite loop
            if (binding.bottomNav.selectedItemId != menuId) {
                binding.bottomNav.selectedItemId = menuId
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "MainActivity created")

        // Initialize ViewBinding
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Initialize PermissionManager
        permissionManager = PermissionManager(this)

        // Setup ViewPager2
        pagerAdapter = MainPagerAdapter(this)
        binding.viewPager.apply {
            adapter = pagerAdapter
            registerOnPageChangeCallback(pageChangeCallback)
        }

        // Setup BottomNavigationView
        binding.bottomNav.setOnItemSelectedListener { item ->
            val targetPosition = when (item.itemId) {
                R.id.nav_home -> 0
                R.id.nav_permissions -> 1
                R.id.nav_ai -> 2
                else -> 0
            }

            // Only update if different to avoid infinite loop
            if (binding.viewPager.currentItem != targetPosition) {
                binding.viewPager.setCurrentItem(targetPosition, false)
            }
            true
        }

        // Observe permission state and auto-start service when ready
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                sharedViewModel.permissionState.collect { state ->
                    if (state != null) {
                        handlePermissionStateChange(state)
                    }
                }
            }
        }

        // Auto-grant all permissions via root on first launch
        performAutoRootGrantIfNeeded()

        // Request permissions on first launch
        ensureCriticalPermissions()
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG, "MainActivity resumed - refreshing permissions")
        refreshPermissions()
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "MainActivity destroyed")

        // Unregister page change callback to prevent memory leak
        binding.viewPager.unregisterOnPageChangeCallback(pageChangeCallback)
    }

    /**
     * Handles permission state changes.
     *
     * Auto-starts the service when all permissions are ready.
     * Resets auto-start flag when permissions become unavailable.
     *
     * @param state Current permission state
     */
    private fun handlePermissionStateChange(state: PermissionState) {
        if (state.isReadyForMonitoring && !hasAutoStartedService) {
            Log.i(TAG, "All permissions ready - auto-starting monitoring service")
            MonitorServiceCommands.startService(this)
            hasAutoStartedService = true
        } else if (!state.isReadyForMonitoring) {
            // Reset flag when permissions are lost
            hasAutoStartedService = false
        }
    }

    /**
     * Updates the shared permission state in ViewModel.
     *
     * @param state Current permission state
     */
    private fun handlePermissionCallback(state: PermissionState) {
        Log.d(TAG, "Permission state updated: $state")
        sharedViewModel.updatePermissionState(state)
    }

    // PermissionActionHost implementation

    override fun ensureCriticalPermissions() {
        Log.d(TAG, "Ensuring critical permissions")
        permissionManager.ensureCriticalPermissions(::handlePermissionCallback)
    }

    override fun refreshPermissions() {
        Log.d(TAG, "Refreshing permission state")
        permissionManager.refreshState(::handlePermissionCallback)
    }

    override fun openAccessibilitySettings() {
        Log.d(TAG, "Opening accessibility settings")
        permissionManager.openAccessibilitySettings()
    }

    override fun requestBatteryOptimizationExemption() {
        Log.d(TAG, "Requesting battery optimization exemption")
        permissionManager.requestBatteryOptimizationExemption()
    }

    override fun requestAllFilesAccess() {
        Log.d(TAG, "Requesting all files access")
        permissionManager.requestAllFilesAccess()
    }

    override fun autoGrantAllPermissions(onComplete: (Boolean) -> Unit) {
        Log.d(TAG, "Auto-granting all permissions via root")
        permissionManager.autoGrantAllPermissionsWithRoot { success ->
            // Refresh state after auto-grant
            refreshPermissions()
            onComplete(success)
        }
    }

    /**
     * Performs automatic root permission grant on first launch.
     *
     * This method:
     * - Checks if auto-grant has already been performed
     * - Executes root permission grant in background thread
     * - Marks auto-grant as completed to prevent repeated execution
     * - Refreshes permission state after completion
     */
    private fun performAutoRootGrantIfNeeded() {
        val hasAutoGranted = autoGrantPrefs.getBoolean(KEY_AUTO_GRANTED, false)

        if (!hasAutoGranted) {
            Log.i(TAG, "First launch detected - performing auto root grant")

            // Execute in background thread to avoid blocking UI
            Thread {
                permissionManager.autoGrantAllPermissionsWithRoot { success ->
                    // Mark as completed regardless of success to prevent repeated attempts
                    autoGrantPrefs.edit().putBoolean(KEY_AUTO_GRANTED, true).apply()

                    if (success) {
                        Log.i(TAG, "Auto root grant completed successfully")
                    } else {
                        Log.w(TAG, "Auto root grant failed or incomplete")
                    }

                    // Refresh permission state on UI thread
                    runOnUiThread {
                        refreshPermissions()
                    }
                }
            }.start()
        } else {
            Log.d(TAG, "Auto root grant already performed, skipping")
        }
    }

    companion object {
        private const val TAG = "MainActivity"
        private const val KEY_AUTO_GRANTED = "has_auto_granted"
    }
}
