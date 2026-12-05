package io.github.lecheeel.tortoise.debug

import android.content.Context
import android.os.Build
import io.github.lecheeel.tortoise.BuildConfig
import io.github.lecheeel.tortoise.ai.model.ModelGateway
import io.github.lecheeel.tortoise.ai.model.ModelReference
import io.github.lecheeel.tortoise.ai.model.ModelRole
import io.github.lecheeel.tortoise.ai.model.ModelSettingsRepository
import io.github.lecheeel.tortoise.ai.model.ProviderException
import io.github.lecheeel.tortoise.ai.model.ProviderFailure
import io.github.lecheeel.tortoise.ai.model.ProviderId
import io.github.lecheeel.tortoise.permission.PermissionChecker
import io.github.lecheeel.tortoise.accessibility.VolumeKeyAccessibilityService
import io.github.lecheeel.tortoise.data.results.LatestResultRepository
import io.github.lecheeel.tortoise.data.settings.UserPreferencesRepository
import io.github.lecheeel.tortoise.feedback.VibrationHelper
import io.github.lecheeel.tortoise.service.MonitorServiceCommands
import io.github.lecheeel.tortoise.service.VolumeKeyMonitorService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal class DebugRoutes(private val context: Context) {
    private val models by lazy { ModelSettingsRepository.get(context) }
    private val results by lazy { LatestResultRepository(context) }
    private val preferences by lazy { UserPreferencesRepository(context) }
    private val vibration by lazy { VibrationHelper(context, preferences) }
    private val gateway = ModelGateway()
    private val monitorCommands = Mutex()

    suspend fun handle(request: DebugRequest): DebugResponse = try {
        when (request.method to request.path) {
            "GET" to "/v1/status" -> ok(status())
            "GET" to "/v1/results" -> ok(results())
            "GET" to "/v1/diagnostics/volume" -> ok(volumeDiagnostics())
            "POST" to "/v1/diagnostics/volume/trigger" -> triggerVolume(request.body)
            "GET" to "/v1/models" -> ok(modelSettings())
            "PUT" to "/v1/models/selection" -> selectModel(Json.decodeFromString<Selection>(request.body))
            "POST" to "/v1/providers/check" -> checkProvider(Json.decodeFromString<ProviderCheck>(request.body).provider)
            "POST" to "/v1/monitor/start" -> setMonitorRunning(true)
            "POST" to "/v1/monitor/stop" -> setMonitorRunning(false)
            else -> DebugResponse.error(404, "unknown_endpoint")
        }
    } catch (_: SerializationException) {
        DebugResponse.error(400, "invalid_json")
    } catch (e: ProviderException) {
        val status = if (e.kind == ProviderFailure.STORAGE) 500 else 422
        DebugResponse.error(status, e.kind.name.lowercase())
    }

    private fun status() = buildJsonObject {
        put("version", BuildConfig.VERSION_NAME)
        put("androidApi", Build.VERSION.SDK_INT)
        put("monitor", monitorState())
        put("results", results())
        putJsonObject("permissions") {
            put("runtimeGranted", PermissionChecker.areRuntimePermissionsGranted(context))
            put("accessibilityEnabled", PermissionChecker.isAccessibilityServiceEnabled(context))
            put("allFilesAccess", PermissionChecker.isManageExternalStorageGranted())
            put("batteryOptimizationIgnored", PermissionChecker.isBatteryOptimizationIgnored(context))
        }
    }

    private fun results() = buildJsonObject {
        put("latestAnswer", results.latestResult.value?.answer ?: "")
        put("latestTimestamp", results.latestResult.value?.timestamp ?: 0L)
        put("latestError", results.latestError.value ?: "")
        put("historyCount", results.history.value.size)
    }

    private fun volumeDiagnostics() = buildJsonObject {
        val key = VolumeKeyAccessibilityService.debugKeyEventSnapshot()
        put("serviceConnected", key.serviceConnected)
        put("receivedKeyEvents", key.received)
        put("receivedVolumeEvents", key.volume)
        put("lastKeyEventAt", key.lastEventAt)
        put("lastVolumeKeyCode", key.lastVolumeKeyCode ?: 0)
        put("pausedByUser", MonitorServiceCommands.isPaused(context))
        putJsonObject("shortcuts") {
            val prefs = preferences.preferences.value
            put("volumeDownClick", prefs.volumeDownClickAction)
            put("volumeDownLongPress", prefs.volumeDownLongPressAction)
            put("volumeUpClick", prefs.volumeUpClickAction)
            put("volumeUpLongPress", prefs.volumeUpLongPressAction)
            put("vibrationEnabled", prefs.vibrationEnabled)
            put("vibrateOnCaptureStart", prefs.vibrateOnCaptureStart)
            put("vibrateOnAiSuccess", prefs.vibrateOnAiSuccess)
            put("vibrateAnswerEnabled", prefs.vibrateAnswerEnabled)
        }
    }

    private fun triggerVolume(body: String): DebugResponse {
        val action = runCatching { Json.decodeFromString<VolumeTrigger>(body).action }
            .getOrElse { return DebugResponse.error(400, "invalid_action") }
        if (action !in io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction.ALL) {
            return DebugResponse.error(422, "unsupported_action")
        }
        if (!VolumeKeyMonitorService.isRunning.value) return DebugResponse.error(409, "monitor_not_running")
        if (action == io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction.SOLVE ||
            action == io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction.QUICK_SOLVE
        ) {
            vibration.vibrateCaptureStart()
        }
        MonitorServiceCommands.requestVolumeShortcutAction(context, action)
        return ok(buildJsonObject { put("accepted", true); put("action", action) })
    }

    private fun monitorState() = buildJsonObject {
        put("running", VolumeKeyMonitorService.isRunning.value)
        put("pausedByUser", MonitorServiceCommands.isPaused(context))
    }

    private suspend fun setMonitorRunning(running: Boolean): DebugResponse = monitorCommands.withLock {
        val accepted = withContext(Dispatchers.Main.immediate) {
            if (running) MonitorServiceCommands.startService(context) else MonitorServiceCommands.stopService(context)
        }
        val reached = accepted && withTimeoutOrNull(4_000) {
            VolumeKeyMonitorService.isRunning.first { it == running }
            true
        } == true
        DebugResponse(if (reached) 200 else 409, buildJsonObject {
            put("monitor", monitorState())
            if (!reached) put("error", if (accepted) "service_state_not_reached" else "service_command_rejected")
        })
    }

    private fun modelSettings() = buildJsonObject {
        val state = models.state.value
        put("storageUnavailable", state.storageUnavailable)
        putJsonArray("providers") {
            state.providers.forEach { (provider, catalog) ->
                add(buildJsonObject {
                    put("provider", provider.name)
                    put("catalogVerified", catalog.catalogVerified)
                    put("models", Json.encodeToJsonElement(catalog.models))
                })
            }
        }
        put("selections", Json.encodeToJsonElement(state.selections))
    }

    private fun selectModel(selection: Selection): DebugResponse {
        val (role, provider, modelId) = selection
        val reference = when {
            provider == null && modelId == null -> null
            provider != null && !modelId.isNullOrBlank() -> ModelReference(provider, modelId)
            else -> return DebugResponse.error(400, "provider_and_model_id_required")
        }
        models.select(role, reference)
        return ok(modelSettings())
    }

    private suspend fun checkProvider(provider: ProviderId): DebugResponse {
        val access = models.accessForRefresh(provider) ?: return DebugResponse.error(409, "provider_not_configured")
        val catalog = withTimeoutOrNull(20_000) { gateway.discover(provider, access.url, access.key) }
            ?: return DebugResponse.error(504, "provider_timeout")
        return ok(buildJsonObject {
            put("provider", provider.name)
            put("modelCount", catalog.size)
        })
    }

    private fun ok(body: JsonObject) = DebugResponse(200, body)

    @Serializable
    private data class Selection(val role: ModelRole, val provider: ProviderId? = null, val modelId: String? = null)

    @Serializable
    private data class ProviderCheck(val provider: ProviderId)

    @Serializable
    private data class VolumeTrigger(val action: String)
}
