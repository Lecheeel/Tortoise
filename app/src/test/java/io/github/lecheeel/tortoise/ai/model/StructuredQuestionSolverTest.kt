package io.github.lecheeel.tortoise.ai.model

import io.github.lecheeel.tortoise.core.question.QuestionItem
import io.github.lecheeel.tortoise.core.question.QuestionOption
import io.github.lecheeel.tortoise.core.question.QuestionSet
import io.github.lecheeel.tortoise.core.question.QuestionType
import io.github.lecheeel.tortoise.data.knowledge.KnowledgeBatch
import kotlinx.coroutines.flow.flowOf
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
    fun suppliesExtractsFromEveryKnowledgeBatchToTheSolver() = runBlocking {
        val requests = mutableListOf<String>()
        val gateway = ModelGateway(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val buffer = Buffer()
            requireNotNull(request.body).writeTo(buffer)
            requests.add(buffer.readUtf8())
            val answer = when (requests.size) {
                1 -> "Extract from notes.txt"
                2 -> "Extract from chapter.pdf"
                else -> """{"requestId":"fixture-test-1","answers":[{"questionId":"q1","values":["B"]},{"questionId":"q2","values":["Paris"]}]}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("""{"choices":[{"message":{"content":${Json.encodeToString(answer)}}}]}""".toResponseBody())
                .build()
        }.build())
        val model = ModelAccess(ProviderId.QWEN, "https://gateway.example/v1", "fixture-key", "qwen4-max")
        val attachments = flowOf(
            KnowledgeBatch("notes.txt\nReference text"),
            KnowledgeBatch("chapter.pdf · 1/1", listOf("data:image/jpeg;base64,AA=="))
        )

        val answer = StructuredQuestionSolver(gateway).solve(ModelPlan(model, null), questions, "Old notes", files = attachments)

        assertEquals(questions.requestId, answer.requestId)
        assertEquals(3, requests.size)
        assertTrue(requests[0].contains("Reference text"))
        assertTrue(requests[1].contains("data:image/jpeg;base64,AA=="))
        assertTrue(requests[2].contains("Extract from notes.txt"))
        assertTrue(requests[2].contains("Extract from chapter.pdf"))
        assertTrue(requests[2].contains("Old notes"))
    }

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
