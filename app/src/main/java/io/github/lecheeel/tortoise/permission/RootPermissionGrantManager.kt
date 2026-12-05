package io.github.lecheeel.tortoise.permission

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.lecheeel.tortoise.root.RootPermissionHelper

/** Performs the blocking Root permission grants on a worker thread. */
internal class RootPermissionGrantManager(context: Context) {
    private val appContext = context.applicationContext
    private val root = RootPermissionHelper(appContext)

    fun grantMissingPermissions(): Boolean {
        var allSuccess = true
        for (permission in PermissionChecker.getRequiredRuntimePermissions()) {
            if (ContextCompat.checkSelfPermission(appContext, permission) != PackageManager.PERMISSION_GRANTED &&
                !root.grantPermission(permission)
            ) {
                allSuccess = false
                Log.w(TAG, "Failed to grant runtime permission: $permission")
            }
        }
        if (!PermissionChecker.isAccessibilityServiceEnabled(appContext) && !root.enableAccessibilityService()) {
            allSuccess = false
        }
        if (!PermissionChecker.isBatteryOptimizationIgnored(appContext) && !root.disableBatteryOptimization()) {
            allSuccess = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !PermissionChecker.isManageExternalStorageGranted() && !root.grantManageExternalStorage()
        ) {
            allSuccess = false
        }
        return allSuccess
    }

    private companion object {
        const val TAG = "PermissionManager"
    }
}
