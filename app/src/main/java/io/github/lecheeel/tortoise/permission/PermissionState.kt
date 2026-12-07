package io.github.lecheeel.tortoise.permission

import io.github.lecheeel.tortoise.data.settings.StructuredFillMode

/** Current readiness of the permissions and device access used by monitoring. */
data class PermissionState(
    val notificationsGranted: Boolean,
    val accessibilityEnabled: Boolean,
    val ignoringBatteryOptimizations: Boolean,
    val backgroundRestricted: Boolean,
    val manageExternalStorageGranted: Boolean,
    val hasRootAccess: Boolean,
    val accessibilityConnected: Boolean = accessibilityEnabled
) {
    fun isReadyForMonitoring(fillMode: StructuredFillMode): Boolean =
        PermissionSetup.requiredPermissions(fillMode).all { it.isGranted(this) }
}
