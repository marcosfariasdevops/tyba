package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.transformLatest
import kotlin.time.TimeSource

/** The shortest and the longest a playback may wait for data with none arriving before it is an error. */
private const val STALL_MILLIS = 20_000L
private const val LONGEST_STALL_MILLIS = 60_000L

/** How many of a source's waits are kept. */
private const val KEPT_WAITS = 5

/** A wait for data: it ends, and starts over, when anything here changes. */
private data class Wait(val playId: String, val source: String, val position: Long, val buffered: Long, val started: Boolean)

/** What one state of the player says about waiting; [resumed]: it plays again. */
private data class Seen(val wait: Wait?, val playId: String?, val started: Boolean, val resumed: Boolean)

/**
 * Null when there is nothing to time: it loads (the source has its own limits), it plays, it is paused, it failed, or its file is still
 * arriving from peers or a channel, which can take minutes without a byte.
 */
private fun waitOf(np: NowPlaying?, es: EngineState): Wait? {
    if (np == null || np.loading || np.error != null || !es.loaded || es.ended || !es.buffering || !np.starves(es)) return null
    if (np.arriving != null || np.item.source == TORRENT_SOURCE || np.item.source == TELEGRAM_SOURCE) return null
    return Wait(np.playId, np.item.source, es.positionMillis, es.bufferedMillis, es.started)
}

// why: the engine tells its error before the item does, and a wait that ended in one did not end well
private fun seen(np: NowPlaying?, es: EngineState) = Seen(waitOf(np, es), np?.playId, es.started, np != null && !np.loading && np.error == null && es.error == null && es.started && !es.ended && !es.buffering)

/** The limit of a source whose recent playbacks that ended well waited for [waits]: twice the worst, from [floor] to [ceiling]. */
internal fun stallLimit(waits: List<Long>, floor: Long, ceiling: Long): Long = (2 * (waits.maxOrNull() ?: 0)).coerceIn(floor, ceiling)

// why: a slow source is one for this device's network, so it neither syncs nor goes into backups
internal fun waitsPref(source: String): Pref<String> = stringPref("device.player.waits.$source", PrefScope.DEVICE)

/** The waits of a source's recent playbacks that ended well, and the limit they give it; [slow] when that is over the shortest one. */
public data class VideoWaits(val waits: List<Long>, val limitMillis: Long) {
    val slow: Boolean get() = limitMillis > STALL_MILLIS
}

public suspend fun PrefStore.videoWaits(source: String): VideoWaits {
    val waits = prefValue(waitsPref(source)).split(',').mapNotNull { it.toLongOrNull() }
    return VideoWaits(waits, stallLimit(waits, STALL_MILLIS, LONGEST_STALL_MILLIS))
}

/**
 * How long each source may keep a playback waiting. A source that is slow but works is not cut off at the shortest limit: the waits that
 * ended well are kept, and one that did stall gets the longest limit when it is retried, which is how a slow one is learned.
 */
internal class StallPatience(private val prefs: PrefStore) {
    /** A test waits less. */
    var floor: Long = STALL_MILLIS
    var ceiling: Long = LONGEST_STALL_MILLIS

    private var waiting: Wait? = null
    private var since = TimeSource.Monotonic.markNow()

    /** The longest wait so far of the playback [opening], which has not started. */
    private var longest = 0L
    private var opening: String? = null

    /** The playback whose wait is the last one kept. */
    private var lastKept: String? = null
    private var stalled: String? = null

    /** Emits each time the playing item has waited for its source's limit with neither its position nor its buffer moving. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun stalls(playing: Flow<NowPlaying?>, engine: Flow<EngineState>): Flow<Unit> = combine(playing, engine, ::seen).distinctUntilChanged().onEach { contained { note(it) } }.map { it.wait }.distinctUntilChanged().transformLatest { wait ->
        if (wait != null) {
            delay(contained { limit(wait) } ?: floor)
            stalled = wait.playId
            emit(Unit)
        }
    }

    private suspend fun limit(wait: Wait): Long = if (wait.playId == stalled) ceiling else stallLimit(kept(wait.source), floor, ceiling)

    private suspend fun kept(source: String): List<Long> = prefs.prefValue(waitsPref(source)).split(',').mapNotNull { it.toLongOrNull() }

    /** Keeps how long the wait before [state] took, when it ended well. */
    private suspend fun note(state: Seen) {
        val before = waiting
        if (before == state.wait && before != null) return
        val took = since.elapsedNow().inWholeMilliseconds
        waiting = state.wait
        since = TimeSource.Monotonic.markNow()
        // why: a pause, an error or another item ends a wait that nobody saw through
        if (before == null || state.playId != before.playId || (state.wait == null && !state.resumed)) return
        if (before.started) {
            // why: a short stop in the middle says nothing about a source, and would push a slow opening out of the ones kept
            if (took >= floor / 2) keep(before, took)
            return
        }
        longest = if (opening == before.playId) maxOf(longest, took) else took
        opening = before.playId
        if (state.started) {
            opening = null
            keep(before, longest, opened = true)
        }
    }

    // why: a settings read or write that fails must not end the watch for stalls, nor take the app down
    private suspend fun <T> contained(block: suspend () -> T): T? = runCatchingContained { block() }.onFailure { CrashReports.error("player", it) }.getOrNull()

    private suspend fun keep(wait: Wait, took: Long, opened: Boolean = false) {
        if (stalled == wait.playId) stalled = null
        val waits = kept(wait.source)
        // why: one entry a playback, its longest, so one that stopped often does not push the others out
        val next = if (!opened && lastKept == wait.playId && waits.isNotEmpty()) waits.dropLast(1) + maxOf(took, waits.last()) else waits + took
        lastKept = wait.playId
        prefs.set(waitsPref(wait.source), next.takeLast(KEPT_WAITS).joinToString(","))
    }
}
