package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.GestureSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SystemVolumePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.gestures
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.VideoAds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.UpNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.Votes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.creatorChannels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AutoplayPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerPanelWidthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleAppearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleBackgroundAlphaPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.captionsToRead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentCovers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.torrentId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Screenshots
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguageActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguagesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/** The settings the player reads (docs/player.md), each its stored value from the first frame on, but [gestures], which starts at the defaults. */
data class PlayerSettings(
    val gestures: GestureSettings = GestureSettings(),
    val systemVolume: Boolean = false,
    val systemBrightness: Boolean = false,
    val commentsMode: CommentsMode = CommentsModePref.default,
    val commentOrder: CommentOrder = CommentOrder.LIKED,
    /** The index in SidePaneAnchors the side panel was last dragged to. */
    val panelWidth: Int = 0,
    val subtitles: SubtitleAppearance = SubtitleAppearance(),
    /** Whether Return YouTube Dislike is on, which [PlayerUiState.votes] waits for. */
    val ryd: Boolean = false,
    val autoplay: Boolean = AutoplayPref.default,
)

/**
 * What the player draws beyond the controller's own state (docs/player.md): the queue, the playing item's bookmarks, its Return YouTube Dislike [votes]
 * (null while loading or off), the part and entry progress of its Parts tab, the subscriptions ([subscriptions] null until they load), the channel the
 * Subscribe dialog is open for with the [groups] it offers, the sponsor segments' colours, the comments, the channels the item credits
 * ([channelTargets], its linked copies' too once they load) and what plays after it ([upNext]).
 */
data class PlayerUiState(
    val settings: PlayerSettings = PlayerSettings(),
    val queue: List<QueueEntry> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val votes: Votes? = null,
    val segmentColors: Map<SegmentCategory, Long> = emptyMap(),
    val entryProgress: Map<String, HistoryEntry> = emptyMap(),
    val partProgress: Map<String, PartProgress> = emptyMap(),
    val subscriptions: List<Subscription>? = null,
    val subscribing: ChannelTarget? = null,
    val groups: GroupedSubscriptions? = null,
    val comments: PlayerComments = PlayerComments(),
    val channelTargets: List<ChannelTarget> = emptyList(),
    val upNext: UpNext = UpNext(emptyList(), false),
)

