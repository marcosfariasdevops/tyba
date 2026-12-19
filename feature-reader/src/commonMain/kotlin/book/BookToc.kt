package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_bookmarks
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_notes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_toc
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_toc_close
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_toc_empty
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.TocEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The entry of [toc] that holds [at]: the last one that starts at or before it, or -1 before the first. */
fun currentTocEntry(toc: List<TocEntry>, at: BookPosition): Int = toc.indexOfLast { it.chapter < at.chapter || (it.chapter == at.chapter && it.block <= at.block) }

/** The book's contents (docs/reader.md), indented by depth, with the entry being read marked; a tap goes there through [onPick] and closes the sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookTocSheet(
    toc: List<TocEntry>,
    at: BookPosition,
    onPick: (BookPosition) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    bookmarks: List<BookBookmarkRow> = emptyList(),
    onPickBookmark: (BookBookmarkRow) -> Unit = {},
    startOnBookmarks: Boolean = false,
    notes: @Composable (close: (() -> Unit) -> Unit) -> Unit = {},
) {
    var tab by rememberSaveable { mutableIntStateOf(if (startOnBookmarks) 1 else 0) }
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    val hide: (() -> Unit) -> Unit = { then -> scope.launch { sheet.hide() }.invokeOnCompletion { then() } }
    val current = remember(toc, at) { currentTocEntry(toc, at) }
    // why: a long contents list opened at its top hides where the reader is; two rows above it stay visible for context
    val list = rememberLazyListState((current - 2).coerceAtLeast(0))
    ModalBottomSheet(onDismiss, sheetState = sheet, modifier = modifier.testTag("book-toc")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter).padding(bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(ReaderRes.string.book_toc), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            IconAction(Icons.Default.Close, stringResource(ReaderRes.string.book_toc_close), { hide(onDismiss) })
        }
        PrimaryTabRow(tab) {
            Tab(tab == 0, { tab = 0 }, Modifier.testTag("book-toc-tab-contents"), text = { Text(stringResource(ReaderRes.string.book_toc)) })
            Tab(tab == 1, { tab = 1 }, Modifier.testTag("book-toc-tab-bookmarks"), text = { Text(stringResource(ReaderRes.string.book_bookmarks)) })
            Tab(tab == 2, { tab = 2 }, Modifier.testTag("book-toc-tab-notes"), text = { Text(stringResource(ReaderRes.string.book_notes)) })
        }
        if (tab == 2) {
            notes { then ->
                hide {
                    onDismiss()
                    then()
                }
            }
        } else if (tab == 1) {
            BookBookmarksList(bookmarks) { row ->
                onPickBookmark(row)
                hide(onDismiss)
            }
        } else if (toc.isEmpty()) {
            Text(stringResource(ReaderRes.string.book_toc_empty), Modifier.padding(Spacing.gutter), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(state = list) {
                itemsIndexed(toc) { i, entry ->
                    val here = i == current
                    ListItem(
                        headlineContent = {
                            Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = if (here) FontWeight.Bold else null)
                        },
                        modifier = Modifier
                            .semantics { selected = here }
                            .clickable {
                                onPick(BookPosition(entry.chapter, entry.block))
                                hide(onDismiss)
                            }
                            .padding(start = Spacing.lg * entry.depth),
                        colors = if (here) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else ListItemDefaults.colors(),
                    )
                }
            }
        }
    }
}
