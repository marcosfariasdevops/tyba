package io.gitlab.marcosfariasdev.tyba.sharedlogic.item

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.chooseDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.upNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.isFilm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.canAddToQueue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.isSessionQueueable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.sameQueueItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * What the app knows about an item that decides its actions. [downloadKnown] false: the download row is not read yet, so no download is offered.
 * [inLibrary]: whether a film is a work of the library; null while that is not read, and for any other item.
 */
internal data class ItemState(
    val builtins: Set<BuiltinPlaylist> = emptySet(),
    val download: DownloadEntry? = null,
    val queued: Boolean = false,
    val watched: Boolean = false,
    val canHide: Boolean = false,
    val downloadKnown: Boolean = true,
    val inLibrary: Boolean? = null,
)

/** The rule, pure: the actions offered on [item] in [context], in display order. */
internal fun itemActions(item: PlayItem, context: ItemContext, state: ItemState): List<ItemAction> = buildList {
    val builtins = BuiltinPlaylist.entries.map { ItemAction.Builtin(it, it in state.builtins) }
    when (context) {
        // why: a series card is not playable, so only what applies to a page is offered (ADR 0019)
        is ItemContext.Menu -> if (item.kind == ItemKind.SERIES) {
            if (item.source != TORRENT_SOURCE) add(ItemAction.OpenInBrowser)
        } else {
            val live = item.type == ContentType.LIVE
            // why: an entry the source cannot open is not playable, so only the actions that work on its page are offered (API 1.29.0)
            val unavailable = item.unavailable != null
            if (context.channel && item.creatorId != null && state.canHide) add(ItemAction.HideChannel)
            // why: a chapter is read, not played: no like, dislike or watch later (grill Q1)
            if (!item.type.readable) addAll(builtins)
            add(ItemAction.SaveToPlaylist)
            if (item.isFilm && state.inLibrary == false) add(ItemAction.AddToLibrary)
            if (!live && !unavailable) add(ItemAction.Watched(state.watched))
            // why: a chapter is read, not played, so it never joins the queue (grill Q1)
            if (context.queue && !unavailable && !item.type.readable) {
                add(ItemAction.PlayNext)
                add(ItemAction.Queue(state.queued))
            }
            // why: the menu has no retry or progress entry, so it offers only a fresh download
            if (item.type.downloadable && !unavailable && state.downloadKnown && downloadOffer(state.download, live, offline = false, choice = null) == DownloadOffer.AVAILABLE) {
                add(ItemAction.Download(DownloadOffer.AVAILABLE))
                if (!item.oneFormat) add(ItemAction.Download(DownloadOffer.AVAILABLE, audioOnly = true))
            }
            if (item.source != TORRENT_SOURCE) add(ItemAction.OpenInBrowser)
        }

        is ItemContext.Player -> {
            addAll(builtins)
            add(ItemAction.SaveToPlaylist)
            val offer = if (state.downloadKnown) downloadOffer(state.download, context.live, context.offline, context.choice) else null
            // why: a plain retry picks no format, so it names the row's own and not what plays
            val audioOnly = if (offer == DownloadOffer.RETRY) state.download?.audioOnly == true else context.audioOnly
            // why: in the player audioOnly means "already audio", which drops the audio-only choice; an item of one format gets one Download
            if (offer != null) add(ItemAction.Download(offer, audioOnly || item.oneFormat))
        }
    }
}

/** Whether [item] should offer adding or suggesting to the running watch session queue for [selfId]. */
internal fun watchQueueAction(item: PlayItem, state: SessionState?, selfId: String?): ItemAction? {
    if (state == null || selfId == null) return null
    if (item.unavailable != null || item.kind == ItemKind.SERIES || !item.type.isSessionQueueable) return null
    val wire = item.toWire()
    if (sameQueueItem(state.item, wire) || state.queue.any { sameQueueItem(it.item, wire) } || state.suggestions.any { sameQueueItem(it.item, wire) }) return null
    return ItemAction.WatchQueue(state.canAddToQueue(selfId))
}

/**
 * An item's offered actions and what performing one does, for the item menu and the player's action row alike.
 * The surfaces only draw the actions and tell the [ItemFeedback].
 */
