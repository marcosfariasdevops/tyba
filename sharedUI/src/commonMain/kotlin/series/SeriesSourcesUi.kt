package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryTranslations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.EntryPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.SourceListing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpenInDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesBody
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesWorkUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkSourceUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dialogFits
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryCountText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAction
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailRelatedWork
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSource
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSources
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.SourcesSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_add_match
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_match_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_match_episodes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_source_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_source_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_source_remove_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_source_remove_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_source_remove_title
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.progressText
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.trackStatusLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_loading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_prefer
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_prefer_comic
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_sources_order
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_sources_order_comic
import org.jetbrains.compose.resources.stringResource

/** What the page asks of a work with several sources: the source whose entries it lists alone ([picked]), and the dialog that is open. */
@Stable
internal class SeriesSourcesState(picked: MutableState<String?>) {
    /** The picked source, by its name in a saved state. */
    var picked by picked

    /** The entry whose sources are shown to open it from. */
    var opening by mutableStateOf<EntryTranslations?>(null)

    /** The source whose matching is shown. */
    var matching by mutableStateOf<WorkKey?>(null)

    /** The search result whose matching is shown before it is added. */
    var adding by mutableStateOf<SourcedItem?>(null)

    /** The source that is about to leave the work. */
    var removing by mutableStateOf<WorkKey?>(null)
}

@Composable
internal fun rememberSeriesSources(route: SeriesRoute): SeriesSourcesState {
    val picked = rememberSaveable(route.source, route.seriesId) { mutableStateOf<String?>(null) }
    return remember(picked) { SeriesSourcesState(picked) }
}

/** The entries of [work] as the page's body lists them; null for a work of one source, or while none is known. */
@Composable
internal fun seriesWork(work: SeriesWork, installed: InstalledSources, page: SeriesSourcesState): SeriesWorkUi? {
    val listing = work.listing ?: return null
    val sources = work.entries?.listings.orEmpty().map { WorkSourceUi(it, installed.nameOf(it.source.source)) { SourceMark(it.source, installed) } }
    return SeriesWorkUi(listing, sources, sources.firstOrNull { it.key.id == page.picked }?.key, { page.picked = it?.id }) { page.opening = it }
}

private val WorkKey.id: String get() = "$source\n$seriesId"

@Composable
internal fun InstalledSources.nameOf(source: String): String = sourceLabel(source, installed.orEmpty())

@Composable
private fun SourceMark(source: WorkKey, installed: InstalledSources) = ExtensionIcon(installed.nameOf(source.source), installed.extensionIcons[source.source])

/** What the page's model shows of the sources of its work; null for a work of one. */
@Composable
internal fun detailSources(state: SeriesUiState, body: SeriesBody, page: SeriesSourcesState, sources: SeriesSources, onOpen: () -> Unit, onAdd: () -> Unit): DetailSources? {
    val all = state.work.sources?.takeIf { it.isNotEmpty() } ?: return null
    val installed = state.settings.sources
    val listings = state.work.entries?.listings.orEmpty().associateBy { it.source }
    val uri = LocalUriHandler.current
    val prefer = stringResource(if (body.comic) CoreRes.string.work_source_prefer_comic else CoreRes.string.work_source_prefer)
    val match = stringResource(if (body.comic) Res.string.work_match_chapters else Res.string.work_match_episodes)
    val retry = stringResource(CoreRes.string.error_try_again)
    val remove = stringResource(Res.string.work_source_remove)
    val rows = all.mapIndexed { i, source ->
        val key = source.key
        val name = installed.nameOf(source.source)
        val listing = listings[key] ?: SourceListing(key, null)
        DetailSource(
            key,
            name,
            if (state.work.merges) sourceLine(listing, body.terms) else null,
            failed = listing.error != null,
            actions = listOfNotNull(
                if (i > 0) DetailAction(prefer, Icons.Default.Check) { sources.prefer(key) } else null,
                if (source.url.isNotBlank()) DetailAction(stringResource(CoreRes.string.work_source_open, name), Icons.AutoMirrored.Filled.OpenInNew) { uri.openWeb(source.url) } else null,
                if (state.work.merges) DetailAction(match, Icons.AutoMirrored.Filled.Sort) { page.matching = key } else null,
                if (listing.error != null) DetailAction(retry, Icons.Default.Refresh, onClick = sources::retry) else null,
            ),
            remove = DetailAction(remove, Icons.Default.Close) { page.removing = key },
        ) { SourceMark(key, installed) }
    }
    return DetailSources(rows, onOpen, { order -> sources.reorder(order.filterIsInstance<WorkKey>()) }, DetailAction(stringResource(Res.string.work_source_add), Icons.Default.Add, state.info != null, onClick = onAdd))
}

@Composable
private fun sourceLine(listing: SourceListing, terms: Terms): String {
    val count = listing.entries
    return when {
        listing.error != null -> stringResource(CoreRes.string.work_source_failed)
        count == null -> stringResource(CoreRes.string.work_source_loading)
        else -> entryCountText(terms.entry, count)
    }
}

