package io.github.lecheeel.tortoise.ui.models

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.model.ModelGateway
import io.github.lecheeel.tortoise.ai.model.ModelReference
import io.github.lecheeel.tortoise.ai.model.ModelRole
import io.github.lecheeel.tortoise.ai.model.ModelSettingsRepository
import io.github.lecheeel.tortoise.ai.model.ProviderId
import io.github.lecheeel.tortoise.ai.model.SolveModel
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.ui.design.TortoiseTheme
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.security.KeyStore
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

class ModelsScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun savesUserKeyFetchesModelsAndAssignsRoles() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val name = "model-ui-test-${UUID.randomUUID()}"
        val token = "fixture-key-${UUID.randomUUID()}"
        val repository = ModelSettingsRepository(app, name)
        val calls = AtomicInteger()
        val gateway = ModelGateway(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            check(request.url.toString() == "https://gateway.example/v1/models")
            check(request.header("Authorization") == "Bearer $token")
            val firstAttempt = calls.incrementAndGet() == 1
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(if (firstAttempt) 404 else 200).message(if (firstAttempt) "Not Found" else "OK")
                .body((if (firstAttempt) "{}" else
                    """{"data":[{"id":"fixture-vision","input_modalities":["image","text"]},{"id":"fixture-text","input_modalities":["text"]}]}""").toResponseBody())
                .build()
        }.build())
        val viewModel = ModelSettingsViewModel(app, repository, gateway)
        var provider by mutableStateOf<ProviderId?>(null)
        var preferences by mutableStateOf(UserPreferences())
        try {
            compose.setContent {
                TortoiseTheme {
                    ModelsScreen(
                        viewModel, preferences, provider, {},
                        { preferences = preferences.copy(solveModel = it) },
                        { preferences = preferences.copy(secondaryModelEnabled = it) }
                    ) { provider = it }
                }
            }
            compose.onNodeWithText(app.getString(R.string.models_solve_with_primary)).performScrollTo().assertIsSelected()
            val useQuick = compose.onNodeWithText(app.getString(R.string.models_solve_with_quick))
            useQuick.performClick()
            useQuick.assertIsSelected()
            val enableSecond = compose.onNodeWithContentDescription(app.getString(R.string.models_secondary_enabled))
            enableSecond.performScrollTo().assertIsOff().performClick()
            enableSecond.assertIsOn()
            assertEquals(SolveModel.QUICK, preferences.solveModel)
            assertTrue(preferences.secondaryModelEnabled)

            compose.onNodeWithText(app.getString(R.string.models_provider_custom)).performScrollTo().performClick()
            compose.onNodeWithText(app.getString(R.string.models_configure_connection)).performClick()
            compose.onNode(hasSetTextAction() and hasText(app.getString(R.string.models_endpoint)))
                .performTextInput("https://gateway.example/v1")
            compose.onNode(hasSetTextAction() and hasText(app.getString(R.string.models_api_key))).performTextInput(token)
            compose.onNodeWithText(app.getString(R.string.models_connect)).performScrollTo().performClick()
            compose.waitUntil(10_000) {
                viewModel.operations.value[ProviderId.CUSTOM] is ProviderOperation.Failed
            }
            compose.onNodeWithText(app.getString(R.string.models_save_without_catalog)).performScrollTo().performClick()
            compose.waitUntil(10_000) { repository.state.value.providers.containsKey(ProviderId.CUSTOM) }
            assertFalse(repository.state.value.providers.getValue(ProviderId.CUSTOM).catalogVerified)
            compose.onNodeWithText(app.getString(R.string.models_add_manual)).performScrollTo().performClick()
            compose.onNode(hasSetTextAction() and hasText(app.getString(R.string.models_model_id))).performTextInput("fallback-model")
            compose.onNodeWithText(app.getString(R.string.models_vision_yes)).performClick()
            compose.onNodeWithText(app.getString(R.string.models_add_model_action)).performClick()
            compose.waitUntil(10_000) { repository.state.value.providers.getValue(ProviderId.CUSTOM).models.any { it.manual } }
            compose.onNodeWithText(app.getString(R.string.models_refresh)).performScrollTo().performClick()
            compose.waitUntil(10_000) { repository.state.value.providers.getValue(ProviderId.CUSTOM).catalogVerified }
            assertEquals(3, repository.state.value.providers.getValue(ProviderId.CUSTOM).models.size)
            compose.onNodeWithText("fixture-text").assertDoesNotExist()
            compose.onNodeWithText(app.getString(R.string.models_only_vision)).performScrollTo().performClick()
            compose.onNodeWithText("fixture-text").performClick()
            compose.onNodeWithText(app.getString(R.string.models_primary)).assertIsNotEnabled()
            compose.onNodeWithText(app.getString(R.string.models_secondary)).performClick()
            compose.waitUntil(10_000) { repository.state.value.selections[ModelRole.SECONDARY]?.modelId == "fixture-text" }
            compose.runOnIdle { provider = null }
            for ((role, resource, id) in listOf(
                Triple(ModelRole.PRIMARY, R.string.models_primary, "fixture-vision"),
                Triple(ModelRole.SECONDARY, R.string.models_secondary, "fixture-vision"),
                Triple(ModelRole.QUICK, R.string.models_quick, "fixture-vision")
            )) {
                compose.onNodeWithText(app.getString(resource)).performScrollTo().performClick()
                compose.onNodeWithText("fixture-text").assertDoesNotExist()
                compose.onNodeWithText(id).performClick()
                compose.waitUntil(10_000) { repository.state.value.selections[role]?.modelId == id }
            }
            compose.runOnIdle { provider = ProviderId.CUSTOM }
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("fixture-vision"))
            val row = compose.onNodeWithText("fixture-vision").fetchSemanticsNode().boundsInRoot
            val capability = compose.onAllNodesWithText(app.getString(R.string.models_vision_yes), useUnmergedTree = true)
                .fetchSemanticsNodes().single { row.contains(it.boundsInRoot.center) }.boundsInRoot
            val labels = listOf(R.string.models_primary, R.string.models_secondary, R.string.models_quick).map { resource ->
                compose.onNodeWithText(app.getString(resource), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            }
            assertTrue(labels.all { it.top >= capability.bottom && row.contains(it.center) })
            for ((index, label) in labels.withIndex()) {
                assertTrue(labels.drop(index + 1).none { it.overlaps(label) })
            }
            val file = File(app.noBackupFilesDir, "$name.bin")
            assertFalse(file.readBytes().decodeToString().contains(token))
            val restored = ModelSettingsRepository(app, name)
            assertEquals(token, restored.accessForRefresh(ProviderId.CUSTOM)?.key)
            restored.select(ModelRole.QUICK, ModelReference(ProviderId.CUSTOM, "fallback-model"))
            restored.select(ModelRole.SECONDARY, ModelReference(ProviderId.CUSTOM, "fixture-text"))
            val defaults = UserPreferences()
            val mainPlan = requireNotNull(restored.plan(defaults, quickShortcut = false))
            assertEquals("fixture-vision", mainPlan.first.modelId)
            assertEquals(null, mainPlan.second)
            val quickPlan = requireNotNull(restored.plan(defaults.copy(solveModel = SolveModel.QUICK), quickShortcut = false))
            assertEquals("fallback-model", quickPlan.first.modelId)
            assertEquals(null, quickPlan.second)
            val quickWithSecond = requireNotNull(restored.plan(preferences, quickShortcut = false))
            assertEquals("fallback-model", quickWithSecond.first.modelId)
            assertEquals("fixture-text", quickWithSecond.second?.modelId)
            val shortcutPlan = requireNotNull(restored.plan(defaults.copy(secondaryModelEnabled = true), quickShortcut = true))
            assertEquals("fallback-model", shortcutPlan.first.modelId)
            assertEquals(null, shortcutPlan.second)
            restored.select(ModelRole.SECONDARY, null)
            assertEquals(null, requireNotNull(restored.plan(preferences, quickShortcut = false)).second)
            restored.select(ModelRole.QUICK, null)
            assertEquals(null, restored.plan(preferences, quickShortcut = false))
            restored.removeProvider(ProviderId.CUSTOM)
            assertEquals(null, restored.plan(defaults, quickShortcut = false))
        } finally {
            File(app.noBackupFilesDir, "$name.bin").delete()
            KeyStore.getInstance("AndroidKeyStore").apply {
                load(null)
                deleteEntry("tortoise.$name.v1")
            }
        }
    }
}
