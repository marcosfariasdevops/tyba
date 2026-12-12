package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextRange
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.selectedText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookHighlightColor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addBookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.bookHighlightsOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.deleteBookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setBookHighlightColor
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberTextCopier
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_highlight_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_highlight_blue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_highlight_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_highlight_color
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_highlight_copy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_highlight_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_highlight_green
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_highlight_pink
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_highlight_yellow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_note_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_note_edit
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val HIGHLIGHT_ALPHA = 0.32f

internal class BookSelection {
    private var initial by mutableStateOf<BookTextRange?>(null)
    var range by mutableStateOf<BookTextRange?>(null)
        private set
    var chosen by mutableStateOf<BookHighlight?>(null)
        private set

    val active: Boolean get() = range != null || chosen != null

    /** The range a second tap or an accessibility action extends from; null until a selection has started. */
    val anchor: BookTextRange? get() = initial

    fun start(at: BookTextRange) {
        initial = at
        range = at
        chosen = null
    }

    fun extend(at: Int) {
        val origin = initial ?: return
        range = BookTextRange(minOf(at, origin.start), maxOf(at, origin.end))
    }

    fun tap(at: Int, highlights: List<BookHighlight>): Boolean {
        if (initial != null) {
            extend(at)
            return true
        }
        chosen = highlights.lastOrNull { at >= it.startOffset && at < it.endOffset }
        return chosen != null
    }

    fun clear() {
        initial = null
        range = null
        chosen = null
    }
}

/** Watches persistent highlights and supplies the renderer with both saved and temporary ranges. */
@Composable
internal fun rememberBookTextInteraction(library: Library, item: PlayItem, selection: BookSelection): BookTextInteraction {
    val rows by remember(library, item) { library.bookHighlightsOf(item) }.collectAsState(emptyList())
    val current = selection.range
    val selected = MaterialTheme.colorScheme.primary.copy(alpha = HIGHLIGHT_ALPHA)
    val backgrounds = remember(rows, current, selected) {
        buildList {
            rows.filter { it.startOffset >= 0 && it.endOffset > it.startOffset }.forEach { row ->
                add(BookTextHighlight(BookTextRange(row.startOffset, row.endOffset), row.color.swatch().copy(alpha = HIGHLIGHT_ALPHA)))
            }
            if (current != null) add(BookTextHighlight(current, selected))
        }
    }
    val targets = remember { BookTextTargets() }
    val anchor = selection.anchor
    return BookTextInteraction(backgrounds, targets, anchor, selection::start, selection::extend) { selection.tap(it, rows) }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun BookSelectionActions(
    library: Library,
    item: PlayItem,
    document: BookDocument,
    selection: BookSelection,
    modifier: Modifier = Modifier,
    onEditNote: (BookHighlight) -> Unit,
) {
    val range = selection.range
    val chosen = selection.chosen
    val quote = remember(document, range, chosen) { range?.let(document::selectedText) ?: chosen?.quote.orEmpty() }
    // why: clearing the selection removes these actions from composition, which would cancel a scope they own; the library's scope outlives them
    val scope = library.scope
    val copy = rememberTextCopier()
    Surface(modifier.testTag("book-selection-actions"), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        FlowRow(
            Modifier.padding(horizontal = Spacing.sm),
            horizontalArrangement = Arrangement.Center,
        ) {
            TextButton(
                onClick = {
                    copy(quote)
                    selection.clear()
                },
                enabled = quote.isNotBlank(),
            ) {
                Text(stringResource(Res.string.book_highlight_copy))
            }
            BookHighlightColorMenu(editing = chosen != null, enabled = quote.isNotBlank()) { color ->
                selection.clear()
                scope.launch {
                    if (chosen != null) {
                        library.setBookHighlightColor(chosen.id, color)
                    } else if (range != null) {
                        library.addBookHighlight(item, range.start, range.end, quote, color)
                    }
                }
            }
            if (chosen != null) {
                TextButton(onClick = { onEditNote(chosen) }) {
                    Text(stringResource(if (chosen.note == null) Res.string.book_note_add else Res.string.book_note_edit))
                }
                TextButton(onClick = {
                    selection.clear()
                    scope.launch { library.deleteBookHighlight(chosen.id) }
                }) {
                    Text(stringResource(Res.string.book_highlight_delete))
                }
            }
            TextButton(onClick = selection::clear) { Text(stringResource(Res.string.book_highlight_clear)) }
        }
    }
}

@Composable
private fun BookHighlightColorMenu(editing: Boolean, enabled: Boolean, onPick: (BookHighlightColor) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }, enabled = enabled) {
            Text(stringResource(if (editing) Res.string.book_highlight_color else Res.string.book_highlight_add))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            BookHighlightColor.entries.forEach { color ->
                DropdownMenuItem(
                    text = { Text(stringResource(color.label())) },
                    leadingIcon = { Box(Modifier.size(Spacing.md).background(color.swatch(), CircleShape)) },
                    onClick = {
                        expanded = false
                        onPick(color)
                    },
                )
            }
        }
    }
}

private fun BookHighlightColor.swatch(): Color = when (this) {
    BookHighlightColor.YELLOW -> Color(0xFFF5C542)
    BookHighlightColor.GREEN -> Color(0xFF53A865)
    BookHighlightColor.BLUE -> Color(0xFF498BDC)
    BookHighlightColor.PINK -> Color(0xFFDA6397)
}

private fun BookHighlightColor.label() = when (this) {
    BookHighlightColor.YELLOW -> Res.string.book_highlight_yellow
    BookHighlightColor.GREEN -> Res.string.book_highlight_green
    BookHighlightColor.BLUE -> Res.string.book_highlight_blue
    BookHighlightColor.PINK -> Res.string.book_highlight_pink
}
