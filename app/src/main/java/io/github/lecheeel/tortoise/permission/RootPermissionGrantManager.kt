package io.github.lecheeel.tortoise.permission

import android.Manifest
import android.content.Context
import android.os.Build
import android.util.Log
import io.github.lecheeel.tortoise.root.RootPermissionHelper

/** Performs the blocking Root permission grants on a worker thread. */
internal class RootPermissionGrantManager(context: Context) {
    private val appContext = context.applicationContext
    private val root = RootPermissionHelper(appContext)

    fun grantMissingPermissions(required: List<SetupPermission>) {
        val state = PermissionChecker.readState(appContext, hasRoot = true)
        for (permission in required.filterNot { it.isGranted(state) }) {
            val attempted = when (permission) {
                SetupPermission.ROOT -> true
                SetupPermission.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    root.grantPermission(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    false
                }
                SetupPermission.ACCESSIBILITY -> root.enableAccessibilityService()
                SetupPermission.STORAGE -> root.grantManageExternalStorage()
                SetupPermission.BATTERY_EXEMPTION -> root.disableBatteryOptimization()
                SetupPermission.BACKGROUND -> root.allowBackgroundActivity()
            }
            if (!attempted) Log.w(TAG, "Permission requires manual attention: $permission")
        }
    }

    private companion object {
        const val TAG = "PermissionManager"
    }
}
