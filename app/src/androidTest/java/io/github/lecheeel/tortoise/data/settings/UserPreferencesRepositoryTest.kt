package io.github.lecheeel.tortoise.data.settings

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.lecheeel.tortoise.ai.model.SolveModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class UserPreferencesRepositoryTest {

    @Test
    fun readsLegacyValuesAndKeepsActiveRepositoriesInSync() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val testFile = "user_preferences_test_${UUID.randomUUID()}"
        val isolatedContext = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
                assertEquals("user_preferences", name)
                return super.getSharedPreferences(testFile, mode)
            }
        }
        val stored = context.getSharedPreferences(testFile, Context.MODE_PRIVATE)
        stored.edit()
            .putString("vision_model", "qwen3-vl-flash")
            .putString("volume_down_click_action", "invalid")
            .putLong("volume_long_press_threshold_ms", 50L)
            .putString("knowledge_base", "previous notes")
            .apply()

        val writer = UserPreferencesRepository(isolatedContext)
        val reader = UserPreferencesRepository(isolatedContext)
        try {
            val initial = reader.preferences.value
            assertEquals(VolumeInputMode.ROOT, initial.volumeInputMode)
            assertEquals("qwen3.6-flash", initial.visionModel)
            assertEquals(VolumeShortcutAction.NONE, initial.volumeDownClickAction)
            assertEquals(300L, initial.volumeLongPressThresholdMs)
            assertEquals("previous notes", initial.knowledgeBase)
            assertEquals(SolveModel.PRIMARY, initial.solveModel)
            assertEquals(true, initial.secondaryModelEnabled)

            instrumentation.runOnMainSync {
                writer.setVisionModel("qwen3.5-plus")
                writer.setVolumeLongPressThresholdMs(2000L)
                writer.setVolumeInputMode(VolumeInputMode.AUTO)
                writer.setKnowledgeBase("  ")
                writer.setSolveModel(SolveModel.QUICK)
                writer.setSecondaryModelEnabled(false)
            }

            assertEquals(writer.preferences.value, reader.preferences.value)
            assertEquals("qwen3.7-plus", stored.getString("vision_model", null))
            assertEquals(1500L, stored.getLong("volume_long_press_threshold_ms", 0L))
            assertEquals(VolumeInputMode.AUTO, reader.preferences.value.volumeInputMode)
            assertEquals("AUTO", stored.getString("volume_input_mode", null))
            assertNull(stored.getString("knowledge_base", null))
            assertNull(reader.preferences.value.knowledgeBase)
            assertEquals(SolveModel.QUICK, reader.preferences.value.solveModel)
            assertEquals(false, reader.preferences.value.secondaryModelEnabled)
            val restored = UserPreferencesRepository(isolatedContext)
            try {
                assertEquals(reader.preferences.value, restored.preferences.value)
            } finally {
                restored.cleanup()
            }
        } finally {
            reader.cleanup()
            writer.cleanup()
            context.deleteSharedPreferences(testFile)
        }
    }
}
