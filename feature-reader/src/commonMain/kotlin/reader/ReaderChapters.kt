package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_chapters_failed
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_retry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookTocRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.titleRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import org.jetbrains.compose.resources.stringResource

/** What the chapters came to: null while they are on their way, [items] null when they cannot be had. */
private class ChapterList(val items: List<PlayItem>?)

/** The chapters of the volume [current] is in, with it marked (docs/reader.md); [load] gets them, null when they cannot be had. A tap on another one closes the panel and opens it. */
@Composable
internal fun ReaderChapters(current: PlayItem, terms: Terms, load: suspend () -> List<PlayItem>?, onPick: (PlayItem) -> Unit, onDismiss: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    val found by produceState<ChapterList?>(null, attempt) {
        value = null
        value = ChapterList(load())
    }
    ReaderPanel(stringResource(terms.entry.titleRes()), stringResource(CoreRes.string.common_close), onDismiss, Modifier.testTag("reader-chapters")) { close ->
        val list = found
        when {
            list == null -> Box(Modifier.fillMaxWidth().padding(Spacing.xxl), contentAlignment = Alignment.Center) { LoadingIndicator() }

            list.items == null -> Column(Modifier.fillMaxWidth().padding(Spacing.gutter), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(ReaderRes.string.reader_chapters_failed))
                Button({ attempt++ }, Modifier.padding(top = Spacing.md)) { Text(stringResource(ReaderRes.string.reader_retry)) }
            }

            else -> ChapterRows(list.items, current, terms) { item -> close { if (item.itemId != current.itemId) onPick(item) } }
        }
    }
}

@Composable
private fun ChapterRows(items: List<PlayItem>, current: PlayItem, terms: Terms, onPick: (PlayItem) -> Unit) {
    val here = items.indexOfFirst { it.itemId == current.itemId }
    // why: a long list opened at its top hides where the reader is; two rows above it stay visible for context
    val state = rememberLazyListState((here - 2).coerceAtLeast(0))
    Box(Modifier.fillMaxWidth()) {
        LazyColumn(state = state) {
            items(items, key = { it.itemId }) { item ->
                val label = entryLabel(terms, null, item.entry?.number)
                BookTocRow(listOfNotNull(label, item.title.takeIf { it.isNotBlank() && it != label }).joinToString(" · "), 0, here = item.itemId == current.itemId, onClick = { onPick(item) })
            }
        }
        ListScrollbar(state, Modifier.align(Alignment.CenterEnd))
    }
}
