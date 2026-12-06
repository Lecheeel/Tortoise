package io.github.lecheeel.tortoise.xposed

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.util.Log
import io.github.lecheeel.tortoise.core.question.FillFailure
import io.github.lecheeel.tortoise.core.question.FillReceipt
import io.github.lecheeel.tortoise.core.question.QuestionProtocol
import io.github.libxposed.api.XposedInterface
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

internal class FixtureQuestionHook(
    private val xposed: XposedInterface,
    private val classLoader: ClassLoader
) {
    fun install() {
        runCatching {
            val activityClass = classLoader.loadClass(FIXTURE_ACTIVITY)
            val onResume = activityClass.getDeclaredMethod("onResume")
            xposed.hook(onResume)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val result = chain.proceed()
                    (chain.thisObject as? Activity)?.let(::readAndSubmitQuestion)
                    result
                }
            xposed.log(Log.INFO, TAG, "Installed structured question adapter for the local fixture")
        }.onFailure {
            xposed.log(Log.ERROR, TAG, "Could not install local fixture adapter", it)
        }
    }

    private fun readAndSubmitQuestion(activity: Activity) {
        val questionJson = runCatching {
            activity.javaClass.getMethod("getTortoiseQuestionJson").invoke(activity) as? String
        }.getOrNull() ?: return
        val submitted = runCatching {
            activity.contentResolver.call(BRIDGE_URI, METHOD_REPORT_HOST_HOOK, "fixture", null)
            activity.contentResolver.call(
                BRIDGE_URI,
                METHOD_SUBMIT_QUESTION,
                null,
                Bundle().apply { putString(KEY_QUESTION_JSON, questionJson) }
            )
        }.getOrNull() ?: return
        val requestId = submitted.getString(KEY_REQUEST_ID) ?: return
        if (submitted.getBoolean(KEY_DUPLICATE, false) || !submitted.getBoolean(KEY_ACCEPTED, false)) return
        if (submitted.getBoolean(KEY_FILL_DISABLED, false) || !pendingRequests.add(requestId)) return

        val activityReference = WeakReference(activity)
        Thread({ awaitAnswer(activityReference, requestId) }, "tortoise-fixture-$requestId").apply {
            isDaemon = true
            start()
        }
    }

    private fun awaitAnswer(activityReference: WeakReference<Activity>, requestId: String) {
        try {
            repeat(MAX_POLLS) {
                val activity = activityReference.get() ?: return
                val response = runCatching {
                    activity.contentResolver.call(BRIDGE_URI, METHOD_GET_ANSWER, requestId, null)
                }.getOrNull() ?: return
                if (response.getString(KEY_STATUS) == STATUS_FAILED || response.getString(KEY_ERROR) == "request_not_found") return

                val answerJson = response.getString(KEY_ANSWER_JSON)
                if (response.getBoolean(KEY_FILL_ENABLED, false) && !answerJson.isNullOrBlank()) {
                    activity.runOnUiThread { applyAnswer(activity, requestId, answerJson) }
                    return
                }
                Thread.sleep(POLL_INTERVAL_MS)
            }
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
        } finally {
            pendingRequests.remove(requestId)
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
        private const val METHOD_SUBMIT_QUESTION = "submit_question"
        private const val METHOD_GET_ANSWER = "get_answer"
        private const val METHOD_REPORT_RECEIPT = "report_receipt"
        private const val METHOD_REPORT_HOST_HOOK = "report_host_hook"
        private const val KEY_QUESTION_JSON = "question_json"
        private const val KEY_REQUEST_ID = "request_id"
        private const val KEY_DUPLICATE = "duplicate"
        private const val KEY_ACCEPTED = "accepted"
        private const val KEY_FILL_DISABLED = "fill_disabled"
        private const val KEY_FILL_ENABLED = "fill_enabled"
        private const val KEY_STATUS = "status"
        private const val KEY_ANSWER_JSON = "answer_json"
        private const val KEY_RECEIPT_JSON = "receipt_json"
        private const val KEY_ERROR = "error"
        private const val STATUS_FAILED = "failed"
        private const val MAX_POLLS = 180
        private const val POLL_INTERVAL_MS = 1_000L
        private val pendingRequests = ConcurrentHashMap.newKeySet<String>()
    }
}
