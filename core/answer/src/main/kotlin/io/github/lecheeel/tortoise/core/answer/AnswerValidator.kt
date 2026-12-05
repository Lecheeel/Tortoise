package io.github.lecheeel.tortoise.core.answer

data class AnswerValidationResult(
    val isValid: Boolean,
    val issues: List<AnswerValidationIssue>
)

enum class AnswerValidationIssue {
    MISSING_START_TAG,
    MISSING_END_TAG,
    TAGS_NOT_ON_OWN_LINES,
    TEXT_OUTSIDE_TAGS,
    NESTED_TAGS,
    MULTIPLE_TAG_PAIRS,
    MARKDOWN_POLLUTION,
    LATEX_POLLUTION,
    CODE_BLOCK_POLLUTION,
    DAMAGED_TAG
}

internal object AnswerValidator {

    private val latexPatterns = listOf(
        Regex("""\\[a-zA-Z]+"""),
        Regex("""(?s)\$\$.*?\$\$"""),
        Regex("""(?s)\$[^$\n]+\$"""),
        Regex("""(?s)\\\(.*?\\\)"""),
        Regex("""(?s)\\\[.*?\\\]""")
    )

    private val markdownPatterns = listOf(
        Regex("""(?m)^\s{0,3}#{1,6}\s+"""),
        Regex("""(?m)^\s{0,3}>\s?"""),
        Regex("""(?m)^\s*[-*+]\s+"""),
        Regex("""(?m)^\s*\d+[.)]\s+"""),
        Regex("""\*\*.*?\*\*"""),
        Regex("""__.*?__"""),
        Regex("""\[([^]]+)]\([^)]+\)"""),
        Regex("""(?m)^\s*\|.*\|\s*$""")
    )

    fun validateWrapped(content: String): AnswerValidationResult {
        val issues = mutableListOf<AnswerValidationIssue>()
        val trimmed = content.trim()
        val startCount = countOccurrences(trimmed, AnswerProtocol.FINAL_START)
        val endCount = countOccurrences(trimmed, AnswerProtocol.FINAL_END)

        if (startCount == 0) issues += AnswerValidationIssue.MISSING_START_TAG
        if (endCount == 0) issues += AnswerValidationIssue.MISSING_END_TAG
        if (startCount > 1 || endCount > 1) issues += AnswerValidationIssue.MULTIPLE_TAG_PAIRS
        if (hasDamagedTag(trimmed)) issues += AnswerValidationIssue.DAMAGED_TAG

        val startIndex = trimmed.indexOf(AnswerProtocol.FINAL_START)
        val endIndex = trimmed.indexOf(AnswerProtocol.FINAL_END)
        if (startIndex >= 0 && endIndex >= 0 && startIndex < endIndex) {
            val before = trimmed.substring(0, startIndex).trim()
            val after = trimmed.substring(endIndex + AnswerProtocol.FINAL_END.length).trim()
            if (before.isNotEmpty() || after.isNotEmpty()) {
                issues += AnswerValidationIssue.TEXT_OUTSIDE_TAGS
            }
            if (!tagsAreOnOwnLines(trimmed, startIndex, endIndex)) {
                issues += AnswerValidationIssue.TAGS_NOT_ON_OWN_LINES
            }
            val answer = trimmed.substring(startIndex + AnswerProtocol.FINAL_START.length, endIndex)
            if (answer.contains(AnswerProtocol.FINAL_START) || answer.contains(AnswerProtocol.FINAL_END)) {
                issues += AnswerValidationIssue.NESTED_TAGS
            }
            addContentIssues(answer, issues)
        }

        return AnswerValidationResult(issues.isEmpty(), issues.distinct())
    }

    fun validateAnswerContent(answer: String): AnswerValidationResult {
        val issues = mutableListOf<AnswerValidationIssue>()
        if (answer.contains(AnswerProtocol.FINAL_START) || answer.contains(AnswerProtocol.FINAL_END)) {
            issues += AnswerValidationIssue.NESTED_TAGS
        }
        addContentIssues(answer, issues)
        return AnswerValidationResult(issues.isEmpty(), issues.distinct())
    }

    private fun addContentIssues(content: String, issues: MutableList<AnswerValidationIssue>) {
        if (content.contains("```")) issues += AnswerValidationIssue.CODE_BLOCK_POLLUTION
        if (markdownPatterns.any { it.containsMatchIn(content) }) {
            issues += AnswerValidationIssue.MARKDOWN_POLLUTION
        }
        if (latexPatterns.any { it.containsMatchIn(content) }) {
            issues += AnswerValidationIssue.LATEX_POLLUTION
        }
    }

    private fun tagsAreOnOwnLines(content: String, startIndex: Int, endIndex: Int): Boolean {
        return tagIsOnOwnLine(content, startIndex, AnswerProtocol.FINAL_START.length) &&
            tagIsOnOwnLine(content, endIndex, AnswerProtocol.FINAL_END.length)
    }

    private fun tagIsOnOwnLine(content: String, index: Int, length: Int): Boolean {
        val beforeLine = content.substring(content.lastIndexOf('\n', index - 1).let { it + 1 }, index)
        val lineEnd = content.indexOf('\n', index + length).let { if (it == -1) content.length else it }
        val afterLine = content.substring(index + length, lineEnd)
        return beforeLine.isBlank() && afterLine.isBlank()
    }

    private fun countOccurrences(text: String, token: String): Int {
        var count = 0
        var index = text.indexOf(token)
        while (index >= 0) {
            count++
            index = text.indexOf(token, index + token.length)
        }
        return count
    }

    private fun hasDamagedTag(text: String): Boolean {
        val compact = text.replace(" ", "")
        return ("FINAL_ANSWER_START" in compact && AnswerProtocol.FINAL_START !in text) ||
            ("FINAL_ANSWER_END" in compact && AnswerProtocol.FINAL_END !in text) ||
            ("<|FINAL" in compact && AnswerProtocol.FINAL_START !in text && AnswerProtocol.FINAL_END !in text)
    }
}