/**
 * The player's state over its repositories and the shared use cases (docs/ui.md): App's, as the player is drawn outside NavDisplay, so it follows
 * the item the screen shows ([show]) rather than a route. The reads of each item restart when the item changes; the Subscribe dialog closes with it.
 * Its items' menus do what [menu] says and its texts' links what [links] say.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModel(
    private val queue: QueueRepository,
    private val bookmarks: BookmarkRepository,
    private val streams: StreamRepository,
    extensions: ExtensionRepository,
    private val subscriptions: SubscriptionRepository,
    private val groups: GroupRepository,
    private val series: SeriesRepository,
    private val history: HistoryRepository,
    private val watch: WatchTogether,
    private val prefs: PrefStore,
    private val mediaLinks: MediaLinkRepository,
    private val itemActions: ItemActions,
    linkTrust: LinkTrustUseCase,
    private val upNextUseCase: UpNextUseCase,
    titleLanguagesUseCase: TitleLanguagesUseCase,
    channels: ChannelRepository,
    private val covers: TorrentCovers,
) : ViewModel() {
    /** The stored languages the user reads, raw (comma-separated); screens resolve them against the app language. */
    val keptLanguages: StateFlow<String> = prefs.prefState(KeptLanguagesPref)

    /** The details chip's title language state and events, over the session use case. */
    val titleLanguages: TitleLanguageActions = TitleLanguageActions(titleLanguagesUseCase, viewModelScope)

    /** What the menus of the player's items do. */
    val menu: ItemMenuEvents = itemActions.menuEvents()

    /** What a link in the player's texts (the description, comments) does. */
    val links: LinkEvents = linkTrust.events()

    private val playing = MutableStateFlow<NowPlaying?>(null)
    private val subscribing = MutableStateFlow<ChannelTarget?>(null)

    /** The ads that the source's service has shown over the video. */
    val ads: VideoAds = channels.videoAds(viewModelScope, playing.map { it?.item })

    private val systemVolume = prefs.prefState(SystemVolumePref)
    private val systemBrightness = prefs.prefState(SystemBrightnessPref)
    private val commentsMode = prefs.prefState(CommentsModePref)
    private val commentOrder = prefs.prefState(CommentOrderPref)
    private val panelWidth = prefs.prefState(PlayerPanelWidthPref)
    private val subScale = prefs.prefState(SubtitleScalePref)
    private val subBackground = prefs.prefState(SubtitleBackgroundAlphaPref)
    private val ryd = prefs.prefState(IntegrationSwitch.RYD.pref)
    private val autoplay = prefs.prefState(AutoplayPref)

    private val levels = combine(systemVolume, systemBrightness, panelWidth) { v, b, w -> Triple(v, b, w) }
    private val subtitles = combine(subScale, subBackground) { s, a -> SubtitleAppearance(s, a) }

    private val reading = MutableStateFlow<NowPlaying?>(null)

    /** The lines of the captions the item given to [readCaptions] has in place of a transcript; empty while they load, also after a failure, and when there are none. */
    val captions: StateFlow<List<TranscriptCue>> = combine(reading, prefs.pref(SubtitlesLanguagePref)) { n, saved -> n?.let { captionsToRead(it, saved) }?.let { it to n.streams?.playerHeaders.orEmpty() } }
        .distinctUntilChanged()
        .transformLatest { track ->
            emit(emptyList())
            if (track == null) return@transformLatest
            var lines = streams.captionLines(track.first, track.second)
            // why: captions that could not be read have no line, and nothing else asks for them again while the item plays
            for (wait in CAPTIONS_AGAIN_MILLIS) {
                if (lines.isNotEmpty()) break
                delay(wait)
                lines = streams.captionLines(track.first, track.second)
            }
            emit(lines)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), emptyList())

    private val settings: Flow<PlayerSettings> = combine(prefs.gestures().onStart { emit(GestureSettings()) }, levels, commentsMode, commentOrder, combine(subtitles, ryd, autoplay) { s, r, a -> Triple(s, r, a) }) { g, l, m, o, s ->
        PlayerSettings(g, l.first, l.second, m, o, l.third, s.first, s.second, s.third)
    }

    private val item: Flow<PlayItem?> = playing.map { it?.item }.distinctUntilChanged()

    private val itemBookmarks: Flow<List<Bookmark>> = item.flatMapLatest { i -> i?.let(bookmarks::of) ?: flowOf(emptyList()) }

    // why: the last count stays until the next item's arrive, as the bar does not blink between items
    private val votes: Flow<Votes?> = combine(item, ryd) { i, on -> i?.takeIf { on } }.mapLatest { i -> i?.let { streams.dislikeVotes(it) } }

    private val reads = combine(
        queue.queue().onStart { emit(emptyList()) },
        itemBookmarks.onStart { emit(emptyList()) },
        votes.onStart { emit(null) },
        streams.segmentColors().onStart { emit(emptyMap()) },
        subscriptions.all().onStart<List<Subscription>?> { emit(null) },
    ) { q, b, v, c, s -> Reads(q, b, v, c, s) }

    private val entryProgress: Flow<Map<String, HistoryEntry>> = playing.map { n -> n?.takeIf(::showsEntries)?.let { it.item.source to it.entries.map { e -> e.id } } }
        .distinctUntilChanged()
        .flatMapLatest { k -> k?.let { series.progress(it.first, it.second) } ?: flowOf(emptyMap()) }

    private val partProgress: Flow<Map<String, PartProgress>> = playing.map { n -> n?.takeIf { partPosition(it) != null }?.let { it.item.source to it.item.itemId } }
        .distinctUntilChanged()
        .flatMapLatest { k -> k?.let { history.observePartProgress(it.first, it.second) } ?: flowOf(emptyMap()) }

    private val progress = combine(entryProgress.onStart { emit(emptyMap()) }, partProgress.onStart { emit(emptyMap()) }) { e, p -> e to p }

    // why: the groups load only while the Subscribe dialog is up
    private val dialog: Flow<Pair<ChannelTarget?, GroupedSubscriptions?>> = subscribing.flatMapLatest { t ->
        if (t == null) flowOf(null to null) else groups.grouped().map<GroupedSubscriptions, Pair<ChannelTarget?, GroupedSubscriptions?>> { t to it }.onStart { emit(t to null) }
    }

    // why: the item's own channels show at once; its linked copies' channels are read once per item, as the row read them
    private val targets: Flow<List<ChannelTarget>> = item.flatMapLatest { i ->
        if (i == null) {
            flowOf(emptyList())
        } else {
            flow {
                emit(channelTargets(i.source, i.creatorChannels()))
                emit(channelTargets(i.source, i.creatorChannels(), mediaLinks.channelCopies(i.source, i.itemId)))
            }
        }
    }

    // why: until the hidden channels and words are applied, up next is the detail's related items, as the panel showed them
    private val upNext: Flow<UpNext> = playing.map { n -> n?.detail to n?.item?.source }.distinctUntilChanged().flatMapLatest { (detail, source) ->
        if (source == null) flowOf(UpNext(emptyList(), false)) else upNextUseCase.upNext(detail, source).onStart { emit(UpNext(detail?.related.orEmpty(), false)) }
    }

    private val extras = combine(targets.onStart { emit(emptyList()) }, upNext) { t, u -> t to u }

    private val comments = CommentFeeds(streams, extensions, playing, commentsMode, commentOrder, viewModelScope).state

    val uiState: StateFlow<PlayerUiState> = combine(settings, reads, progress, combine(dialog, extras) { d, e -> d to e }, comments) { s, r, p, de, c ->
        val (d, e) = de
        PlayerUiState(s, r.queue, r.bookmarks, r.votes, r.segmentColors, p.first, p.second, r.subscriptions, d.first, d.second, c, e.first, e.second)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), PlayerUiState(stored()))

    /** The watch-together session now, which a held speed belongs to. */
    val watchSession: SessionControl? get() = watch.session.value

    /** The item the screen shows; a new item closes the Subscribe dialog. */
    fun show(n: NowPlaying?) {
        if (n?.item?.let { it.source to it.itemId } != playing.value?.item?.let { it.source to it.itemId }) subscribing.value = null
        playing.value = n
    }

    /** Gives each torrent played while the screen is open a frame of its video as its cover, if it has none. */
    suspend fun keepCovers(engine: Flow<EngineState>, screenshots: Screenshots) {
        item.map { it?.torrentId }.distinctUntilChanged().collectLatest { id -> if (id != null) covers.keep(id, playing, engine, screenshots::picture) }
    }

    /** The item whose captions the audio page reads as a transcript, or null on any other page, where they are over the picture. */
    fun readCaptions(n: NowPlaying?) {
        reading.value = n
    }

    fun setCommentsMode(mode: CommentsMode) = write(CommentsModePref, mode)

    fun setCommentOrder(order: CommentOrder) = write(CommentOrderPref, order)

    fun setAutoplay(on: Boolean) = write(AutoplayPref, on)

    fun setPanelWidth(index: Int) = write(PlayerPanelWidthPref, index)

    /** The context the actions bar offers [n]'s actions in. */
    fun playerContext(n: NowPlaying): ItemContext.Player = itemActions.player(n)

    /** Marks [id] as the entry playing and hands back what to play. */
    suspend fun playFromQueue(id: Long): PlayItem? = queue.playFromQueue(id)

    fun clearPlayed() {
        viewModelScope.launch { queue.clearPlayed() }
    }

    fun clearQueue() {
        viewModelScope.launch { queue.clearQueue() }
    }

    fun moveInQueue(id: Long, to: Int) {
        viewModelScope.launch { queue.moveInQueue(id, to) }
    }

    fun removeFromQueue(id: Long) {
        viewModelScope.launch { queue.removeFromQueue(id) }
    }

    /** Puts [entry] back at [index], undoing its removal. */
    fun restoreToQueue(entry: QueueEntry, index: Int) {
        viewModelScope.launch { queue.restoreToQueue(entry, index) }
    }

    /** Shuffles what is up next and returns the order it had, for [orderUpNext]. */
    suspend fun shuffleUpNext(): List<Long> = queue.shuffleUpNext()

    suspend fun orderUpNext(ids: List<Long>) = queue.orderUpNext(ids)

    /** Saves a bookmark on [item] at [atMillis]; returns once it is stored, so the screen confirms it then. */
    suspend fun addBookmark(item: PlayItem, atMillis: Long, note: String) {
        bookmarks.add(item, atMillis, note)
    }

    fun setBookmarkNote(id: Long, note: String) {
        viewModelScope.launch { bookmarks.setNote(id, note) }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { bookmarks.delete(id) }
    }

    /** Marks [part] of [item] heard or not heard (an audiobook's chapter, docs/library.md). */
    fun markPartHeard(item: PlayItem, part: Part, heard: Boolean) {
        viewModelScope.launch { history.markPartHeard(item, part, heard) }
    }

    /** Opens the Subscribe dialog for [target], or closes it with null. */
    fun showSubscribe(target: ChannelTarget?) {
        subscribing.value = target
    }

    /** Subscribes to [target] in the ticked groups [groupIds] and the new groups [newGroups]. */
    suspend fun subscribe(target: ChannelTarget, groupIds: Set<Long>, newGroups: List<String>) {
        subscriptions.subscribe(target.source, target.creator, groupIds, newGroups, awaitFetch = false)
    }

    fun unsubscribe(target: ChannelTarget) {
        viewModelScope.launch { subscriptions.remove(target.source, target.creator.id) }
    }

    private fun <T> write(pref: Pref<T>, value: T) {
        viewModelScope.launch { prefs.set(pref, value) }
    }

    // why: the stored settings, so the first frame lays the panel out at its width and the switches at their state
    private fun stored() = PlayerSettings(
        GestureSettings(),
        systemVolume.value,
        systemBrightness.value,
        commentsMode.value,
        commentOrder.value,
        panelWidth.value,
        SubtitleAppearance(subScale.value, subBackground.value),
        ryd.value,
        autoplay.value,
    )

    private class Reads(
        val queue: List<QueueEntry>,
        val bookmarks: List<Bookmark>,
        val votes: Votes?,
        val segmentColors: Map<SegmentCategory, Long>,
        val subscriptions: List<Subscription>?,
    )

    private companion object {
        // why: the player's reads keep running through a configuration change, then stop once nothing reads them
        const val STOP_AFTER_MILLIS = 5_000L

        /** How long to wait before each new try at captions that could not be read. */
        val CAPTIONS_AGAIN_MILLIS = listOf(5_000L, 15_000L, 60_000L)
    }
}
