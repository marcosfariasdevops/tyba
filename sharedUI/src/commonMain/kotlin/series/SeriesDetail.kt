package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalUriHandler
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.Tag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.frequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.shelved
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AiTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesBody
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguageUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TranslateAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VolumeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.duration
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryCountText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingEntries
import io.gitlab.marcosfariasdev.tyba.sharedui.core.offerLook
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.resumePosition
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.titleRes
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAbout
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAction
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailActions
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailArt
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailBell
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailCreator
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFact
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFactKind
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFollow
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailIdentity
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailModel
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailPrimary
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSave
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSources
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailStep
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSynopsis
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailTag
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.PublicationStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.label
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.visibility
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.bytes
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_shuffle
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_pick
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_unnamed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_to
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_linked_to
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_edit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_source_add_menu
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.AddToListIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.LibraryEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.trackStatusLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_menu
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_cover_change
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_menu_library
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_menu_work
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize
import org.jetbrains.compose.resources.stringResource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction as ItemOffer

/** The series can bring something new: an album is published once, unless its source says it still grows. Until the type is known it is not offered, or it would be taken back. */
private val SeriesUiState.canFollow: Boolean get() {
    val series = info?.series ?: return tracked != null && tracked.type != ContentType.MUSIC
    return series.type != ContentType.MUSIC || series.ongoing == true
}

/** The rating the page goes by. A load that failed still returns the cached series, with its rating, or one that knows none. */
private val SeriesUiState.rating: ContentRating? get() = if (info == null) storedRating else info.series.contentRating

private val SeriesUiState.ratingPending: Boolean get() = info == null && storedRating == null

/** The content gate blurs the page of this series on [source], and so whatever the page opens: a dialog names it no more than the header does. */
@Composable
@ReadOnlyComposable
internal fun SeriesUiState.blurred(source: String): Boolean = visibility(source) == ContentVisibility.BLUR

/** What the content gate does with the page of this series on [source]. */
@Composable
@ReadOnlyComposable
internal fun SeriesUiState.visibility(source: String): ContentVisibility = DetailIdentity("", source, rating = rating, ratingPending = ratingPending).visibility()

/** How often a followed podcast publishes, once enough of its episodes are known to tell. */
private val SeriesUiState.schedule: UploadFrequency? get() = subscription?.takeIf { followed && info?.series?.type == ContentType.PODCAST && (it.uploadGapMillis ?: 0) > 0 }?.frequency()

/** What the detail of a series asks for, as plain functions: the page and its ViewModel do it. */
internal class SeriesDetailEvents(
    val play: (PlayItem) -> Unit,
    /** Looks for the entry to carry on with and plays it; null while it looks. */
    val carryOn: (() -> Unit)?,
    val show: (SeriesDialog) -> Unit,
    val volume: (VolumeDialog) -> Unit,
    val pickCover: () -> Unit,
    val notify: (NotifyMode) -> Unit,
    val inInbox: (Boolean) -> Unit,
    val linkTracker: (TrackerService) -> Unit,
    /** Marks an item finished, or not. */
    val mark: (PlayItem, Boolean) -> Unit,
    /** Plays a list in its order. */
    val playAll: (List<PlayItem>) -> Unit,
    /** What the synopsis' links do, and their items' menu. */
    val links: LinkEvents,
    val menu: ItemMenuEvents,
)

/** What AI translates of the page; [onTranslate] runs when the person asks for its title. */
internal class SeriesTexts(val texts: AiTexts = AiTexts(), val onTranslate: (from: String?) -> Unit = {})

/**
 * The series page's [state] and entries ([body]) as a detail page shows them (docs/ui.md, "Detail pages"): saving, following and the bell are
 * three independent actions, and a part the source does not know is left out. A book on this device is one book: it has no volumes,
 * chapters or downloads of its own, and its place is a share of its text. [notice] is the page's own recovery of a failed load, and
 * [sources] are those of a work that has several.
 */
