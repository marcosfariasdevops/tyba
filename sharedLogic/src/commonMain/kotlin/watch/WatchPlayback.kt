package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.withoutTorrentLink
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.abs

internal class WatchPlayback(
    private val controller: PlayerController,
    private val sessions: StateFlow<SessionControl?>,
    scope: CoroutineScope,
    dispatcher: CoroutineDispatcher?,
    private val clock: (SessionControl) -> Long? = SessionControl::sessionNow,
) {
    init {
        scope.launch(dispatcher ?: EmptyCoroutineContext) {
            sessions.collectLatest { session ->
                if (session != null) follow(session)
            }
        }
    }

    private suspend fun follow(session: SessionControl) {
        controller.resetForWatch()
        val engine = controller.engine
        val follower = Follower(session)
        val updates = merge(
            session.state.map { Unit },
            controller.nowPlaying.map { np -> np?.let { Triple(it.item, it.loading, it.error) } }.distinctUntilChanged().map { Unit },
            engine.state.map(::EngineStatus).distinctUntilChanged().map { Unit },
            flow {
                while (true) {
                    val now = clock(session)
                    val state = session.state.value
                    val end = state?.countdownEndsAtMillis?.takeIf { state.playing && !state.stalled && now != null && now < it }
                    val wait = if (end != null && now != null) (end - now).coerceIn(1, TICK_MILLIS) else TICK_MILLIS
                    delay(wait)
                    val current = session.state.value
                    if (current?.item?.type?.isWatchPlayback == true && (current.playing || !follower.clockKnown)) emit(Unit)
                }
            },
        )
        try {
            updates.collect {
                if (sessions.value === session) controller.guarded { follower.update() }
            }
        } finally {
            follower.detach()
        }
    }

    private inner class Follower(private val session: SessionControl) {
        private var item: WireItem? = null
        private var readiness: Readiness? = null
        private var acknowledged = false
        private var heldSeek: Long? = null
        private var opening = false
        private var adjustedRate = false
        private var liveConfigured = false
        private var liveReach: Boolean? = null
        var clockKnown = false
            private set
        private val engine get() = controller.engine

        suspend fun update() {
            val state = session.state.value
            val requested = state?.item?.takeIf { it.type.isWatchPlayback }
            if (!sameItem(item, requested)) {
                detach()
                item = requested
                readiness = null
                acknowledged = false
                heldSeek = null
                opening = false
                adjustedRate = false
                liveConfigured = false
                liveReach = null
            }
            if (state == null || requested == null) return

            val np = controller.nowPlaying.value
            if (np == null || !sameItem(np.item, requested)) {
                open(requested)
                return
            }
            opening = false
            val es = engine.state.value
            val error = np.error ?: es.error.takeUnless { np.loading }
            val self = state.participants.firstOrNull { it.id == session.selfId }
            if (self?.readiness == Readiness.Paused) {
                // why: a guest paused under "pause makes only me not ready" stays paused locally until they resume, even if the host goes on
                if (es.wantsPlayback) engine.pause()
                return
            }
            val current = when {
                error != null -> Readiness.Failed(error.loadFailure())
                np.loading || !es.loaded -> Readiness.Loading
                !es.started && !es.prepared -> Readiness.Loading
                es.buffering -> Readiness.Buffering
                else -> Readiness.Ready
            }
            if (!report(requested, current) || session.state.value != state) return
            val now = clock(session) ?: return
            clockKnown = true
            if (np.loading || !es.loaded || error != null) return

            val edge = es.durationMillis
            // why: only an engine that reports a live edge can supply a live distance and window; live items without one follow the absolute position
            if (es.live && edge != null && !state.live && !liveConfigured && state.hostId == session.selfId && (es.started || es.prepared)) {
                liveConfigured = true
                val window = (edge - es.seekableStartMillis).coerceAtLeast(0)
                val distance = (edge - es.positionMillis).coerceAtLeast(0)
                session.command(Command.SetLive(distance, window))
                // why: the next state snapshot switches to live distance; never fall through with the stale absolute state
                return
            }
            val playing = state.isPlayingAt(now)
            if (state.live) {
                val target = liveTarget(es, state, now)
                if (target == null) {
                    liveReach = null
                } else {
                    reportLiveReach(target.reachable)
                    if (es.started || es.prepared) correctPosition(es, target.positionMillis, 1.0, playing)
                }
            } else {
                liveReach = null
                if (es.started || es.prepared) {
                    correctPosition(es, state.positionAt(now), state.speed, playing)
                }
            }
            if (playing != es.wantsPlayback && !(playing && es.ended)) {
                if (playing) engine.play() else engine.pause()
            }
        }

        private suspend fun open(requested: WireItem) {
            if (opening) return
            // why: RSS passes the enclosure straight to the engine, while other items resolve their streams locally
            if (requested.source == RSS_SOURCE && !isWebUrl(requested.url)) {
                report(requested, Readiness.Failed(LoadFailure.OTHER))
            } else if (report(requested, Readiness.Loading)) {
                val state = session.state.value ?: return
                opening = true
                val start = clock(session)?.let(state::positionAt) ?: state.positionMillis
                // why: another person's session must not make this device fetch and share a torrent nobody here picked (ADR 0028)
                controller.openFromWatch(session, requested.toPlayItem().withoutTorrentLink(), start)
            }
        }

        private suspend fun report(requested: WireItem, current: Readiness): Boolean {
            if (!isCurrent(requested)) return false
            val onHost = session.state.value?.participants?.firstOrNull { it.id == session.selfId }?.readiness
            if (onHost != null && onHost == readiness) acknowledged = true
            // why: Open resets readiness on the host even when the same item stays in the player
            val reset = acknowledged && onHost == Readiness.Loading && current != Readiness.Loading
            if (current != readiness || reset) {
                session.ready(current)
                readiness = current
                acknowledged = false
            }
            return isCurrent(requested)
        }

        private fun isCurrent(requested: WireItem): Boolean = sessions.value === session && sameItem(session.state.value?.item, requested)

        private suspend fun reportLiveReach(reachable: Boolean) {
            if (liveReach == reachable) return
            liveReach = reachable
            session.liveReachable(reachable)
        }

        private fun liveTarget(es: EngineState, state: SessionState, now: Long): LiveTarget? {
            val edge = es.durationMillis ?: return null
            val window = (edge - es.seekableStartMillis).coerceAtLeast(0)
            val wanted = state.liveDistanceAt(now)
            val reachable = wanted <= window + LIVE_REACH_TOLERANCE_MILLIS
            val distance = wanted.coerceAtMost(window)
            return LiveTarget((edge - distance).coerceAtLeast(es.seekableStartMillis), reachable)
        }

        private fun correctPosition(es: EngineState, target: Long, speed: Double, playing: Boolean) {
            val drift = es.positionMillis.toDouble() - target
            val magnitude = abs(drift)
            // why: an ended guest waits for the host's next item, but a session seek back can still restart it
            val canSeek = !es.buffering && (!es.ended || drift > HELD_DRIFT_MILLIS)
            if (playing) heldSeek = null
            val rate = when {
                !playing -> {
                    if (canSeek && magnitude > HELD_DRIFT_MILLIS && heldSeek != target) {
                        heldSeek = target
                        engine.seekTo(target)
                    }
                    speed
                }

                !es.started || magnitude <= CLOSE_DRIFT_MILLIS -> speed

                magnitude <= SEEK_DRIFT_MILLIS -> speed * (1 - drift / RATE_WINDOW_MILLIS).coerceIn(MIN_RATE, MAX_RATE)

                else -> {
                    if (canSeek) engine.seekTo(target)
                    speed
                }
            }.toFloat()
            if (es.speed != rate) {
                engine.setSpeed(rate)
                adjustedRate = true
            }
        }

        fun detach() {
            if (adjustedRate && sameItem(controller.nowPlaying.value?.item, item)) controller.restoreLocalPlaybackSpeed()
        }
    }
}

