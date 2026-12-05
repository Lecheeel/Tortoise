package io.github.lecheeel.tortoise.ai.model

import io.github.lecheeel.tortoise.core.question.QuestionItem
import io.github.lecheeel.tortoise.core.question.QuestionOption
import io.github.lecheeel.tortoise.core.question.QuestionSet
import io.github.lecheeel.tortoise.core.question.QuestionType
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredQuestionSolverTest {
    private val questions = QuestionSet(
        requestId = "fixture-test-1",
        questions = listOf(
            QuestionItem(
                id = "q1",
                type = QuestionType.SINGLE_CHOICE,
                stem = "What is 5 + 7?",
                options = listOf(QuestionOption("A", "10"), QuestionOption("B", "12"))
            ),
            QuestionItem("q2", QuestionType.FILL_IN_BLANK, "The capital of France")
        )
    )

    @Test
    fun solvesStructuredQuestionsWithoutSendingAnImage() = runBlocking {
        var requestBody = ""
        val responseJson = """{"requestId":"fixture-test-1","answers":[{"questionId":"q1","values":["B"]},{"questionId":"q2","values":["Paris"]}]}"""
        val gateway = ModelGateway(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = Buffer()
            requireNotNull(request.body).writeTo(body)
            requestBody = body.readUtf8()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("""{"choices":[{"message":{"content":${Json.encodeToString(responseJson)}}}]}""".toResponseBody())
                .build()
        }.build())
        val model = ModelAccess(ProviderId.DEEPSEEK, "https://api.deepseek.com", "synthetic-test-key", "reasoner")

        val answer = StructuredQuestionSolver(gateway).solve(ModelPlan(model, null), questions, null)

        assertEquals(questions.requestId, answer.requestId)
        assertEquals(listOf("B"), answer.answers.first { it.questionId == "q1" }.values)
        assertFalse(requestBody.contains("image_url"))
        assertFalse(requestBody.contains("data:image"))
        assertTrue(requestBody.contains("What is 5 + 7?"))
    }

    @Test
    fun rejectsChoiceIdsThatAreNotPresentInTheQuestion() = runBlocking {
        val responseJson = """{"requestId":"fixture-test-1","answers":[{"questionId":"q1","values":["Z"]},{"questionId":"q2","values":["Paris"]}]}"""
        val gateway = ModelGateway(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("""{"choices":[{"message":{"content":${Json.encodeToString(responseJson)}}}]}""".toResponseBody())
                .build()
        }.build())
        val model = ModelAccess(ProviderId.DEEPSEEK, "https://api.deepseek.com", "synthetic-test-key", "reasoner")

        val error = runCatching { StructuredQuestionSolver(gateway).solve(ModelPlan(model, null), questions, null) }
            .exceptionOrNull() as ProviderException

        assertEquals(ProviderFailure.RESPONSE, error.kind)
    }
}
