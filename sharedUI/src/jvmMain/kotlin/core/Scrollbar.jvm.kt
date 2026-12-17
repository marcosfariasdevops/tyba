package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier

@Composable
internal actual fun ListScrollbar(state: LazyGridState, modifier: Modifier) {
    VerticalScrollbar(rememberScrollbarAdapter(state), modifier, style = themedScrollbar())
}

@Composable
internal actual fun ListScrollbar(state: LazyListState, modifier: Modifier) {
    VerticalScrollbar(rememberScrollbarAdapter(state), modifier, style = themedScrollbar())
}

@Composable
internal actual fun ListScrollbar(state: ScrollState, modifier: Modifier) {
    VerticalScrollbar(rememberScrollbarAdapter(state), modifier, style = themedScrollbar())
}

// why: the default thumb is black at 12% and 50%, which vanishes on a dark surface; the theme's onSurface shows on both
@Composable
@ReadOnlyComposable
private fun themedScrollbar(): ScrollbarStyle {
    val ink = MaterialTheme.colorScheme.onSurface
    return defaultScrollbarStyle().copy(shape = MaterialTheme.shapes.extraSmall, unhoverColor = ink.copy(alpha = 0.24f), hoverColor = ink.copy(alpha = 0.5f))
}
