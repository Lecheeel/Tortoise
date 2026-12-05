package io.github.lecheeel.tortoise.ui.settings

import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.databinding.FragmentVibrationSettingsBinding
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VibrationSettingsLayoutTest {

    @Test
    fun includedSectionsRetainTheirViewIds() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val themedContext = ContextThemeWrapper(instrumentation.targetContext, R.style.Theme_Tortoise)
            val binding = FragmentVibrationSettingsBinding.inflate(LayoutInflater.from(themedContext))

            assertEquals(R.id.layoutCaptureVibrationSection, binding.layoutCaptureVibrationSection.root.id)
            assertEquals(R.id.layoutAnswerVibrationSection, binding.layoutAnswerVibrationSection.root.id)
            assertEquals(R.id.layoutSuccessVibrationSection, binding.layoutSuccessVibrationSection.root.id)
        }
    }
}
