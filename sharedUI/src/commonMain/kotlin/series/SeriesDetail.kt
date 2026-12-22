package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.Tag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfWalk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesBody
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguageUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VolumeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pageProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.timeProgress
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
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailStep
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSynopsis
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailTag
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.PublicationStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_pick
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_anilist
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_link_mal
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_linked_anilist
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracker_linked_mal
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.LibraryEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.trackStatusLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_resume_at
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_menu
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_cover_change
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_more
import org.jetbrains.compose.resources.stringResource

/** What the detail of a series asks for, as plain functions: the page and its ViewModel do it. */
internal class SeriesDetailEvents(
    val play: (PlayItem) -> Unit,
    val show: (SeriesDialog) -> Unit,
    val volume: (VolumeDialog) -> Unit,
    val pickCover: () -> Unit,
    /** Opens the title language picker; null while the bar has it, or there is nothing to pick. */
    val moreLanguages: (() -> Unit)?,
    val notify: (NotifyMode) -> Unit,
    val inInbox: (Boolean) -> Unit,
    val linkTracker: (TrackerService) -> Unit,
    /** What the synopsis' links do, and their items' menu. */
    val links: LinkEvents,
    val menu: ItemMenuEvents,
)

/**
 * The series page's [state] and entries ([body]) as a detail page shows them (docs/ui.md, "Detail pages"): saving, following and the bell are
 * three independent actions, and a part the source does not know is left out. [notice] is the page's own recovery of a failed load.
 */
@Composable
internal fun seriesDetail(
    route: SeriesRoute,
    state: SeriesUiState,
    body: SeriesBody,
    title: TitleLanguageUi,
    events: SeriesDetailEvents,
    notice: (@Composable () -> Unit)?,
): DetailModel {
    val series = state.info?.series
    val tracked = state.tracked
    // why: docs/reader.md, a book on this device has no source to follow
    val isLocal = route.source == LOCAL_SOURCE
    val sub = state.subscription?.takeIf { state.followed }
    val follow = DetailFollow(
        state.followed,
        { events.show(if (state.followed) SeriesDialog.UNFOLLOW else SeriesDialog.FOLLOW) },
        sub?.let { DetailBell(it.notify, events.notify, it.showInInbox, events.inInbox) },
        enabled = series != null || state.followed,
    )
    return DetailModel(
        identity(route, state, title, events),
        DetailActions(
            primary = if (isLocal && !state.hasCopy) null else primary(state, body, events.play),
            save = DetailSave(tracked?.let { trackStatusLabel(it.status, it.type) }, enabled = series != null) { events.show(SeriesDialog.EDIT) },
            follow = follow.takeUnless { isLocal },
            secondary = if (body.shelved) {
                listOf(DetailAction(stringResource(Res.string.series_download_pick), Icons.Default.Download, enabled = series != null) { events.show(SeriesDialog.DOWNLOAD) })
            } else {
                emptyList()
            },
            overflow = overflow(state, body, isLocal, events),
        ),
        progress(state, body),
        about(route, state, body, title, events),
        notice,
    )
}

@Composable
private fun identity(route: SeriesRoute, state: SeriesUiState, title: TitleLanguageUi, events: SeriesDetailEvents): DetailIdentity {
    val info = state.info
    val series = info?.series
    val nav = LocalShell.current.nav
    val type = series?.type ?: state.tracked?.type
    val shown = title.text?.title ?: series?.title ?: route.title.orEmpty()
    return DetailIdentity(
        shown,
        route.source,
        art = DetailArt.Cover(
            listOfNotNull(series?.poster ?: route.poster),
            type ?: ContentType.COMIC,
            cardShape(type ?: ContentType.COMIC, ItemKind.SERIES),
            pinned = state.customCover?.bytes,
        ) { events.show(SeriesDialog.COVER) },
        // why: a load that failed still returns the cached series, with its rating, or one that knows none
        rating = if (info == null) state.storedRating else series?.contentRating,
        ratingPending = info == null && state.storedRating == null,
        sourceName = sourceLabel(route.source, state.settings.sources.installed.orEmpty()),
        creators = listOfNotNull(
            series?.creator?.let { c ->
                val open = { nav.openChannel(ChannelRoute(route.source, c.id, c.name, c.avatar)) }
                DetailCreator(c.name, open.takeIf { route.source != LOCAL_SOURCE && c.id.isNotBlank() })
            },
        ),
        type = type,
        year = series?.year,
        status = series?.ongoing?.let { if (it) PublicationStatus.ONGOING else PublicationStatus.COMPLETE },
        originalTitle = series?.let { it.originalTitle ?: it.title },
        banner = series?.banner,
    )
}

/** The entry to carry on with, else the first one; nothing while the entries failed to load, since the contents say so and try again. */
@Composable
private fun primary(state: SeriesUiState, body: SeriesBody, play: (PlayItem) -> Unit): DetailPrimary? {
    val item = state.continuing?.item ?: body.first ?: return when {
        state.info?.error != null -> null
        body.loadingEntries -> DetailPrimary.Loading
        body.hasEntries -> DetailPrimary.Unavailable()
        else -> null
    }
    val step = when {
        state.continuing != null -> DetailStep.CONTINUE
        body.finished == 0 -> DetailStep.START
        body.finished == body.total -> DetailStep.AGAIN
        else -> DetailStep.OPEN
    }
    val seen = (body.shelfState?.progress ?: body.progress)[item.itemId]
    return DetailPrimary.Ready(
        step,
        item.type,
        // why: a special has no number to be told by, but its group has a name
        target = item.entry?.let { entryLabel(body.terms, it.section, it.number) } ?: body.groupName(item),
        resume = pageProgress(seen) ?: timeProgress(seen)?.let { stringResource(CoreRes.string.detail_resume_at, it) },
    ) { play(item) }
}

