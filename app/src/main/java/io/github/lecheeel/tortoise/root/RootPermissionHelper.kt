package io.github.lecheeel.tortoise.root

import android.content.ComponentName
import android.content.Context
import android.os.UserManager
import android.provider.Settings
import android.util.Log
import androidx.core.content.getSystemService
import io.github.lecheeel.tortoise.accessibility.VolumeKeyAccessibilityService

/**
 * Helper class for managing permissions and system settings using root privileges.
 *
 * This class provides methods to:
 * - Check root access availability
 * - Enable accessibility services via root
 * - Grant runtime permissions via root
 * - Disable battery optimizations via root
 *
 * All operations are blocking and should be called from background threads.
 *
 * @property context Application context
 */
class RootPermissionHelper(private val context: Context) {

    /**
     * Checks if root access is available on the device.
     *
     * WARNING: This method can block for several seconds if a root manager
     * prompts the user. Should only be called from a background thread.
     *
     * @return true if root access is available, false otherwise
     */
    fun checkRootAccess(): Boolean = RootCommandExecutor.checkRootAccess()

    /**
     * Enables the accessibility service using root privileges.
     *
     * This method directly modifies system settings to enable the
     * VolumeKeyAccessibilityService without requiring user interaction.
     *
     * @return true if successful, false otherwise
     */
    fun enableAccessibilityService(): Boolean = synchronized(accessibilityLock) {
        Log.d(TAG, "Attempting to enable accessibility service via root")

        val service = ComponentName(context, VolumeKeyAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty().split(':').filter { it.isNotBlank() }
        if (enabledServices.none { ComponentName.unflattenFromString(it) == service }) {
            val setting = (enabledServices + service.flattenToShortString()).joinToString(":")
                .replace("'", "'\"'\"'")
            if (!executeRootCommand("settings put secure enabled_accessibility_services '$setting'")) {
                Log.e(TAG, "Failed to enable accessibility service")
                return@synchronized false
            }
        }
        if (!executeRootCommand("settings put secure accessibility_enabled 1")) {
            Log.e(TAG, "Failed to enable accessibility service")
            return@synchronized false
        }

        Log.i(TAG, "Accessibility service enabled successfully via root")
        true
    }

    /**
     * Grants a runtime permission using root privileges.
     *
     * @param permission The permission to grant (e.g., "android.permission.POST_NOTIFICATIONS")
     * @return true if successful, false otherwise
     */
    fun grantPermission(permission: String): Boolean {
        Log.d(TAG, "Attempting to grant permission: $permission")

        val success = executeRootCommand(
            "pm grant ${context.packageName} $permission"
        )

        if (success) {
            Log.i(TAG, "Permission granted successfully: $permission")
        } else {
            Log.e(TAG, "Failed to grant permission: $permission")
        }

        return success
    }

    /**
     * Disables battery optimization for this app using root privileges.
     *
     * @return true if successful, false otherwise
     */
    fun disableBatteryOptimization(): Boolean {
        Log.d(TAG, "Attempting to disable battery optimization via root")

        val success = executeRootCommand(
            "dumpsys deviceidle whitelist +${context.packageName}"
        )

        if (success) {
            Log.i(TAG, "Battery optimization disabled successfully via root")
        } else {
            Log.e(TAG, "Failed to disable battery optimization")
        }

        return success
    }

    /** Clears the Android background AppOp for Tortoise in the system user. */
    fun allowBackgroundActivity(): Boolean {
        if (context.getSystemService<UserManager>()?.isSystemUser != true) return false
        return executeRootCommand("cmd appops set --user 0 ${context.packageName} RUN_ANY_IN_BACKGROUND allow")
    }

    /**
     * Grants MANAGE_EXTERNAL_STORAGE permission using root privileges.
     *
     * @return true if successful, false otherwise
     */
    fun grantManageExternalStorage(): Boolean {
        Log.d(TAG, "Attempting to grant MANAGE_EXTERNAL_STORAGE via root")

        // Use appops to grant MANAGE_EXTERNAL_STORAGE
        val success = executeRootCommand(
            "appops set ${context.packageName} MANAGE_EXTERNAL_STORAGE allow"
        )

        if (success) {
            Log.i(TAG, "MANAGE_EXTERNAL_STORAGE granted successfully via root")
        } else {
            Log.e(TAG, "Failed to grant MANAGE_EXTERNAL_STORAGE")
        }

        return success
    }

    private fun executeRootCommand(command: String): Boolean =
        RootCommandExecutor.executeForSuccess(command, COMMAND_TIMEOUT_SECONDS)

    companion object {
        private val accessibilityLock = Any()
        private const val TAG = "RootPermissionHelper"
        private const val COMMAND_TIMEOUT_SECONDS = 10L
    }
}
