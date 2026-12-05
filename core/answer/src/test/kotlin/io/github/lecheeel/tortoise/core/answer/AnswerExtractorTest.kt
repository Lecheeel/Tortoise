package io.github.lecheeel.tortoise.core.answer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnswerExtractorTest {

    @Test
    fun `extractAnswer extracts multiline unicode content`() {
        val content = """
            <|FINAL_ANSWER_START|>
            解：x² = 4
            x = 2 或 x = -2
            <|FINAL_ANSWER_END|>
        """.trimIndent()

        val result = AnswerExtractor.extractAnswer(content)

        assertEquals("解：x² = 4\nx = 2 或 x = -2", result)
    }

    @Test
    fun `extractAnswer trims whitespace around answer`() {
        val content = """
            <|FINAL_ANSWER_START|>

                x = 2

            <|FINAL_ANSWER_END|>
        """.trimIndent()

        val result = AnswerExtractor.extractAnswer(content)

        assertEquals("x = 2", result)
    }

    @Test
    fun `extractAnswer returns empty string for valid empty answer`() {
        val content = """
            <|FINAL_ANSWER_START|>
            <|FINAL_ANSWER_END|>
        """.trimIndent()

        val result = AnswerExtractor.extractAnswer(content)

        assertEquals("", result)
    }

    @Test
    fun `extractAnswer returns null when start tag is missing`() {
        val result = AnswerExtractor.extractAnswer("x = 2\n<|FINAL_ANSWER_END|>")

        assertNull(result)
    }

    @Test
    fun `extractAnswer returns null when end tag is missing`() {
        val result = AnswerExtractor.extractAnswer("<|FINAL_ANSWER_START|>\nx = 2")

        assertNull(result)
    }

    @Test
    fun `extractAnswer uses non greedy first complete pair`() {
        val content = """
            <|FINAL_ANSWER_START|>
            first
            <|FINAL_ANSWER_END|>
            <|FINAL_ANSWER_START|>
            second
            <|FINAL_ANSWER_END|>
        """.trimIndent()

        val result = AnswerExtractor.extractAnswer(content)

        assertEquals("first", result)
    }
}
