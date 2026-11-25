package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.core.download.ChapterSet
import io.gitlab.marcosfariasdev.tyba.core.download.SeriesChapter
import io.gitlab.marcosfariasdev.tyba.core.download.chapterRanges
import io.gitlab.marcosfariasdev.tyba.core.download.pickChapters
import org.jetbrains.compose.resources.pluralStringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.runtime.rememberUpdatedState
import io.gitlab.marcosfariasdev.tyba.core.library.HistoryEntry
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.LinkContext
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.OpensIn
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.opensIn
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.core.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.core.library.MemberKey
import io.gitlab.marcosfariasdev.tyba.core.library.NewMember
import androidx.compose.material.icons.filled.Link
import io.gitlab.marcosfariasdev.tyba.core.library.cachedSectionEntries
import io.gitlab.marcosfariasdev.tyba.core.library.followSeries
import io.gitlab.marcosfariasdev.tyba.core.library.ScoreScalePref
import io.gitlab.marcosfariasdev.tyba.core.library.newTracked
import io.gitlab.marcosfariasdev.tyba.core.library.saveTracked
import io.gitlab.marcosfariasdev.tyba.core.library.trackTags
import io.gitlab.marcosfariasdev.tyba.core.library.trackedWork
import io.gitlab.marcosfariasdev.tyba.core.library.trackedWorks
import io.gitlab.marcosfariasdev.tyba.core.library.untrack
import io.gitlab.marcosfariasdev.tyba.core.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.core.library.SectionWalk
import io.gitlab.marcosfariasdev.tyba.core.library.seriesContinue
import io.gitlab.marcosfariasdev.tyba.core.library.browsesTags
import io.gitlab.marcosfariasdev.tyba.extensionapi.Tag
import io.gitlab.marcosfariasdev.tyba.core.library.customCover
import io.gitlab.marcosfariasdev.tyba.core.library.resetCustomCover
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.filled.Image
import io.gitlab.marcosfariasdev.tyba.core.library.SectionReads
import io.gitlab.marcosfariasdev.tyba.core.library.sectionReads
import io.gitlab.marcosfariasdev.tyba.core.library.seriesInfo
import io.gitlab.marcosfariasdev.tyba.core.library.seriesProgress
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.progress
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import io.gitlab.marcosfariasdev.tyba.core.library.CustomVolume
import io.gitlab.marcosfariasdev.tyba.core.library.Volume
import io.gitlab.marcosfariasdev.tyba.core.library.VolumeBlockPref
import io.gitlab.marcosfariasdev.tyba.core.library.VolumeKind
import io.gitlab.marcosfariasdev.tyba.core.library.addCustomVolume
import io.gitlab.marcosfariasdev.tyba.core.library.allChapters
import io.gitlab.marcosfariasdev.tyba.core.library.clearCustomVolumes
import io.gitlab.marcosfariasdev.tyba.core.library.customVolumes
import io.gitlab.marcosfariasdev.tyba.core.library.deleteCustomVolume
import io.gitlab.marcosfariasdev.tyba.core.library.moveToCustomVolume
import io.gitlab.marcosfariasdev.tyba.core.library.updateCustomVolume
import io.gitlab.marcosfariasdev.tyba.core.library.volumesOf
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.stringResource

/** A series page (ADR 0066); [title] and [poster] fill the header while the series loads. */
@Serializable
internal data class SeriesRoute(val source: String, val seriesId: String, val title: String? = null, val poster: String? = null) : PushedRoute

