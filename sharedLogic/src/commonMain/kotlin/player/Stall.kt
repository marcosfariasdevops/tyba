package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest

/** How long a playback may wait for data with none arriving before it is an error. */
internal const val STALL_MILLIS: Long = 20_000

/** A wait for data: it ends, and starts over, when anything here changes. */
private data class Wait(val playId: String, val position: Long, val buffered: Long, val started: Boolean)

/**
 * Null when there is nothing to time: it loads (the source has its own limits), it plays, it is paused, it failed, or its file is still
 * arriving from peers or a channel, which can take minutes without a byte.
 */
private fun waitOf(np: NowPlaying?, es: EngineState): Wait? {
    if (np == null || np.loading || np.error != null || !es.loaded || es.ended || !es.buffering || !np.starves(es)) return null
    if (np.arriving != null || np.item.source == TORRENT_SOURCE || np.item.source == TELEGRAM_SOURCE) return null
    return Wait(np.playId, es.positionMillis, es.bufferedMillis, es.started)
}

/** Emits each time the playing item has waited for [millis] with neither its position nor its buffer moving. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun stalls(playing: Flow<NowPlaying?>, engine: Flow<EngineState>, millis: () -> Long): Flow<Unit> = combine(playing, engine, ::waitOf).distinctUntilChanged().transformLatest { wait ->
    if (wait != null) {
        delay(millis())
        emit(Unit)
    }
}
