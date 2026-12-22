package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Tag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ChapterSet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SeriesChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.chapterRanges
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.pickChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.shelved
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.Volume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.trackTags
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChapterSelectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CoverViewer
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButtonStyle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderDescription
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NotifyBellAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesItemsUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ShelfPanes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ShelfWords
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceRecovery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubscribeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguageChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VolumeActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VolumeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VolumeDialogs
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberCoverPicker
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSeriesBody
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTitleLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTitleLanguageChipState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.seriesBody
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shelfLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.show
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.span
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.library.rememberBookFilePicker
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.AddToMediaLinkScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_not_here
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_open_file
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_remove_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_continue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_continue_plain
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_all_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_nothing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_pick
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_following
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_play_first
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_read_first
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_unfollow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_unfollow_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_unfollow_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_anilist
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_mal
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_linked_anilist
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_linked_mal
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_remove_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_remove_title
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagChips
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.LibraryButton
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.LibraryDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.TrackerLinkDialog
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_menu
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_play
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_cover_change
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_cover_view
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_follow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_more
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Clock

/** A series page (ADR 0019): everything it shows and does is [viewModel]'s; an entry's tap goes to [onPlay]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SeriesScreen(route: SeriesRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit, viewModel: SeriesViewModel = koinViewModel(parameters = seriesParameters(route))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extensions = koinInject<ExtensionRepository>()
    val device = koinInject<DeviceState>()
    val info = state.info
    val sub = state.subscription
    val followed = state.followed
    val settings = state.settings
    val installedExtensions = settings.sources.installed.orEmpty()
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
    val kept = keptLanguagesFor(keptStored, Locale.current.toLanguageTag())
    val series = info?.series
    val titleLanguage = rememberTitleLanguage(viewModel.titleLanguages, route.source, series, kept)
    val chipState = rememberTitleLanguageChipState()
    val shownTitle = titleLanguage.text?.title ?: series?.title ?: route.title.orEmpty()
    val shownDescription = titleLanguage.text?.description?.takeIf { it.isNotBlank() } ?: series?.description
    val scale = settings.scale
    val items = SeriesItemsUi(state.items.statuses, viewModel.menu, viewModel::sfwOff, state.items.covers, viewModel::setOwnCover)
    val body = rememberSeriesBody(viewModel.sections, items, route.source, route.seriesId, info, state.reload, tracked?.type, selectable = true) { viewModel.settled() }
    val shelfState = body.shelfState
    // why: a volume dialog holds the shelf's own volumes and the picked chapters, which a saved state cannot hold, so the page keeps it
    var volumeDialog by remember(route) { mutableStateOf<VolumeDialog?>(null) }
    val terms = body.terms
    val notices = LocalNotices.current
    val shell = LocalShell.current
    // why: docs/library.md, the source's tags when it gives them (they carry ids it can list), else its genres by name
    val seriesTags = series?.let { s -> s.tags.ifEmpty { s.genres.map { Tag("", it) } } }.orEmpty()
    val customCover = state.customCover?.bytes
    val context = LocalPlatformContext.current
    val cover: Any? = customCover ?: (series?.poster ?: route.poster)?.let { sourceImageModel(context, it, route.source) }
    val coverShape = cardShape(series?.type ?: tracked?.type ?: ContentType.COMIC, ItemKind.SERIES)
    val pickCover = rememberCoverPicker(viewModel::setCover, scope, notices)
    // why: the page's scope, not the sheet's, so the queueing outlives the sheet closing
    val queuing = rememberActionRunner(describe = { getString(body.words.queueFailed, it.errorText()) }, report = { notices.show(it) })
    val queue: (suspend () -> Int) -> Unit = { start ->
        queuing.run {
            val n = start()
            notices.show(if (n == 0) getString(Res.string.series_download_nothing) else getPluralString(body.words.queued, n, n))
        }
    }
    val downloadChapters: (List<SeriesChapter>) -> Unit = { chapters -> queue { viewModel.downloadChapters(chapters) } }
    val downloadVolume: (Volume) -> Unit = { v ->
        body.shelf?.let { shelf -> queue { viewModel.downloadChapters(shelf.toDownload(v.id).map { SeriesChapter(it, false, false) }) } }
    }
    val volumeActions = VolumeActions(downloadVolume, { volumeDialog = it }) { v -> viewModel.deleteVolume(v.id) }

    val continuing = state.continuing

    val resume = continuing != null
    val target = continuing?.item ?: body.first

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        // why: docs/ui.md, the page can be a detail pane, so the header's layout follows the page's own size class
        val compactPage = !paneSizeClass(width).atLeastMedium
        val seriesDensity = settings.density
        val scroll = rememberBarScroll(BarKind.Small)
        val workLanguageAction = series?.takeIf { it.languages.size >= 2 }
        val bellAction = sub?.takeIf { followed }
        // why: docs/library.md, on a compact page the chip's More languages button moves to the overflow menu
        val chipMoreInline = !compactPage
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            // why: the name sits in the bar beside Back (Material's small top app bar), so the header below does not repeat it
            if (shelfState != null && shelfState.selected.isNotEmpty()) {
                ChapterSelectionBar(body.words, shelfState.selectedEntries, { body.shelf?.clearSelection() }) { volumeDialog = VolumeDialog.Move }
            } else {
                AppBar(shownTitle, onBack = onBack, scroll = scroll) {
                    if (titleLanguage.visible) {
                        TitleLanguageChip(titleLanguage, Modifier.padding(start = Spacing.sm), chipState, showMoreButton = chipMoreInline)
                    }
                    workLanguageAction?.let { s ->
                        WorkLanguagesAction(s, settings.workLanguages, settings.readingLanguages) { tags -> viewModel.pickLanguages(s, tags) }
                    }
                    if (!body.shelved) ViewAction(LayoutScreen.SERIES, seriesDensity, width, viewModel::setDensity)
                    bellAction?.let { s -> NotifyBellAction(s.notify, viewModel::setNotify, s.showInInbox, viewModel::setShowInInbox) }
                    OverflowAction { close ->
                        if (titleLanguage.visible && titleLanguage.moreLanguages.isNotEmpty() && !chipMoreInline) {
                            OverflowItem(stringResource(CoreRes.string.title_language_more), Icons.Default.Translate) {
                                close()
                                chipState.pickerOpen = true
                            }
                        }
                        if (isLocal && hasCopy) {
                            OverflowItem(stringResource(Res.string.local_remove), Icons.Default.Delete, enabled = series != null) {
                                close()
                                viewModel.show(SeriesDialog.REMOVE_COPY)
                            }
                        }
                        if (body.shelved) {
                            OverflowItem(stringResource(Res.string.series_download_pick), Icons.Default.Download, enabled = series != null) {
                                close()
                                viewModel.show(SeriesDialog.DOWNLOAD)
                            }
                        }
                        if (body.shelved) {
                            OverflowItem(stringResource(body.words.new), Icons.Default.Add, enabled = series != null) {
                                close()
                                volumeDialog = VolumeDialog.Create()
                            }
                        }
                        if (body.shelved) {
                            OverflowItem(stringResource(CoreRes.string.series_organize), Icons.Default.Tune, enabled = series != null) {
                                close()
                                volumeDialog = VolumeDialog.Organize
                            }
                        }
                        if (body.shelved && shelfState?.custom?.isNotEmpty() == true) {
                            OverflowItem(stringResource(body.words.restore), Icons.Default.Restore) {
                                close()
                                volumeDialog = VolumeDialog.Restore
                            }
                        }
                        OverflowItem(stringResource(CoreRes.string.series_cover_change), Icons.Default.Image) {
                            close()
                            pickCover()
                        }
                        OverflowItem(stringResource(CoreRes.string.media_link_menu), Icons.Default.Link) {
                            close()
                            viewModel.show(SeriesDialog.LINK)
                        }
                        tracked?.takeIf { it.type in TRACKER_TYPES }?.let { w ->
                            TrackerLinkItems(state.items.trackers, state.items.trackerLinks) { service ->
                                close()
                                viewModel.linkTracker(service)
                            }
                        }
                    }
                }
            }
            LoadingBar(refreshing)
            val header: @Composable (Dp, Dp, Boolean, Boolean) -> Unit = { inset, headerWidth, compact, beside ->
                val bannerHeight = ((headerWidth - inset * 2) / 6).coerceAtMost(120.dp)
                Column(Modifier.padding(horizontal = inset, vertical = Spacing.sm)) {
                    series?.banner?.let {
                        Box(Modifier.padding(bottom = Spacing.md).fillMaxWidth().height(bannerHeight).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            AsyncImage(sourceImageModel(context, it, route.source), null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop)
                        }
                    }
                    Row {
                        Box(
                            Modifier.width(if (compact) 96.dp else 120.dp).aspectRatio(coverShape.aspect).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable(onClickLabel = stringResource(CoreRes.string.series_cover_view), role = Role.Button) { viewModel.show(SeriesDialog.COVER) }.testTag("series-cover"),
                        ) {
                            cover?.let { AsyncImage(it, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop) }
                        }
                        Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                            series?.year?.toString()?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(sourceLabel(route.source, installedExtensions), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    FlowRow(Modifier.padding(top = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        target?.let { t ->
                            val label = t.entry?.let { entryLabel(terms, it.section, it.number) }
                            val comic = t.type.readable
                            HeaderButton(
                                if (comic) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.PlayArrow,
                                when {
                                    label == null && resume -> stringResource(Res.string.series_continue_plain)
                                    label == null -> stringResource(if (comic) Res.string.series_read else CoreRes.string.player_play)
                                    resume -> stringResource(Res.string.series_continue, label)
                                    else -> stringResource(if (comic) Res.string.series_read_first else Res.string.series_play_first, label)
                                },
                                { onPlay(t) },
                                HeaderButtonStyle.PRIMARY,
                            )
                        }
                        LibraryButton(tracked, enabled = series != null) { viewModel.show(SeriesDialog.EDIT) }
                        // why: docs/library.md, saving and following are two actions, and a book on this device has no source to follow
                        if (!isLocal) FollowButton(followed, enabled = series != null || followed) { viewModel.show(if (followed) SeriesDialog.UNFOLLOW else SeriesDialog.FOLLOW) }
                        if (body.shelved) HeaderButton(Icons.Default.Download, stringResource(Res.string.series_download_pick), { viewModel.show(SeriesDialog.DOWNLOAD) }, HeaderButtonStyle.TONAL, enabled = series != null)
                    }
                    TagChips(seriesTags, state.browsesTags, Modifier.padding(top = Spacing.sm)) { t -> shell.nav.openTag(TagRoute(route.source, t.id, t.name)) }
                    shownDescription?.takeIf { it.isNotBlank() }?.let { HeaderDescription(it, LinkContext(route.source), viewModel.links, viewModel.menu, onPlay, startExpanded = beside) }
                    info?.error?.let { msg ->
                        val cause = info.errorCause
                        if (cause != null && diagnoseSourceError(cause) != SourceErrorKind.OTHER) {
                            SourceRecovery(cause, viewModel::refresh, extensions, device, Modifier.padding(top = Spacing.sm))
                        } else {
                            Text(stringResource(CoreRes.string.series_failed, msg), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            HeaderBeside(width, "series", { inset, w -> header(inset, w, true, true) }) { mainWidth, beside ->
                val layout = if (body.shelved) shelfLayout(mainWidth) else gridLayout(seriesDensity, mainWidth)
                // why: ADR 0019 and docs/library.md, from a medium pane the shelf and the chosen volume's entries sit side by side, for one volume or several
                val volumePanes = body.shelved && shelfState != null && !shelfState.noEntries && paneSizeClass(mainWidth).atLeastMedium
                val loadRecovery = sourceRecovery(body.page?.errorCause) { body.section?.id?.let(body.retry) }
                    ?: sourceRecovery(shelfState?.open?.errorCause) { shelfState?.open?.id?.let { body.shelf?.retry(it) } }
                    ?: sourceRecovery(shelfState?.walkErrorCause) { body.shelf?.retryWalk() }
                RefreshBox(refreshing, { viewModel.refresh() }) {
                    if (volumePanes) {
                        if (loadRecovery != null) {
                            Column(Modifier.fillMaxSize()) {
                                SourceRecovery(loadRecovery.first, loadRecovery.second, extensions, device, Modifier.padding(horizontal = Spacing.md))
                                Box(Modifier.weight(1f)) {
                                    ShelfPanes(body, shelfState, mainWidth, if (beside) null else ({ w -> header(Spacing.sm, w, true, false) }), onPlay, volumeActions)
                                }
                            }
                        } else {
                            ShelfPanes(body, shelfState, mainWidth, if (beside) null else ({ w -> header(Spacing.sm, w, true, false) }), onPlay, volumeActions)
                        }
                    } else {
                        MediaGrid(layout) {
                            if (!beside) item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header(layout.inset, mainWidth, compactPage, false) }
                            if (loadRecovery != null) {
                                item(key = "load-recovery", span = { GridItemSpan(maxLineSpan) }, contentType = "note") {
                                    SourceRecovery(loadRecovery.first, loadRecovery.second, extensions, device, Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm))
                                }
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
                            } else {
                                seriesBody(body, layout, volumeActions, onPlay)
                            }
                        }
                    }
                }
            }
        }
    }

    VolumeDialogs(viewModel.volumeEvents, body, volumeDialog) { volumeDialog = it }
    if (state.shows(SeriesDialog.COVER)) {
        CoverViewer(
            cover,
            series?.title ?: route.title.orEmpty(),
            pickCover,
            onReset = if (customCover != null) viewModel::resetCover else null,
        ) { viewModel.hide(SeriesDialog.COVER) }
    }
    if (state.shows(SeriesDialog.DOWNLOAD)) series?.let { s -> DownloadChaptersSheet(body.words, s.id, { viewModel.seriesChapters(s.title) }, downloadChapters) { viewModel.hide(SeriesDialog.DOWNLOAD) } }
    if (state.shows(SeriesDialog.LINK)) {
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
    state.trackerLinking?.let { service -> tracked?.let { w -> TrackerLinkDialog(w, service, state.items.trackerLinks[service], viewModel.trackerEvents) { viewModel.linkTracker(null) } } }
    if (state.shows(SeriesDialog.FOLLOW)) {
        series?.let { s ->
            SubscribeDialog(state.items.grouped, route.source, CreatorRef(s.id, s.title, s.poster), { viewModel.hide(SeriesDialog.FOLLOW) }, series = true) { ids, names ->
                viewModel.follow(s, ids, names)
            }
        }
    }
    if (state.shows(SeriesDialog.EDIT)) {
        series?.let { s ->
            val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()).toString() }
            LibraryDialog(
                tracked ?: viewModel.newWork(s),
                scale = scale,
                today = today,
                tags = trackTags(state.allTracked),
                onSave = viewModel::save,
                onRemove = if (tracked != null) ({ viewModel.show(SeriesDialog.REMOVE_TRACKING) }) else null,
                onDismiss = { viewModel.hide(SeriesDialog.EDIT) },
            )
        }
    }
    if (state.shows(SeriesDialog.REMOVE_TRACKING)) {
        ConfirmDialog(
            title = stringResource(Res.string.tracking_remove_title, series?.title ?: route.title.orEmpty()),
            text = stringResource(Res.string.tracking_remove_body),
            confirmLabel = stringResource(Res.string.tracking_remove),
            destructive = true,
            onConfirm = { viewModel.removeTracking() },
            onDismiss = { viewModel.hide(SeriesDialog.REMOVE_TRACKING) },
        )
    }
    if (state.shows(SeriesDialog.REMOVE_COPY)) {
        val name = series?.title ?: route.title.orEmpty()
        ConfirmDialog(
            title = stringResource(Res.string.local_remove),
            text = stringResource(Res.string.local_remove_confirm, name),
            confirmLabel = stringResource(Res.string.local_remove),
            destructive = true,
            onConfirm = { viewModel.removeCopy() },
            onDismiss = { viewModel.hide(SeriesDialog.REMOVE_COPY) },
        )
    }
    if (state.shows(SeriesDialog.UNFOLLOW)) {
        ConfirmDialog(
            title = stringResource(Res.string.series_unfollow_title, series?.title ?: route.title.orEmpty()),
            text = stringResource(Res.string.series_unfollow_body),
            confirmLabel = stringResource(Res.string.series_unfollow),
            icon = Icons.Default.Close,
            onConfirm = { viewModel.unfollow() },
            onDismiss = { viewModel.hide(SeriesDialog.UNFOLLOW) },
        )
    }
}

/** Follow, or Following, which offers to stop: whether the work's new entries reach the Feed, apart from the library and from its notification bell. */
@Composable
private fun FollowButton(followed: Boolean, enabled: Boolean, onClick: () -> Unit) = if (followed) {
    HeaderButton(Icons.Default.Check, stringResource(Res.string.series_following), onClick, HeaderButtonStyle.OUTLINED, enabled)
} else {
    HeaderButton(Icons.Default.Add, stringResource(CoreRes.string.series_follow), onClick, HeaderButtonStyle.TONAL, enabled)
}

