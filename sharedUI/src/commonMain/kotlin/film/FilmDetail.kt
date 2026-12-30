package io.gitlab.marcosfariasdev.tyba.sharedui.film

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.creatorChannels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.offerLook
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.releaseYear
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberCardText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.resumePosition
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.timeLeft
import io.gitlab.marcosfariasdev.tyba.sharedui.core.watchTime
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAbout
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAction
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailActions
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailArt
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailCreator
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFact
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFactKind
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailIdentity
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailModel
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailPrimary
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSave
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailStep
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSynopsis
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailTag
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.trackStatusLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.film_badge
import org.jetbrains.compose.resources.stringResource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction as ItemOffer

/** What a film's page asks for: to play it, to do what the item menu offers on it, and to edit its place in the library. */
internal class FilmEvents(val play: (PlayItem) -> Unit, val perform: (ItemOffer) -> Unit, val edit: () -> Unit)

/** The year a film came out: the one its source gives for it, else that of the day it lists. */
private val FilmUiState.year: String? get() = detail?.year?.toString() ?: detail?.item?.publishedAtMillis?.let(::releaseYear)

private val FilmUiState.finished: Boolean get() = seen?.finished ?: statuses.status(item.source, item.itemId).watched

@Composable
private fun FilmUiState.length(): String? = item.durationSeconds?.takeIf { it > 0 }?.let { watchTime(it * 1000) }

/** The film's [state] as a detail page's header shows it. With About [beside] it the genres are there, and else on a line here. [offered] is the item menu's. */
@Composable
internal fun filmDetail(state: FilmUiState, beside: Boolean, offered: List<ItemOffer>, events: FilmEvents, notice: (@Composable () -> Unit)?): DetailModel {
    val item = state.item
    val download = offered.firstOrNull { it is ItemOffer.Download && !it.audioOnly }
    return DetailModel(
        identity(state, beside),
        DetailActions(
            primary = primary(state, events.play),
            save = DetailSave(state.work?.let { trackStatusLabel(it.status, it.type) }, enabled = state.read, events.edit),
            secondary = listOfNotNull(download?.let { DetailAction(stringResource(CoreRes.string.dlmenu_download), Icons.Default.Download) { events.perform(it) } }),
            overflow = offered.filter { it != download && it.fitsThePage }.map { offer ->
                val (label, icon) = offerLook(offer, item.type)
                DetailAction(stringResource(label), icon) { events.perform(offer) }
            },
        ),
        progress(state),
        notice = notice,
    )
}

/** What of the item menu the page has in its own: not what is a button of it already, nor the way to the source, which is in About. */
private val ItemOffer.fitsThePage: Boolean get() = this !is ItemOffer.AddToLibrary && this !is ItemOffer.OpenInBrowser && this !is ItemOffer.HideChannel

@Composable
private fun identity(state: FilmUiState, beside: Boolean): DetailIdentity {
    val item = state.item
    val nav = LocalShell.current.nav
    val genres = state.detail?.genres.orEmpty().filter { it.isNotBlank() }
    return DetailIdentity(
        rememberCardText(item, rememberBranded(item).title, visible = !state.ratingPending).title,
        item.source,
        art = DetailArt.Cover(listOfNotNull(item.thumbnail), item.type, cardShape(ContentType.VIDEO, ItemKind.WORK), pinned = state.statuses.of(item).pinnedThumbnail),
        rating = state.rating,
        ratingPending = state.ratingPending,
        creatorId = item.creatorId,
        sourceName = if (beside) sourceLabel(item.source, state.sources.installed.orEmpty()) else null,
        creators = item.creatorChannels().filter { it.name.isNotBlank() }.map { c -> DetailCreator(c.name) { nav.openChannel(ChannelRoute(item.source, c.id, c.name, c.avatar)) } },
        // why: the type of a film is that of any video, so what it is, its year and its length are one line of their own words
        summary = listOfNotNull(stringResource(CoreRes.string.film_badge), state.year, state.length()).joinToString(" · "),
        genres = genres.joinToString(", ").ifEmpty { null }.takeUnless { beside },
    )
}

@Composable
private fun primary(state: FilmUiState, play: (PlayItem) -> Unit): DetailPrimary {
    val item = state.item
    item.unavailable?.let { return DetailPrimary.Unavailable(it.ifBlank { null }) }
    val resume = resumePosition(state.seen)
    val step = when {
        state.finished -> DetailStep.AGAIN
        resume != null -> DetailStep.CONTINUE
        else -> DetailStep.START
    }
    return DetailPrimary.Ready(step, item.type, resume = resume.takeIf { step == DetailStep.CONTINUE }) { play(item) }
}

/** How far into the film the user is, as a bar with the time left; null for one not begun, finished or of no known length. */
@Composable
private fun progress(state: FilmUiState): DetailProgress? {
    val seen = state.seen?.takeUnless { state.finished || resumePosition(it) == null } ?: return null
    val length = seen.durationMillis?.takeIf { it > 0 }?.let { it / 1000 } ?: state.item.durationSeconds ?: return null
    return DetailProgress((seen.positionMillis / 1000).toInt(), length.toInt(), location = timeLeft(seen, state.item.durationSeconds))
}

/** The film's About, which its page has among its contents and not on a tab: what the source says of it, or before it answers the little its card did. */
@Composable
internal fun filmAbout(state: FilmUiState, synopsis: (String) -> DetailSynopsis): DetailModel {
    val item = state.item
    val uri = LocalUriHandler.current
    return DetailModel(
        DetailIdentity(item.title, item.source, rating = state.rating, ratingPending = state.ratingPending, creatorId = item.creatorId, sourceName = sourceLabel(item.source, state.sources.installed.orEmpty())),
        about = DetailAbout(
            synopsis = state.detail?.description?.takeIf { it.isNotBlank() }?.let(synopsis),
            facts = listOf(
                DetailFact(DetailFactKind.YEAR, state.year.orEmpty()),
                DetailFact(DetailFactKind.DURATION, state.length().orEmpty()),
            ),
            tags = state.detail?.genres.orEmpty().map { DetailTag(it) },
            onOpenSource = if (isWebUrl(item.url)) ({ uri.openWeb(item.url) }) else null,
            tagKind = DetailFactKind.GENRES,
        ),
    )
}

/** What the links in the film's description need. */
internal fun filmSynopsis(state: FilmUiState, viewModel: FilmViewModel, onPlay: (PlayItem) -> Unit): (String) -> DetailSynopsis = { text ->
    DetailSynopsis(text, LinkContext(state.item.source, state.item.sourceId), viewModel.links, viewModel.menu, onPlay = onPlay)
}
