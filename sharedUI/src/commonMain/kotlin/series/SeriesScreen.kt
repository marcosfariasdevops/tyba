package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ChapterSet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SeriesChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.chapterRanges
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.pickChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.shelved
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.Volume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChapterSelectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CoverViewer
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAppLocale
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPageTitles
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NextReleaseLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PageTitles
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SelectionActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesItemsUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ShelfTools
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ShelfWords
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceRecovery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubscribeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VolumeActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VolumeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VolumeDialogs
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorksNotice
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.incomplete
import io.gitlab.marcosfariasdev.tyba.sharedui.core.keptImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingEntries
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playAll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberAiTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberCoverPicker
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSeriesBody
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTitleLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.seriesBody
import io.gitlab.marcosfariasdev.tyba.sharedui.core.show
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.span
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.titleLanguageInput
import io.gitlab.marcosfariasdev.tyba.sharedui.core.titleRes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.wideNotice
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailContents
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailPage
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSection
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSections
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.rememberDetailPageState
import io.gitlab.marcosfariasdev.tyba.sharedui.library.rememberBookFilePicker
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.AddToMediaLinkScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_not_here
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_open_file
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_remove_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_continue_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_all_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_nothing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_unfollow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_unfollow_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_unfollow_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_files
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_remove_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_remove_title
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.OtherFiles
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.RemoveTorrentDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.TorrentWait
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.AddToListDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.LibraryDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.TrackerLinkDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.lists
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_toc
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_failed
import kotlinx.coroutines.launch
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Clock

