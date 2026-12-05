package io.github.lecheeel.tortoise.core.answer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerValidatorTest {

    @Test
    fun `validateWrapped accepts strict wrapped content`() {
        val content = """
            <|FINAL_ANSWER_START|>
            x = 2
            <|FINAL_ANSWER_END|>
        """.trimIndent()

        assertTrue(AnswerValidator.validateWrapped(content).isValid)
    }

    @Test
    fun `validateWrapped rejects text outside tags`() {
        val content = """
            答案如下：
            <|FINAL_ANSWER_START|>
            x = 2
            <|FINAL_ANSWER_END|>
        """.trimIndent()

        assertFalse(AnswerValidator.validateWrapped(content).isValid)
    }

    @Test
    fun `validateWrapped rejects inline tags`() {
        val content = "<|FINAL_ANSWER_START|>x = 2<|FINAL_ANSWER_END|>"

        assertFalse(AnswerValidator.validateWrapped(content).isValid)
    }

    @Test
    fun `validateWrapped rejects markdown and latex pollution`() {
        val content = """
            <|FINAL_ANSWER_START|>
            **${'$'}x^2${'$'}**
            <|FINAL_ANSWER_END|>
        """.trimIndent()

        assertFalse(AnswerValidator.validateWrapped(content).isValid)
    }

    @Test
    fun `validateWrapped rejects nested tags`() {
        val content = """
            <|FINAL_ANSWER_START|>
            <|FINAL_ANSWER_START|>
            x = 2
            <|FINAL_ANSWER_END|>
            <|FINAL_ANSWER_END|>
        """.trimIndent()

        assertFalse(AnswerValidator.validateWrapped(content).isValid)
    }
}
