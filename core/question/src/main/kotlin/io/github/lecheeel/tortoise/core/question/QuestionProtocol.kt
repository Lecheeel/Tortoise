package io.github.lecheeel.tortoise.core.question

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class QuestionSet(
    val requestId: String,
    val title: String = "",
    val questions: List<QuestionItem>
)

@Serializable
data class QuestionItem(
    val id: String,
    val type: QuestionType,
    val stem: String,
    val options: List<QuestionOption> = emptyList()
)

@Serializable
data class QuestionOption(val id: String, val text: String)

@Serializable
enum class QuestionType {
    SINGLE_CHOICE,
    MULTIPLE_CHOICE,
    TRUE_FALSE,
    FILL_IN_BLANK,
    SHORT_ANSWER
}

@Serializable
data class AnswerSet(val requestId: String, val answers: List<QuestionAnswer>)

@Serializable
data class QuestionAnswer(
    val questionId: String,
    val values: List<String>,
    val confidence: Double? = null
)

@Serializable
data class FillFailure(val questionId: String, val reason: String)

@Serializable
data class FillReceipt(
    val requestId: String,
    val attempted: Int,
    val applied: Int,
    val verified: Int,
    val failures: List<FillFailure> = emptyList(),
    val appliedQuestionIds: List<String> = emptyList(),
    val verifiedQuestionIds: List<String> = emptyList()
)

object QuestionProtocol {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encode(questions: QuestionSet): String = json.encodeToString(questions)

    fun decodeQuestionSet(value: String): QuestionSet =
        decodeAndValidate(value, { json.decodeFromString<QuestionSet>(it) }, ::validateQuestionSet)

    fun encode(answers: AnswerSet): String = json.encodeToString(answers)

    fun decodeAnswerSet(value: String): AnswerSet =
        decodeAndValidate(value, { json.decodeFromString<AnswerSet>(it) }, ::validateAnswerSet)

    fun encode(receipt: FillReceipt): String = json.encodeToString(receipt)

    fun decodeReceipt(value: String): FillReceipt =
        decodeAndValidate(value, { json.decodeFromString<FillReceipt>(it) }, ::validateReceipt)

    fun validateAnswerSet(answers: AnswerSet) {
        require(answers.requestId.isNotBlank()) { "requestId is required" }
        require(answers.answers.isNotEmpty()) { "answers must not be empty" }
        require(answers.answers.all { it.questionId.isNotBlank() && it.values.isNotEmpty() }) {
            "each answer requires an id and at least one value"
        }
        require(answers.answers.map { it.questionId }.distinct().size == answers.answers.size) {
            "answer question ids must be unique"
        }
        require(answers.answers.all { it.confidence == null || it.confidence in 0.0..1.0 }) {
            "confidence must be between 0 and 1"
        }
    }

    fun validateAnswerSet(answers: AnswerSet, questions: QuestionSet) {
        validateQuestionSet(questions)
        validateAnswerSet(answers)
        require(answers.requestId == questions.requestId) { "answer requestId does not match the question" }
        val questionById = questions.questions.associateBy { it.id }
        require(answers.answers.map { it.questionId }.toSet() == questionById.keys) {
            "answers must match all question ids"
        }
        answers.answers.forEach { answer ->
            require(answer.values.distinct().size == answer.values.size) { "answer values must be unique" }
            val question = questionById.getValue(answer.questionId)
            when (question.type) {
                QuestionType.SINGLE_CHOICE -> require(
                    answer.values.size == 1 && answer.values.all { value -> question.options.any { it.id == value } }
                ) { "single-choice answer must select one available option" }
                QuestionType.MULTIPLE_CHOICE -> require(
                    answer.values.all { value -> question.options.any { it.id == value } }
                ) { "multiple-choice answer contains an unknown option" }
                QuestionType.TRUE_FALSE -> require(
                    answer.values.size == 1 && answer.values.single() in setOf("true", "false")
                ) { "true-false answer must be true or false" }
                QuestionType.FILL_IN_BLANK, QuestionType.SHORT_ANSWER -> require(answer.values.none(String::isBlank)) {
                    "text answer must not be blank"
                }
            }
        }
    }

    fun validateReceipt(receipt: FillReceipt) {
        require(receipt.requestId.isNotBlank()) { "requestId is required" }
        require(receipt.attempted >= 0 && receipt.applied in 0..receipt.attempted) {
            "receipt counts are inconsistent"
        }
        require(receipt.verified in 0..receipt.applied) { "verified cannot exceed applied" }
        require(receipt.appliedQuestionIds.distinct().size == receipt.appliedQuestionIds.size) {
            "applied question ids must be unique"
        }
        require(receipt.verifiedQuestionIds.distinct().size == receipt.verifiedQuestionIds.size) {
            "verified question ids must be unique"
        }
        require(receipt.applied == receipt.appliedQuestionIds.size && receipt.verified == receipt.verifiedQuestionIds.size) {
            "receipt counts must match their question ids"
        }
        require(receipt.verifiedQuestionIds.all { it in receipt.appliedQuestionIds }) {
            "verified question ids must have been applied"
        }
        require(receipt.failures.map { it.questionId }.distinct().size == receipt.failures.size) {
            "failure question ids must be unique"
        }
        require(receipt.failures.all { it.questionId.isNotBlank() && it.reason.isNotBlank() }) {
            "each failure requires a question id and reason"
        }
    }

    private fun validateQuestionSet(questions: QuestionSet) {
        require(questions.requestId.isNotBlank()) { "requestId is required" }
        require(questions.questions.isNotEmpty()) { "questions must not be empty" }
        require(questions.questions.all { it.id.isNotBlank() && it.stem.isNotBlank() }) {
            "each question requires an id and a stem"
        }
        require(questions.questions.map { it.id }.distinct().size == questions.questions.size) {
            "question ids must be unique"
        }
        questions.questions.forEach { question ->
            if (question.type == QuestionType.SINGLE_CHOICE || question.type == QuestionType.MULTIPLE_CHOICE) {
                require(question.options.size >= 2) { "choice questions require at least two options" }
                require(question.options.all { it.id.isNotBlank() && it.text.isNotBlank() }) {
                    "each option requires an id and text"
                }
                require(question.options.map { it.id }.distinct().size == question.options.size) {
                    "option ids must be unique per question"
                }
            }
        }
    }

    private fun <T> decodeAndValidate(value: String, decode: (String) -> T, validate: (T) -> Unit): T {
        val decoded = try {
            decode(value)
        } catch (error: SerializationException) {
            throw IllegalArgumentException("invalid question protocol JSON", error)
        }
        validate(decoded)
        return decoded
    }
}
