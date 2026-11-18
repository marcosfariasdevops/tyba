package io.gitlab.marcosfariasdev.tyba.core.download

import java.io.File

/** A folder downloads can live in. [label] is the platform's name for the volume (null: show the path). */
public data class DownloadLocation(val path: String, val label: String? = null)

/** What each app module gives the downloader: storage, network state and muxing (ffmpeg on desktop, Media3 muxer on Android). */
public interface DownloadHost {
    /** Folders the user can pick; the first is the default (app storage). Never empty. */
    public fun locations(): List<DownloadLocation>

    /** True on an unmetered network (Wi-Fi, Ethernet). Archive downloads wait for it by default. */
    public fun unmetered(): Boolean

    /** Container of muxed and manifest downloads, without the dot: "mkv" (desktop) or "mp4" (Android). */
    public val muxExtension: String

    /** Joins a video-only and an audio-only file into [out] without re-encoding. [out] may have any extension (it is a temp name). */
    public suspend fun mux(video: File, audio: File, out: File)

    /** True when [fetchManifest] works (desktop, ffmpeg). Android: false, manifest-only items are "Download unavailable". */
    public val supportsManifests: Boolean

    /**
     * Saves the HLS/DASH manifest at [url] into [out] ([muxExtension] container, any file name), sending [headers],
     * video capped at [maxHeight] (null: best), no video when [audioOnly]. Reports bytes written so far.
     * Cancelling the coroutine stops the work.
     */
    public suspend fun fetchManifest(
        url: String,
        headers: Map<String, String>,
        maxHeight: Int?,
        audioOnly: Boolean,
        out: File,
        onProgress: (bytes: Long) -> Unit,
    )
}
