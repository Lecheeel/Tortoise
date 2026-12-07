package io.github.lecheeel.tortoise.permission

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit

/** Opens the system UI for grants that still require a user action. */
internal class PermissionManager(
    private val activity: ComponentActivity,
    onReturn: () -> Unit
) {
    private val requestHistory = activity.getPreferences(Context.MODE_PRIVATE)
    private val notificationLauncher = activity.registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        requestHistory.edit { putBoolean(KEY_NOTIFICATIONS_REQUESTED, true) }
        onReturn()
    }
    private val settingsLauncher = activity.registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { onReturn() }

    private val packageUri = Uri.fromParts("package", activity.packageName, null)

    fun request(permission: SetupPermission): Boolean = when (permission) {
        SetupPermission.ROOT -> false
        SetupPermission.NOTIFICATIONS -> requestNotifications()
        SetupPermission.ACCESSIBILITY -> openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        SetupPermission.STORAGE -> openSettings(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, packageUri),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        )
        SetupPermission.BATTERY_EXEMPTION -> requestBatteryExemption()
        SetupPermission.BACKGROUND -> openSettings(appDetails())
    }

    fun requestXiaomiSetting(setting: XiaomiBackgroundSetting): Boolean =
        isXiaomiDevice && openSettings(setting.intent(activity), appDetails())

    private fun requestBatteryExemption(): Boolean {
        val optimizationList = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        return if (PermissionChecker.isBatteryOptimizationIgnored(activity)) {
            openSettings(optimizationList, appDetails())
        } else {
            openSettings(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri), optimizationList, appDetails())
        }
    }

    private fun requestNotifications(): Boolean {
        if (PermissionChecker.areNotificationsGranted(activity)) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionChecker.hasNotificationRuntimeGrant(activity)
        ) {
            val permission = Manifest.permission.POST_NOTIFICATIONS
            if (!requestHistory.getBoolean(KEY_NOTIFICATIONS_REQUESTED, false) ||
                activity.shouldShowRequestPermissionRationale(permission)
            ) {
                notificationLauncher.launch(permission)
                return true
            }
        }
        return openSettings(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName),
            appDetails()
        )
    }

    private fun appDetails() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)

    private fun openSettings(vararg intents: Intent): Boolean {
        for (intent in intents) {
            try {
                settingsLauncher.launch(intent)
                return true
            } catch (error: ActivityNotFoundException) {
                Log.w(TAG, "Settings page unavailable: ${intent.action}", error)
            } catch (error: SecurityException) {
                Log.w(TAG, "Settings page blocked: ${intent.action}", error)
            }
        }
        return false
    }

    private companion object {
        const val TAG = "PermissionManager"
        const val KEY_NOTIFICATIONS_REQUESTED = "notifications_requested"
    }
}

internal val isXiaomiDevice: Boolean
    get() = listOf(Build.MANUFACTURER, Build.BRAND).any { brand ->
        brand.equals("xiaomi", ignoreCase = true) || brand.equals("redmi", ignoreCase = true) ||
            brand.equals("poco", ignoreCase = true)
    }

internal enum class XiaomiBackgroundSetting {
    BATTERY, AUTOSTART;

    fun intent(context: Context): Intent = when (this) {
        BATTERY -> Intent().setComponent(ComponentName(
            "com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
        )).putExtra("package_name", context.packageName)
            .putExtra("package_label", context.applicationInfo.loadLabel(context.packageManager).toString())
        AUTOSTART -> Intent().setComponent(ComponentName(
            "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"
        ))
    }
}