/**
 * What the gate does with series [seriesId] of [source] in a list of works, by [rating], else by its stored rating as a follow or media link member,
 * else, for a creator of a built-in source, by what that creator counts as (docs/library.md). While the stored ratings are read it is the strictest.
 */
internal fun ContentGate.seriesVisibility(source: String, seriesId: String, rating: ContentRating?): ContentVisibility {
    // why: an unrated series of a built-in source would otherwise count as the most adult of the chosen creators, since it is a stored row
    val creator = creatorRating(source, seriesId).takeIf { followRatings?.containsKey(SubKey(source, seriesId)) == false }
    return visibility(MemberKey(source, SubscriptionKind.SERIES, seriesId), rating ?: creator)
}

/** The same work in other formats that the content gate lets show, by the rating known of it, else of its followed series or creator, each with where the user is in it, or else its source. */
@Composable
internal fun detailRelated(related: List<RelatedWork>, installed: InstalledSources): List<DetailRelatedWork> {
    val nav = LocalShell.current.nav
    val gate = LocalContentGate.current
    return related.mapNotNull { (work, rating) ->
        val type = work.type ?: return@mapNotNull null
        val from = work.sources.firstOrNull() ?: return@mapNotNull null
        val visibility = work.sources.maxOf { (key) -> gate.seriesVisibility(key.source, key.seriesId, rating) }
        if (visibility == ContentVisibility.HIDE) return@mapNotNull null
        val saved = work.saved
        val line = if (saved == null) installed.nameOf(from.key.source) else listOf(trackStatusLabel(saved.status, type), saved.progressText()).joinToString(" · ")
        val poster = saved?.poster ?: from.poster
        val blurred = visibility != ContentVisibility.SHOW
        DetailRelatedWork(if (blurred) work.title.masked() else work.title, type, poster, from.key.source, line, blurred) { nav.openSeries(SeriesRoute(from.key.source, from.key.seriesId, work.title, poster)) }
    }
}

/** Another source for the work of the page: a search for it, then how its entries match, which adds it once confirmed. */
@Composable
internal fun AddSourceDialogs(page: SeriesSourcesState, state: SeriesUiState, body: SeriesBody, sources: SeriesSources, search: SearchSession, onClose: () -> Unit) {
    val info = state.info ?: return
    val series = info.series
    val installed = state.settings.sources
    val has = state.work.sources.orEmpty().mapTo(hashSetOf(WorkKey(info.source, series.id))) { it.key }
    // why: one dialog at a time in a wide window; Cancel in the matching brings the results back, which the search keeps
    if (page.adding == null || !dialogFits()) AddSourceDialog(SoughtWork(series.title, series.type, has), search, installed, { page.adding = it }, onClose)
    val picked = page.adding?.asWorkSource() ?: return
    val close = { page.adding = null }
    val name = installed.nameOf(picked.key.source)
    // why: the places wait for Add source, so a source that is not added leaves nothing behind
    val places = remember(picked.key) { mutableMapOf<String, EntryPlace?>() }
    SourceMatchDialog(
        stringResource(Res.string.work_add_match, name),
        picked.key,
        MatchWords(body.comic, body.terms) { installed.nameOf(it.source) },
        { sources.preview(picked.key) },
        { id, at -> places[id] = at },
        close,
        { TextButton(close) { Text(stringResource(CoreRes.string.common_cancel)) } },
    ) { known ->
        Button(
            {
                sources.add(series, picked, places.toMap())
                close()
                search.clear()
                onClose()
            },
            Modifier.testTag("source-match-add"),
            known,
        ) { Text(stringResource(Res.string.work_source_add)) }
    }
}

/** The sheet and the dialogs of the sources of a work: [sheet] while its list is open, closed with [onClose]. */
@Composable
internal fun SeriesSourcesDialogs(page: SeriesSourcesState, state: SeriesUiState, body: SeriesBody, sources: SeriesSources, sheet: DetailSources?, onClose: () -> Unit, open: (PlayItem) -> Unit) {
    val installed = state.settings.sources
    // why: over a sheet these are asked on top of it, so they come after
    if (sheet != null) SourcesSheet(sheet, stringResource(if (body.comic) CoreRes.string.work_sources_order_comic else CoreRes.string.work_sources_order), onClose)
    page.opening?.let { entry -> OpenInDialog(body, entry, open) { page.opening = null } }
    page.matching?.let { key ->
        val close = { page.matching = null }
        SourceMatchDialog(
            stringResource(if (body.comic) Res.string.work_match_chapters else Res.string.work_match_episodes),
            key,
            MatchWords(body.comic, body.terms) { installed.nameOf(it.source) },
            { sources.preview(key) },
            { id, at -> sources.place(key, id, at) },
            close,
        ) { TextButton(close) { Text(stringResource(CoreRes.string.common_close)) } }
    }
    page.removing?.let { key ->
        ConfirmDialog(
            stringResource(Res.string.work_source_remove_title, installed.nameOf(key.source)),
            stringResource(Res.string.work_source_remove_confirm),
            { sources.remove(key) },
            { page.removing = null },
            text = stringResource(Res.string.work_source_remove_body),
            destructive = true,
        )
    }
}
