package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A vertical scrollbar for a long list or page on desktop, placed by the caller at the list's end edge; nothing on Android, where lists scroll by touch.
 * [rowStarts] is the first item of each row in a grid whose slots are not its columns ([JustifiedPlan]).
 */
@Composable
expect fun ListScrollbar(state: LazyGridState, modifier: Modifier = Modifier, rowStarts: List<Int>? = null)

/** [ListScrollbar] for a [LazyListState]. */
@Composable
expect fun ListScrollbar(state: LazyListState, modifier: Modifier = Modifier)

/** [ListScrollbar] for a [ScrollState] (a `verticalScroll` column). */
@Composable
expect fun ListScrollbar(state: ScrollState, modifier: Modifier = Modifier)