@Composable
internal fun seriesDetail(
    route: SeriesRoute,
    state: SeriesUiState,
    body: SeriesBody,
    title: TitleLanguageUi,
    ai: SeriesTexts,
    events: SeriesDetailEvents,
    notice: (@Composable () -> Unit)?,
    sources: DetailSources? = null,
): DetailModel {
    val series = state.info?.series
    val tracked = state.tracked
    val isLocal = route.source == LOCAL_SOURCE
    val isTorrent = route.source == TORRENT_SOURCE
    val sub = state.subscription?.takeIf { state.followed }
    val follow = DetailFollow(
        state.followed,
        { events.show(if (state.followed) SeriesDialog.UNFOLLOW else SeriesDialog.FOLLOW) },
        sub?.let { DetailBell(it.notify, events.notify, it.showInInbox, events.inInbox) },
        enabled = series != null || state.followed,
    )
    return DetailModel(
        identity(route, state, body, title, ai, events, sources),
        DetailActions(
            primary = if ((isLocal && !state.hasCopy) || (isTorrent && state.torrent?.torrent?.content == null)) null else primary(state, body, isLocal, events),
            save = DetailSave(tracked?.let { trackStatusLabel(it.status, it.type) }, enabled = series != null) { events.show(SeriesDialog.EDIT) },
            // why: docs/reader.md, a book on this device has no source to follow; a follow made before can always be undone
            follow = follow.takeIf { !isLocal && !isTorrent && (state.followed || state.canFollow) },
            secondary = when {
                isLocal -> emptyList()
                isTorrent && state.torrent?.torrent?.content == null -> emptyList()
                isTorrent || body.shelved || series?.type == ContentType.PODCAST -> listOf(DetailAction(stringResource(Res.string.series_download_pick), Icons.Default.Download, enabled = series != null, short = stringResource(CoreRes.string.dlmenu_download)) { events.show(SeriesDialog.DOWNLOAD) })
                series?.type == ContentType.MUSIC -> listOf(shuffle(body, events.playAll))
                else -> emptyList()
            },
            overflow = overflow(state, body, isLocal, isTorrent, events) + if (state.blurred(route.source)) emptyList() else links(state, isLocal, events),
        ),
        if (isLocal) bookProgress(state, body) else progress(state, body),
        about(route, state, body, title, ai, events, sources),
        notice,
        sources,
        detailRelated(state.work.related, state.settings.sources),
    )
}

@Composable
private fun shuffle(body: SeriesBody, playAll: (List<PlayItem>) -> Unit): DetailAction {
    val tracks = body.page?.items?.let(body::shown).orEmpty().filter { it.unavailable == null }
    return DetailAction(stringResource(Res.string.playlists_shuffle), Icons.Default.Shuffle, enabled = tracks.isNotEmpty()) { playAll(tracks.shuffled()) }
}

@Composable
private fun identity(route: SeriesRoute, state: SeriesUiState, body: SeriesBody, title: TitleLanguageUi, ai: SeriesTexts, events: SeriesDetailEvents, sources: DetailSources?): DetailIdentity {
    val info = state.info
    val series = info?.series
    val nav = LocalShell.current.nav
    val type = series?.type ?: state.tracked?.type
    val shown = (ai.texts.over(title.text, series?.title.orEmpty())?.title ?: series?.title ?: route.title.orEmpty()).ifEmpty { if (route.source == TORRENT_SOURCE) stringResource(Res.string.torrents_unnamed) else "" }
    return DetailIdentity(
        shown,
        route.source,
        art = DetailArt.Cover(
            listOfNotNull(series?.poster ?: route.poster),
            type ?: ContentType.COMIC,
            cardShape(type ?: ContentType.COMIC, ItemKind.SERIES),
            pinned = state.customCover,
        ) { events.show(SeriesDialog.COVER) },
        rating = state.rating,
        ratingPending = state.ratingPending,
        sourceName = sources?.label() ?: sourceLabel(route.source, state.settings.sources.installed.orEmpty()),
        creators = listOfNotNull(
            series?.creator?.let { c ->
                val open = { nav.openChannel(ChannelRoute(route.source, c.id, c.name, c.avatar)) }
                DetailCreator(c.name, open.takeIf { route.source != LOCAL_SOURCE && c.id.isNotBlank() })
            },
        ),
        type = type,
        year = series?.year,
        // why: how often it comes says that it still does
        status = series?.ongoing?.takeIf { state.schedule == null }?.let { if (it) PublicationStatus.ONGOING else PublicationStatus.COMPLETE },
        originalTitle = series?.let { it.originalTitle ?: it.title },
        summary = when {
            // why: the progress under it counts a podcast's episodes already, so this says how often they come, or else how long they are together
            type == ContentType.PODCAST -> state.schedule?.let { stringResource(it.label) } ?: body.seconds?.let { duration(it) }

            body.audio -> listing(body)

            else -> null
        },
        titleAction = if (ai.texts.offers(title)) ({ TranslateAction(ai.texts, title, onTranslate = ai.onTranslate) }) else null,
    )
}

