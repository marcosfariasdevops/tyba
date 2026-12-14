package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import kotlinx.coroutines.flow.filter

/**
 * How often [source]'s titles language changed while the caller is shown; a page that loads again on it shows the new text (docs/library.md).
 * A ViewModel keeps the count in its state from `TitlesChangesUseCase.changes` instead.
 */
@Composable
internal fun titlesChanges(library: Library, source: String): Int {
    var n by remember(source) { mutableIntStateOf(0) }
    LaunchedEffect(source) { library.titles.changed.filter { it == source }.collect { n++ } }
    return n
}