/** The entries that could be opened first are still on their way. */
internal val SeriesBody.loadingEntries: Boolean get() {
    val st = shelfState
    return when {
        info == null -> true
        !shelved -> section != null && page == null
        st == null -> true
        else -> st.walk == ShelfWalk.WALKING || listOfNotNull(st.open, st.volumes.firstOrNull()).any { it.complete == null }
    }
}

private val SeriesBody.hasEntries: Boolean get() = if (shelved) shelfState?.volumes.orEmpty().any { it.chapters.isNotEmpty() } else page?.items?.isNotEmpty() == true

/** Entries finished: every one the shelf knows, or of a series without a shelf the listed ones. */
private val SeriesBody.finished: Int get() = shelfState?.finished ?: progress.values.count { it.finished }

/** How many entries the series has; null while that is not known, which a series listing one of its sections never tells. */
private val SeriesBody.total: Int? get() = if (shelved) shelfState?.total else page?.takeIf { sections.size == 1 && it.next == null && it.error == null }?.items?.size

// why: a series without a shelf lists one section at a time, so only its library entry knows how far the user is over all of them
private fun progress(state: SeriesUiState, body: SeriesBody): DetailProgress? = if (body.shelved) {
    body.shelfState?.let { DetailProgress(it.finished, it.total, body.terms.entry) }
} else {
    state.tracked?.let { DetailProgress(it.progress, it.total, body.terms.entry) }
}

@Composable
private fun about(route: SeriesRoute, state: SeriesUiState, body: SeriesBody, title: TitleLanguageUi, events: SeriesDetailEvents): DetailAbout {
    val series = state.info?.series
    val tracked = state.tracked
    val nav = LocalShell.current.nav
    val uri = LocalUriHandler.current
    val text = title.text?.description?.takeIf { it.isNotBlank() } ?: series?.description
    return DetailAbout(
        synopsis = text?.let { DetailSynopsis(it, LinkContext(route.source), events.links, events.menu, onPlay = events.play) },
        facts = listOf(
            DetailFact(DetailFactKind.ENTRIES, body.total?.toString().orEmpty()),
            DetailFact(DetailFactKind.LANGUAGES, series?.languages.orEmpty().joinToString(", ") { languageName(it) }),
        ),
        tags = series?.sourceTags.orEmpty().map { t ->
            val open = { nav.openTag(TagRoute(route.source, t.id, t.name)) }
            DetailTag(t.name, open.takeIf { state.browsesTags && t.id.isNotEmpty() })
        },
        myTags = tracked?.tagList.orEmpty(),
        libraryEntry = tracked?.let { work -> { LibraryEntry(work, state.settings.scale) { events.show(SeriesDialog.EDIT) } } },
        onOpenSource = series?.url?.takeIf { route.source != LOCAL_SOURCE && it.isNotBlank() }?.let { url ->
            { uri.openWeb(url) }
        },
    )
}

/** The source's tags when it gives them (they carry ids it can list), else its genres by name (docs/library.md). */
private val Series.sourceTags: List<Tag> get() = tags.ifEmpty { genres.map { Tag("", it) } }

@Composable
private fun overflow(state: SeriesUiState, body: SeriesBody, isLocal: Boolean, events: SeriesDetailEvents): List<DetailAction> {
    val loaded = state.info != null
    return listOfNotNull(
        events.moreLanguages?.let { DetailAction(stringResource(CoreRes.string.title_language_more), Icons.Default.Translate, onClick = it) },
        if (isLocal && state.hasCopy) DetailAction(stringResource(Res.string.local_remove), Icons.Default.Delete, loaded) { events.show(SeriesDialog.REMOVE_COPY) } else null,
        if (body.shelved) DetailAction(stringResource(body.words.new), Icons.Default.Add, loaded) { events.volume(VolumeDialog.Create()) } else null,
        if (body.shelved) DetailAction(stringResource(CoreRes.string.series_organize), Icons.Default.Tune, loaded) { events.volume(VolumeDialog.Organize) } else null,
        if (body.shelfState?.custom?.isNotEmpty() == true) DetailAction(stringResource(body.words.restore), Icons.Default.Restore) { events.volume(VolumeDialog.Restore) } else null,
        DetailAction(stringResource(CoreRes.string.series_cover_change), Icons.Default.Image, onClick = events.pickCover),
        DetailAction(stringResource(CoreRes.string.media_link_menu), Icons.Default.Link) { events.show(SeriesDialog.LINK) },
    ) + if (state.tracked?.type in TRACKER_TYPES) trackerLinks(state.items, events.linkTracker) else emptyList()
}

private val TRACKER_TYPES = setOf(ContentType.VIDEO, ContentType.LIVE, ContentType.COMIC)

// why: linking is the user's choice (docs/library.md), so each tracker the user is signed in to gets an item, worded as a change when the work is already linked.
@Composable
private fun trackerLinks(items: SeriesItems, onPick: (TrackerService) -> Unit): List<DetailAction> = items.trackers.map { service ->
    val anilist = service == TrackerService.ANILIST
    val label = when {
        service in items.trackerLinks -> if (anilist) Res.string.tracker_linked_anilist else Res.string.tracker_linked_mal
        else -> if (anilist) Res.string.tracker_link_anilist else Res.string.tracker_link_mal
    }
    DetailAction(stringResource(label), Icons.Default.Link) { onPick(service) }
}

/** A failed load of the series itself, as the header says it. */
@Composable
internal fun LoadFailure(text: String) = Text(text, color = MaterialTheme.colorScheme.error)
