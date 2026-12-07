package io.github.lecheeel.tortoise.permission

import io.github.lecheeel.tortoise.data.settings.StructuredFillMode
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionSetupTest {
    private val granted = PermissionState(
        notificationsGranted = true,
        accessibilityEnabled = true,
        ignoringBatteryOptimizations = true,
        backgroundRestricted = false,
        manageExternalStorageGranted = true,
        hasRootAccess = true
    )

    @Test
    fun entryRequiresCompletionAndEveryDeviceGrant() {
        val required = PermissionSetup.requiredPermissions(VolumeInputMode.ROOT, StructuredFillMode.OFF)
        assertEquals(SetupPermission.ROOT, required.first())
        assertFalse(PermissionSetupState(granted, completed = false).canEnter(required))
        assertTrue(PermissionSetupState(granted, completed = true).canEnter(required))

        val missingGrants = mapOf(
            SetupPermission.ROOT to granted.copy(hasRootAccess = false),
            SetupPermission.NOTIFICATIONS to granted.copy(notificationsGranted = false),
            SetupPermission.ACCESSIBILITY to granted.copy(accessibilityEnabled = false),
            SetupPermission.STORAGE to granted.copy(manageExternalStorageGranted = false),
            SetupPermission.BATTERY_EXEMPTION to granted.copy(ignoringBatteryOptimizations = false),
            SetupPermission.BACKGROUND to granted.copy(backgroundRestricted = true)
        )
        for ((missing, permissions) in missingGrants) {
            assertEquals(missing, required.first { !it.isGranted(permissions) })
            assertFalse(PermissionSetupState(permissions, completed = true).canEnter(required))
        }
    }

    @Test
    fun fullyStructuredModeRequiresNotificationsAndBothBatteryChecks() {
        val required = PermissionSetup.requiredPermissions(VolumeInputMode.XPOSED, StructuredFillMode.XPOSED)
        val permissions = granted.copy(hasRootAccess = false, manageExternalStorageGranted = false, accessibilityEnabled = false)
        assertEquals(listOf(SetupPermission.NOTIFICATIONS, SetupPermission.BATTERY_EXEMPTION, SetupPermission.BACKGROUND), required)
        assertTrue(PermissionSetupState(permissions, completed = true).canEnter(required))
        assertFalse(PermissionSetupState(permissions.copy(notificationsGranted = false), completed = true).canEnter(required))
        assertFalse(PermissionSetupState(permissions.copy(ignoringBatteryOptimizations = false), completed = true).canEnter(required))
        assertFalse(PermissionSetupState(permissions.copy(backgroundRestricted = true), completed = true).canEnter(required))
    }
}
