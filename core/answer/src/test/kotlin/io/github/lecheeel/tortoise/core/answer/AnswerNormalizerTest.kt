package io.github.lecheeel.tortoise.core.answer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerNormalizerTest {

    @Test
    fun `normalize keeps valid wrapped answer`() {
        val raw = """
            <|FINAL_ANSWER_START|>
            x = 2
            <|FINAL_ANSWER_END|>
        """.trimIndent()

        val normalized = AnswerNormalizer.normalize(raw)

        assertEquals("x = 2", normalized.answer)
        assertFalse(normalized.wasRepaired)
        assertTrue(normalized.validation.isValid)
    }

    @Test
    fun `normalize repairs text outside tags`() {
        val raw = """
            答案如下：
            <|FINAL_ANSWER_START|>
            x = 2
            <|FINAL_ANSWER_END|>
        """.trimIndent()

        val normalized = AnswerNormalizer.normalize(raw)

        assertEquals("x = 2", normalized.answer)
        assertTrue(normalized.wasRepaired)
        assertTrue(normalized.validation.isValid)
    }

    @Test
    fun `normalize removes markdown code fence`() {
        val raw = """
            ```markdown
            <|FINAL_ANSWER_START|>
            **x = 2**
            <|FINAL_ANSWER_END|>
            ```
        """.trimIndent()

        val normalized = AnswerNormalizer.normalize(raw)

        assertEquals("x = 2", normalized.answer)
        assertTrue(normalized.validation.isValid)
    }

    @Test
    fun `normalize converts latex to unicode`() {
        val raw = """
            <|FINAL_ANSWER_START|>
            ${'$'}x^2 \times 3 \leq 12${'$'}
            <|FINAL_ANSWER_END|>
        """.trimIndent()

        val normalized = AnswerNormalizer.normalize(raw)

        assertEquals("x² × 3 ≤ 12", normalized.answer)
        assertTrue(normalized.wasRepaired)
        assertTrue(normalized.validation.isValid)
    }

    @Test
    fun `normalize wraps answer when tags are absent`() {
        val raw = "答案如下：\n- x = 2"

        val normalized = AnswerNormalizer.normalize(raw)

        assertEquals("答案如下：\nx = 2", normalized.answer)
        assertTrue(normalized.wasRepaired)
        assertTrue(normalized.validation.isValid)
    }

    @Test
    fun `normalize handles incomplete start tag by recovering content`() {
        val raw = "<|FINAL_ANSWER_START|>\n# x^2 = 4"

        val normalized = AnswerNormalizer.normalize(raw)

        assertEquals("x² = 4", normalized.answer)
        assertTrue(normalized.wasRepaired)
        assertTrue(normalized.validation.isValid)
    }

    @Test
    fun `normalize preserves valid empty answer`() {
        val raw = """
            <|FINAL_ANSWER_START|>
            <|FINAL_ANSWER_END|>
        """.trimIndent()

        val normalized = AnswerNormalizer.normalize(raw)

        assertEquals("", normalized.answer)
        assertFalse(normalized.wasRepaired)
        assertTrue(normalized.validation.isValid)
    }
}