/** What the page knows of one section's entries: the pages loaded so far, in order, and where it was last fetched. */
internal class SectionPage(
    val walk: SectionWalk,
    /** The [reload] count this was fetched at; -1 for a copy from the cache. */
    val generation: Int = -1,
    val error: String? = null,
) {
    val items: List<PlayItem> = walk.items.map { it.toPlayItem(walk.source) }
    val next: String? get() = walk.cursor
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SeriesScreen(library: Library, route: SeriesRoute, onBack: () -> Unit) {
    var reload by remember(route) { mutableIntStateOf(0) }
    val info by produceState<SeriesInfo?>(null, route, reload) { value = library.seriesInfo(route.source, route.seriesId) }
    val sub by remember(route) { library.subscriptions.of(route.source, route.seriesId) }.collectAsState(null)
    val followed = sub?.kind == SubscriptionKind.SERIES
    val extensions by remember { library.installedExtensions() }.collectAsState(emptyList())
    val player = LocalPlayerUi.current
    val scope = rememberCoroutineScope()
    var following by remember { mutableStateOf(false) }
    var confirmUnfollow by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    val tracked by remember(route) { library.trackedWork(route.source, route.seriesId) }.collectAsState(null)
    val allTracked by remember { library.trackedWorks() }.collectAsState(emptyList())
    val scale = rememberPref(library, ScoreScalePref).value
    var editing by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }

    val series = info?.series
    val selection = remember(route) { ChapterSelection() }
    val body = rememberSeriesBody(library, route.source, route.seriesId, info, reload, tracked?.type, selection) { refreshing = false }
    var volumeDialog by remember(route) { mutableStateOf<VolumeDialog?>(null) }
    val sections = body.sections
    val terms = body.terms
    val downloads = LocalPlayerUi.current.downloads
    val notices = LocalNotices.current
    var picking by remember { mutableStateOf(false) }
    val shell = LocalShell.current
    // why: ADR 0082, the source's tags when it gives them (they carry ids it can list), else its genres by name
    val seriesTags = series?.let { s -> s.tags.ifEmpty { s.genres.map { Tag("", it) } } }.orEmpty()
    val browsesTags by produceState(false, route.source) { value = library.browsesTags(route.source) }
    val customCover by remember(route) { library.customCover(route.source, route.seriesId) }.collectAsState(null)
    val cover: Any? = customCover ?: series?.poster ?: route.poster
    var viewingCover by remember { mutableStateOf(false) }
    val pickCover = rememberCoverPicker(library, route.source, route.seriesId, scope, notices)
    // why: the page's scope, not the sheet's, so the queueing outlives the sheet closing
    val queue: (suspend () -> Int) -> Unit = { start ->
        scope.launch {
            val text = try {
                val n = start()
                if (n == 0) getString(Res.string.series_download_nothing) else getPluralString(Res.plurals.series_download_queued, n, n)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                getString(Res.string.series_download_failed, e.errorText())
            }
            notices.show(text)
        }
    }
    val downloadChapters: (List<SeriesChapter>) -> Unit = { chapters -> queue { downloads.downloadChapters(chapters) } }
    val downloadVolume: (Volume) -> Unit = { v ->
        val section = sections.firstOrNull { it.id == v.id }
        if (v.kind == VolumeKind.SOURCE) {
            if (section != null) series?.let { sr -> queue { downloads.downloadSection(route.source, EntryRef(sr.id, sr.title, section.id, section.number)) } }
        } else {
            val chapters = body.chaptersOf(v).filter { it.unavailable == null }.map { SeriesChapter(it, body.progress[it.itemId]?.finished == true, false) }
            queue { downloads.downloadChapters(chapters) }
        }
    }
    val volumeActions = VolumeActions(downloadVolume, { volumeDialog = it }) { v -> scope.launch { library.deleteCustomVolume(route.source, route.seriesId, v.id) } }

    val continuing by remember(route) { library.seriesContinue(route.source, route.seriesId) }.collectAsState(null)

    val resume = continuing != null
    val target = continuing?.item ?: body.first

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        // why: ADR 0051, the page can be a detail pane, so the header's layout follows the page's own size class
        val compactPage = !paneSizeClass(width).atLeastMedium
        val seriesDensity by remember { library.density(LayoutScreen.SERIES) }.collectAsState(null)
        val scroll = rememberBarScroll(BarKind.Small)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            // why: the name sits in the bar beside Back (Material's small top app bar), so the header below does not repeat it
            if (selection.active) ChapterSelectionBar(selection) { volumeDialog = VolumeDialog.Move } else AppBar(series?.title ?: route.title.orEmpty(), onBack = onBack, scroll = scroll) {
                series?.takeIf { it.languages.size >= 2 }?.let { s -> WorkLanguagesAction(library, route.source, s) { refreshing = true; reload++ } }
                if (!body.comic) ViewAction(library, LayoutScreen.SERIES, seriesDensity, width)
                sub?.takeIf { followed }?.let { s -> NotifyBellAction(library, s) }
                OverflowAction { close ->
                    if (body.comic) OverflowItem(stringResource(Res.string.series_download_pick), Icons.Default.Download, enabled = series != null) { close(); picking = true }
                    if (body.comic) OverflowItem(stringResource(Res.string.series_volume_new), Icons.Default.Add, enabled = series != null) { close(); volumeDialog = VolumeDialog.Create() }
                    if (body.comic && body.customVolumes.isNotEmpty()) OverflowItem(stringResource(Res.string.series_volume_restore), Icons.Default.Restore) { close(); volumeDialog = VolumeDialog.Restore }
                    OverflowItem(stringResource(Res.string.series_cover_change), Icons.Default.Image) { close(); pickCover() }
                    OverflowItem(stringResource(Res.string.media_link_menu), Icons.Default.Link) { close(); linking = true }
                }
            }
            LoadingBar(refreshing)
            val header: @Composable (Dp, Dp, Boolean, Boolean) -> Unit = { inset, headerWidth, compact, beside ->
                val bannerHeight = ((headerWidth - inset * 2) / 6).coerceAtMost(120.dp)
                Column(Modifier.padding(horizontal = inset, vertical = Spacing.sm)) {
                    series?.banner?.let {
                        Box(Modifier.padding(bottom = Spacing.md).fillMaxWidth().height(bannerHeight).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            AsyncImage(it, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop)
                        }
                    }
                    Row {
                        Box(
                            Modifier.width(if (compact) 96.dp else 120.dp).aspectRatio(2f / 3f).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable(onClickLabel = stringResource(Res.string.series_cover_view), role = Role.Button) { viewingCover = true }.testTag("series-cover"),
                        ) {
                            cover?.let { AsyncImage(it, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop) }
                        }
                        Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                            series?.year?.toString()?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(sourceLabel(route.source, extensions), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    FlowRow(Modifier.padding(top = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        target?.let { t ->
                            val label = t.entry?.let { entryLabel(terms, it.section, it.number) }
                            val comic = t.type.opensIn == OpensIn.READER
                            HeaderButton(
                                if (comic) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.PlayArrow,
                                when {
                                    label == null && resume -> stringResource(Res.string.series_continue_plain)
                                    label == null -> stringResource(if (comic) Res.string.series_read else Res.string.player_play)
                                    resume -> stringResource(Res.string.series_continue, label)
                                    else -> stringResource(if (comic) Res.string.series_read_first else Res.string.series_play_first, label)
                                },
                                { player.open(t) }, HeaderButtonStyle.PRIMARY,
                            )
                        }
                        LibraryButton(tracked, followed, enabled = series != null) { editing = true }
                        if (body.comic) HeaderButton(Icons.Default.Download, stringResource(Res.string.series_download_pick), { picking = true }, HeaderButtonStyle.TONAL, enabled = series != null)
                    }
                    TagChips(seriesTags, browsesTags, Modifier.padding(top = Spacing.sm)) { t -> shell.nav.openTag(TagRoute(route.source, t.id, t.name)) }
                    series?.description?.takeIf { it.isNotBlank() }?.let { HeaderDescription(it, LinkContext(route.source), startExpanded = beside) }
                    info?.error?.let { Text(stringResource(Res.string.series_failed, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error) }
                }
            }
            HeaderBeside(width, "series", { inset, w -> header(inset, w, true, true) }) { mainWidth, beside ->
                val layout = if (body.comic) comicLayout(mainWidth) else gridLayout(seriesDensity ?: LayoutScreen.SERIES.default, mainWidth)
                // why: ADR 0080, from a medium pane a comic's volumes and the chosen volume's chapters sit side by side
                val volumePanes = body.comic && body.volumes.size > 1 && paneSizeClass(mainWidth).atLeastMedium
                RefreshBox(refreshing, { refreshing = true; reload++ }) {
                    if (volumePanes) ComicVolumePanes(body, mainWidth, if (beside) null else ({ w -> header(Spacing.sm, w, true, false) }), { player.open(it) }, volumeActions)
                    else MediaGrid(layout) {
                        if (!beside) item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header(layout.inset, mainWidth, compactPage, false) }
                        seriesBody(body, layout, volumeActions) { player.open(it) }
                    }
                }
            }
        }
    }

    VolumeDialogs(library, route.source, route.seriesId, body, volumeDialog) { volumeDialog = it }
    if (viewingCover) CoverViewer(
        cover, series?.title ?: route.title.orEmpty(), pickCover,
        onReset = if (customCover != null) ({ scope.launch { library.resetCustomCover(route.source, route.seriesId) } }) else null,
    ) { viewingCover = false }
    if (picking) series?.let { s -> DownloadChaptersSheet(route.source, s.id, s.title, downloadChapters) { picking = false } }
    if (linking) {
        val s = series
        val member = NewMember(
            MemberKey(route.source, SubscriptionKind.SERIES, route.seriesId), s?.title ?: route.title ?: route.seriesId, s?.poster ?: route.poster, s?.url, s?.type ?: tracked?.type,
        )
        AddToMediaLinkPicker(library, member) { linking = false }
    }
    if (following) series?.let { s ->
        SubscribeDialog(
            library, route.source, CreatorRef(s.id, s.title, s.poster), { following = false },
            follow = { ids, names -> library.followSeries(route.source, s, ids, names) },
        )
    }
    if (editing) series?.let { s ->
        val today = remember { java.time.LocalDate.now().toString() }
        LibraryDialog(
            tracked ?: library.newTracked(route.source, s), isNew = tracked == null, followed = followed, scale = scale, today = today, tags = trackTags(allTracked),
            onSave = { row, follow ->
                scope.launch { library.saveTracked(row) }
                if (follow && !followed) following = true
                if (!follow && followed) scope.launch { library.subscriptions.remove(route.source, route.seriesId) }
            },
            onRemove = if (tracked != null || followed) ({ confirmRemove = true }) else null,
            onDismiss = { editing = false },
        )
    }
    if (confirmRemove) ConfirmDialog(
        title = stringResource(Res.string.tracking_remove_title, series?.title ?: route.title.orEmpty()),
        text = stringResource(Res.string.tracking_remove_body),
        confirmLabel = stringResource(Res.string.tracking_remove),
        destructive = true,
        onConfirm = {
            editing = false
            scope.launch {
                library.untrack(route.source, route.seriesId)
                if (followed) library.subscriptions.remove(route.source, route.seriesId)
            }
        },
        onDismiss = { confirmRemove = false },
    )
    if (confirmUnfollow) ConfirmDialog(
        title = stringResource(Res.string.subs_unsub_title),
        text = stringResource(Res.string.subs_unsub_body, series?.title ?: route.title.orEmpty()),
        confirmLabel = stringResource(Res.string.subs_unsubscribe),
        destructive = true,
        onConfirm = { scope.launch { library.subscriptions.remove(route.source, route.seriesId) } },
        onDismiss = { confirmUnfollow = false },
    )
}

/** A series' sections and entries as the series page lists them; the series page and a media link's series tab both use it. */
internal class SeriesBody(
    private val library: Library,
    val source: String,
    val info: SeriesInfo?,
    /** The series opens in the reader (a comic): its sections are a shelf of volumes (ADR 0080). */
    val comic: Boolean,
    val sections: List<Section>,
    val section: Section?,
    val terms: Terms,
    private val pages: MutableMap<String, SectionPage>,
    val progress: Map<String, HistoryEntry>,
    /** How far each section is read, by section id, from history. */
    val reads: Map<String, SectionReads>,
    val select: (String) -> Unit,
    /** Fetches section [Section]'s first page unless this reload already has it. */
    val load: suspend (Section) -> Unit,
    /** The comic's shelf (ADR 0088): the source's sections as SOURCE volumes until every chapter is loaded, then [volumesOf]. */
    val volumes: List<Volume> = emptyList(),
    /** The chosen volume. */
    val volume: Volume? = null,
    val customVolumes: List<CustomVolume> = emptyList(),
    /** Every chapter of the series once walked; null until then. */
    private val all: List<Item>? = null,
    /** The chapters picked on the page; null where the page cannot act on them. */
    val selection: ChapterSelection? = null,
    /** Every chapter is still being walked, so [volumes] may change. */
    val walking: Boolean = false,
) {
    private val allById: Map<String, Item> by lazy { all.orEmpty().associateBy { it.id } }
    private val allPlay: Map<String, PlayItem> by lazy { allById.mapValues { it.value.toPlayItem(source) } }

    /** The chapter [id] of a walked series, as listed by the source. */
    fun itemOf(id: String): Item? = allById[id]

    /** The chapters of [v] in order; a SOURCE volume's are what its section has loaded so far. */
    fun chaptersOf(v: Volume): List<PlayItem> =
        if (v.kind == VolumeKind.SOURCE) pageOf(v.id)?.items.orEmpty() else v.itemIds.mapNotNull { allPlay[it] }

    /** What is loaded of section [id]; null until its first page arrives. */
    fun pageOf(id: String): SectionPage? = pages[id]

    /** The open section's entries so far; null until they first load. */
    internal val page: SectionPage? get() = section?.let { pages[it.id] }

    /** The first openable entry of the first section, what Play starts with nothing to continue (unavailable entries are passed over). */
    val first: PlayItem? get() = sections.firstOrNull()?.let { pages[it.id] }?.items?.firstOrNull { it.unavailable == null }

    /** Loads section [sectionId]'s next page; a failure keeps what was loaded and shows its error. */
    suspend fun more(sectionId: String) {
        val cur = pages[sectionId] ?: return
        try {
            pages[sectionId] = SectionPage(cur.walk.more(), cur.generation)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            pages[sectionId] = SectionPage(SectionWalk(library, source, cur.walk.ref, cur.walk.items), cur.generation, e.errorText())
        }
    }
}

/**
 * The [SeriesBody] of series [seriesId] on [source] once [info] is known: the open section's entries are fetched again whenever
 * [reload] changes, then [onSettled] runs. [fallbackType] names the entries while the series is unknown.
 */
@Composable
internal fun rememberSeriesBody(
    library: Library, source: String, seriesId: String, info: SeriesInfo?, reload: Int, fallbackType: ContentType?,
    selection: ChapterSelection? = null, onSettled: () -> Unit = {},
): SeriesBody {
    var savedSection by rememberSaveable(source, seriesId) { mutableStateOf<String?>(null) }
    val series = info?.series
    val sections = series?.sections.orEmpty()
    val terms = series?.let { Terms.of(it) } ?: Terms.of(fallbackType ?: ContentType.VIDEO)
    val comic = (series?.type ?: fallbackType)?.opensIn == OpensIn.READER
    // why: a comic opens on the volume holding the chapter to continue, the way a reader picks up a book where they left it
    val continuing by remember(source, seriesId) { library.seriesContinue(source, seriesId) }.collectAsState(null)
    val resumeAt = if (comic) continuing?.item?.entry?.sectionId else null
    val section = sections.firstOrNull { it.id == savedSection } ?: sections.firstOrNull { it.id == resumeAt } ?: sections.firstOrNull()
    val pages = remember(source, seriesId) { mutableStateMapOf<String, SectionPage>() }
    val inFlight = remember(source, seriesId) { mutableSetOf<String>() }
    val settled by rememberUpdatedState(onSettled)
    val custom by remember(source, seriesId) { library.customVolumes(source, seriesId) }.collectAsState(emptyList())
    val blockSize = rememberPref(library, VolumeBlockPref).value
    var all by remember(source, seriesId) { mutableStateOf<List<Item>?>(null) }
    var walked by remember(source, seriesId) { mutableStateOf(false) }
    // why: ADR 0088, a source's sections are used as they are; a single section or the user's own volumes need every chapter
    val walkAll = comic && series != null && (sections.size <= 1 || custom.isNotEmpty())
    val volumes = remember(sections, all, custom, blockSize, walkAll) {
        val made = if (walkAll) all?.let { volumesOf(sections, it, custom, blockSize) } else null
        made?.takeIf { it.isNotEmpty() } ?: sections.map { Volume(it.id, VolumeKind.SOURCE, it.title.ifBlank { null }, it.number, emptyList()) }
    }
    val resumeItem = if (comic) continuing?.item else null
    val volume = volumes.firstOrNull { it.id == savedSection }
        ?: resumeItem?.let { r -> volumes.firstOrNull { if (it.kind == VolumeKind.SOURCE) it.id == r.entry?.sectionId else r.itemId in it.itemIds } }
        ?: volumes.firstOrNull()

    // why: the cached first page shows at once and the fetch replaces it; one fetch per section and reload, however many effects ask
    suspend fun fetch(s: Series, section: Section) {
        if (pages[section.id]?.generation == reload || !inFlight.add(section.id)) return
        val generation = reload
        try {
            val empty = SectionWalk(library, source, EntryRef(s.id, s.title, section.id, section.number))
            if (pages[section.id] == null) library.cachedSectionEntries(source, seriesId, section.id)?.let { c ->
                pages[section.id] = SectionPage(SectionWalk(library, source, empty.ref, c.items, c.nextCursor))
            }
            pages[section.id] = try {
                SectionPage(empty.load(), generation)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SectionPage(pages[section.id]?.walk ?: empty, generation, e.errorText())
            }
        } finally {
            inFlight -= section.id
        }
    }

    LaunchedEffect(series?.id, section?.id, reload, walkAll) {
        try {
            coroutineScope {
                if (series != null && section != null) launch { fetch(series, section) }
                if (series != null && walkAll) launch {
                    try {
                        all = library.allChapters(source, series)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // why: the shelf falls back to the source's sections and the section's own page shows the error
                    } finally {
                        walked = true
                    }
                }
            }
        } finally { settled() }
    }
    // why: with nothing to continue, Play starts the first section, which may not be the one on screen
    LaunchedEffect(series?.id, sections.firstOrNull()?.id) {
        val first = sections.firstOrNull()
        if (series != null && first != null) fetch(series, first)
    }
    val loadedIds = (sections.flatMap { s -> pages[s.id]?.items.orEmpty() }.map { it.itemId } + all.orEmpty().map { it.id }).distinct()
    val progress by remember(source, loadedIds) { library.seriesProgress(source, loadedIds) }.collectAsState(emptyMap())
    val reads by remember(source, seriesId) { library.sectionReads(source, seriesId) }.collectAsState(emptyMap())
    return SeriesBody(library, source, info, comic, sections, section, terms, pages, progress, reads, { savedSection = it }, { s -> series?.let { fetch(it, s) } }, volumes, volume, custom, all, selection, walkAll && !walked)
}

/** [b]'s section tabs and entries, as items of a [MediaGrid]; a comic shows its shelf of volumes instead ([comicVolumes]), [volumeActions] act on a volume. */
internal fun LazyGridScope.seriesBody(b: SeriesBody, layout: GridLayout, volumeActions: VolumeActions? = null, open: (PlayItem) -> Unit) {
    if (b.comic) return comicVolumes(b, layout, open, volumeActions)
    val sections = b.sections
    val section = b.section
    val page = b.page
    val terms = b.terms
    if (sections.size > 1) item(key = "sections", span = { GridItemSpan(maxLineSpan) }, contentType = "sections") {
        PrimaryScrollableTabRow(
            sections.indexOf(section).coerceAtLeast(0), minTabWidth = 0.dp,
            edgePadding = (layout.inset - Spacing.md).coerceAtLeast(0.dp),
        ) {
            sections.forEach { s ->
                Tab(s == section, { b.select(s.id) }, Modifier.height(48.dp)) {
                    Text(
                        s.title.ifBlank { sectionName(terms.section, s.number ?: sections.indexOf(s) + 1) }, Modifier.padding(horizontal = Spacing.md),
                        maxLines = 1, style = MaterialTheme.typography.titleSmall,
                        color = if (s == section) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    page?.error?.let { msg ->
        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(Res.string.series_failed, msg), Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
        }
    }
    when {
        b.info == null || (section != null && page == null) -> loadingSkeletons(layout, 6)
        section == null || page?.items?.isEmpty() == true -> if (page?.error == null) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(Icons.Outlined.VideoLibrary, stringResource(terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp))
        }
        else -> {
            items(page!!.items, key = { it.itemId }, contentType = { "entry" }) { play ->
                val seen = b.progress[play.itemId]
                MediaEntry(
                    play, { open(play) }, layout,
                    meta = listOfNotNull(play.entry?.let { entryLabel(terms, it.section, it.number) }, pageProgress(seen)).joinToString(" · ").ifEmpty { null },
                    status = entryStatus(play),
                    statusColor = if (play.unavailable != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    progress = seen?.let { it.progress.fraction },
                    creatorLink = false,
                    badge = if (play.unavailable != null) stringResource(Res.string.series_unavailable) else null,
                )
            }
            val more = page.next
            if (more != null && section != null) item(key = "more", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
                // why: coming into view pulls the next page, and again when it lands while the footer is still in view
                LaunchedEffect(more) { b.more(section.id) }
                Box(Modifier.fillMaxWidth().height(48.dp))
            }
        }
    }
}

/**
 * The chapter picker of a comic series (#150): which chapters (unread, read or all) and how many, over every chapter of the series, skipping
 * the ones already downloaded; [onDownload] queues the pick.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadChaptersSheet(source: String, seriesId: String, seriesTitle: String, onDownload: (List<SeriesChapter>) -> Unit, onDismiss: () -> Unit) {
    val downloads = LocalPlayerUi.current.downloads
    var set by rememberSaveable { mutableStateOf(ChapterSet.UNREAD) }
    var limit by rememberSaveable { mutableStateOf<Int?>(10) }
    val loaded by produceState<Result<List<SeriesChapter>>?>(null, source, seriesId) {
        value = try {
            Result.success(downloads.seriesChapters(source, seriesId, seriesTitle))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val chapters = loaded?.getOrNull()
    val pool = chapters?.let { pickChapters(it, set, null) }
    val picked = chapters?.let { pickChapters(it, set, limit) }.orEmpty()
    val label: @Composable (String) -> Unit = { Text(it, Modifier.padding(top = Spacing.lg, bottom = Spacing.sm), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
    ModalBottomSheet(onDismiss) {
        Column(Modifier.padding(horizontal = Spacing.xl).padding(bottom = Spacing.xl).testTag("series-download-sheet")) {
            Text(stringResource(Res.string.series_download_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            label(stringResource(Res.string.series_download_which))
            val sets = listOf(ChapterSet.UNREAD to Res.string.series_download_unread, ChapterSet.READ to Res.string.series_download_read, ChapterSet.ALL to Res.string.common_all)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                sets.forEachIndexed { i, (v, name) ->
                    SegmentedButton(set == v, { set = v }, SegmentedButtonDefaults.itemShape(i, sets.size)) { Text(stringResource(name), maxLines = 1) }
                }
            }
            label(stringResource(Res.string.series_download_count))
            val limits = listOf(5, 10, 20, null)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                limits.forEachIndexed { i, v ->
                    SegmentedButton(limit == v, { limit = v }, SegmentedButtonDefaults.itemShape(i, limits.size)) {
                        Text(v?.toString() ?: pool?.let { stringResource(Res.string.series_download_all_count, it.size) } ?: stringResource(Res.string.common_all), maxLines = 1)
                    }
                }
            }
            Surface(Modifier.fillMaxWidth().padding(top = Spacing.lg), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Column(Modifier.padding(Spacing.md).heightIn(min = 44.dp), verticalArrangement = Arrangement.Center) {
                    val failure = loaded?.exceptionOrNull()
                    when {
                        loaded == null -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                        failure != null -> Text(stringResource(Res.string.series_download_load_failed, failure.errorText()), color = MaterialTheme.colorScheme.error)
                        else -> {
                            Text(
                                if (picked.isEmpty()) stringResource(Res.string.series_download_none)
                                else pluralStringResource(Res.plurals.series_download_summary, picked.size, picked.size, chapterRanges(picked.mapNotNull { it.item.entry?.number })),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(stringResource(Res.string.series_download_skipped), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
                TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) }
                Button({ onDownload(picked); onDismiss() }, enabled = picked.isNotEmpty(), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                    Icon(Icons.Default.Download, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(pluralStringResource(Res.plurals.series_download_confirm, picked.size, picked.size))
                }
            }
        }
    }
}