/** A series page (ADR 0019): everything it shows and does is [viewModel]'s; an entry's tap goes to [onPlay], and a line of a book's contents to [onPlayFrom], with its place in the text. */
@Composable
internal fun SeriesScreen(
    route: SeriesRoute,
    onPlay: (PlayItem) -> Unit,
    onBack: () -> Unit,
    onPlayFrom: (PlayItem, Long) -> Unit = { item, _ -> onPlay(item) },
    viewModel: SeriesViewModel = koinViewModel(parameters = seriesParameters(route)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extensions = koinInject<ExtensionRepository>()
    val device = koinInject<DeviceState>()
    val works by viewModel.works.collectAsStateWithLifecycle()
    val info = state.info
    val settings = state.settings
    val scope = rememberCoroutineScope()
    val tracked = state.tracked
    val refreshing = state.refreshing
    // why: docs/reader.md, a book on this device has no source to follow; its copy may be missing (never imported here, or removed)
    val isLocal = route.source == LOCAL_SOURCE
    val hasCopy = state.hasCopy
    val nav = LocalShell.current.nav
    val openBookFile = rememberBookFilePicker(viewModel::importBook) { hash, title ->
        if (hash == route.seriesId) viewModel.bookImported() else nav.openSeries(SeriesRoute(LOCAL_SOURCE, hash, title))
    }

    val keptStored by viewModel.keptLanguages.collectAsStateWithLifecycle()
    val kept = keptLanguagesFor(keptStored, LocalAppLocale.current.toLanguageTag())
    val series = info?.series
    val titleLanguage = rememberTitleLanguage(viewModel.titleLanguages, route.source, series, kept)
    val texts = rememberAiTexts(
        route.source,
        route.seriesId,
        TextVariantKind.SERIES,
        remember(series) { series?.titleLanguageInput() },
        titleLanguage,
        sourceLabel(route.source, settings.sources.installed.orEmpty()),
        remember(series) { series?.let { WorkInfo(it.type, it.poster, it.url, it.contentRating, creatorId = it.creator?.id, creatorName = it.creator?.name) } },
        visible = state.visibility(route.source) == ContentVisibility.SHOW,
    )
    // why: who asks for the title of a work wants its list too, where titles are translated on demand
    var asked by rememberSaveable(route) { mutableStateOf(false) }
    var askedFrom by rememberSaveable(route) { mutableStateOf<String?>(null) }
    val scale = settings.scale
    val items = SeriesItemsUi(state.items.statuses, viewModel.menu, viewModel::sfwOff, state.items.covers, viewModel::setOwnCover)
    val sourcesPage = rememberSeriesSources(route)
    val work = seriesWork(state.work, settings.sources, sourcesPage)
    // why: until it is known whose entries they are the page would ask its own source for a list it may not show
    val body = rememberSeriesBody(viewModel.sections, items, route.source, route.seriesId, info.takeIf { state.work.ready }, state.reload, series?.type ?: tracked?.type, selectable = true, pending = state.items.pending, continuing = state.continuing?.item?.itemId, work = work) { viewModel.settled() }
    val sources = detailSources(state, body, sourcesPage, viewModel.work, { viewModel.show(SeriesDialog.SOURCES) }) { viewModel.show(SeriesDialog.ADD_SOURCE) }
    val shelfState = body.shelfState
    // why: a volume dialog holds the shelf's own volumes and the picked chapters, which a saved state cannot hold, so the page keeps it
    var volumeDialog by remember(route) { mutableStateOf<VolumeDialog?>(null) }
    val notices = LocalNotices.current
    val customCover = state.customCover
    val context = LocalPlatformContext.current
    val cover: Any? = customCover?.let { keptImageModel(context, it) } ?: (series?.poster ?: route.poster)?.let { sourceImageModel(context, it, route.source) }
    val pickCover = rememberCoverPicker(viewModel::setCover, scope, notices)
    // why: the page's scope, not the sheet's, so the queueing outlives the sheet closing
    val queuing = rememberActionRunner(describe = { getString(body.words.queueFailed, it.errorText()) }, report = { notices.show(it) })
    val queue: (suspend () -> Int) -> Unit = { start ->
        queuing.run {
            val n = start()
            notices.show(if (n == 0) getString(Res.string.series_download_nothing) else getPluralString(body.words.queued, n, n))
        }
    }
    val carryingOn = rememberActionRunner(report = { notices.show(getString(CoreRes.string.common_failed, it)) })
    val carryOn: () -> Unit = {
        carryingOn.run {
            val next = viewModel.entryToContinue()
            if (next != null) onPlay(next) else notices.show(getString(Res.string.series_continue_none))
        }
    }
    val downloadChapters: (List<SeriesChapter>) -> Unit = { chapters -> queue { viewModel.downloadChapters(chapters) } }
    val downloadVolume: (Volume) -> Unit = { v ->
        body.shelf?.let { shelf -> queue { viewModel.downloadGroup(shelf.toDownload(v.id), work?.picked) } }
    }
    val isTorrent = route.source == TORRENT_SOURCE
    // why: a torrent is grouped by the names of its files
    val volumeActions = VolumeActions(downloadVolume, if (isTorrent) null else ({ volumeDialog = it })) { v -> viewModel.deleteVolume(v.id) }

    val downloadPicked: () -> Unit = {
        val picked = body.picked
        queue { viewModel.download(picked) }
        body.shelf?.clearSelection()
    }
    val select = SelectionActions(
        finish = { finished ->
            viewModel.mark(body.picked, finished)
            body.shelf?.clearSelection()
        },
        download = downloadPicked,
        move = { volumeDialog = VolumeDialog.Move }.takeUnless { isTorrent },
        all = { body.shelf?.pick(body.rows) },
    )
    val loadError = info?.error ?: state.work.error
    val loadCause = info?.errorCause?.takeIf { diagnoseSourceError(it) != SourceErrorKind.OTHER }
    val notice: (@Composable () -> Unit)? = loadError?.let { msg ->
        { if (loadCause != null) SourceRecovery(loadCause, viewModel::refresh, extensions, device) else LoadFailure(stringResource(CoreRes.string.series_failed, msg)) }
    }

    // why: Back undoes the last step, which is the selection, before it leaves the page
    BackHandler(enabled = shelfState?.selected?.isNotEmpty() == true) { body.shelf?.clearSelection() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        // why: docs/ui.md, the page can be a detail pane, so its bar follows the page's own size class: the bar is over the contents alone where the page has its header beside them, so it holds their tools
        val beside = paneSizeClass(width).atLeastExpanded
        val page = rememberDetailPageState()
        val scroll = rememberBarScroll(BarKind.Small)
        val detail = seriesDetail(
            route,
            state,
            body,
            titleLanguage,
            SeriesTexts(texts) { from ->
                asked = true
                // why: a title asked for again has its language already, and the list still goes by the one the person named
                askedFrom = from ?: askedFrom
            },
            SeriesDetailEvents(
                play = onPlay,
                carryOn = carryOn.takeUnless { carryingOn.busy },
                show = viewModel::show,
                volume = { volumeDialog = it },
                pickCover = pickCover,
                notify = viewModel::setNotify,
                inInbox = viewModel::setShowInInbox,
                linkTracker = viewModel::linkTracker,
                mark = viewModel::mark,
                playAll = { list -> scope.launch { playAll(list, viewModel.menu, onPlay) } },
                links = viewModel.links,
                menu = viewModel.menu,
            ),
            notice,
            sources,
        )
        val loadRecovery = sourceRecovery(body.page?.errorCause) { body.section?.id?.let(body.retry) }
            ?: sourceRecovery(shelfState?.open?.errorCause) { shelfState?.open?.id?.let { body.shelf?.retry(it) } }
            ?: sourceRecovery(shelfState?.walkErrorCause) { body.shelf?.retryWalk() }
        // why: a copy that is there and still cannot be read has no section, and the shelf says there is nothing to read
        val isBook = isLocal && series?.sections?.isEmpty() != true
        val filesUnknown = isTorrent && state.torrent?.torrent?.content == null
        // why: the discs of an album or the parts of a book share the page's one tab row with About
        val sections = if (!body.shelved && body.sections.size > 1) DetailSections(body.sections.map { DetailSection(it.id, body.sectionLabel(it)) }, body.section?.id.orEmpty(), body.select) else null
        val rows: LazyGridScope.(GridLayout, ContentRating?) -> Unit = { layout, rating ->
            if (loadRecovery != null) {
                item(key = "load-recovery", span = { GridItemSpan(maxLineSpan) }, contentType = "note") {
                    SourceRecovery(loadRecovery.first, loadRecovery.second, extensions, device, Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm))
                }
            }
            if (works.works?.incomplete == true) {
                item(key = "works-notice", span = { GridItemSpan(maxLineSpan) }, contentType = "note") { WorksNotice(works, viewModel::readOlder, series?.type, wide = layout.width.wideNotice, Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm)) }
            }
            state.next?.takeIf { it.visibility == ContentVisibility.SHOW }?.let { expected ->
                item(key = "next-release", span = { GridItemSpan(maxLineSpan) }, contentType = "note") { NextReleaseLine(expected, Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm)) }
            }
            if (isLocal && !hasCopy) {
                item(key = "not-here", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                    EmptyState(
                        Icons.Default.AutoStories,
                        stringResource(Res.string.local_not_here),
                        Modifier.heightIn(max = 320.dp),
                        actionLabel = stringResource(Res.string.local_open_file),
                        onAction = openBookFile,
                        actionIcon = Icons.Default.AutoStories,
                    )
                }
            } else if (filesUnknown) {
                item(key = "torrent-wait", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") { state.torrent?.let { TorrentWait(it, viewModel::lookAgain, viewModel::addKept) } }
            } else if (isBook) {
                bookContents(info?.contents, shelfState?.progress?.get(route.seriesId), body.first?.let { book -> { offset: Int -> onPlayFrom(book, offset.toLong()) } })
            } else {
                // why: the bar of a selection takes the place of the tools, and a selection is narrowed with them
                seriesBody(body, layout, volumeActions, rating, ownTabs = false, barTools = beside && shelfState?.selected.isNullOrEmpty(), onPlay)
                state.torrent?.torrent?.content?.others?.takeIf { it.isNotEmpty() }?.let { files ->
                    item(key = "other-files", span = { GridItemSpan(maxLineSpan) }, contentType = "files") { OtherFiles(files, Modifier.padding(horizontal = layout.inset, vertical = Spacing.md)) }
                }
            }
        }
        val contents = DetailContents(
            stringResource(
                if (isLocal) {
                    CoreRes.string.book_toc
                } else if (filesUnknown) {
                    Res.string.torrents_files
                } else {
                    body.terms.entry.titleRes()
                },
            ),
            { w -> if (body.shelved || body.audio) body.layout(w) else gridLayout(settings.density, w) },
            items = rows,
            sections = sections,
            loading = body.loadingEntries && !filesUnknown,
        )
        CompositionLocalProvider(LocalPageTitles provides PageTitles(original = texts.title?.state?.original == true, asked = asked, from = askedFrom)) {
            DetailPage(
                detail,
                "series",
                viewModel::sfwOff,
                bar = { bar ->
                    Column {
                        if (shelfState != null && shelfState.selected.isNotEmpty()) {
                            ChapterSelectionBar(body.words, shelfState.selectedEntries, { body.shelf?.clearSelection() }, select)
                        } else {
                            AppBar(bar.title, onBack = onBack, scroll = scroll, container = bar.container) {
                                series?.takeIf { it.languages.size >= 2 }?.let { s ->
                                    WorkLanguagesAction(s, settings.workLanguages, settings.readingLanguages) { tags -> viewModel.pickLanguages(s, tags) }
                                }
                                if (!body.shelved && !body.audio) ViewAction(LayoutScreen.SERIES, settings.density, width, viewModel::setDensity)
                                if (bar.beside && !isBook && !body.shelved) ShelfTools(body, bar.rating) { scope.launch { page.contentsGrid.animateScrollToItem(0) } }
                                bar.actions()
                            }
                        }
                        LoadingBar(refreshing)
                    }
                },
                barScroll = scroll,
                state = page,
                contents = contents,
                refreshing = refreshing,
                onRefresh = viewModel::refresh,
            )
        }
    }

    // why: a series the gate hides has nothing over it either, which would name it
    if (state.visibility(route.source) == ContentVisibility.HIDE) return
    VolumeDialogs(viewModel.volumeEvents, body, volumeDialog) { volumeDialog = it }
    val blurred = state.blurred(route.source)
    SeriesSourcesDialogs(sourcesPage, state, body, viewModel.work, sources?.takeIf { state.shows(SeriesDialog.SOURCES) && !blurred }, { viewModel.hide(SeriesDialog.SOURCES) }, onPlay)
    if (state.shows(SeriesDialog.ADD_SOURCE) && !blurred) AddSourceDialogs(sourcesPage, state, body, viewModel.work, viewModel.sourceSearch) { viewModel.hide(SeriesDialog.ADD_SOURCE) }
    state.same?.takeUnless { blurred }?.let { same -> SameWorkDialog(same, settings.sources, { viewModel.answer(same, join = it) }) { viewModel.hide(SeriesDialog.SAME_WORK) } }
    val name = (texts.title?.shown ?: series?.title ?: route.title.orEmpty()).let { if (blurred) it.masked() else it }
    if (state.shows(SeriesDialog.COVER) && !blurred) {
        CoverViewer(
            cover,
            name,
            pickCover,
            onReset = if (customCover != null) viewModel::resetCover else null,
        ) { viewModel.hide(SeriesDialog.COVER) }
    }
    if (state.shows(SeriesDialog.DOWNLOAD)) series?.let { s -> DownloadChaptersSheet(body.words, body.unfinishedLabel, body.finishedLabel, s.id, { viewModel.seriesChapters(s.title) }, downloadChapters) { viewModel.hide(SeriesDialog.DOWNLOAD) } }
    if (state.shows(SeriesDialog.LINK) && !blurred) {
        val s = series
        val member = NewMember(
            MemberKey(route.source, SubscriptionKind.SERIES, route.seriesId),
            s?.title ?: route.title ?: route.seriesId,
            s?.poster ?: route.poster,
            s?.url,
            s?.type ?: tracked?.type,
        )
        AddToMediaLinkScreen(member) { viewModel.hide(SeriesDialog.LINK) }
    }
    state.trackerLinking?.takeUnless { blurred }?.let { service -> tracked?.let { w -> TrackerLinkDialog(w, service, state.items.trackerLinks[service], viewModel.trackerEvents) { viewModel.linkTracker(null) } } }
    if (state.shows(SeriesDialog.FOLLOW)) {
        series?.let { s ->
            SubscribeDialog(state.items.grouped, route.source, CreatorRef(s.id, s.title, s.poster), { viewModel.hide(SeriesDialog.FOLLOW) }, series = true, masked = blurred) { ids, names ->
                viewModel.follow(s, ids, names)
            }
        }
    }
    if (state.shows(SeriesDialog.EDIT)) {
        series?.let { s ->
            val today = remember { Clock.System.todayIn(systemTimeZone()).toString() }
            LibraryDialog(
                tracked ?: viewModel.newWork(s),
                scale = scale,
                today = today,
                tags = state.listNames,
                onSave = viewModel::save,
                onRemove = if (tracked != null) ({ viewModel.show(SeriesDialog.REMOVE_TRACKING) }) else null,
                onDismiss = { viewModel.hide(SeriesDialog.EDIT) },
                masked = blurred,
            )
        }
    }
    if (state.shows(SeriesDialog.LISTS)) {
        val gate = LocalContentGate.current
        val lists = remember(state.library, gate) { state.library?.lists(gate) }
        val row = tracked ?: series?.let(viewModel::newWork)
        if (lists != null && row != null) AddToListDialog(lists, tracked?.tagList.orEmpty().toSet(), { list, on -> viewModel.setInList(row, list, on) }, { viewModel.addToNewList(row, it) }, viewModel::closeLists)
    }
    if (state.shows(SeriesDialog.REMOVE_TRACKING)) {
        ConfirmDialog(
            title = stringResource(Res.string.tracking_remove_title, name),
            text = stringResource(Res.string.tracking_remove_body),
            confirmLabel = stringResource(Res.string.tracking_remove),
            destructive = true,
            onConfirm = { viewModel.removeTracking() },
            onDismiss = { viewModel.hide(SeriesDialog.REMOVE_TRACKING) },
        )
    }
    if (state.shows(SeriesDialog.REMOVE_COPY)) {
        ConfirmDialog(
            title = stringResource(Res.string.local_remove),
            text = stringResource(Res.string.local_remove_confirm, name),
            confirmLabel = stringResource(Res.string.local_remove),
            destructive = true,
            onConfirm = { viewModel.removeCopy() },
            onDismiss = { viewModel.hide(SeriesDialog.REMOVE_COPY) },
        )
    }
    if (state.shows(SeriesDialog.REMOVE_TORRENT)) {
        RemoveTorrentDialog(name, { viewModel.removeTorrent(onBack) }) { viewModel.hide(SeriesDialog.REMOVE_TORRENT) }
    }
    if (state.shows(SeriesDialog.UNFOLLOW)) {
        ConfirmDialog(
            title = stringResource(Res.string.series_unfollow_title, name),
            text = stringResource(Res.string.series_unfollow_body),
            confirmLabel = stringResource(Res.string.series_unfollow),
            icon = Icons.Default.Close,
            onConfirm = { viewModel.unfollow() },
            onDismiss = { viewModel.hide(SeriesDialog.UNFOLLOW) },
        )
    }
}