internal val ContentType.isWatchPlayback: Boolean get() = this == ContentType.VIDEO || this == ContentType.MUSIC || this == ContentType.LIVE

internal fun sameItem(a: ItemRow?, b: ItemRow?): Boolean = if (a == null || b == null) a == b else a.source == b.source && a.itemId == b.itemId && a.type == b.type

private val EngineState.wantsPlayback: Boolean get() = playWhenReady ?: playing

private data class EngineStatus(
    val loaded: Boolean,
    val started: Boolean,
    val prepared: Boolean,
    val buffering: Boolean,
    val wantsPlayback: Boolean,
    val ended: Boolean,
    val error: String?,
    val live: Boolean,
    val durationMillis: Long?,
    val seekableStartMillis: Long,
) {
    constructor(es: EngineState) : this(es.loaded, es.started, es.prepared, es.buffering, es.wantsPlayback, es.ended, es.error, es.live, es.durationMillis, es.seekableStartMillis)
}

private fun String.loadFailure(): LoadFailure {
    val message = lowercase()
    return when {
        "extension not installed" in message || "missing extension" in message || "extension missing" in message -> LoadFailure.EXTENSION_MISSING
        REGION_ERROR.containsMatchIn(message) -> LoadFailure.REGION_BLOCKED
        NOT_FOUND_ERROR.containsMatchIn(message) -> LoadFailure.NOT_FOUND
        else -> LoadFailure.OTHER
    }
}

private data class LiveTarget(val positionMillis: Long, val reachable: Boolean)

private val REGION_ERROR = Regex("""geo[- ]?(block|restrict)|region[- ]?(block|restrict)|(?:unavailable|not available|blocked|restricted) in (?:your|this) (?:country|region)""")
private val NOT_FOUND_ERROR = Regex("""\b(?:404|410|not found|removed|deleted)\b""")
private const val TICK_MILLIS = 500L
private const val HELD_DRIFT_MILLIS = 250
private const val CLOSE_DRIFT_MILLIS = 150
private const val SEEK_DRIFT_MILLIS = 1_500
private const val RATE_WINDOW_MILLIS = 10_000
private const val MIN_RATE = 0.95
private const val MAX_RATE = 1.05
private const val LIVE_REACH_TOLERANCE_MILLIS = 250L
