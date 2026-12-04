package com.qalam.privatejournal

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.createGraph

/** The authenticated model owns route policy. Navigation supplies a session-local transition host. */
@Composable
internal fun PrivateNavigation(
    route: Route,
    motion: Boolean,
    editorOrigin: Route,
    screen: @Composable AnimatedContentScope.(Route) -> Unit
) {
    // Neither the controller nor a private destination is restored from the activity's saved state.
    CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
        val controller = rememberNavController()
        val currentScreen = rememberUpdatedState(screen)
        val initialRoute = remember { route }
        val graph = remember(controller, initialRoute) {
            controller.createGraph(startDestination = initialRoute.name) {
                Route.entries.filter { it != Route.DEMO && it != Route.AUTH }.forEach { destination ->
                    composable(destination.name) { currentScreen.value(this, destination) }
                }
            }
        }
        LaunchedEffect(route) {
            val previous = controller.currentDestination ?: return@LaunchedEffect
            if (previous.route != route.name) {
                controller.navigate(route.name) {
                    // Back is routed through the model so dismissing the editor always flushes its draft.
                    popUpTo(previous.id) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
        NavHost(controller, graph,
            enterTransition = {
                if (!motion) EnterTransition.None
                else if (returning(initialState.destination.route, targetState.destination.route, editorOrigin)) {
                    fadeIn(tween(170))
                } else fadeIn(tween(180)) + slideInVertically(tween(270)) { it / 18 }
            },
            exitTransition = {
                if (!motion) ExitTransition.None
                else if (returning(initialState.destination.route, targetState.destination.route, editorOrigin)) {
                    fadeOut(tween(125)) + slideOutVertically(tween(210)) { it / 22 }
                } else fadeOut(tween(115))
            }
        )
    }
}

private fun returning(from: String?, to: String?, origin: Route): Boolean =
    to == Route.SANCTUARY.name ||
        (from == Route.EDITOR.name && to == origin.name) ||
        (from == Route.IMAGE.name && to == Route.EDITOR.name) ||
        (from == Route.DAY.name && to == Route.CALENDAR.name) ||
        (from == Route.ENVIRONMENT.name && to == Route.SETTINGS.name)
