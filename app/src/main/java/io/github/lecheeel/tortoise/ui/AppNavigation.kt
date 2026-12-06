package io.github.lecheeel.tortoise.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEvent
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.model.ProviderId
import kotlinx.serialization.Serializable

@Serializable
internal enum class AppPage(val title: Int, val tabIcon: Int? = null) {
    HOME(R.string.app_name, R.drawable.ic_home),
    RESULTS(R.string.app_nav_results, R.drawable.ic_ai),
    SETTINGS(R.string.settings_title, R.drawable.ic_settings),
    MODELS(R.string.models_title),
    PERMISSIONS(R.string.settings_permissions_title),
    SHORTCUTS(R.string.settings_category_volume_title),
    OUTPUT(R.string.settings_category_output_title),
    VIBRATION(R.string.settings_category_vibration_title),
    KNOWLEDGE(R.string.settings_category_knowledge_title),
    ABOUT(R.string.settings_category_about_title)
}

@Serializable
internal data class AppRoute(val page: AppPage, val provider: ProviderId? = null) : NavKey

@Composable
internal fun AppNavigation(
    content: @Composable (AppRoute, (AppRoute) -> Unit, () -> Unit) -> Unit
) {
    val home = AppRoute(AppPage.HOME)
    val stack = rememberNavBackStack(home)
    val open: (AppRoute) -> Unit = { route ->
        if (route != stack.last()) {
            Snapshot.withMutableSnapshot {
                if (route.page.tabIcon != null) {
                    stack.subList(1, stack.size).clear()
                }
                if (route != home) stack.add(route)
            }
        }
    }
    val back: () -> Unit = { if (stack.size > 1) stack.removeLastOrNull() }
    val layoutSign = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1

    NavDisplay(
        backStack = stack,
        onBack = back,
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
        modifier = Modifier.fillMaxSize().clipToBounds().background(MaterialTheme.colorScheme.surfaceContainer),
        transitionSpec = {
            slideInHorizontally(tween(260)) { it * layoutSign } togetherWith
                (scaleOut(tween(260), targetScale = 0.96f) + fadeOut(tween(180)))
        },
        popTransitionSpec = { returnTransition(layoutSign) },
        predictivePopTransitionSpec = { edge ->
            returnTransition(if (edge == NavigationEvent.EDGE_RIGHT) -1 else 1)
        },
        entryProvider = { key ->
            val route = key as AppRoute
            val metadata = if (route.page.tabIcon != null) {
                NavDisplay.transitionSpec { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) }
            } else emptyMap()
            NavEntry(route, metadata = metadata) { content(route, open, back) }
        }
    )
}

private fun returnTransition(direction: Int) =
    (scaleIn(tween(240), initialScale = 0.96f) + fadeIn(tween(240))) togetherWith
        (slideOutHorizontally(tween(240)) { it * direction } + scaleOut(tween(240), targetScale = 0.94f))
