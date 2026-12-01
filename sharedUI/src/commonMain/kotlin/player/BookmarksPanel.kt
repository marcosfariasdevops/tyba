package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.deleteBookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setBookmarkNote
import io.gitlab.marcosfariasdev.tyba.sharedui.BookmarkNoteDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.BookmarkRow
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_add_here
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_edit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_item_empty
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The side panel's Bookmarks tab: the item's bookmarks by position, tap to seek, plus a button that adds one at [positionMillis]. */
@Composable
internal fun BookmarksPanel(
    library: Library,
    bookmarks: List<Bookmark>,
    positionMillis: Long,
    canAdd: Boolean,
    onAdd: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Bookmark?>(null) }
    LazyColumn(modifier, contentPadding = PaddingValues(vertical = Spacing.xs)) {
        item(key = "add") {
            FilledTonalButton(onAdd, Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.xs), enabled = canAdd) {
                Icon(Icons.Default.Flag, null)
                Text(stringResource(Res.string.bookmarks_add_here, formatTime(positionMillis)), Modifier.padding(start = Spacing.sm))
            }
        }
        if (bookmarks.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(Res.string.bookmarks_item_empty),
                    Modifier.padding(Spacing.gutter),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(bookmarks, key = { it.id }) { b ->
            BookmarkRow(b, { onSeek(b.positionMillis) }, { editing = b }, { scope.launch { library.deleteBookmark(b.id) } })
        }
    }
    editing?.let { b ->
        BookmarkNoteDialog(stringResource(Res.string.bookmarks_edit), b.note.orEmpty(), { scope.launch { library.setBookmarkNote(b.id, it) } }, { editing = null })
    }
}
