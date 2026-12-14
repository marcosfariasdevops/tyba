package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/** A dropdown that stops at [Sizes.menuMax] and scrolls, opened with the [selected] row (an index) in view. */
@Composable
internal fun ScrollMenu(expanded: Boolean, onDismiss: () -> Unit, selected: Int = -1, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    val row = with(LocalDensity.current) { MenuItemHeight.roundToPx() }
    // why: a long list opened at its top hides the current pick; two rows above it stay visible for context
    LaunchedEffect(expanded) { if (expanded && selected > 2) scroll.scrollTo((selected - 2) * row) }
    DropdownMenu(expanded, onDismiss, Modifier.heightIn(max = Sizes.menuMax), scrollState = scroll, content = content)
}

/** Calls [onClick] with the pointer position on a right click (a secondary press), consumed before the node's own click sees it. */
@Composable
internal fun Modifier.onSecondaryClick(onClick: (at: Offset) -> Unit): Modifier {
    // why: the gesture loop outlives a recomposition, so it reads the callback through this state and never holds a stale one
    val current by rememberUpdatedState(onClick)
    return pointerInput(Unit) {
        awaitEachGesture {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) {
                e.changes.forEach { it.consume() }
                current(e.changes.first().position)
            }
        }
    }
}

/**
 * Opens [menu] (the item's overflow menu content; [close] dismisses it) at the pointer on a right click of whatever [content] puts the
 * given modifier on. The menu is one M3 dropdown, the same as the overflow button's.
 */
@Composable
internal fun ContextMenuBox(menu: @Composable ColumnScope.(close: () -> Unit) -> Unit, modifier: Modifier = Modifier, content: @Composable (Modifier) -> Unit) {
    var at by remember { mutableStateOf<Offset?>(null) }
    Box(modifier) {
        content(Modifier.onSecondaryClick { at = it })
        at?.let { p ->
            // why: a zero-size anchor at the pointer makes the popup open there instead of under the whole item
            Box(Modifier.offset { IntOffset(p.x.toInt(), p.y.toInt()) }) { DropdownMenu(true, { at = null }) { menu { at = null } } }
        }
    }
}

// why: DropdownMenuItem's minimum height (MenuDefaults has no public constant for it)
private val MenuItemHeight = 48.dp
