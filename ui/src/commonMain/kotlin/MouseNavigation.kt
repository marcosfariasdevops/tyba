package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.isForwardPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner

/** What mouse-forward reopens: a page mouse-back left, or the player it collapsed. */
private sealed interface Forward {
    data class Page(val open: (NavHostController) -> Unit) : Forward
    data object Player : Forward
}

/**
 * The mouse's back and forward buttons. Back goes through the same back handlers as Esc and the ← buttons;
 * forward reopens what mouse-back closed, as long as nothing else was opened since.
 */
@Composable
internal fun Modifier.mouseNavigation(nav: NavHostController, player: PlayerUi): Modifier {
    val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    val input = remember { DirectNavigationEventInput() }
    DisposableEffect(dispatcher) {
        dispatcher?.addInput(input)
        onDispose { dispatcher?.removeInput(input) }
    }
    val state = remember { MouseHistory() }
    return pointerInput(nav, player, input) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.type != PointerEventType.Press) continue
                when {
                    e.buttons.isBackPressed -> { state.back(nav, player, input); e.changes.forEach { it.consume() } }
                    e.buttons.isForwardPressed -> { state.forward(nav, player); e.changes.forEach { it.consume() } }
                }
            }
        }
    }
}

private class MouseHistory {
    private val stack = ArrayDeque<Forward>()
    // why: forward is only meaningful while the user is still where mouse-back left them
    private var landedOn: String? = null
    private var landedExpanded = false

    private fun here(nav: NavHostController, player: PlayerUi) = nav.currentBackStackEntry?.id to player.expanded

    fun back(nav: NavHostController, player: PlayerUi, input: DirectNavigationEventInput) {
        if (here(nav, player) != landedOn to landedExpanded) stack.clear()
        val wasExpanded = player.expanded
        val entry = nav.currentBackStackEntry
        input.backCompleted()
        when {
            wasExpanded && !player.expanded -> stack.addLast(Forward.Player)
            entry != null && nav.currentBackStackEntry?.id != entry.id -> reopen(entry)?.let { stack.addLast(it) }
        }
        landedOn = nav.currentBackStackEntry?.id
        landedExpanded = player.expanded
    }

    fun forward(nav: NavHostController, player: PlayerUi) {
        if (here(nav, player) != landedOn to landedExpanded) { stack.clear(); return }
        when (val f = stack.removeLastOrNull() ?: return) {
            Forward.Player -> player.expanded = true
            is Forward.Page -> f.open(nav)
        }
        landedOn = nav.currentBackStackEntry?.id
        landedExpanded = player.expanded
    }

    private fun reopen(entry: NavBackStackEntry): Forward.Page? {
        val d = entry.destination
        return when {
            d.hasRoute<ChannelRoute>() -> entry.toRoute<ChannelRoute>().let { r -> Forward.Page { it.navigate(r) } }
            d.hasRoute<CreatorRoute>() -> entry.toRoute<CreatorRoute>().let { r -> Forward.Page { it.navigate(r) } }
            d.hasRoute<RemotePlaylistRoute>() -> entry.toRoute<RemotePlaylistRoute>().let { r -> Forward.Page { it.navigate(r) } }
            else -> d.route?.let { r -> Forward.Page { it.navigate(r) { launchSingleTop = true } } }
        }
    }
}
