package io.github.lecheeel.tortoise.permission

import android.Manifest
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationManagerCompat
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

    fun areNotificationsGranted(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || hasNotificationRuntimeGrant(context)) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    internal fun hasNotificationRuntimeGrant(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    internal fun readState(context: Context, hasRoot: Boolean) = PermissionState(
        notificationsGranted = areNotificationsGranted(context),
        accessibilityEnabled = isAccessibilityServiceEnabled(context),
        ignoringBatteryOptimizations = isBatteryOptimizationIgnored(context),
        backgroundRestricted = isBackgroundRestricted(context),
        manageExternalStorageGranted = isManageExternalStorageGranted(),
        hasRootAccess = hasRoot,
        accessibilityConnected = VolumeKeyAccessibilityService.isConnected
    )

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

    fun isManageExternalStorageGranted(): Boolean = Environment.isExternalStorageManager()

    fun isBackgroundRestricted(context: Context): Boolean =
        context.getSystemService<ActivityManager>()?.isBackgroundRestricted ?: true
}
