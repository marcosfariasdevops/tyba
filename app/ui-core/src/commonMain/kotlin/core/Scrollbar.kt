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

/**
 * The scrollbar of a side list (Settings' categories, Library's sections, Browse's sources), in a gutter [Sizes.listGutter] wide that the
 * list leaves free at its end edge, so the bar never touches a card (docs/ui.md). Thin at rest, wider under the pointer or while dragged.
 */
@Composable
expect fun SideListScrollbar(state: ScrollState, modifier: Modifier = Modifier)

/** [SideListScrollbar] for a [LazyListState]. */
@Composable
expect fun SideListScrollbar(state: LazyListState, modifier: Modifier = Modifier)

/** [SideListScrollbar] for a [LazyGridState]. */
@Composable
expect fun SideListScrollbar(state: LazyGridState, modifier: Modifier = Modifier)