/** "12 tracks · 48:20": how much there is to listen to, once every entry is listed; the length only when each of them has one. */
@Composable
private fun listing(body: SeriesBody): String? {
    val total = body.total?.takeIf { it > 0 } ?: return null
    return listOfNotNull(entryCountText(body.terms.entry, total), body.seconds?.let { duration(it) }).joinToString(" · ")
}

/** The entry to carry on with, looked for on the press when it is not known, else the first one; nothing while the entries failed to load, since the contents say so and try again. */
@Composable
private fun primary(state: SeriesUiState, body: SeriesBody, isLocal: Boolean, events: SeriesDetailEvents): DetailPrimary? {
    val carryOn = events.carryOn ?: return DetailPrimary.Loading
    val item = state.continuing?.item ?: body.first ?: return when {
        state.info?.error != null -> null
        body.loadingEntries || body.awaitsFirst -> DetailPrimary.Loading
        body.hasEntries -> DetailPrimary.Unavailable()
        else -> null
    }
    val step = when {
        state.continuing != null -> DetailStep.CONTINUE

        // why: an album is played, over and over, and not started once
        item.type == ContentType.MUSIC -> DetailStep.OPEN

        body.finished == 0 -> DetailStep.START

        body.finished == body.total -> DetailStep.AGAIN

        else -> DetailStep.OPEN
    }
    val seen = body.seen(item)
    // why: the only section of a list is not worth naming, and a book on this device has neither sections nor entries
    val entry = body.entryOf(item).takeUnless { isLocal || (step == DetailStep.OPEN && item.type == ContentType.MUSIC) }
    return DetailPrimary.Ready(
        step,
        item.type,
        // why: a special has no number to be told by, but its group has a name
        target = entry?.let { entryLabel(body.terms, it.section.takeIf { body.shelved || body.sections.size > 1 }, it.number) } ?: body.groupName(item),
        resume = resumePosition(seen),
        // why: until it is known what follows, the entry shown is one that is finished
        onClick = if (state.continuing?.known == false) carryOn else { -> events.play(item) },
    )
}

private val SeriesBody.hasEntries: Boolean get() = if (shelved) shelfState?.volumes.orEmpty().any { it.chapters.isNotEmpty() } else page?.items?.isNotEmpty() == true

/** Entries finished: every one the shelf knows, or of a series without a shelf the listed ones. */
private val SeriesBody.finished: Int get() = shelfState?.finished ?: progress.values.count { it.finished }

/** How many entries the series has; null while that is not known, which a series listing one of its sections never tells. */
private val SeriesBody.total: Int? get() = if (shelved) shelfState?.total else page?.takeIf { sections.size == 1 && it.next == null && it.error == null }?.items?.size

/** How long the whole series is, in seconds; null while an entry is still to be listed or has no length. */
private val SeriesBody.seconds: Long? get() {
    val entries = page?.items.takeIf { total != null } ?: return null
    return entries.sumOf { it.durationSeconds ?: return null }.takeIf { it > 0 }
}

