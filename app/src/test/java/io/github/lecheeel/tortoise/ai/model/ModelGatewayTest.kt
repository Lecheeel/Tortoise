package io.github.lecheeel.tortoise.ai.model

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Collections

class ModelGatewayTest {
    @Test
    fun includesReferenceImagesAfterTheQuestionInBothApiFormats() {
        val question = "data:image/png;base64,AA=="
        val references = listOf("data:image/jpeg;base64,AQ==", "data:image/jpeg;base64,Ag==")
        for (responses in listOf(false, true)) {
            val payload = generationPayload("vision", "system", "question", question, responses, referenceImages = references)
                .toString()
            val images = listOf(question) + references
            assertTrue(images.map(payload::indexOf).zipWithNext().all { (first, second) -> first >= 0 && first < second })
        }
    }

    @Test
    fun thinkingDepthPreservesProviderDefaultsAndUsesSupportedRequestFields() {
        fun payload(provider: ProviderId, id: String, depth: ThinkingDepth) =
            generationPayload(id, "system", "question", null, provider == ProviderId.OPENAI, provider, depth)

        for (provider in ProviderId.entries) {
            val model = when (provider) {
                ProviderId.QWEN -> "qwen4-max"
                ProviderId.DEEPSEEK -> "deepseek-v4-pro"
                else -> "gpt-5.4"
            }
            val auto = payload(provider, model, ThinkingDepth.AUTO)
            assertTrue(auto.keys.none { it.contains("thinking") || it.contains("reasoning") })
        }

        val qwen = payload(ProviderId.QWEN, "qwen3.7-plus", ThinkingDepth.LOW).toString()
        assertTrue(qwen.contains("\"thinking_budget\":1000"))
        assertTrue(qwen.contains("\"enable_thinking\":true"))
        assertFalse(payload(ProviderId.QWEN, "qwen3.7-plus", ThinkingDepth.OFF).containsKey("enable_thinking"))
        assertTrue(payload(ProviderId.QWEN, "qwen4-max", ThinkingDepth.HIGH).toString().contains("\"reasoning_effort\":\"xhigh\""))
        assertFalse(payload(ProviderId.QWEN, "qwen4-max", ThinkingDepth.HIGH).containsKey("thinking_budget"))
        assertTrue(payload(ProviderId.DEEPSEEK, "deepseek-v4-flash", ThinkingDepth.OFF).toString().contains("\"type\":\"disabled\""))
        assertTrue(payload(ProviderId.OPENAI, "gpt-5.4", ThinkingDepth.OFF).toString().contains("\"effort\":\"none\""))
        assertTrue(payload(ProviderId.OPENAI, "o3", ThinkingDepth.OFF).toString().contains("\"effort\":\"low\""))
        assertFalse(payload(ProviderId.CUSTOM, "gpt-5.4", ThinkingDepth.HIGH).containsKey("reasoning"))
        assertEquals(ThinkingDepth.AUTO, ThinkingDepth.fromPreference(null))
    }

    @Test
    fun usesPublishedVisionCapabilitiesBeforeModelNameHeuristics() {
        val models = parseCatalog(ProviderId.DEEPSEEK, """
            {"data":[
                {"id":"deepseek-v4-pro","input_modalities":["text"],"output_modalities":["text"]},
                {"id":"deepseek-flash","name":"Flash","input_modalities":["text","image"]},
                {"id":"deepseek-future","input_modalities":["image"],"output_modalities":["text"]},
                {"id":"audio-generator","output_modalities":["audio"]}
            ]}
        """.trimIndent()).associateBy { it.id }
        assertEquals(3, models.size)
        assertEquals("Flash", models.getValue("deepseek-flash").name)
        assertTrue(models.getValue("deepseek-future").canFill(ModelRole.QUICK))
        assertFalse(models.getValue("deepseek-v4-pro").canFill(ModelRole.PRIMARY))
        assertTrue(models.getValue("deepseek-v4-pro").canFill(ModelRole.SECONDARY))
    }

