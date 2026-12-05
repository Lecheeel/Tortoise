package io.github.lecheeel.tortoise.core.answer

/**
 * Shared final-answer protocol used by prompts and response parsing.
 */
object AnswerProtocol {
    const val FINAL_START = "<|FINAL_ANSWER_START|>"
    const val FINAL_END = "<|FINAL_ANSWER_END|>"

    val EMPTY_WRAPPED_ANSWER: String = wrap("")

    fun wrap(answer: String): String {
        return buildString {
            appendLine(FINAL_START)
            appendLine(answer.trim())
            append(FINAL_END)
        }
    }
}
