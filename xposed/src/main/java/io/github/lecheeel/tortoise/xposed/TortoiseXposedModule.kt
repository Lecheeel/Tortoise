package io.github.lecheeel.tortoise.xposed

import android.app.KeyguardManager
import android.content.Context
import android.os.Handler
import android.os.Bundle
import android.os.Looper
import android.net.Uri
import android.util.Log
import android.view.KeyEvent
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface

class TortoiseXposedModule : XposedModule() {
    override fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        val context = systemContext(param.classLoader) ?: run {
            log(Log.ERROR, TAG, "Could not obtain system context")
            return
        }

        val policyClass = runCatching {
            param.classLoader.loadClass("com.android.server.policy.PhoneWindowManager")
        }.getOrElse {
            log(Log.ERROR, TAG, "PhoneWindowManager is unavailable", it)
            return
        }
        val intercept = policyClass.declaredMethods.firstOrNull { method ->
            method.name == "interceptKeyBeforeQueueing" &&
                method.parameterTypes.size == 2 &&
                method.parameterTypes[0] == KeyEvent::class.java &&
                method.parameterTypes[1] == Int::class.javaPrimitiveType &&
                method.returnType == Int::class.javaPrimitiveType
        }
        if (intercept == null) {
            reportSystemHook(context, "unsupported")
            log(Log.ERROR, TAG, "No supported interceptKeyBeforeQueueing method was found")
            return
        }

        val hookInstalled = runCatching {
            hook(intercept)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val event = chain.args[0] as? KeyEvent
                    if (event == null || !event.isVolumeKey() || !isTortoiseInputActive(context) || isLocked(context)) {
                        chain.proceed()
                    } else {
                        if (dispatchVolumeEvent(context, event)) 0 else chain.proceed()
                    }
                }
        }.onFailure { log(Log.ERROR, TAG, "Could not install PhoneWindowManager hook", it) }.isSuccess
        reportSystemHook(context, if (hookInstalled) "installed" else "unsupported")
        log(
            if (hookInstalled) Log.INFO else Log.ERROR,
            TAG,
            if (hookInstalled) "Installed PhoneWindowManager volume-key hook" else "PhoneWindowManager hook installation failed"
        )
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        if (param.packageName != FIXTURE_PACKAGE) return
        FixtureQuestionHook(this, param.classLoader).install()
    }

    private fun isTortoiseInputActive(context: Context): Boolean = runCatching {
        val response = context.contentResolver.call(
            BRIDGE_URI,
            METHOD_VOLUME_INPUT_ACTIVE,
            null,
            null
        )
        response?.getBoolean(KEY_ENABLED, false) == true
    }.getOrDefault(false)

    private fun dispatchVolumeEvent(context: Context, event: KeyEvent): Boolean = runCatching {
        val response = context.contentResolver.call(
            BRIDGE_URI,
            METHOD_DISPATCH_VOLUME_KEY,
            null,
            Bundle().apply {
                putInt(KEY_KEY_CODE, event.keyCode)
                putInt(KEY_KEY_ACTION, event.action)
                putInt(KEY_REPEAT_COUNT, event.repeatCount)
                putLong(KEY_EVENT_TIME, event.eventTime)
            }
        )
        response?.getBoolean(KEY_ACCEPTED, false) == true
    }.onFailure {
        log(Log.ERROR, TAG, "Could not forward volume key to Tortoise", it)
    }.getOrDefault(false)

    private fun reportSystemHook(context: Context, state: String, attempt: Int = 0) {
        val accepted = runCatching {
            context.contentResolver.call(
                BRIDGE_URI,
                METHOD_REPORT_SYSTEM_HOOK,
                state,
                Bundle()
            )
                ?.getBoolean(KEY_ACCEPTED, false) == true
        }.getOrDefault(false)
        if (!accepted && attempt < SYSTEM_HOOK_REPORT_RETRIES) {
            Handler(Looper.getMainLooper()).postDelayed(
                { reportSystemHook(context, state, attempt + 1) },
                SYSTEM_HOOK_REPORT_RETRY_DELAY_MS
            )
        } else if (!accepted) {
            log(Log.ERROR, TAG, "Could not report system Hook state after retries")
        }
    }

    private fun isLocked(context: Context): Boolean = runCatching {
        (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked
    }.getOrDefault(true)

    private fun systemContext(classLoader: ClassLoader): Context? = runCatching {
        val activityThreadClass = classLoader.loadClass("android.app.ActivityThread")
        val activityThread = activityThreadClass.getDeclaredMethod("currentActivityThread").invoke(null)
        activityThreadClass.getDeclaredMethod("getSystemContext").invoke(activityThread) as? Context
    }.getOrNull()

    private fun KeyEvent.isVolumeKey() =
        keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP

    companion object {
        private const val TAG = "TortoiseXposed"
        private const val FIXTURE_PACKAGE = "io.github.lecheeel.tortoise.fixture.learning"
        private val BRIDGE_URI = Uri.parse("content://io.github.lecheeel.tortoise.xposed/bridge")
        private const val METHOD_VOLUME_INPUT_ACTIVE = "volume_input_active"
        private const val METHOD_REPORT_SYSTEM_HOOK = "report_system_hook"
        private const val METHOD_DISPATCH_VOLUME_KEY = "dispatch_volume_key"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_ACCEPTED = "accepted"
        private const val SYSTEM_HOOK_REPORT_RETRIES = 10
        private const val SYSTEM_HOOK_REPORT_RETRY_DELAY_MS = 1_000L
        private const val KEY_KEY_CODE = "key_code"
        private const val KEY_KEY_ACTION = "key_action"
        private const val KEY_REPEAT_COUNT = "repeat_count"
        private const val KEY_EVENT_TIME = "event_time"
    }
}
