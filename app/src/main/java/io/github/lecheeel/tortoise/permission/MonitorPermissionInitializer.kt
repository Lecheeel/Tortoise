package io.github.lecheeel.tortoise.permission

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.lecheeel.tortoise.root.RootPermissionHelper
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode
import java.io.IOException

/** Runs the permission checks after the monitoring service has started in the foreground. */
internal class MonitorPermissionInitializer(
    private val context: Context,
    private val inputMode: VolumeInputMode
) {

    private val rootPermissionHelper = RootPermissionHelper(context)

    fun start() {
        checkRootAccessAsync()
        autoGrantPermissionsIfNeededAsync()
    }

    private fun checkRootAccessAsync() {
        Thread {
            try {
                val hasRoot = rootPermissionHelper.checkRootAccess()
                if (!hasRoot) {
                    Log.w(TAG, "Root access not available - screenshots may fail")
                } else {
                    Log.d(TAG, "Root access confirmed")
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "Root access denied by security policy", e)
            } catch (e: IOException) {
                Log.e(TAG, "Root access check I/O error", e)
            }
        }.start()
    }

    /**
     * Automatically grants all necessary permissions using root privileges if needed.
     * This method runs asynchronously on a background thread.
     */
    private fun autoGrantPermissionsIfNeededAsync() {
        Thread {
            try {
                Log.i(TAG, "Checking if permissions need to be granted...")

                val needsGrant = !PermissionChecker.areRuntimePermissionsGranted(context)
                    || (inputMode != VolumeInputMode.XPOSED && !PermissionChecker.isAccessibilityServiceEnabled(context))
                    || !PermissionChecker.isBatteryOptimizationIgnored(context)
                    || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                        && !PermissionChecker.isManageExternalStorageGranted())

                if (!needsGrant) {
                    Log.i(TAG, "All permissions already granted, skipping auto-grant")
                    return@Thread
                }

                Log.i(TAG, "Auto-granting permissions via root...")
                autoGrantAllPermissionsWithRoot()

            } catch (e: SecurityException) {
                Log.e(TAG, "Permission grant denied by security policy", e)
            } catch (e: IOException) {
                Log.e(TAG, "Permission grant I/O error", e)
            }
        }.start()
    }

    /**
     * Automatically grants all missing permissions using root privileges.
     * This method is blocking and should be called from a background thread.
     */
    private fun autoGrantAllPermissionsWithRoot() {
        try {
            var allSuccess = true

            PermissionChecker.getRequiredRuntimePermissions().forEach { permission ->
                if (ContextCompat.checkSelfPermission(context, permission)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    Log.d(TAG, "Granting runtime permission: $permission")
                    if (!rootPermissionHelper.grantPermission(permission)) {
                        allSuccess = false
                        Log.w(TAG, "Failed to grant: $permission")
                    }
                }
            }

            if (inputMode != VolumeInputMode.XPOSED && !PermissionChecker.isAccessibilityServiceEnabled(context)) {
                Log.d(TAG, "Enabling accessibility service")
                if (!rootPermissionHelper.enableAccessibilityService()) {
                    allSuccess = false
                    Log.w(TAG, "Failed to enable accessibility service")
                }
            }

            if (!PermissionChecker.isBatteryOptimizationIgnored(context)) {
                Log.d(TAG, "Disabling battery optimization")
                if (!rootPermissionHelper.disableBatteryOptimization()) {
                    allSuccess = false
                    Log.w(TAG, "Failed to disable battery optimization")
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                && !PermissionChecker.isManageExternalStorageGranted()
            ) {
                Log.d(TAG, "Granting MANAGE_EXTERNAL_STORAGE")
                if (!rootPermissionHelper.grantManageExternalStorage()) {
                    allSuccess = false
                    Log.w(TAG, "Failed to grant MANAGE_EXTERNAL_STORAGE")
                }
            }

            Log.i(TAG, "Auto-grant completed, success: $allSuccess")
        } catch (e: SecurityException) {
            Log.e(TAG, "Auto-grant denied by security policy", e)
        } catch (e: IOException) {
            Log.e(TAG, "Auto-grant I/O error", e)
        }
    }

    private companion object {
        const val TAG = "VolumeKeyMonitorSvc"
    }
}
