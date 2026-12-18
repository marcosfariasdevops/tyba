package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.positionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BOOK_BOOKMARK_SPAN
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_bookmarks_empty
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_row_percent
import io.gitlab.marcosfariasdev.tyba.uicore.resources.bookmarks_go
import org.jetbrains.compose.resources.stringResource

/** One bookmark of the open book as the sheet lists it: the chapter it is in, how far into the book, its note and the text offset it jumps to. */
internal data class BookBookmarkRow(val id: Long, val chapterTitle: String, val percent: Int, val note: String?, val offset: Int)

/** The rows of [marks] in [doc], by position; a chapter without a title shows its number. */
internal fun bookBookmarkRows(doc: BookDocument, marks: List<Bookmark>, length: Int): List<BookBookmarkRow> = marks.sortedWith(compareBy<Bookmark> { it.positionMillis }.thenBy { it.id }).map { b ->
    val offset = b.positionMillis.coerceIn(0, length.toLong()).toInt()
    val chapter = doc.positionOf(offset).chapter
    BookBookmarkRow(b.id, doc.chapters.getOrNull(chapter)?.title?.takeIf { it.isNotBlank() } ?: "${chapter + 1}", bookPercent(offset, length), b.note, offset)
}

/** The bookmarks of the open book (docs/reader.md): [marks] as they stand, whether the page at the offset has one, and the toggle for it. */
internal class BookBookmarks(val marks: State<List<Bookmark>>, private val toggleAt: (Int) -> Unit) {
    fun onPage(offset: Int): Boolean = marks.value.any { it.positionMillis in offset.toLong() until offset.toLong() + BOOK_BOOKMARK_SPAN }

    fun toggle(offset: Int) = toggleAt(offset)
}

/** The bookmarks of the open book over [marks] as they stand; [toggle] adds or removes the one of the page at an offset. */
@Composable
internal fun rememberBookBookmarks(marks: List<Bookmark>, toggle: (Int) -> Unit): BookBookmarks {
    val current = rememberUpdatedState(marks)
    val toggleNow by rememberUpdatedState(toggle)
    return remember { BookBookmarks(current) { at -> toggleNow(at) } }
}

/** The Bookmarks tab of the contents sheet: a row per bookmark with the chapter, the percent and the note; a tap goes there through [onPick]. */
@Composable
internal fun BookBookmarksList(rows: List<BookBookmarkRow>, onPick: (BookBookmarkRow) -> Unit) {
    if (rows.isEmpty()) {
        Text(
            stringResource(Res.string.book_bookmarks_empty),
            Modifier.padding(Spacing.gutter).testTag("book-bookmarks-empty"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val go = stringResource(CoreRes.string.bookmarks_go)
    LazyColumn(Modifier.testTag("book-bookmarks")) {
        items(rows, key = { it.id }) { row ->
            ListItem(
                headlineContent = { Text(row.chapterTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = row.note?.let { { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
                trailingContent = { Text(stringResource(CoreRes.string.book_row_percent, row.percent), style = MaterialTheme.typography.labelLarge) },
                modifier = Modifier.clickable(onClickLabel = go, role = Role.Button) { onPick(row) },
            )
        }
    }
}
