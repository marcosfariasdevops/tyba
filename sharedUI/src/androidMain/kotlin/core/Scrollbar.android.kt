package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal actual fun ListScrollbar(state: LazyGridState, modifier: Modifier) = Unit

@Composable
internal actual fun ListScrollbar(state: LazyListState, modifier: Modifier) = Unit

@Composable
internal actual fun ListScrollbar(state: ScrollState, modifier: Modifier) = Unit
