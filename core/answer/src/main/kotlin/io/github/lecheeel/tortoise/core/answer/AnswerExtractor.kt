package io.github.lecheeel.tortoise.core.answer

/**
 * Strict extractor for the final-answer protocol.
 *
 * Returns null when the required complete tag pair is absent or incomplete.
 * Empty tagged answers are valid and return an empty string.
 */
internal object AnswerExtractor {

    private val answerRegex = Regex(
        Regex.escape(AnswerProtocol.FINAL_START) +
            """\s*([\s\S]*?)\s*""" +
            Regex.escape(AnswerProtocol.FINAL_END)
    )

    fun extractAnswer(content: String): String? {
        return answerRegex.find(content)?.groupValues?.getOrNull(1)?.trim()
    }
}
