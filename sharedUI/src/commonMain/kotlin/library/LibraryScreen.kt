package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.pointerIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.upNext
import io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks.BookmarksScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListDetail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PLAYED_ALPHA
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwipeToRemove
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barColour
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.removeWithUndo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.show
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.DownloadsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.PlaylistsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.queue.QueueScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_already
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_open_file
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_refused_broken
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_refused_drm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_refused_fixed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_clear_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_search
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.TorrentsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.AddToListDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.CollectionContinue
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.CollectionFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.CollectionList
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.FilmDialogs
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.FilmEditEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.MyListsEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.MyListsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.TrackingScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.TrackingViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.WorkListKind
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.continuing
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.rememberAllLists
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_clear_played
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_empty
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_now_playing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_remove
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_removed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_up_next
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okio.Buffer
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * The Library destination: its sections as Material's list-detail layout, the chosen one beside the list or after it. An item plays through
 * [onPlay], a bookmark through [onPlayFrom], and the queue's now playing opens the player through [onShowPlayer].
 */
// why: ADR 0014 follows Material's list-detail layout: the sections are the list pane and the chosen section is the detail pane, side by side on two-pane windows and one after the other (list, then detail, Back to the list) on one
@Composable
internal fun LibraryScreen(
    onPlay: (PlayItem) -> Unit,
    onPlayFrom: (PlayItem, Long) -> Unit,
    onShowPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = koinViewModel(),
    tracking: TrackingViewModel = koinViewModel(),
    suggestions: SuggestionsViewModel = koinViewModel(),
    toLink: ToLinkViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val collection by tracking.uiState.collectAsStateWithLifecycle()
    val kept by viewModel.counts.collectAsStateWithLifecycle()
    val waiting by suggestions.uiState.collectAsStateWithLifecycle()
    // why: the number alone, so an answer of a running search draws nothing here
    val unlinkedState = toLink.uiState.collectAsStateWithLifecycle()
    val unlinked by remember(unlinkedState) { derivedStateOf { unlinkedState.value.total } }
    val counts = remember(kept, waiting.total, unlinked) { kept.copy(suggestions = waiting.total, toLink = unlinked) }
    val gate = LocalContentGate.current
    val visible = remember(collection, gate) { collection.shown(gate) }
    val tracked = visible.rows.orEmpty()
    // why: the saved works as stored, so a library the content gate only hides is not called empty
    val empty = counts.untouched && collection.rows?.isEmpty() == true && collection.continuing.isEmpty()
    val lists = rememberAllLists(collection, gate)
    val section = state.picked ?: state.start
    val tag = state.tag
    val rules = state.rules
    var searchAll by remember { mutableStateOf(false) }
    val sectionState = rememberSaveableStateHolder()
    val select = viewModel::select
    val margin = LocalShell.current.window.windowMargin
    val navigator = LocalShell.current.nav
    val listEvents = remember(viewModel, tracking) {
        MyListsEvents(
            open = { list ->
                when {
                    list.kind == WorkListKind.HAND -> viewModel.pickTag(list.key)

                    // why: All works says what such a list lost and lets its view be changed or deleted
                    list.blocked -> {
                        tracking.openBlocked(list)
                        select(LibrarySection.WORKS)
                    }

                    else -> viewModel.pickRules(list.id)
                }
            },
            create = { name, picks -> if (picks == null) viewModel.pickTag(tracking.createList(name)) else viewModel.pickRules(tracking.createRules(name, picks)) },
            pin = { list, pinned -> if (list.kind == WorkListKind.HAND) tracking.pinList(list.key, pinned) else tracking.pinRules(list.key, pinned) },
            save = tracking::saveRules,
        )
    }
    val filmEvents = remember(tracking) { FilmEditEvents(tracking::saveFilm, tracking::askToRemoveFilm, tracking::removeFilm) { tracking.editFilm(null) } }
    SideEffect(navigator.libraryFocus) {
        navigator.libraryFocus?.let(select)
        navigator.libraryFocus = null
    }
    CompositionLocalProvider(LocalGridMargin provides margin) {
        ListDetail(
            selected = if (state.onSection) section else null,
            onSelect = { s -> if (s == null) viewModel.showList() else select(s) },
            tag = "library",
            modifier = modifier,
            listWidth = Sizes.sideNav,
            anchors = LibraryPaneAnchors,
            cardGap = Spacing.sm,
            listOnChrome = true,
            list = { pane ->
                val padding = PaddingValues(start = Spacing.sm, end = maxOf(Sizes.listGutter, pane.handleReach), bottom = Spacing.xs)
                Column(Modifier.fillMaxSize()) {
                    val nav = LocalShell.current.nav
                    val openBookFile = rememberBookFilePicker(viewModel::importBook) { hash, title -> nav.openSeries(SeriesRoute(LOCAL_SOURCE, hash, title)) }
                    // why: the list's title starts where the icons and headings under it do; a phone's tiles start at the window's margin, as its title does
                    CompositionLocalProvider(LocalGridMargin provides if (pane.twoPane) Spacing.xl else margin) {
                        AppBar(stringResource(Res.string.nav_library), container = if (pane.twoPane) MaterialTheme.colorScheme.surfaceContainer else barColour()) {
                            if (!pane.twoPane) {
                                val all = stringResource(LibrarySection.WORKS.label).replaceFirstChar { it.lowercase() }
                                SearchAction(stringResource(Res.string.tracking_search, all), Modifier.testTag("library-search")) {
                                    searchAll = true
                                    select(LibrarySection.WORKS)
                                }
                            }
                            OverflowAction { close ->
                                OverflowItem(stringResource(Res.string.local_open_file), Icons.Default.AutoStories) {
                                    close()
                                    openBookFile()
                                }
                            }
                        }
                    }
                    if (pane.twoPane) {
                        LibrarySideList(tracked, counts, lists.orEmpty().size, section, padding, select)
                    } else {
                        LibraryHome(tracked, counts, lists.orEmpty().size, select, firstRun = empty) {
                            val continuing = remember(visible) { visible.continuing.continuing(CollectionFilter(), tracked) }
                            if (continuing.isNotEmpty()) CollectionContinue(continuing, visible, margin, onPlay, tracking::next)
                        }
                    }
                }
            },
            detail = { key, pane ->
                val shown = key ?: section
                val bar = SectionBar(stringResource(shown.label), pane.back)
                val width = pane.width
                // why: each list keeps its own place, and the page of them all has it back when one closes
                sectionState.SaveableStateProvider((tag ?: rules)?.takeIf { shown == LibrarySection.LISTS }?.let { "${shown.name}/$it" } ?: shown.name) {
                    when (shown) {
                        LibrarySection.TRACKING -> TrackingScreen(CollectionList(TrackStatus.CURRENT), width, bar, onPlay, viewModel::setTag)

                        LibrarySection.LISTS -> if (tag == null && rules == null) {
                            MyListsScreen(lists, collection, bar, listEvents)
                        } else {
                            BackHandler { viewModel.setTag(null) }
                            // why: the page closes once its list is gone, so it has to read the lists and the state they were made of as one
                            TrackingScreen(CollectionList(tag = tag, rules = rules), width, SectionBar(bar.title) { viewModel.setTag(null) }, onPlay, viewModel::setTag, stored = collection, rules = lists?.firstOrNull { it.id == rules })
                        }

                        LibrarySection.SUGGESTIONS -> SuggestionsScreen(width, bar)

                        LibrarySection.TO_LINK -> ToLinkScreen(width, bar)

                        LibrarySection.QUEUE -> QueueScreen(onPlay, onShowPlayer, width, bar)

                        LibrarySection.HISTORY -> HistoryScreen(onPlay, width, bar)

                        LibrarySection.BOOKMARKS -> BookmarksScreen(onPlay, onPlayFrom, width, bar)

                        LibrarySection.PLAYLISTS -> PlaylistsScreen(onPlay, width, bar)

                        LibrarySection.TORRENTS -> TorrentsScreen(width, bar)

                        LibrarySection.DOWNLOADS -> DownloadsScreen(onPlay, width, bar)

                        LibrarySection.VIDEOS, LibrarySection.MUSIC -> MediaPageScreen(checkNotNull(shown.family), bar.title, collection, tracking::setStatus, tracking::pickLists, tracking::turnSfwOff, width, bar.onBack, onPlay)

                        LibrarySection.TELEGRAM -> TelegramPageScreen(bar.title, tracking::turnSfwOff, width, bar.onBack, onPlay)

                        else -> TrackingScreen(CollectionList(family = shown.family), width, bar, onPlay, viewModel::setTag, startSearch = searchAll, onSearchStarted = { searchAll = false }, untouched = counts.untouched)
                    }
                }
            },
        )
    }
    tracked.firstOrNull { SubKey(it.source, it.seriesId) == collection.listing }?.let { work ->
        AddToListDialog(lists.orEmpty().filter { it.kind == WorkListKind.HAND }, work.tagList.toSet(), { list, on -> tracking.setInList(work, list, on) }, { tracking.addToNewList(work, it) }) { tracking.pickLists(null) }
    }
    FilmDialogs(visible, lists.orEmpty(), gate, filmEvents)
}

