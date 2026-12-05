package io.github.lecheeel.tortoise.permission

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import io.github.lecheeel.tortoise.accessibility.VolumeKeyAccessibilityService

/**
 * Shared, stateless helpers for querying permission / system-settings status.
 *
 * Both [PermissionManager] (Activity-scoped) and [VolumeKeyMonitorService]
 * need these checks. Keeping them in one place avoids drift between copies.
 */
object PermissionChecker {

    /**
     * Returns the runtime permissions required for the current Android version.
     */
    fun getRequiredRuntimePermissions(): Array<String> = buildList {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                add(Manifest.permission.POST_NOTIFICATIONS)
                add(Manifest.permission.READ_MEDIA_IMAGES)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            else -> {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }.toTypedArray()

    /**
     * Checks whether all required runtime permissions are granted.
     */
    fun areRuntimePermissionsGranted(context: Context): Boolean {
        return getRequiredRuntimePermissions().all { permission ->
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Checks if the VolumeKeyAccessibilityService is enabled in system settings.
     */
    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            0
        )
        if (enabled == 0) return false

        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val service = ComponentName(context, VolumeKeyAccessibilityService::class.java)
        val names = enabledServices.split(':').filter { it.isNotBlank() }
        return names.any { value ->
            value == service.flattenToString() ||
                value == service.flattenToShortString() ||
                ComponentName.unflattenFromString(value)?.let {
                    it.packageName == service.packageName && it.className == service.className
                } == true
        }
    }

    /**
     * Checks if battery optimizations are ignored for this app.
     */
    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        val powerManager = context.getSystemService<PowerManager>()
        return powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    }

    /**
     * Checks if MANAGE_EXTERNAL_STORAGE permission is granted (Android 11+).
     */
    fun isManageExternalStorageGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }
}
