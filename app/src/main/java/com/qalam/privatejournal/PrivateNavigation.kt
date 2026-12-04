package com.qalam.privatejournal

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection

internal val Route.journalIndex: Int
    get() = when (this) {
        Route.SANCTUARY -> 0
        Route.CALENDAR -> 1
        Route.MEMORIES -> 2
        else -> -1
    }

internal val Route.hasJournalTabs: Boolean get() = journalIndex >= 0

/** Routes and retained scroll positions belong to the authenticated composition. */
@Composable
internal fun PrivateNavigation(
    route: Route,
    motion: Boolean,
    editorOrigin: Route,
    modifier: Modifier = Modifier,
    screen: @Composable AnimatedContentScope.(Route) -> Unit,
) {
    val horizontal = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
        AnimatedContent(
            targetState = route,
            modifier = modifier,
            label = "private destinations",
            transitionSpec = {
                val from = initialState
                val to = targetState
                val lateral = from.hasJournalTabs && to.hasJournalTabs
                val forward = when {
                    lateral -> to.journalIndex > from.journalIndex
                    from == Route.EDITOR -> to != editorOrigin
                    from == Route.IMAGE -> false
                    from == Route.DAY && to == Route.CALENDAR -> false
                    from == Route.ENVIRONMENT && to == Route.SETTINGS -> false
                    else -> to != Route.SANCTUARY
                }
                val direction = if (forward) 1 else -1
                val position = spring(.94f, 490f, IntOffset(1, 1))
                val transition = when {
                    !motion -> EnterTransition.None togetherWith ExitTransition.None
                    lateral -> (
                        slideInHorizontally(position) { direction * horizontal * it / 7 } +
                            fadeIn(tween(150), initialAlpha = .58f)
                    ) togetherWith (
                        slideOutHorizontally(position) { -direction * horizontal * it / 9 } +
                            fadeOut(tween(155), targetAlpha = .18f)
                    )
                    from in sharedDestinations || to in sharedDestinations ->
                        fadeIn(tween(165)) togetherWith fadeOut(tween(130))
                    forward -> (slideInVertically(position) { it / 14 } + fadeIn(tween(175))) togetherWith fadeOut(tween(125))
                    else -> fadeIn(tween(140)) togetherWith (slideOutVertically(position) { it / 14 } + fadeOut(tween(140)))
                }
                transition.using(null)
            },
            content = screen,
        )
    }
}

private val sharedDestinations = setOf(Route.EDITOR, Route.IMAGE, Route.DAY, Route.ENVIRONMENT)
