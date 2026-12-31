package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManifestCopier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManifestStream
import okio.IOException
import okio.Path

/** What a [Remuxer] says while it works. Called on the thread that called it. */
public interface RemuxWatch {
    /** Asked often, with the bytes written so far; false stops the work. */
    public fun mayGoOn(written: Long): Boolean

    /** A stream of the manifest: its number, `video`, `audio` or another kind, its height and its bits per second, each 0 when unknown. */
    public fun found(index: Int, type: String, height: Int, bitrate: Long)

    /** After the streams: the stream [index] is in the program [program]. */
    public fun inProgram(program: Int, index: Int)
}

/**
 * Copies streams into a Matroska file without encoding them again. The Swift shell brings it (`FFmpegRemuxer.swift`), since only a Mac can give
 * Kotlin a view of FFmpeg's C functions. Each call blocks its thread and returns what went wrong, or null.
 */
public interface Remuxer {
    /** Writes the video of the file [video] and the audio of the file [audio] into [out]. */
    public fun join(video: String, audio: String, out: String, watch: RemuxWatch): String?

    /** Tells [watch] the streams of the HLS or DASH manifest at [url], which it opens through the HTTP proxy [proxy] and in no other way. */
    public fun streams(url: String, proxy: String, watch: RemuxWatch): String?

    /** Writes the streams [indexes] of the manifest at [url] into [out], as [streams] opens it. */
    public fun save(url: String, proxy: String, indexes: List<Int>, out: String, watch: RemuxWatch): String?
}

/** A [RemuxWatch] that goes on while [proceed] says so and keeps what was [streams]. */
internal class Watching(private val proceed: (Long) -> Boolean) : RemuxWatch {
    val streams = mutableListOf<ManifestStream>()

    override fun mayGoOn(written: Long): Boolean = proceed(written)

    override fun found(index: Int, type: String, height: Int, bitrate: Long) {
        streams += ManifestStream(index, type, height.takeIf { it > 0 }, bitrate.takeIf { it > 0 })
    }

    override fun inProgram(program: Int, index: Int) {
        val at = streams.indexOfFirst { it.index == index }
        if (at >= 0) streams[at] = streams[at].copy(programs = streams[at].programs + program)
    }
}

/** [remuxer] as the shared downloads take it. */
internal class RemuxerCopier(private val remuxer: Remuxer) : ManifestCopier {
    override fun streams(url: String, proxy: String, proceed: () -> Boolean): List<ManifestStream> {
        val watch = Watching { proceed() }
        remuxer.streams(url, proxy, watch).orThrow("Could not read the video's playlist")
        return watch.streams
    }

    override fun save(url: String, proxy: String, indexes: List<Int>, out: Path, proceed: (written: Long) -> Boolean) {
        remuxer.save(url, proxy, indexes, out.toString(), Watching(proceed)).orThrow("Could not save the video")
    }
}

/** Throws this failure, if there is one, after [what]. */
internal fun String?.orThrow(what: String) {
    if (this != null) throw IOException("$what: $this")
}
