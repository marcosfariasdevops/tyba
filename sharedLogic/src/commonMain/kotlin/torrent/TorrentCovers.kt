package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.CoverRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import okio.ByteString.Companion.toByteString

/** How far into a video its picture is taken: past the black and the logos it starts with. */
private const val LATEST_PICTURE_MILLIS = 5 * 60_000L
private const val PICTURE_PART = 10

/** The cover of a torrent, which brings none: a frame of its video, kept on this device (docs/torrents.md). */
public class TorrentCovers(private val db: TybaDatabase, private val artwork: ArtworkRepository) {
    /**
     * Waits until the video of torrent [id] is far enough in [playing] and [engine], then makes [picture], the frame on screen, its cover. Does
     * nothing for a torrent that has a cover, that had such a frame before, or that is not on this device.
     */
    public suspend fun keep(id: String, playing: Flow<NowPlaying?>, engine: Flow<EngineState>, picture: suspend () -> ByteArray?) {
        if (!wants(id)) return
        combine(playing, engine) { now, state -> now != null && now.shows(id) && state.pictured }.first { it }
        val image = picture() ?: return
        // why: the person may have chosen a cover or removed the torrent while the video played
        if (!wants(id)) return
        try {
            artwork.setCustomCover(TORRENT_SOURCE, id, image)
            db.torrents().setFrame(id, image.toByteString().sha256().hex())
        } catch (_: CoverRejected) {
            // The picture of a broken video is no cover; the placeholder stays
        }
    }

    private suspend fun wants(id: String) = db.torrents().get(id)?.let { it.frame == null } == true && artwork.customCover(TORRENT_SOURCE, id).first() == null

    private fun NowPlaying.shows(id: String) = !loading && !audioOnly && item.torrentId == id && item.type == ContentType.VIDEO

    private val EngineState.pictured get() = playing && rendered && positionMillis >= minOf(LATEST_PICTURE_MILLIS, durationMillis?.div(PICTURE_PART) ?: LATEST_PICTURE_MILLIS)
}
