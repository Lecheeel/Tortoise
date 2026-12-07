package io.github.lecheeel.tortoise.permission

import android.content.Context
import androidx.core.content.edit
import io.github.lecheeel.tortoise.data.settings.StructuredFillMode
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode

internal enum class SetupPermission {
    ROOT, NOTIFICATIONS, ACCESSIBILITY, STORAGE, BATTERY_EXEMPTION, BACKGROUND;

    fun isGranted(state: PermissionState): Boolean = when (this) {
        ROOT -> state.hasRootAccess
        NOTIFICATIONS -> state.notificationsGranted
        ACCESSIBILITY -> state.accessibilityEnabled
        STORAGE -> state.manageExternalStorageGranted
        BATTERY_EXEMPTION -> state.ignoringBatteryOptimizations
        BACKGROUND -> !state.backgroundRestricted
    }
}

internal object PermissionSetup {
    private const val PREFERENCES = "permission_setup"
    private const val KEY_COMPLETED = "completed"

    fun requiredPermissions(inputMode: VolumeInputMode, fillMode: StructuredFillMode): List<SetupPermission> =
        if (inputMode == VolumeInputMode.XPOSED && fillMode == StructuredFillMode.XPOSED) {
            listOf(SetupPermission.NOTIFICATIONS, SetupPermission.BATTERY_EXEMPTION, SetupPermission.BACKGROUND)
        } else {
            SetupPermission.entries
        }

    fun isCompleted(context: Context): Boolean = preferences(context).getBoolean(KEY_COMPLETED, false)

    fun markCompleted(context: Context) {
        preferences(context).edit { putBoolean(KEY_COMPLETED, true) }
    }

    private fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
}
