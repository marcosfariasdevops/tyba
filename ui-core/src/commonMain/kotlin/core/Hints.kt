package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RichTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.Hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hint_got_it
import org.jetbrains.compose.resources.stringResource

/** What is on top of the app: a hint of a control that something covers waits, as its card would draw over what covers it. */
enum class HintLayer { PAGES, READER, OTHER }

private val Hint.layer: HintLayer get() = if (this == Hint.READER_PLAYER) HintLayer.READER else HintLayer.PAGES

/** Which one-time hint is on screen: at most one, each once per device ([seen]). */
@Stable
class HintHost(private val seen: PrefState<Set<Hint>>) {
    var layer by mutableStateOf(HintLayer.PAGES)
    var showing by mutableStateOf<Hint?>(null)
        private set

    private var owner: Any? = null

    /** Whether [hint] would show now. */
    fun due(hint: Hint): Boolean = showing == null && hint.layer == layer && hint !in seen.value

    /** Shows [hint] by the control [by] if it is due, and remembers it: one left by Back or by leaving the page does not come back. */
    fun offer(hint: Hint, by: Any) {
        if (due(hint)) {
            owner = by
            showing = hint
            seen.set(seen.value + hint)
        }
    }

    /** Whether the control [by] is the one showing [hint]; another of the same hint leaves it alone. */
    fun holds(hint: Hint, by: Any): Boolean = showing == hint && owner === by

    /** Whether the card of [hint] belongs on screen, by the control [by]. */
    fun shows(hint: Hint, by: Any): Boolean = holds(hint, by) && hint.layer == layer

    /** Takes [hint] away from the control [by]: it was read, or the control was pressed or left the screen. */
    fun close(hint: Hint, by: Any) {
        if (holds(hint, by)) showing = null
    }

    /** What [hint] teaches was done, from whichever control. */
    fun used(hint: Hint) {
        if (showing == hint) showing = null
    }

    /** Every hint shows once more (Settings). */
    fun again() = seen.set(emptySet())
}

/** The app's hints; null where none are taught, as in a preview. */
val LocalHints = staticCompositionLocalOf<HintHost?> { null }

/**
 * [content], the control [hint] teaches, with Material's rich tooltip [position]ed by it the first time (docs/ui.md). It goes on "Got it", on a
 * tap elsewhere, on Back and on a press of the control. It takes its child's place, so an alignment goes on a box around it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HintTip(
    hint: Hint,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    position: TooltipAnchorPosition = TooltipAnchorPosition.Below,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val host = LocalHints.current
    if (host == null) {
        Box(modifier) { content() }
        return
    }
    val control = remember { Any() }
    val due = enabled && host.due(hint)
    val shown = enabled && host.shows(hint, control)
    SideEffect {
        if (due) host.offer(hint, control)
        // why: covered or no longer wanted, so it frees the screen for the next one
        if (!shown && !due) host.close(hint, control)
    }
    DisposableEffect(host, hint) { onDispose { host.close(hint, control) } }
    // why: its own mutex, or hovering any other control's tooltip would take the hint away
    val tip = rememberTooltipState(isPersistent = true, mutatorMutex = remember { MutatorMutex() })
    LaunchedEffect(shown) { if (shown) tip.show() else tip.dismiss() }
    BackHandler(shown) { host.close(hint, control) }
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(position),
        tooltip = {
            RichTooltip(
                Modifier.testTag("hint-${hint.name}"),
                title = { Text(title) },
                action = { TextButton({ host.close(hint, control) }) { Text(stringResource(CoreRes.string.hint_got_it)) } },
                caretShape = TooltipDefaults.caretShape(),
            ) { Text(text) }
        },
        state = tip,
        // why: a press on the control is seen before the control takes it, so using it ends the hint and still does its job
        modifier = modifier.pointerInput(host, hint) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                host.close(hint, control)
            }
        },
        onDismissRequest = { host.close(hint, control) },
        // why: a focusable popup would take the first tap meant for the app
        focusable = false,
        enableUserInput = false,
        hasAction = true,
        content = content,
    )
}