/**
 * The entry picker of a shelved series (#150, docs/library.md): which chapters or episodes (unread, read or all) and how many, over every entry of the series
 * ([loadChapters]), skipping the ones already downloaded; [onDownload] queues the pick.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadChaptersSheet(words: ShelfWords, seriesId: String, loadChapters: suspend () -> List<SeriesChapter>, onDownload: (List<SeriesChapter>) -> Unit, onDismiss: () -> Unit) {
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
            val sets = listOf(ChapterSet.UNREAD to words.pickUnfinished, ChapterSet.READ to words.pickFinished, ChapterSet.ALL to CoreRes.string.common_all)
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

private val TRACKER_TYPES = setOf(ContentType.VIDEO, ContentType.LIVE, ContentType.COMIC)

// why: only recognized failures are classified and rendered; each retries the operation that failed
private fun sourceRecovery(cause: Throwable?, retry: () -> Unit): Pair<Throwable, () -> Unit>? = cause?.takeIf { diagnoseSourceError(it) != SourceErrorKind.OTHER }?.let { it to retry }

// why: linking is the user's choice (docs/library.md), so each tracker the user is [signedIn] to gets an item, worded as a change when the work is already linked.
@Composable
private fun TrackerLinkItems(signedIn: List<TrackerService>, links: Map<TrackerService, String>, onPick: (TrackerService) -> Unit) {
    for (service in signedIn) {
        val anilist = service == TrackerService.ANILIST
        val label = when {
            service in links -> if (anilist) Res.string.tracker_linked_anilist else Res.string.tracker_linked_mal
            else -> if (anilist) Res.string.tracker_link_anilist else Res.string.tracker_link_mal
        }
        OverflowItem(stringResource(label), Icons.Default.Link) { onPick(service) }
    }
}
