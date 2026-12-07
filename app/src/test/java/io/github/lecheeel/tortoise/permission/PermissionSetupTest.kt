package io.github.lecheeel.tortoise.permission

import io.github.lecheeel.tortoise.data.settings.StructuredFillMode
import io.github.lecheeel.tortoise.xposed.XposedStatus.Availability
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
        val required = PermissionSetup.requiredPermissions(StructuredFillMode.OFF)
        assertEquals(SetupPermission.ROOT, required.first())
        val setup = PermissionSetupState(granted, completed = true, framework = Availability.ACTIVE)
        assertFalse(setup.copy(completed = false).canEnter(required))
        assertTrue(setup.canEnter(required))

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
            assertFalse(setup.copy(permissions = permissions).canEnter(required))
        }
    }

    @Test
    fun fullyStructuredModeRequiresNotificationsAndBothBatteryChecks() {
        val required = PermissionSetup.requiredPermissions(StructuredFillMode.XPOSED)
        val permissions = granted.copy(hasRootAccess = false, manageExternalStorageGranted = false, accessibilityEnabled = false)
        assertEquals(listOf(SetupPermission.NOTIFICATIONS, SetupPermission.BATTERY_EXEMPTION, SetupPermission.BACKGROUND), required)
        val setup = PermissionSetupState(permissions, completed = true, framework = Availability.ACTIVE)
        assertTrue(setup.canEnter(required))
        assertFalse(setup.copy(permissions = permissions.copy(notificationsGranted = false)).canEnter(required))
        assertFalse(setup.copy(permissions = permissions.copy(ignoringBatteryOptimizations = false)).canEnter(required))
        assertFalse(setup.copy(permissions = permissions.copy(backgroundRestricted = true)).canEnter(required))
    }

    @Test
    fun completedSetupStillRequiresAnActiveSystemHook() {
        val setup = PermissionSetupState(granted, completed = true)
        val required = PermissionSetup.requiredPermissions(StructuredFillMode.OFF)
        assertFalse(setup.canEnter(required))
        for (status in Availability.entries) {
            assertEquals(status.name, status == Availability.ACTIVE, setup.copy(framework = status).canEnter(required))
        }
    }
}
