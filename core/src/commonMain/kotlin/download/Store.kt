package io.gitlab.marcosfariasdev.tyba.core.download

import io.gitlab.marcosfariasdev.tyba.core.library.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.prefValue
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import java.io.File

/** Where downloads live. Never deletes or moves a file outside every download location (a restored backup can carry any path). */
internal class DownloadStore(private val library: Library, private val host: DownloadHost) {
    fun locations(): List<DownloadLocation> = host.locations()

    /** The chosen location ([DownloadLocationPref]), else the first. */
    suspend fun current(): DownloadLocation {
        val path = library.prefValue(DownloadLocationPref)
        return host.locations().firstOrNull { it.path == path } ?: host.locations().first()
    }

    suspend fun choose(to: DownloadLocation) = library.set(DownloadLocationPref, to.path)

    fun managed(path: String): Boolean {
        val f = File(path).canonicalFile.toPath()
        return host.locations().any { f.startsWith(File(it.path).canonicalFile.toPath()) }
    }

    /** The row's file and subtitle sidecars when managed, and the temp files of [base] in [dir]. */
    fun deleteFiles(e: DownloadEntry, base: String, dir: File) {
        e.path?.takeIf(::managed)?.let { File(it).delete() }
        decodeSubtitles(e.subtitlesJson).forEach { if (managed(it.url)) File(it.url).delete() }
        listOf("part", "video.part", "audio.part", "part.total", "video.part.total", "audio.part.total").forEach { File(dir, "$base.$it").delete() }
    }

    /** Copies a DONE row's managed file and managed sidecars into [target], calls [save] with the updated row, then deletes the old copies. False when there is no managed file to move. */
    suspend fun move(e: DownloadEntry, target: File, save: suspend (DownloadEntry) -> Unit): Boolean {
        val old = e.path?.takeIf(::managed)?.let(::File)?.takeIf { it.exists() } ?: return false
        val copied = mutableListOf<File>()
        fun copy(f: File) = File(target, f.name).also { copied += it; f.copyTo(it, overwrite = true) }
        val subs = decodeSubtitles(e.subtitlesJson)
        val moved: File
        val newSubs: List<Subtitle>
        try {
            moved = copy(old)
            newSubs = subs.map { s -> File(s.url).takeIf { managed(s.url) && it.exists() }?.let { f -> s.copy(url = copy(f).path) } ?: s }
        } catch (t: Throwable) {
            copied.forEach { it.delete() }
            throw t
        }
        save(e.copy(path = moved.path, subtitlesJson = encodeSubtitles(newSubs)))
        old.delete()
        subs.zip(newSubs).forEach { (o, n) -> if (o.url != n.url) File(o.url).delete() }
        return true
    }
}
