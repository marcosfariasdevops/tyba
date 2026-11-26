package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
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

// why: DropdownMenuItem's minimum height (MenuDefaults has no public constant for it)
private val MenuItemHeight = 48.dp