// why: the list pane's width snaps to the side list's width or a narrower one
private val LibraryPaneAnchors = listOf(
    PaneExpansionAnchor.Offset.fromStart(Sizes.sideNav - 56.dp),
    PaneExpansionAnchor.Offset.fromStart(Sizes.sideNav),
)

private val BOOK_FILE_EXTENSIONS = setOf("epub", "fb2", "md", "markdown", "txt")

/** What importing a book file came to: the notice to show, and the imported work's id and title when it is on this device. */
internal class BookFileImport(val message: String, val hash: String?, val title: String?)

/** Imports [bytes] (a file named [fileName]) into [books] and says how it went, as [rememberBookFilePicker] tells it; a ViewModel's import. */
internal suspend fun importBookFile(books: LocalBookRepository, bytes: ByteArray, fileName: String? = null): BookFileImport = try {
    val book = books.importBook(Buffer().write(bytes), fileName)
    BookFileImport(getString(if (book.alreadyThere) Res.string.local_already else Res.string.local_added, book.title), book.hash, book.title)
} catch (e: BookRejected) {
    val reason = when (e.reason) {
        BookRejection.DRM -> Res.string.local_refused_drm
        BookRejection.FIXED_LAYOUT -> Res.string.local_refused_fixed
        else -> Res.string.local_refused_broken
    }
    BookFileImport(getString(reason), null, null)
}

/**
 * Open a book file: a function that opens the file picker for an `.epub`, `.fb2`, `.md` or `.txt` file, hands the pick to [import] (a ViewModel's
 * [importBookFile] over `LocalBookRepository`), tells the user how it went and calls [onOpen] with the work's id and title. The file is read once
 * and its place forgotten (docs/reader.md).
 */
@Composable
internal fun rememberBookFilePicker(import: suspend (bytes: ByteArray, fileName: String?) -> BookFileImport, onOpen: (hash: String, title: String) -> Unit): () -> Unit {
    val notices = LocalNotices.current
    val runner = rememberActionRunner()
    val open by rememberUpdatedState(onOpen)
    val picker = rememberFilePickerLauncher(type = FileKitType.File(extensions = BOOK_FILE_EXTENSIONS)) { file ->
        if (file != null) {
            runner.run {
                val result = import(file.readBytes(), file.name)
                notices.show(result.message)
                result.hash?.let { open(it, result.title.orEmpty()) }
            }
        }
    }
    return { picker.launch() }
}
