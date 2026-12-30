package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.isForwardPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator

/**
 * The mouse's back and forward buttons. Back goes through the same back handlers as Esc and the ← buttons;
 * forward reopens what mouse-back closed (see [Navigator.mouseBack]), except where [forward] is off.
 */
@Composable
internal fun Modifier.mouseNavigation(navigator: Navigator, forward: Boolean = true): Modifier {
    val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    val input = remember { DirectNavigationEventInput() }
    DisposableEffect(dispatcher) {
        dispatcher?.addInput(input)
        onDispose { dispatcher?.removeInput(input) }
    }
    val goesForward by rememberUpdatedState(forward)
    return pointerInput(navigator, input) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.type != PointerEventType.Press) continue
                when {
                    e.buttons.isBackPressed -> {
                        navigator.mouseBack { input.backCompleted() }
                        e.changes.forEach { it.consume() }
                    }

                    e.buttons.isForwardPressed -> {
                        if (goesForward) navigator.mouseForward()
                        e.changes.forEach { it.consume() }
                    }
                }
            }
        }
    }
}
