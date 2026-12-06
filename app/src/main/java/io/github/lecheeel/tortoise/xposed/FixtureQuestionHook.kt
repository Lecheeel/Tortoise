package io.github.lecheeel.tortoise.xposed

import android.app.Activity
import android.database.ContentObserver
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.lecheeel.tortoise.BuildConfig
import io.github.lecheeel.tortoise.core.question.FillFailure
import io.github.lecheeel.tortoise.core.question.FillReceipt
import io.github.lecheeel.tortoise.core.question.QuestionProtocol
import io.github.libxposed.api.XposedInterface

internal class FixtureQuestionHook(
    private val xposed: XposedInterface,
    private val classLoader: ClassLoader
) {
    private val pages = mutableMapOf<Activity, PageObserver>()

    fun install() {
        runCatching {
            val activityClass = classLoader.loadClass(FIXTURE_ACTIVITY)
            val onResume = activityClass.getDeclaredMethod("onResume")
            val onPause = runCatching { activityClass.getDeclaredMethod("onPause") }.getOrElse {
                Activity::class.java.getDeclaredMethod("onPause")
            }
            xposed.hook(onResume)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val result = chain.proceed()
                    (chain.thisObject as? Activity)?.let(::readAndSubmitQuestion)
                    result
                }
            xposed.hook(onPause)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    (chain.thisObject as? Activity)?.let(::leaveQuestion)
                    chain.proceed()
                }
            xposed.log(Log.INFO, TAG, "Installed structured question adapter for the local fixture")
        }.onFailure {
            xposed.log(Log.ERROR, TAG, "Could not install local fixture adapter", it)
        }
    }

    private fun readAndSubmitQuestion(activity: Activity) {
        if (activity in pages) return
        val questionJson = runCatching {
            activity.javaClass.getMethod("getTortoiseQuestionJson").invoke(activity) as? String
        }.getOrNull() ?: return
        val token = Binder()
        val submitted = runCatching {
            activity.contentResolver.call(BRIDGE_URI, METHOD_REPORT_HOST_HOOK, "fixture", null)
            activity.contentResolver.call(
                BRIDGE_URI,
                METHOD_SUBMIT_QUESTION,
                null,
                Bundle().apply {
                    putString(KEY_QUESTION_JSON, questionJson)
                    putBinder(KEY_HOST_TOKEN, token)
                    putInt("version_code", BuildConfig.VERSION_CODE)
                }
            )
        }.onFailure { xposed.log(Log.WARN, TAG, "Could not register fixture question", it) }.getOrNull() ?: return
        val requestId = submitted.getString(KEY_REQUEST_ID) ?: return
        if (!submitted.getBoolean(KEY_ACCEPTED, false)) return
        val observer = PageObserver(activity, requestId, token)
        pages[activity] = observer
        runCatching {
            activity.contentResolver.registerContentObserver(ANSWER_CHANGES, false, observer)
            observer.onChange(false)
        }.onFailure {
            xposed.log(Log.WARN, TAG, "Could not observe fixture answers", it)
            leaveQuestion(activity)
        }
    }

    private fun leaveQuestion(activity: Activity) {
        val observer = pages.remove(activity) ?: return
        runCatching {
            activity.contentResolver.call(
                BRIDGE_URI, METHOD_LEAVE_QUESTION, observer.requestId,
                Bundle().apply { putBinder(KEY_HOST_TOKEN, observer.token) }
            )
        }.onFailure { xposed.log(Log.WARN, TAG, "Could not unregister fixture question", it) }
        activity.contentResolver.unregisterContentObserver(observer)
    }

    private inner class PageObserver(
        private val activity: Activity,
        val requestId: String,
        val token: Binder
    ) : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            if (pages[activity] !== this) return
            val response = runCatching {
                activity.contentResolver.call(BRIDGE_URI, METHOD_GET_ANSWER, requestId, null)
            }.onFailure { xposed.log(Log.WARN, TAG, "Could not read fixture answer", it) }.getOrNull() ?: return
            if (response.getString(KEY_STATUS) != STATUS_ANSWERED || !response.getBoolean(KEY_FILL_ENABLED)) return
            val answerJson = response.getString(KEY_ANSWER_JSON)?.takeIf(String::isNotBlank) ?: return
            applyAnswer(activity, requestId, answerJson)
        }
    }

    private fun applyAnswer(activity: Activity, requestId: String, answerJson: String) {
        val receiptJson = runCatching {
            activity.javaClass.getMethod("applyTortoiseAnswerJson", String::class.java)
                .invoke(activity, answerJson) as String
        }.getOrElse {
            val answers = runCatching { QuestionProtocol.decodeAnswerSet(answerJson).answers }.getOrDefault(emptyList())
            QuestionProtocol.encode(
                FillReceipt(
                    requestId,
                    answers.size,
                    0,
                    0,
                    answers.map { FillFailure(it.questionId, "fixture_apply_failed") },
                    emptyList(),
                    emptyList()
                )
            )
        }
        runCatching {
            activity.contentResolver.call(
                BRIDGE_URI,
                METHOD_REPORT_RECEIPT,
                requestId,
                Bundle().apply { putString(KEY_RECEIPT_JSON, receiptJson) }
            )
        }.onFailure {
            xposed.log(Log.ERROR, TAG, "Could not report fixture fill receipt", it)
        }
    }

    companion object {
        private const val TAG = "TortoiseFixtureHook"
        private const val FIXTURE_ACTIVITY = "io.github.lecheeel.tortoise.fixture.learning.FixtureActivity"
        private val BRIDGE_URI = Uri.parse("content://io.github.lecheeel.tortoise.xposed/bridge")
        private val ANSWER_CHANGES = Uri.parse("content://io.github.lecheeel.tortoise.xposed/answer")
        private const val METHOD_SUBMIT_QUESTION = "submit_question"
        private const val METHOD_LEAVE_QUESTION = "leave_question"
        private const val METHOD_GET_ANSWER = "get_answer"
        private const val METHOD_REPORT_RECEIPT = "report_receipt"
        private const val METHOD_REPORT_HOST_HOOK = "report_host_hook"
        private const val KEY_QUESTION_JSON = "question_json"
        private const val KEY_REQUEST_ID = "request_id"
        private const val KEY_HOST_TOKEN = "host_token"
        private const val KEY_ACCEPTED = "accepted"
        private const val KEY_FILL_ENABLED = "fill_enabled"
        private const val KEY_STATUS = "status"
        private const val KEY_ANSWER_JSON = "answer_json"
        private const val KEY_RECEIPT_JSON = "receipt_json"
        private const val STATUS_ANSWERED = "answered"
    }
}
