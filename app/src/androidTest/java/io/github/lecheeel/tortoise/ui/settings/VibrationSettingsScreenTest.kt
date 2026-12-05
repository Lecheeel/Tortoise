package io.github.lecheeel.tortoise.ui.settings

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.ui.AppPage
import io.github.lecheeel.tortoise.ui.design.TortoiseTheme
import org.junit.Rule
import org.junit.Test

class VibrationSettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun displaysCaptureSuccessAndAnswerControls() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = SettingsViewModel(app)
        compose.setContent { TortoiseTheme { SettingsDetailScreen(AppPage.VIBRATION, viewModel, UserPreferences()) } }
        for (button in listOf(R.string.button_test_capture_vibration, R.string.button_test_success_vibration,
            R.string.button_test_answer_vibration)) {
            compose.onNodeWithText(app.getString(button)).performScrollTo().assertIsDisplayed()
        }
    }
}
