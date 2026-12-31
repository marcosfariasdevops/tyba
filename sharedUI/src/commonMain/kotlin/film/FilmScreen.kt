package io.gitlab.marcosfariasdev.tyba.sharedui.film

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.isMarkedFilm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.shelfCardWidth
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.shelfCell
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.shelfGap
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.shelfGrowth
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FilmRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceRecovery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.releaseYear
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberItemPerform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.withoutHidden
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAboutContent
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailContents
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailModel
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailPage
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.visibility
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.SaveToPlaylistScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.film_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.film_remove_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.film_similar
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_remove_title
import io.gitlab.marcosfariasdev.tyba.sharedui.series.LoadFailure
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.LibraryDialog
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_title
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Clock

/**
 * A film's page (docs/library.md): its cover, how far the user is, Watch, Save and Download, what its source says of it, and the works the source lists as like it. All of
 * it is [viewModel]'s. Watch goes to [onPlay], and the card of another work to [onOpen].
 */
@Composable
internal fun FilmScreen(route: FilmRoute, onPlay: (PlayItem) -> Unit, onOpen: (PlayItem) -> Unit, onBack: () -> Unit, viewModel: FilmViewModel = koinViewModel(parameters = filmParameters(route))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extensions = koinInject<ExtensionRepository>()
    val device = koinInject<DeviceState>()
    val item = state.item
    var choosing by rememberSaveable(route) { mutableStateOf(false) }
    val perform = rememberItemPerform(viewModel.menu.perform, item) { choosing = true }
    val menu = viewModel.menu
    // why: hiding the channel is for a list of its videos; here it would leave the page of what it hid
    val context = remember { ItemContext.Menu(channel = false) }
    val offered by remember(menu, item) { menu.offered(item, context) }.collectAsStateWithLifecycle(remember(menu, item) { menu.offeredNow(item, context) })
    val events = FilmEvents(onPlay, perform) { viewModel.show(FilmDialog.EDIT) }
    val notice: (@Composable () -> Unit)? = state.error?.let { e ->
        { if (diagnoseSourceError(e) != SourceErrorKind.OTHER) SourceRecovery(e, viewModel::refresh, extensions, device) else LoadFailure(stringResource(Res.string.film_failed, e.errorText())) }
    }
    val about = filmAbout(state, filmSynopsis(state, viewModel, onPlay))
    val visibility = about.identity.visibility()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scroll = rememberBarScroll(BarKind.Small)
        DetailPage(
            filmDetail(state, beside = paneSizeClass(maxWidth).atLeastExpanded, offered, events, notice),
            "film",
            viewModel::sfwOff,
            bar = { bar ->
                Column {
                    AppBar(bar.title, onBack = onBack, scroll = scroll, container = bar.container) { bar.actions() }
                    LoadingBar(state.loading)
                }
            },
            barScroll = scroll,
            contents = DetailContents(
                stringResource(CoreRes.string.about_title),
                { gridLayout(FeedDensity.LIST, it, multiColumnList = false) },
                items = { layout, _ -> filmContents(state, about, visibility == ContentVisibility.SHOW, layout, menu, onOpen) },
                loading = state.detail == null && state.loading,
            ),
            refreshing = state.loading,
            onRefresh = viewModel::refresh,
        )
    }
    // why: a film the gate hides has nothing over it either, which would name it
    if (visibility == ContentVisibility.HIDE) return
    FilmPageDialogs(state, about.identity.title, visibility == ContentVisibility.BLUR, viewModel::show, viewModel::save, viewModel::remove)
    if (choosing) SaveToPlaylistScreen(item) { choosing = false }
}

