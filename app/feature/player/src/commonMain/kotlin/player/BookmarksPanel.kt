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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.bookmarks_add_here
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.bookmarks_item_empty
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookmarkNoteDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookmarkRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.bookmarks_edit
import org.jetbrains.compose.resources.stringResource

/** The side panel's Bookmarks tab: the item's bookmarks by position, tap to seek, plus a button that adds one at [positionMillis]. */
@Composable
fun BookmarksPanel(
    bookmarks: PlayerBookmarks,
    positionMillis: Long,
    canAdd: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf<Bookmark?>(null) }
    LazyColumn(modifier, contentPadding = PaddingValues(vertical = Spacing.xs)) {
        item(key = "add") {
            FilledTonalButton(bookmarks.onAdd, Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.xs), enabled = canAdd) {
                Icon(Icons.Default.Flag, null)
                Text(stringResource(PlayerRes.string.bookmarks_add_here, formatTime(positionMillis)), Modifier.padding(start = Spacing.sm))
            }
        }
        if (bookmarks.list.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(PlayerRes.string.bookmarks_item_empty),
                    Modifier.padding(Spacing.gutter),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(bookmarks.list, key = { it.id }) { b ->
            BookmarkRow(b, { onSeek(b.positionMillis) }, { editing = b }, { bookmarks.onDelete(b.id) })
        }
    }
    editing?.let { b ->
        BookmarkNoteDialog(stringResource(CoreRes.string.bookmarks_edit), b.note.orEmpty(), { bookmarks.onNote(b.id, it) }, { editing = null })
    }
}
