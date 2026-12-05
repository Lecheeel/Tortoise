package io.github.lecheeel.tortoise.core.answer

data class NormalizedAnswer(
    val answer: String,
    val wrapped: String,
    val wasRepaired: Boolean,
    val validation: AnswerValidationResult
)

/**
 * Stable normalization pipeline for model responses.
 */
object AnswerNormalizer {

    fun normalize(raw: String): NormalizedAnswer {
        val strictAnswer = AnswerExtractor.extractAnswer(raw)
        val strictValidation = AnswerValidator.validateWrapped(raw)

        if (strictAnswer != null && strictValidation.isValid) {
            return NormalizedAnswer(
                answer = strictAnswer,
                wrapped = AnswerProtocol.wrap(strictAnswer),
                wasRepaired = false,
                validation = strictValidation
            )
        }

        val candidate = strictAnswer ?: recoverCandidate(raw)
        val cleaned = removeProtocolTags(AnswerCleaner.clean(candidate)).trim()
        val wrapped = AnswerProtocol.wrap(cleaned)
        val repairedValidation = AnswerValidator.validateWrapped(wrapped)

        return NormalizedAnswer(
            answer = cleaned,
            wrapped = wrapped,
            wasRepaired = true,
            validation = repairedValidation
        )
    }

    private fun recoverCandidate(raw: String): String {
        val trimmed = raw.trim()
        val startIndex = trimmed.indexOf(AnswerProtocol.FINAL_START)
        val endIndex = trimmed.indexOf(AnswerProtocol.FINAL_END)

        if (startIndex >= 0 && endIndex > startIndex) {
            return trimmed.substring(startIndex + AnswerProtocol.FINAL_START.length, endIndex)
        }

        if (startIndex >= 0) {
            return trimmed.substring(startIndex + AnswerProtocol.FINAL_START.length)
        }

        if (endIndex >= 0) {
            return trimmed.substring(0, endIndex)
        }

        return trimmed
    }

    private fun removeProtocolTags(input: String): String {
        return input
            .replace(AnswerProtocol.FINAL_START, "")
            .replace(AnswerProtocol.FINAL_END, "")
            .replace("{{<ANS>}}", "")
            .replace("{{</ANS>}}", "")
            .replace("{{<ANS>>", "")
            .trim()
    }
}