/** About and, where the page [shows] what it is of, the works like it: nothing here has a tab, so a phone lists them under the header and a wide window beside it. */
private fun LazyGridScope.filmContents(state: FilmUiState, about: DetailModel, shows: Boolean, layout: GridLayout, menu: ItemMenuEvents, onOpen: (PlayItem) -> Unit) {
    item(key = "film-about", span = { GridItemSpan(maxLineSpan) }, contentType = "about") { DetailAboutContent(about, titled = true, Modifier.padding(horizontal = layout.inset)) }
    val related = state.detail?.related.orEmpty()
    if (shows && related.isNotEmpty()) item(key = "film-similar", span = { GridItemSpan(maxLineSpan) }, contentType = "similar") { SimilarWorks(related, state, layout, menu, onOpen) }
}

/** The [related] works of the film's source as a row of cards, each with its own content rating, under their heading; nothing when the gate hides them all. */
@Composable
private fun SimilarWorks(related: List<Item>, state: FilmUiState, layout: GridLayout, menu: ItemMenuEvents, onOpen: (PlayItem) -> Unit) {
    val source = state.item.source
    val works = remember(related, state.item) { related.distinctBy { it.id }.map { it to it.toPlayItem(source, state.item.sourceId) }.filter { (_, play) -> play.itemId != state.item.itemId } }
        .withoutHidden({ source }, { it.second.contentRating }, { it.second.creatorId })
    if (works.isEmpty()) return
    val gap = shelfGap()
    val compact = !LocalShell.current.window.atLeastMedium
    val room = layout.width - layout.inset * 2
    val covers = shelfCardWidth(CardShape.PORTRAIT, null, room, gap, compact, shelfGrowth())
    // why: among films alone the word says nothing, as in Browse
    val mixed = works.any { !it.second.isMarkedFilm }
    val row = rememberLazyListState()
    Column(Modifier.testTag("film-similar")) {
        SectionHeader(stringResource(Res.string.film_similar), inset = layout.inset)
        HorizontalScrollFrame(row) {
            LazyRow(state = row, contentPadding = PaddingValues(horizontal = (layout.inset - gap / 2).coerceAtLeast(0.dp))) {
                items(works, key = { it.second.itemId }) { (work, play) ->
                    val shape = cardShape(play.type, play.kind)
                    val width = if (shape == CardShape.LANDSCAPE) shelfCardWidth(shape, null, room, gap, compact, shelfGrowth()) else covers
                    val card = remember(width, gap) { GridLayout(FeedDensity(columns = 1), width + gap, fixedColumns = 1) }
                    Box(Modifier.width(width + gap)) {
                        MediaEntry(
                            state.statuses.of(play),
                            menu,
                            { onOpen(play) },
                            card,
                            meta = work.publishedAtMillis?.takeIf { play.isMarkedFilm }?.let { releaseYear(it) } ?: creatorLine(play),
                            cell = shelfCell(width, shape, gap),
                            kindBadge = mixed,
                        )
                    }
                }
            }
        }
    }
}

/** The library editor of the film and the question before it is taken out; [blurred] by the content gate, neither names it. */
@Composable
private fun FilmPageDialogs(state: FilmUiState, title: String, blurred: Boolean, onShow: (FilmDialog?) -> Unit, onSave: (TrackedWork) -> Unit, onRemove: () -> Unit) {
    val editing = state.editing ?: return
    val today = remember { Clock.System.todayIn(systemTimeZone()).toString() }
    LibraryDialog(
        editing,
        scale = state.scale,
        today = today,
        tags = state.lists,
        onSave = onSave,
        onRemove = if (state.work != null) ({ onShow(FilmDialog.REMOVE) }) else null,
        onDismiss = { onShow(null) },
        masked = blurred,
    )
    if (state.removing) {
        ConfirmDialog(
            title = stringResource(Res.string.tracking_remove_title, if (blurred) title.masked() else title),
            text = stringResource(Res.string.film_remove_body),
            confirmLabel = stringResource(Res.string.tracking_remove),
            destructive = true,
            onConfirm = onRemove,
            onDismiss = { onShow(FilmDialog.EDIT) },
        )
    }
}
