package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import okio.Path

/** A folder downloads can live in. [label] is the platform's name for the volume (null: show the path). */
public data class DownloadLocation(val path: String, val label: String? = null)

/** What each app module gives the downloader: storage, network state and muxing (ffmpeg on desktop, its libraries on iOS, Media3 muxer on Android). */
public interface DownloadHost {
    /** Folders the user can pick; the first is the default (app storage). Never empty. */
    public fun locations(): List<DownloadLocation>

    /** How many bytes the app may still write on the volume that holds [folder], which need not exist yet; null when the system does not say. */
    public suspend fun freeBytes(folder: Path): Long?

    /** True on an unmetered network (Wi-Fi, Ethernet). Archive downloads wait for it by default. */
    public fun unmetered(): Boolean

    /** Container of muxed and manifest downloads, without the dot: "mkv" (desktop, iOS) or "mp4" (Android). */
    public val muxExtension: String

    /** Joins a video-only and an audio-only file into [out] without re-encoding. [out] may have any extension (it is a temp name). */
    public suspend fun mux(video: Path, audio: Path, out: Path)

    /** Null where manifests cannot be saved (Android): manifest-only items are "Download unavailable". */
    public val manifests: ManifestFetcher?

    /** Null where the app itself goes on off the screen (Android, the desktop). */
    public val systemDownloads: SystemDownloads? get() = null
}

/**
 * Saves the HLS/DASH manifest at [url] into [out] ([DownloadHost.muxExtension] container, any file name), sending [headers],
 * video capped at [maxHeight] (null: best), no video when [audioOnly]. Reports bytes written so far.
 * Cancelling the coroutine stops the work.
 */
public fun interface ManifestFetcher {
    public suspend fun fetch(url: String, headers: Map<String, String>, maxHeight: Int?, audioOnly: Boolean, out: Path, onProgress: (bytes: Long) -> Unit)
}
