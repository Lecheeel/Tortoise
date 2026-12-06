package io.github.lecheeel.tortoise.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.model.ProviderId
import io.github.lecheeel.tortoise.ui.design.TortoiseTheme
import io.github.lecheeel.tortoise.ui.settings.SettingsScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AppNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun previewsFromBothEdgesAndRestoresTheParentStateOnCommit() {
        val input = DirectNavigationEventInput()
        compose.activityRule.scenario.onActivity { it.navigationEventDispatcher.addInput(input) }
        compose.setContent {
            TortoiseTheme {
                AppNavigation { route, open, back ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        when (route.page) {
                            AppPage.HOME -> Button(onClick = { open(AppRoute(AppPage.SETTINGS)) }) { Text("Open settings") }
                            AppPage.SETTINGS -> SettingsScreen { open(AppRoute(it)) }
                            AppPage.MODELS -> if (route.provider == null) {
                                var count by rememberSaveable { mutableIntStateOf(0) }
                                Column {
                                    Button(onClick = { count++ }) { Text("Overview state: $count") }
                                    Button(onClick = { open(AppRoute(AppPage.MODELS, ProviderId.CUSTOM)) }) {
                                        Text("Open provider")
                                    }
                                }
                            } else {
                                Button(modifier = Modifier.testTag("provider"), onClick = back) { Text("Provider") }
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Open settings").performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.models_title)).performClick()
        compose.onNodeWithText("Overview state: 0").performClick()
        compose.onNodeWithText("Open provider").performClick()
        val provider = compose.onNodeWithTag("provider")
        val center = { provider.fetchSemanticsNode().boundsInRoot.center.x }
        val restX = center()

        compose.runOnIdle { input.backStarted(NavigationEvent(NavigationEvent.EDGE_LEFT)) }
        compose.runOnIdle { input.backProgressed(NavigationEvent(NavigationEvent.EDGE_LEFT, progress = 0.30f)) }
        assertTrue(center() > restX)
        compose.runOnIdle { input.backCancelled() }
        compose.waitUntil(5_000) { kotlin.math.abs(center() - restX) < 1f }
        compose.onNodeWithText("Overview state: 1").assertDoesNotExist()

        compose.runOnIdle { input.backStarted(NavigationEvent(NavigationEvent.EDGE_RIGHT)) }
        compose.runOnIdle { input.backProgressed(NavigationEvent(NavigationEvent.EDGE_RIGHT, progress = 0.30f)) }
        assertTrue(center() < restX)
        compose.runOnIdle { input.backCompleted() }
        provider.assertDoesNotExist()
        compose.onNodeWithText("Overview state: 1").assertExists()

        compose.runOnIdle { input.backCompleted() }
        compose.onNodeWithText(compose.activity.getString(R.string.models_title)).assertExists()
        compose.runOnIdle { input.backCompleted() }
        compose.onNodeWithText("Open settings").assertExists()
    }
}