    @Test
    fun sendsImagesInTheCorrectFormatAndOnlyReturnsVisibleText() {
        val chat = generationPayload("vision", "system", "question", "data:image/png;base64,AA", false).toString()
        val responses = generationPayload("vision", "system", "question", "data:image/png;base64,AA", true).toString()
        assertTrue(chat.contains("\"image_url\":{\"url\":\"data:image/png;base64,AA\"}"))
        assertTrue(responses.contains("\"store\":false"))
        assertTrue(responses.contains("\"type\":\"input_image\""))
        assertEquals("visible", parseAnswer("""{"output":[{"type":"reasoning","content":[]},{"type":"message","content":[{"type":"output_text","text":"visible"}]}]}""", true))
        assertEquals("visible", parseAnswer("""{"choices":[{"message":{"reasoning_content":"hidden","content":"visible"}}]}""", false))
        assertEquals("qwen visible", parseAnswer(
            """{"output":{"choices":[{"message":{"content":[{"type":"text","text":"qwen visible"}]}}]}}""",
            false
        ))
        assertEquals("nested visible", parseAnswer(
            """{"choices":[{"message":{"content":{"type":"text","content":"nested visible"}}}]}""",
            false
        ))
    }

    @Test
    fun fetchesModelsWithOnlyTheConfiguredAuthorizationAndDoesNotEchoServerErrors() = runBlocking {
        val gateway = ModelGateway(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("https://gateway.example/v1/models", request.url.toString())
            assertEquals("Bearer synthetic-test-key", request.header("Authorization"))
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(401).message("Unauthorized")
                .body("provider attempted to echo synthetic-test-key".toResponseBody()).build()
        }.build())
        val failure = runCatching { gateway.discover(ProviderId.CUSTOM, "https://gateway.example/v1/", "synthetic-test-key") }
            .exceptionOrNull() as ProviderException
        assertEquals(ProviderFailure.AUTHENTICATION, failure.kind)
        assertFalse(failure.toString().contains("synthetic-test-key"))
        for (url in listOf("http://gateway.example/v1", "https://user:pwd@gateway.example/v1", "https://gateway.example/v1?token=1")) {
            val rejected = runCatching { ModelGateway.normalizeAddress(url) }.exceptionOrNull() as ProviderException
            assertEquals(ProviderFailure.ADDRESS, rejected.kind)
        }
    }

    @Test
    fun stagesUseTheirOwnProviderAndOnlyTheFirstStageReceivesTheImage() = runBlocking {
        val requests = Collections.synchronizedList(mutableListOf<ObservedRequest>())
        val gateway = ModelGateway(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = Buffer()
            requireNotNull(request.body).writeTo(body)
            requests.add(ObservedRequest(request.url.encodedPath, request.header("Authorization"), body.readUtf8()))
            val payload = if (request.url.encodedPath == "/v1/responses") {
                """{"output":[{"type":"message","content":[{"type":"output_text","text":"question from image"}]}]}"""
            } else {
                """{"choices":[{"message":{"content":"final answer"}}]}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(payload.toResponseBody()).build()
        }.build())
        val screenshot = File.createTempFile("screen", ".png")
        try {
            screenshot.writeBytes(byteArrayOf(1, 2, 3))
            val vision = ModelAccess(ProviderId.OPENAI, "https://api.openai.com/v1", "test-key-a", "vision")
            val text = ModelAccess(ProviderId.DEEPSEEK, "https://api.deepseek.com", "test-key-b", "reasoner")
            val solver = ScreenshotSolver(gateway)
            assertEquals("final answer", solver.solve(ModelPlan(vision, text), screenshot, "supplied facts"))
            assertEquals(listOf("/v1/responses", "/chat/completions"), requests.map { it.path })
            assertEquals(listOf("Bearer test-key-a", "Bearer test-key-b"), requests.map { it.authorization })
            assertTrue(requests[0].body.contains("data:image/png;base64,"))
            assertFalse(requests[0].body.contains("supplied facts"))
            assertFalse(requests[1].body.contains("data:image"))
            assertTrue(requests[1].body.contains("question from image"))
            assertTrue(requests[1].body.contains("supplied facts"))
            requests.clear()
            assertEquals("question from image", solver.solve(ModelPlan(vision, null), screenshot, "supplied facts"))
            assertTrue(requests.single().body.contains("supplied facts"))
        } finally {
            screenshot.delete()
        }
    }

    private data class ObservedRequest(val path: String, val authorization: String?, val body: String)
}