// why: a series without a shelf lists one section at a time, so only its library entry knows how far the user is over all of them, unless it has just the one
private fun progress(state: SeriesUiState, body: SeriesBody): DetailProgress? = when {
    body.shelved -> body.shelfState?.let { DetailProgress(it.finished, it.total, body.terms.entry) }
    body.audio && body.total != null && state.info?.series?.type != ContentType.MUSIC -> DetailProgress(body.finished, body.total, body.terms.entry)
    else -> state.tracked?.let { DetailProgress(it.progress, it.total, body.terms.entry) }
}

/** The share of its text the reader is past, and the heading there. */
private fun bookProgress(state: SeriesUiState, body: SeriesBody): DetailProgress? {
    val seen = body.shelfState?.progress?.values?.firstOrNull()
    val contents = state.info?.contents.orEmpty()
    return seen?.progress?.percent?.let { DetailProgress(it, 100, location = contents.getOrNull(contents.readingAt(seen))?.title) }
}

@Composable
private fun about(route: SeriesRoute, state: SeriesUiState, body: SeriesBody, title: TitleLanguageUi, ai: SeriesTexts, events: SeriesDetailEvents, sources: DetailSources?): DetailAbout {
    val series = state.info?.series
    val tracked = state.tracked
    val nav = LocalShell.current.nav
    val uri = LocalUriHandler.current
    val text = ai.texts.over(title.text, series?.title.orEmpty())?.description?.takeIf { it.isNotBlank() } ?: series?.description
    return DetailAbout(
        synopsis = text?.let { DetailSynopsis(it, LinkContext(route.source), events.links, events.menu, onPlay = events.play) },
        facts = listOfNotNull(
            // why: the header counts the sources, and here is the room to name them
            sources?.let { DetailFact(DetailFactKind.SOURCE, it.all.joinToString(", ") { s -> s.name }) },
            DetailFact(DetailFactKind.NARRATOR, body.page?.walk?.items.orEmpty().flatMap { it.narrators }.distinct().joinToString(", ")),
            DetailFact(DetailFactKind.SCHEDULE, state.schedule?.let { stringResource(it.label) }.orEmpty()),
            DetailFact(DetailFactKind.ENTRIES, body.total?.takeIf { route.source != LOCAL_SOURCE }?.toString().orEmpty()),
            DetailFact(DetailFactKind.DURATION, body.seconds?.let { duration(it) }.orEmpty()),
            DetailFact(DetailFactKind.SIZE, state.torrent?.torrent?.takeIf { it.content != null }?.let { bytes(it.size) }.orEmpty()),
            DetailFact(DetailFactKind.ADDED, state.torrent?.torrent?.let { relativeTime(it.addedAtMillis) }.orEmpty()),
            DetailFact(DetailFactKind.LANGUAGES, series?.languages.orEmpty().joinToString(", ") { languageName(it) }),
        ),
        tags = series?.sourceTags.orEmpty().map { t ->
            val open = { nav.openTag(TagRoute(route.source, t.id, t.name)) }
            DetailTag(t.name, open.takeIf { state.browsesTags && t.id.isNotEmpty() })
        },
        myTags = tracked?.tagList.orEmpty(),
        libraryEntry = tracked?.let { work -> { LibraryEntry(work, state.settings.scale) } },
        editEntry = tracked?.let { DetailAction(stringResource(Res.string.tracking_edit), Icons.Outlined.EditNote) { events.show(SeriesDialog.EDIT) } },
        onOpenSource = series?.url?.takeIf { route.source != LOCAL_SOURCE && route.source != TORRENT_SOURCE && it.isNotBlank() }?.let { url ->
            { uri.openWeb(url) }
        },
        tagKind = DetailFactKind.GENRES,
    )
}

/** The source's tags when it gives them (they carry ids it can list), else its genres by name (docs/library.md). */
private val Series.sourceTags: List<Tag> get() = tags.ifEmpty { genres.map { Tag("", it) } }

