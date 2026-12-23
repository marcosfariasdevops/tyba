package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_chapters_failed
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_chapters_paused
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_chapters_rest_failed
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_retry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookTocRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.titleRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.browse_load_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import org.jetbrains.compose.resources.stringResource

/** The key of the row that stands for the pages not loaded; a number, since a chapter is keyed by its id, which can be any text. */
private const val REST = 0

/** The rows left in view above the open chapter, for context. */
private const val ROWS_ABOVE = 2

/**
 * The chapters of the volume [current] is in, with it marked and in view (docs/reader.md). [load] reads them as far as [current], and with `further` as far
 * as another one. A tap on another chapter closes the panel and opens it.
 */
@Composable
internal fun ReaderChapters(current: PlayItem, terms: Terms, load: suspend (further: Boolean) -> ReaderChapterList, onPick: (PlayItem) -> Unit, onDismiss: () -> Unit) {
    var asks by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var found by remember { mutableStateOf<ReaderChapterList?>(null) }
    val read by rememberUpdatedState(load)
    LaunchedEffect(asks) {
        loading = true
        found = read(asks > 0)
        loading = false
    }
    ReaderPanel(stringResource(terms.entry.titleRes()), stringResource(CoreRes.string.common_close), onDismiss, Modifier.testTag("reader-chapters")) { close ->
        val list = found
        val none = list == null || (list.items.isEmpty() && list.end == ChapterListEnd.FAILED)
        when {
            none && loading -> Box(Modifier.fillMaxWidth().padding(Spacing.xxl), contentAlignment = Alignment.Center) { LoadingIndicator() }

            list == null || none -> Column(Modifier.fillMaxWidth().padding(Spacing.gutter), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(ReaderRes.string.reader_chapters_failed))
                Button({ asks++ }, Modifier.padding(top = Spacing.md)) { Text(stringResource(ReaderRes.string.reader_retry)) }
            }

            else -> ChapterRows(list, current, terms, loading, onMore = { asks++ }) { item -> close { if (item.itemId != current.itemId) onPick(item) } }
        }
    }
}

@Composable
private fun ChapterRows(list: ReaderChapterList, current: PlayItem, terms: Terms, loading: Boolean, onMore: () -> Unit, onPick: (PlayItem) -> Unit) {
    val rest = list.end != ChapterListEnd.ALL
    val here = if (list.reached) list.items.indexOfFirst { it.itemId == current.itemId } else list.items.size + if (rest) 1 else 0
    val top = (here - ROWS_ABOVE).coerceAtLeast(0)
    // why: a long list opened at its top hides where the reader is
    val state = rememberLazyListState(top)
    var wasReached by remember { mutableStateOf(list.reached) }
    DisposableEffect(list) {
        // why: until the open chapter is reached the pages that land go above it, and would push it out of view
        if (!wasReached && state.layoutInfo.visibleItemsInfo.any { it.key == current.itemId }) state.requestScrollToItem(top)
        wasReached = list.reached
        onDispose {}
    }
    val row: @Composable (PlayItem) -> Unit = { item ->
        val label = entryLabel(terms, null, item.entry?.number)
        BookTocRow(listOfNotNull(label, item.title.takeIf { it.isNotBlank() && it != label }).joinToString(" · "), 0, here = item.itemId == current.itemId, onClick = { onPick(item) })
    }
    Box(Modifier.fillMaxWidth()) {
        LazyColumn(state = state) {
            items(list.items, key = { it.itemId }) { row(it) }
            if (rest) chapterRest(list, loading, onMore)
            if (!list.reached) item(key = current.itemId) { row(current) }
        }
        ListScrollbar(state, Modifier.align(Alignment.CenterEnd))
    }
}

/** The pages not loaded, in their place: more on their way once this comes into view, else what stopped them and the button that goes on. */
private fun LazyListScope.chapterRest(list: ReaderChapterList, loading: Boolean, onMore: () -> Unit) = item(key = REST) {
    val waits = list.end != ChapterListEnd.MORE
    if (!loading && !waits) SideEffect(list) { onMore() }
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.md), Arrangement.Center, Alignment.CenterHorizontally) {
        if (loading || !waits) {
            LoadingIndicator()
        } else {
            val failed = list.end == ChapterListEnd.FAILED
            Text(
                stringResource(if (failed) ReaderRes.string.reader_chapters_rest_failed else ReaderRes.string.reader_chapters_paused),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            TextButton(onMore) { Text(if (failed) stringResource(ReaderRes.string.reader_retry) else stringResource(CoreRes.string.browse_load_more)) }
        }
    }
}
