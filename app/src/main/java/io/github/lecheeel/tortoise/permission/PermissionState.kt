package io.github.lecheeel.tortoise.permission

import io.github.lecheeel.tortoise.data.settings.StructuredFillMode
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode

/** Current readiness of the permissions and device access used by monitoring. */
data class PermissionState(
    val runtimePermissionsGranted: Boolean,
    val accessibilityEnabled: Boolean,
    val ignoringBatteryOptimizations: Boolean,
    val manageExternalStorageGranted: Boolean,
    val hasRootAccess: Boolean,
    val accessibilityConnected: Boolean = accessibilityEnabled
) {
    val isReadyForMonitoring: Boolean
        get() = runtimePermissionsGranted && accessibilityEnabled && manageExternalStorageGranted && hasRootAccess

    fun isReadyForMonitoring(inputMode: VolumeInputMode, fillMode: StructuredFillMode): Boolean =
        if (inputMode == VolumeInputMode.XPOSED && fillMode == StructuredFillMode.XPOSED) {
            true
        } else {
            isReadyForMonitoring
        }
}
