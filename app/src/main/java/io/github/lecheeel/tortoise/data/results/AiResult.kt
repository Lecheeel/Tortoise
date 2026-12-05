package io.github.lecheeel.tortoise.data.results

import kotlinx.serialization.Serializable

/**
 * Data class representing the result of an AI analysis.
 *
 * @property answer The extracted answer from the AI response
 * @property timestamp The Unix timestamp when the analysis was completed
 * @property triggerSource The source that triggered the screenshot (e.g., "volume_key")
 * @property screenshotPath The absolute path to the screenshot file
 */
@Serializable
data class AiResult(
    val answer: String,
    val timestamp: Long,
    val triggerSource: String,
    val screenshotPath: String,
    val structuredAnswerJson: String? = null,
    val structuredRequestId: String? = null,
    val fillReceiptJson: String? = null
)
