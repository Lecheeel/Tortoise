package io.github.lecheeel.tortoise.permission

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.getSystemService
import io.github.lecheeel.tortoise.accessibility.VolumeKeyAccessibilityService
import io.github.lecheeel.tortoise.root.RootPermissionHelper

/**
 * Centralized permission manager for handling all runtime permissions,
 * accessibility service status, battery optimizations, and storage access.
 *
 * This class provides a unified interface for requesting and checking various
 * permissions required by the application to function properly.
 *
 * @property activity The ComponentActivity instance for permission requests
 */
class PermissionManager(private val activity: ComponentActivity) {

    private var stateCallback: ((PermissionState) -> Unit)? = null

    /** Helper for root permission operations */
    private val rootHelper = RootPermissionHelper(activity)
    private val rootGrantManager = RootPermissionGrantManager(activity)

    /** Handler for posting results to main thread */
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Cached root access status */
    @Volatile
    private var cachedRootAccess: Boolean? = null

    private val requiredRuntimePermissions: Array<String>
        get() = PermissionChecker.getRequiredRuntimePermissions()

    /**
     * Activity result launcher for requesting multiple permissions at once.
     */
    private val permissionLauncher = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grantResults ->
        Log.d(TAG, "Permission request completed: $grantResults")
        val allGranted = checkRuntimePermissions()
        emitCurrentState(allGranted)
    }

    /**
     * Ensures all critical runtime permissions are granted.
     * If not granted, launches the permission request flow.
     *
     * @param onStateChanged Callback invoked with current permission state
     */
    fun ensureCriticalPermissions(onStateChanged: (PermissionState) -> Unit) {
        stateCallback = onStateChanged

        // First check root access asynchronously
        checkRootAccessAsync {
            // Then check runtime permissions
            if (checkRuntimePermissions()) {
                Log.d(TAG, "All runtime permissions already granted")
                emitCurrentState(runtimeGranted = true)
            } else {
                Log.d(TAG, "Requesting runtime permissions: ${requiredRuntimePermissions.contentToString()}")
                if (requiredRuntimePermissions.isNotEmpty()) {
                    permissionLauncher.launch(requiredRuntimePermissions)
                } else {
                    emitCurrentState(runtimeGranted = true)
                }
            }
        }
    }

    /**
     * Refreshes and emits the current permission state without requesting permissions.
     *
     * @param onStateChanged Callback invoked with current permission state (optional, uses cached callback if null)
     */
    fun refreshState(onStateChanged: ((PermissionState) -> Unit)? = null) {
        val callback = onStateChanged ?: stateCallback
        if (callback == null) {
            Log.w(TAG, "refreshState called but no callback available")
            return
        }
        stateCallback = callback
        emitCurrentState(checkRuntimePermissions())
    }

    /**
     * Opens the system accessibility settings screen for the user to enable
     * the accessibility service manually.
     */
    fun openAccessibilitySettings() {
        Log.d(TAG, "Opening accessibility settings")
        runCatching {
            activity.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }.onFailure { error ->
            Log.e(TAG, "Failed to open accessibility settings", error)
        }
    }

    /**
     * Requests battery optimization exemption to keep the service alive.
     * Only requests if not already exempted.
     */
    fun requestBatteryOptimizationExemption() {
        val powerManager = activity.getSystemService<PowerManager>()
        if (powerManager == null) {
            Log.e(TAG, "PowerManager is null, cannot request battery optimization exemption")
            return
        }

        if (powerManager.isIgnoringBatteryOptimizations(activity.packageName)) {
            Log.d(TAG, "Already ignoring battery optimizations")
            return
        }

        Log.d(TAG, "Requesting battery optimization exemption")
        runCatching {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${activity.packageName}")
            }
            activity.startActivity(intent)
        }.onFailure { error ->
            Log.e(TAG, "Failed to request battery optimization exemption", error)
        }
    }

    /**
     * Requests MANAGE_EXTERNAL_STORAGE permission for Android 11+.
     * This is required to write screenshots to shared storage directories.
     */
    fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Log.d(TAG, "MANAGE_EXTERNAL_STORAGE not required for API < 30")
            return
        }

        if (PermissionChecker.isManageExternalStorageGranted()) {
            Log.d(TAG, "Already has MANAGE_EXTERNAL_STORAGE permission")
            return
        }

        Log.d(TAG, "Requesting MANAGE_EXTERNAL_STORAGE permission")
        runCatching {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${activity.packageName}")
            }
            activity.startActivity(intent)
        }.onFailure { error ->
            Log.e(TAG, "Failed to request all files access", error)
        }
    }

    private fun emitCurrentState(runtimeGranted: Boolean) {
        val state = PermissionState(
            runtimePermissionsGranted = runtimeGranted,
            accessibilityEnabled = PermissionChecker.isAccessibilityServiceEnabled(activity),
            ignoringBatteryOptimizations = PermissionChecker.isBatteryOptimizationIgnored(activity),
            manageExternalStorageGranted = PermissionChecker.isManageExternalStorageGranted(),
            hasRootAccess = cachedRootAccess ?: false,
            accessibilityConnected = VolumeKeyAccessibilityService.isConnected
        )

        Log.d(TAG, "Current permission state: $state")
        stateCallback?.invoke(state)
    }

    private fun checkRuntimePermissions(): Boolean =
        PermissionChecker.areRuntimePermissionsGranted(activity)

    /**
     * Checks root access asynchronously on background thread.
     * Updates the cached root access status and invokes callback on main thread.
     *
     * @param onComplete Callback invoked on main thread after check completes
     */
    private fun checkRootAccessAsync(onComplete: (() -> Unit)? = null) {
        Thread {
            try {
                val hasRoot = rootHelper.checkRootAccess()
                cachedRootAccess = hasRoot
                Log.d(TAG, "Root access check completed: $hasRoot")
                mainHandler.post { onComplete?.invoke() }
            } catch (e: SecurityException) {
                Log.e(TAG, "Root access denied by security policy", e)
                cachedRootAccess = false
                mainHandler.post { onComplete?.invoke() }
            } catch (e: java.io.IOException) {
                Log.e(TAG, "Root access check I/O error", e)
                cachedRootAccess = false
                mainHandler.post { onComplete?.invoke() }
            }
        }.start()
    }

    /**
     * Automatically grants all missing permissions using root privileges.
     * This method runs asynchronously on a background thread.
     *
     * @param onComplete Callback invoked on main thread with success status
     */
    fun autoGrantAllPermissionsWithRoot(onComplete: (Boolean) -> Unit) {
        Log.i(TAG, "Starting auto-grant all permissions via root")

        Thread {
            val allGranted = try {
                rootGrantManager.grantMissingPermissions()
            } catch (error: SecurityException) {
                Log.e(TAG, "Auto-grant denied by security policy", error)
                false
            } catch (error: java.io.IOException) {
                Log.e(TAG, "Auto-grant I/O error", error)
                false
            }
            mainHandler.post {
                refreshState()
                onComplete(allGranted)
            }
        }.start()
    }

    companion object {
        private const val TAG = "PermissionManager"
    }
}
