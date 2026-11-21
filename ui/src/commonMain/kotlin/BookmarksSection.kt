package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.core.library.Bookmark
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.bookmarks
import io.gitlab.marcosfariasdev.tyba.core.library.deleteBookmark
import io.gitlab.marcosfariasdev.tyba.core.library.groupBookmarks
import io.gitlab.marcosfariasdev.tyba.core.library.setBookmarkNote
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Library › Bookmarks: every bookmark under its item, the item with the newest bookmark first; tapping one plays the item from there. */
@Composable
internal fun BookmarksSection(library: Library, width: Dp, tabs: @Composable () -> Unit) {
    val player = LocalPlayerUi.current
    // why: null until the first query answers, so the first frame is a skeleton and not "no bookmarks"
    val all by remember(library) { library.bookmarks() }.collectAsState(null)
    val groups = remember(all) { all?.let(::groupBookmarks) }
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Bookmark?>(null) }
    val layout = GridLayout(FeedDensity.LIST, width, multiColumnList = false)
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(Routes.LIBRARY, gridState)

    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(Res.string.nav_library))
        tabs()
        when {
            groups == null -> MediaGrid(layout) { loadingSkeletons(layout) }
            groups.isEmpty() -> EmptyState(Icons.Default.Flag, stringResource(Res.string.bookmarks_empty))
            else -> MediaGrid(layout, gridState) {
                groups.forEach { g ->
                    item(key = "item/${g.item.source}/${g.item.itemId}", span = { GridItemSpan(maxLineSpan) }, contentType = "item") {
                        MediaEntry(g.item, { player.open(g.item) }, layout)
                    }
                    items(g.bookmarks.size, key = { "b/${g.bookmarks[it].id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "bookmark" }) { i ->
                        val b = g.bookmarks[i]
                        BookmarkRow(
                            b, { player.open(g.item, b.positionMillis) }, { editing = b },
                            { scope.launch { library.deleteBookmark(b.id) } },
                        )
                    }
                }
            }
        }
    }
    editing?.let { b ->
        BookmarkNoteDialog(stringResource(Res.string.bookmarks_edit), b.note.orEmpty(), { scope.launch { library.setBookmarkNote(b.id, it) } }, { editing = null })
    }
}