public class ItemActions(
    private val history: HistoryRepository,
    private val channels: ChannelRepository,
    private val playlists: PlaylistRepository,
    private val queue: QueueRepository,
    private val downloads: DownloadManager,
    private val tracking: TrackingRepository,
    private val watch: WatchTogether? = null,
) {
    /** The player context of [n]: its resolved streams decide whether it can be downloaded. */
    public fun player(n: NowPlaying): ItemContext.Player = ItemContext.Player(
        n.live,
        n.offline,
        n.audioOnly,
        n.streams?.let { chooseDownload(it, n.item.type, null, n.audioOnly, null, downloads.supportsManifests) },
    )

    private data class WatchSnapshot(val state: SessionState, val selfId: String)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun watchSession(): Flow<WatchSnapshot?> = watch?.session?.flatMapLatest { session ->
        if (session == null) flowOf(null) else session.state.map { state -> state?.let { WatchSnapshot(it, session.selfId) } }
    } ?: flowOf(null)

    /** The actions offered on [item] in [context], kept current from the repositories. */
    @OptIn(ExperimentalCoroutinesApi::class)
    public fun offered(item: PlayItem, context: ItemContext): Flow<List<ItemAction>> = combine(state(item, context), watchSession()) { st, session ->
        itemActions(item, context, st) + listOfNotNull(watchQueueAction(item, session?.state, session?.selfId))
    }.distinctUntilChanged()

    /** What [offered] shows before the repositories answer: toggles off, no download. */
    public fun offeredNow(item: PlayItem, context: ItemContext): List<ItemAction> {
        val session = watch?.session?.value?.let { control -> control.state.value?.let { WatchSnapshot(it, control.selfId) } }
        return itemActions(item, context, ItemState(watched = history.statusNow(item.source, item.itemId).watched, downloadKnown = false)) +
            listOfNotNull(watchQueueAction(item, session?.state, session?.selfId))
    }

    /** Marks [itemIds] of [source] unwatched as one change ([HistoryRepository.markUnwatched]), for a row that stands for several releases. */
    public suspend fun markUnwatched(source: String, itemIds: List<String>): Unit = history.markUnwatched(source, itemIds)

    /** Does [action] on [item]; null when there is nothing to tell. A disabled [ItemAction.Download] does nothing. */
    public suspend fun perform(item: PlayItem, action: ItemAction): ItemFeedback? = when (action) {
        ItemAction.HideChannel -> item.creatorId?.let { id ->
            val name = item.creatorName.orEmpty()
            channels.hide(HiddenChannel(item.source, id, name))
            ItemFeedback.ChannelHidden(name)
        }

        is ItemAction.Builtin -> if (playlists.toggleBuiltin(action.playlist, item)) ItemFeedback.Saved(action.playlist) else null

        ItemAction.SaveToPlaylist -> ItemFeedback.ChoosePlaylist

        ItemAction.AddToLibrary -> {
            tracking.saveFilm(item)
            ItemFeedback.AddedToLibrary
        }

        is ItemAction.Watched -> {
            if (action.on) history.markUnwatched(item.source, item.itemId) else history.markWatched(item)
            null
        }

        ItemAction.PlayNext -> queued(item, queue.playNext(item), playNext = true)

        is ItemAction.Queue -> if (action.on) {
            queue.removeFromQueue(item)
            null
        } else {
            queued(item, queue.enqueue(item), playNext = false)
        }

        is ItemAction.Download -> if (action.enabled) {
            downloads.download(item, action.audioOnly, action.keepsFormat)
            ItemFeedback.DownloadAdded
        } else {
            null
        }

        ItemAction.OpenInBrowser -> ItemFeedback.Open(item.url)

        is ItemAction.WatchQueue -> {
            val session = watch?.session?.value ?: return null
            session.command(if (action.direct) Command.AddToQueue(item.toWire()) else Command.SuggestToQueue(item.toWire()))
            ItemFeedback.WatchQueued(action.direct)
        }
    }

    /** [ItemState] kept current: built-in playlists, the item's download row, up next, watched, whether its channel can be hidden here, and whether a film is in the library. */
    internal fun state(item: PlayItem, context: ItemContext = ItemContext.Menu()): Flow<ItemState> {
        val creatorId = item.creatorId
        val canHide = if (context is ItemContext.Menu && context.channel && creatorId != null) channels.canHide(item.source, creatorId) else flowOf(false)
        val inLibrary = if (context is ItemContext.Menu && item.isFilm) tracking.work(item.source, filmId(item.itemId)).map { it != null }.distinctUntilChanged() else flowOf(null)
        val known = combine(
            playlists.builtinsContaining(item),
            downloads.row(item.source, item.itemId),
            queue.queue().map { rows -> rows.upNext().any { it.source == item.source && it.itemId == item.itemId } }.distinctUntilChanged(),
            history.status(item.source, item.itemId).map { it.watched }.distinctUntilChanged(),
            canHide,
        ) { b, d, q, w, h -> ItemState(b, d, q, w, h) }
        return combine(known, inLibrary) { state, saved -> state.copy(inLibrary = saved) }.distinctUntilChanged()
    }

    private fun queued(item: PlayItem, r: QueueResult, playNext: Boolean): ItemFeedback.Queued {
        val change = when (r.outcome) {
            QueueOutcome.Added -> if (playNext && !r.upNextWasEmpty) QueueChange.PLAYING_NEXT else QueueChange.ADDED
            QueueOutcome.MovedNext -> QueueChange.MOVED_NEXT
            QueueOutcome.AlreadyQueued -> QueueChange.ALREADY_QUEUED
            QueueOutcome.AlreadyNext -> QueueChange.ALREADY_NEXT
        }
        val changed = change != QueueChange.ALREADY_QUEUED && change != QueueChange.ALREADY_NEXT
        return ItemFeedback.Queued(change, if (changed) ({ queue.undoQueue(item, r) }) else null)
    }
}
