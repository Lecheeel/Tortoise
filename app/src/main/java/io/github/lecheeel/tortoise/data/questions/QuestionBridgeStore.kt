package io.github.lecheeel.tortoise.data.questions

import android.content.Context
import android.content.SharedPreferences
import io.github.lecheeel.tortoise.core.question.AnswerSet
import io.github.lecheeel.tortoise.core.question.FillReceipt
import io.github.lecheeel.tortoise.core.question.QuestionProtocol
import io.github.lecheeel.tortoise.core.question.QuestionSet

/** Keeps the current host-page exchange readable by the app and its Xposed adapter. */
class QuestionBridgeStore(context: Context) {
    private val preferences: SharedPreferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun register(question: QuestionSet): Boolean {
        val current = snapshot()
        if (current.requestId == question.requestId && current.questionJson == QuestionProtocol.encode(question)) {
            return false
        }
        preferences.edit()
            .putString(KEY_REQUEST_ID, question.requestId)
            .putString(KEY_QUESTION_JSON, QuestionProtocol.encode(question))
            .putString(KEY_STATUS, STATUS_READY)
            .remove(KEY_ANSWER_JSON)
            .remove(KEY_RECEIPT_JSON)
            .remove(KEY_ERROR)
            .apply()
        return true
    }

    @Synchronized
    fun markProcessing(requestId: String) {
        if (preferences.getString(KEY_REQUEST_ID, null) != requestId) return
        preferences.edit()
            .putString(KEY_STATUS, STATUS_PROCESSING)
            .remove(KEY_ANSWER_JSON)
            .remove(KEY_RECEIPT_JSON)
            .remove(KEY_ERROR)
            .apply()
    }

    @Synchronized
    fun complete(requestId: String, answer: AnswerSet): Boolean {
        val current = snapshot()
        if (current.requestId != requestId || answer.requestId != requestId || current.questionJson.isBlank()) return false
        val questions = runCatching { QuestionProtocol.decodeQuestionSet(current.questionJson) }.getOrNull() ?: return false
        if (runCatching { QuestionProtocol.validateAnswerSet(answer, questions) }.isFailure) return false
        preferences.edit()
            .putString(KEY_ANSWER_JSON, QuestionProtocol.encode(answer))
            .putString(KEY_STATUS, STATUS_ANSWERED)
            .remove(KEY_RECEIPT_JSON)
            .remove(KEY_ERROR)
            .apply()
        return true
    }

    @Synchronized
    fun fail(requestId: String, reason: String) {
        if (preferences.getString(KEY_REQUEST_ID, null) != requestId) return
        preferences.edit()
            .putString(KEY_STATUS, STATUS_FAILED)
            .putString(KEY_ERROR, reason)
            .apply()
    }

    @Synchronized
    fun saveReceipt(requestId: String, receipt: FillReceipt): Boolean {
        val current = snapshot()
        if (current.requestId != requestId || receipt.requestId != requestId || current.answerJson.isBlank()) return false
        val answer = runCatching { QuestionProtocol.decodeAnswerSet(current.answerJson) }.getOrNull() ?: return false
        val answerIds = answer.answers.map { it.questionId }.toSet()
        val verifiedIds = receipt.verifiedQuestionIds.toSet()
        val failedIds = receipt.failures.map { it.questionId }.toSet()
        if (receipt.attempted != answer.answers.size ||
            receipt.appliedQuestionIds.any { it !in answerIds } ||
            receipt.failures.any { it.questionId !in answerIds } ||
            verifiedIds.intersect(failedIds).isNotEmpty() ||
            verifiedIds + failedIds != answerIds
        ) return false
        preferences.edit()
            .putString(KEY_RECEIPT_JSON, QuestionProtocol.encode(receipt))
            .putString(KEY_STATUS, STATUS_FILLED)
            .apply()
        return true
    }

    @Synchronized
    fun snapshot(): Snapshot = Snapshot(
        requestId = preferences.getString(KEY_REQUEST_ID, "") ?: "",
        questionJson = preferences.getString(KEY_QUESTION_JSON, "") ?: "",
        answerJson = preferences.getString(KEY_ANSWER_JSON, "") ?: "",
        receiptJson = preferences.getString(KEY_RECEIPT_JSON, "") ?: "",
        status = preferences.getString(KEY_STATUS, STATUS_IDLE) ?: STATUS_IDLE,
        error = preferences.getString(KEY_ERROR, "") ?: ""
    )

    @Synchronized
    fun clear() {
        preferences.edit().clear().apply()
    }

    data class Snapshot(
        val requestId: String,
        val questionJson: String,
        val answerJson: String,
        val receiptJson: String,
        val status: String,
        val error: String
    )

    companion object {
        const val STATUS_IDLE = "idle"
        const val STATUS_PENDING = "pending"
        const val STATUS_READY = "ready"
        const val STATUS_PROCESSING = "processing"
        const val STATUS_ANSWERED = "answered"
        const val STATUS_FILLED = "filled"
        const val STATUS_FAILED = "failed"

        private const val PREFERENCES_NAME = "question_bridge"
        private const val KEY_REQUEST_ID = "request_id"
        private const val KEY_QUESTION_JSON = "question_json"
        private const val KEY_ANSWER_JSON = "answer_json"
        private const val KEY_RECEIPT_JSON = "receipt_json"
        private const val KEY_STATUS = "status"
        private const val KEY_ERROR = "error"
    }
}
