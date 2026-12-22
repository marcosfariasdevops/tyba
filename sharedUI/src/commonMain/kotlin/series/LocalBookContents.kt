package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookContentsEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookTocRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChapterRowSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_toc_empty
import org.jetbrains.compose.resources.stringResource

/** The line of these contents the reader is in, from the book's history row ([seen]); -1 before the first one, and for a book not being read. */
internal fun List<BookContentsEntry>.readingAt(seen: HistoryEntry?): Int = if (seen?.progress?.percent == null) -1 else indexOfLast { it.offset <= seen.progress.resumeOffset }

/** A local book's table of contents ([contents], null until the copy is read), with the line being read marked; [open] opens the book at a place in its text, null until there is a book to open. */
internal fun LazyGridScope.bookContents(contents: List<BookContentsEntry>?, seen: HistoryEntry?, open: ((offset: Int) -> Unit)?) {
    when {
        contents == null -> items(6, key = { "contents-skeleton$it" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "skeleton" }) { ChapterRowSkeleton() }

        contents.isEmpty() -> item(key = "contents-empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
            EmptyState(Icons.Default.AutoStories, stringResource(CoreRes.string.book_toc_empty), Modifier.heightIn(max = 320.dp))
        }

        else -> {
            val current = contents.readingAt(seen)
            itemsIndexed(contents, key = { i, _ -> "contents$i" }, span = { _, _ -> GridItemSpan(maxLineSpan) }, contentType = { _, _ -> "contents" }) { i, line ->
                BookTocRow(line.title, line.depth, here = i == current, onClick = { open?.invoke(line.offset) }, Modifier.testTag("book-contents-row"), enabled = open != null)
            }
        }
    }
}
