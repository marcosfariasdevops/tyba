package io.gitlab.marcosfariasdev.tyba.sharedui.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentSurfaces
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.TimedCommentsTrack
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isLive
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.sourceSortFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.transformLatest

/**
 * The comments of the playing item as the player's ViewModel holds them (docs/player.md): what the source offers ([surfaces], null until known), the sorts
 * it offers ([sorts], null while they load), the threads below the video, live chat and the time-synced track. [commentsUi] turns them into what the screen draws.
 */
internal data class PlayerComments(
    val surfaces: CommentSurfaces? = null,
    val sorts: List<CommentSort>? = null,
    val below: CommentThreads? = null,
    val chat: ChatState? = null,
    val track: TimedCommentsTrack? = null,
)

/**
 * The flows behind [PlayerComments] for what [playing] holds, in [scope]: the comment threads of each item get a scope of their own that ends when the item,
 * the order or the collection ends, so their autoload collector stops with them; chat and the track run only while [mode] is not Off.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class CommentFeeds(
    private val streams: StreamRepository,
    private val extensions: ExtensionRepository,
    private val playing: Flow<NowPlaying?>,
    private val mode: Flow<CommentsMode>,
    private val order: Flow<CommentOrder>,
    scope: CoroutineScope,
) {
    // why: one collector of the source's answer, which the sorts, the threads, chat and the track all read
    private val surfaces: Flow<CommentSurfaces?> = playing.map { n -> n?.let { SurfaceKey(it.item.source, it.item.sourceId, isLive(it)) } }
        .distinctUntilChanged()
        .flatMapLatest { k -> k?.let { streams.commentSurfaces(it.source, it.sourceId, it.live) } ?: flowOf(CommentSurfaces()) }
        .onStart<CommentSurfaces?> { emit(null) }
        // why: the replay is dropped when nothing collects, so a collection that starts again begins at null and not at the last item's surfaces
        .shareIn(scope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)

    private val known: Flow<CommentSurfaces> = surfaces.map { it ?: CommentSurfaces() }

    // why: null again while a new item's sorts load, so the threads below wait for them and load once
    private val sorts: Flow<List<CommentSort>?> = combine(playing.map { n -> n?.item?.let { it.source to it.sourceId } }.distinctUntilChanged(), known.map { it.below.on }.distinctUntilChanged()) { k, on -> k to on }
        .transformLatest { (k, on) ->
            if (k != null && on) {
                emit(null)
                emit(streams.commentSorts(k.first, k.second))
            } else {
                emit(emptyList())
            }
        }
        .onStart { emit(null) }

    private val below: Flow<CommentThreads?> = combine(playing, known, sorts, order) { n, s, offered, o ->
        n?.item?.takeIf { s.below.on && offered != null }?.let { BelowKey(it.source, it.sourceId, it.itemId, sourceSortFor(o, offered.orEmpty())) }
    }
        .distinctUntilChanged()
        .transformLatest { k ->
            if (k == null) {
                emit(null)
            } else {
                coroutineScope {
                    emit(streams.commentThreads(this, k.source, k.sourceId, k.itemId, k.sort))
                    awaitCancellation()
                }
            }
        }
        .onStart { emit(null) }

    private val chatOn: Flow<Boolean> = combine(known, mode) { s, m -> s.chat.on && m != CommentsMode.OFF }.distinctUntilChanged()

    // why: one ChatState per item, which keeps its messages while chat is switched off and on again
    private val chat: Flow<ChatState?> = playing.map { n -> n?.item?.let { it.source to it.itemId } }
        .distinctUntilChanged()
        .transformLatest { k ->
            if (k == null) {
                emit(null)
            } else {
                val state = ChatState()
                emit(state)
                chatOn.collectLatest { on -> if (on) extensions.chat(k.first, k.second).collect { ev -> state.take(ev) } }
            }
        }
        .onStart { emit(null) }

    private val trackOn: Flow<Boolean> = combine(known, mode) { s, m -> s.timed.on && m != CommentsMode.OFF }

    private val track: Flow<TimedCommentsTrack?> = combine(playing.map { n -> n?.let { TrackKey(it.item.source, it.item.sourceId, it.playId) } }, trackOn) { k, on -> k?.takeIf { on } }
        .distinctUntilChanged()
        .map { k -> k?.let { streams.timedComments(it.source, it.playId, it.sourceId) } }
        .onStart { emit(null) }

    val state: Flow<PlayerComments> = combine(surfaces, sorts, below, chat, track) { s, o, b, c, t -> PlayerComments(s, o, b, c, t) }

    private data class SurfaceKey(val source: String, val sourceId: String?, val live: Boolean)

    private data class BelowKey(val source: String, val sourceId: String?, val itemId: String, val sort: CommentSort?)

    private data class TrackKey(val source: String, val sourceId: String?, val playId: String)
}