/**
 * The entry picker of a shelved series or a podcast (#150, docs/library.md): which chapters or episodes ([unfinished], [finished] or all) and how many, over every entry of the series
 * ([loadChapters]), skipping the ones already downloaded; [onDownload] queues the pick.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadChaptersSheet(
    words: ShelfWords,
    unfinished: StringResource,
    finished: StringResource,
    seriesId: String,
    loadChapters: suspend () -> List<SeriesChapter>,
    onDownload: (List<SeriesChapter>) -> Unit,
    onDismiss: () -> Unit,
) {
    var set by rememberSaveable { mutableStateOf(ChapterSet.UNREAD) }
    // why: 0 is "all"; a primitive state avoids boxing a nullable Int
    var limit by rememberSaveable { mutableIntStateOf(10) }
    // why: the entries load once per series; a new loader lambda must not load them again
    val currentLoad by rememberUpdatedState(loadChapters)
    val loaded by produceState<Result<List<SeriesChapter>>?>(null, seriesId) {
        value = runCatchingExceptions {
            Result.success(currentLoad())
        }.getOrElse { e ->
            Result.failure(e)
        }
    }
    val chapters = loaded?.getOrNull()
    val pool = chapters?.let { pickChapters(it, set, null) }
    val picked = chapters?.let { pickChapters(it, set, limit.takeIf { n -> n > 0 }) }.orEmpty()
    val label: @Composable (String) -> Unit = { Text(it, Modifier.padding(top = Spacing.lg, bottom = Spacing.sm), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
    ModalBottomSheet(onDismiss) {
        Column(Modifier.padding(horizontal = Spacing.xl).padding(bottom = Spacing.xl).testTag("series-download-sheet")) {
            Text(stringResource(words.pickTitle), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            label(stringResource(words.pickWhich))
            val sets = listOf(ChapterSet.UNREAD to unfinished, ChapterSet.READ to finished, ChapterSet.ALL to CoreRes.string.common_all)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                sets.forEachIndexed { i, (v, name) ->
                    SegmentedButton(set == v, { set = v }, SegmentedButtonDefaults.itemShape(i, sets.size)) { Text(stringResource(name), maxLines = 1) }
                }
            }
            label(stringResource(Res.string.series_download_count))
            val limits = listOf(5, 10, 20, 0)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                limits.forEachIndexed { i, v ->
                    SegmentedButton(limit == v, { limit = v }, SegmentedButtonDefaults.itemShape(i, limits.size)) {
                        Text(v.takeIf { it > 0 }?.toString() ?: pool?.let { stringResource(Res.string.series_download_all_count, it.size) } ?: stringResource(CoreRes.string.common_all), maxLines = 1)
                    }
                }
            }
            Surface(Modifier.fillMaxWidth().padding(top = Spacing.lg), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Column(Modifier.padding(Spacing.md).heightIn(min = 44.dp), verticalArrangement = Arrangement.Center) {
                    val failure = loaded?.exceptionOrNull()
                    when {
                        loaded == null -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)

                        failure != null -> Text(stringResource(words.pickLoadFailed, failure.errorText()), color = MaterialTheme.colorScheme.error)

                        else -> {
                            Text(
                                if (picked.isEmpty()) {
                                    stringResource(words.pickNone)
                                } else {
                                    pluralStringResource(words.pickSummary, picked.size, picked.size, chapterRanges(picked.mapNotNull { it.item.entry?.number }))
                                },
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(stringResource(words.pickSkipped), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
                TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) }
                Button({
                    onDownload(picked)
                    onDismiss()
                }, enabled = picked.isNotEmpty(), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                    Icon(Icons.Default.Download, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(pluralStringResource(Res.plurals.series_download_confirm, picked.size, picked.size))
                }
            }
        }
    }
}

// why: only recognized failures are classified and rendered; each retries the operation that failed
private fun sourceRecovery(cause: Throwable?, retry: () -> Unit): Pair<Throwable, () -> Unit>? = cause?.takeIf { diagnoseSourceError(it) != SourceErrorKind.OTHER }?.let { it to retry }
