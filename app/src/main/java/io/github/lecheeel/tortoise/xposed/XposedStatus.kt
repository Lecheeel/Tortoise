package io.github.lecheeel.tortoise.xposed

import android.content.Context
import android.provider.Settings
import io.github.lecheeel.tortoise.BuildConfig
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import io.github.lecheeel.tortoise.xposed.XposedStatus.Availability
import kotlinx.coroutines.flow.MutableStateFlow

internal const val FIXTURE_PACKAGE = "io.github.lecheeel.tortoise.fixture.learning"

internal data class XposedStatus(
    val volume: Availability,
    val fill: Availability
) {
    enum class Availability {
        ACTIVE, NOT_CONNECTED, API_TOO_OLD, MISSING_SYSTEM_SCOPE, MISSING_FIXTURE_SCOPE,
        SYSTEM_PENDING, SYSTEM_UNSUPPORTED, QUERY_FAILED
    }

    companion object {
        val disconnected = XposedStatus(Availability.NOT_CONNECTED, Availability.NOT_CONNECTED)
    }
}

internal object XposedConnection : XposedServiceHelper.OnServiceListener {
    private val services = MutableStateFlow<List<XposedService>>(emptyList())
    private val registration = lazy { XposedServiceHelper.registerListener(this) }

    override fun onServiceBind(service: XposedService) {
        synchronized(services) { services.value = services.value + service }
    }

    override fun onServiceDied(service: XposedService) {
        synchronized(services) { services.value = services.value - service }
    }

    /** Call off the main thread because the framework queries are synchronous Binder calls. */
    fun read(context: Context): XposedStatus {
        registration.value
        return services.value.asReversed().firstNotNullOfOrNull { service ->
            runCatching {
                if (service.apiVersion < XposedService.API_102) {
                    XposedStatus(Availability.API_TOO_OLD, Availability.API_TOO_OLD)
                } else {
                    val scope = service.scope
                    val system = when {
                        "system" !in scope && "android" !in scope -> Availability.MISSING_SYSTEM_SCOPE
                        else -> when (SystemHookReport.read(context)) {
                            "installed" -> Availability.ACTIVE
                            "unsupported" -> Availability.SYSTEM_UNSUPPORTED
                            else -> Availability.SYSTEM_PENDING
                        }
                    }
                    val fill = if (FIXTURE_PACKAGE in scope) Availability.ACTIVE else Availability.MISSING_FIXTURE_SCOPE
                    XposedStatus(system, fill)
                }
            }.getOrNull()
        } ?: if (services.value.isEmpty()) XposedStatus.disconnected
        else XposedStatus(XposedStatus.Availability.QUERY_FAILED, XposedStatus.Availability.QUERY_FAILED)
    }
}

internal object SystemHookReport {
    private const val PREFERENCES = "xposed_hook_status"
    private const val STATE = "system_hook_state"
    private const val BOOT = "system_hook_boot_count"
    private const val VERSION = "system_hook_version"

    fun write(context: Context, state: String, version: Int) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putString(STATE, state).putInt(BOOT, bootCount(context)).putInt(VERSION, version).apply()
    }

    fun read(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val currentBoot = bootCount(context)
        if (currentBoot < 0 || prefs.getInt(BOOT, -1) != currentBoot ||
            prefs.getInt(VERSION, -1) != BuildConfig.VERSION_CODE
        ) return null
        return prefs.getString(STATE, null)
    }

    private fun bootCount(context: Context) =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
}
