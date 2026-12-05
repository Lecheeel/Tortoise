package io.github.lecheeel.tortoise.core.question

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class QuestionProtocolTest {
    @Test
    fun roundTripsStructuredQuestionsAndAnswers() {
        val questions = QuestionSet(
            requestId = "fixture-1",
            questions = listOf(
                QuestionItem(
                    id = "q1",
                    type = QuestionType.SINGLE_CHOICE,
                    stem = "Which option is correct?",
                    options = listOf(QuestionOption("A", "First"), QuestionOption("B", "Second"))
                ),
                QuestionItem("q2", QuestionType.FILL_IN_BLANK, "Name the process")
            )
        )
        val answers = AnswerSet("fixture-1", listOf(QuestionAnswer("q1", listOf("B"), 0.9)))

        assertEquals(questions, QuestionProtocol.decodeQuestionSet(QuestionProtocol.encode(questions)))
        assertEquals(answers, QuestionProtocol.decodeAnswerSet(QuestionProtocol.encode(answers)))
    }

    @Test
    fun rejectsDuplicateQuestionIds() {
        val json = """{"requestId":"fixture-2","questions":[{"id":"q","type":"SHORT_ANSWER","stem":"one"},{"id":"q","type":"SHORT_ANSWER","stem":"two"}]}"""

        assertThrows(IllegalArgumentException::class.java) {
            QuestionProtocol.decodeQuestionSet(json)
        }
    }

    @Test
    fun rejectsAnswersWithInvalidConfidence() {
        val answer = AnswerSet("fixture-3", listOf(QuestionAnswer("q1", listOf("yes"), 1.1)))

        assertThrows(IllegalArgumentException::class.java) {
            QuestionProtocol.validateAnswerSet(answer)
        }
    }

    @Test
    fun roundTripsPerQuestionFillOutcomes() {
        val receipt = FillReceipt(
            requestId = "fixture-4",
            attempted = 2,
            applied = 2,
            verified = 1,
            failures = listOf(FillFailure("q2", "readback_mismatch")),
            appliedQuestionIds = listOf("q1", "q2"),
            verifiedQuestionIds = listOf("q1")
        )

        assertEquals(receipt, QuestionProtocol.decodeReceipt(QuestionProtocol.encode(receipt)))
    }

    @Test
    fun rejectsReceiptCountsThatDoNotMatchQuestionIds() {
        val receipt = FillReceipt(
            requestId = "fixture-5",
            attempted = 1,
            applied = 1,
            verified = 1,
            appliedQuestionIds = listOf("q1"),
            verifiedQuestionIds = listOf("q2")
        )

        assertThrows(IllegalArgumentException::class.java) {
            QuestionProtocol.validateReceipt(receipt)
        }
    }
}
