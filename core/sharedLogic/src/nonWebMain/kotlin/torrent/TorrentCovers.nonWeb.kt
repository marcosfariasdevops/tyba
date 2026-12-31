package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.CoverRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFatal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.homeKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import okio.ByteString.Companion.toByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** How far into a video its picture is taken: past the black and the logos it starts with. */
private const val LATEST_PICTURE_MILLIS = 5 * 60_000L
private const val PICTURE_PART = 10

/** The cover of a torrent, which brings none: a frame of its video, kept on this device (docs/torrents.md). */
public class TorrentCovers(
    private val db: TybaDatabase,
    private val artwork: ArtworkRepository,
    /** How long the video plays on before its picture is taken: after a seek, or when the app comes back to the screen, the position is there before the picture is. */
    private val settle: Duration = 1.seconds,
) {
    /**
     * Waits until the video of torrent [id] is far enough in [playing] and [engine], then makes [picture], the frame on screen, its cover. Leaves
     * alone a torrent that has a cover, that had such a frame before, that is not on this device, or whose work has another home (ADR 0030). A failure leaves it without one.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    public suspend fun keep(id: String, playing: Flow<NowPlaying?>, engine: Flow<EngineState>, picture: suspend () -> ByteArray?) {
        combine(playing, engine) { now, state -> now != null && now.shows(id) && state.pictured }.distinctUntilChanged().mapLatest { shows ->
            if (shows) delay(settle)
            shows
        }.first { it }
        runCatchingContained {
            if (wantsFrame(id)) picture()?.let { store(id, it) }
        }.onFailure { e ->
            if (e.isFatal()) throw e
            // why: a full disk must not end the video, and the picture of a broken one is no cover; the placeholder stays
            if (e !is CoverRejected) CrashReports.error("torrent cover", e)
        }
    }

    // why: the cover of a joined torrent is its work's, which has a poster of its own or one the person chose
    private suspend fun wantsFrame(id: String): Boolean = db.workSources().homeKey(TORRENT_SOURCE, id) == WorkKey(TORRENT_SOURCE, id) && db.torrents().wantsFrame(id, TORRENT_SOURCE)

    // why: together, or a frame whose hash was not kept would pass for a cover the person chose; and they may have chosen one, or removed the torrent, since
    private suspend fun store(id: String, image: ByteArray) = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            if (wantsFrame(id)) {
                artwork.setCustomCover(TORRENT_SOURCE, id, image)
                db.torrents().setFrame(id, image.toByteString().sha256().hex())
            }
        }
    }

    private fun NowPlaying.shows(id: String) = !loading && !audioOnly && item.torrentId == id && item.type == ContentType.VIDEO

    private val EngineState.pictured get() = playing && !buffering && rendered && positionMillis >= minOf(LATEST_PICTURE_MILLIS, durationMillis?.div(PICTURE_PART) ?: LATEST_PICTURE_MILLIS)
}