@Composable
private fun overflow(state: SeriesUiState, body: SeriesBody, isLocal: Boolean, isTorrent: Boolean, events: SeriesDetailEvents): List<DetailAction> {
    val loaded = state.info != null
    // why: a book on this device is one entry, so there is nothing in it to group, and a torrent is grouped by the names of its files
    val volumes = body.shelved && !isLocal && !isTorrent
    // why: the dialog starts from the groups the source sets, and a size chosen without knowing them may be one they override
    val groupsKnown = body.shelfState?.groupsKnown == true
    val library = stringResource(CoreRes.string.series_menu_library)
    val work = stringResource(CoreRes.string.series_menu_work)
    val grouping = stringResource(body.terms.entry.titleRes())
    return listOfNotNull(
        DetailAction(stringResource(Res.string.lists_add), AddToListIcon, state.info?.series != null || state.tracked != null, group = library) { events.show(SeriesDialog.LISTS) },
        if (isLocal && state.hasCopy) DetailAction(stringResource(Res.string.local_remove), Icons.Default.Delete, loaded, group = work) { events.show(SeriesDialog.REMOVE_COPY) } else null,
        if (isLocal && state.hasCopy) body.first?.let { markBook(it, body, library, events.mark) } else null,
        if (isTorrent) DetailAction(stringResource(Res.string.torrents_remove), Icons.Default.Delete, group = work) { events.show(SeriesDialog.REMOVE_TORRENT) } else null,
        if (volumes) DetailAction(stringResource(body.words.new), Icons.Default.Add, loaded, group = grouping) { events.volume(VolumeDialog.Create()) } else null,
        if (volumes) DetailAction(stringResource(CoreRes.string.series_organize), Icons.Outlined.Folder, loaded && groupsKnown, group = grouping) { events.volume(VolumeDialog.Organize) } else null,
        if (volumes && body.shelfState?.custom?.isNotEmpty() == true) DetailAction(stringResource(body.words.restore), Icons.Default.Restore, group = grouping) { events.volume(VolumeDialog.Restore) } else null,
        DetailAction(stringResource(CoreRes.string.series_cover_change), Icons.Default.Image, group = work, onClick = events.pickCover),
    )
}

/** Joining the work to others and to a tracker's entry; both name it, so a blurred page has neither. */
@Composable
private fun links(state: SeriesUiState, isLocal: Boolean, events: SeriesDetailEvents): List<DetailAction> {
    val mediaLink = DetailAction(stringResource(CoreRes.string.media_link_menu), Icons.Default.Link, group = stringResource(CoreRes.string.series_menu_work)) { events.show(SeriesDialog.LINK) }
    // why: a work of several sources has this in their list, only a shelf merges the entries of its sources, and a book on this device is no series of a source
    val source = if (state.work.sources?.isEmpty() == true && state.info?.series?.type?.shelved == true && !isLocal) DetailAction(stringResource(Res.string.work_source_add_menu), Icons.Default.Add, group = stringResource(CoreRes.string.series_menu_work)) { events.show(SeriesDialog.ADD_SOURCE) } else null
    return listOfNotNull(source, mediaLink) + if (state.tracked?.type in TRACKER_TYPES) trackerLinks(state.items, events.linkTracker) else emptyList()
}

@Composable
private fun markBook(book: PlayItem, body: SeriesBody, group: String, mark: (PlayItem, Boolean) -> Unit): DetailAction {
    val read = body.shelfState?.progress?.get(book.itemId)?.finished == true
    val (label, icon) = offerLook(ItemOffer.Watched(read), book.type)
    return DetailAction(stringResource(label), icon, group = group) { mark(book, !read) }
}

private val TRACKER_TYPES = setOf(ContentType.VIDEO, ContentType.LIVE, ContentType.COMIC)

// why: linking is the user's choice (docs/library.md), so each tracker the user is signed in to gets an item, worded as a change when the work is already linked.
@Composable
private fun trackerLinks(items: SeriesItems, onPick: (TrackerService) -> Unit): List<DetailAction> = items.trackers.map { service ->
    val label = if (service in items.trackerLinks) Res.string.tracker_linked_to else Res.string.tracker_link_to
    DetailAction(stringResource(label, service.title), Icons.Default.Link, group = stringResource(CoreRes.string.series_menu_library)) { onPick(service) }
}

/** A failed load of the series itself, as the header says it. */
@Composable
internal fun LoadFailure(text: String) = Text(text, color = MaterialTheme.colorScheme.error)
