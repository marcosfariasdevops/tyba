package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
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

    // why: a restored backup can carry any path, so only a folder under a location, not a location itself, holding the page index may go
    private fun chapterDir(path: String?): File? {
        val f = path?.takeIf(::managed)?.let(::File) ?: return null
        val canonical = f.canonicalFile
        if (host.locations().any { File(it.path).canonicalFile == canonical }) return null
        return f.takeIf { it.isChapterDir() }
    }

    fun managed(path: String): Boolean {
        val f = File(path).canonicalFile.toPath()
        return host.locations().any { f.startsWith(File(it.path).canonicalFile.toPath()) }
    }

    /** The row's file and subtitle sidecars when managed, and the temp files of [base] in [dir]. */
    fun deleteFiles(e: DownloadEntry, base: String, dir: File) {
        e.path?.takeIf(::managed)?.let(::File)?.let { f -> if (f.isDirectory) chapterDir(e.path)?.deleteRecursively() else f.delete() }
        decodeSubtitles(e.subtitlesJson).forEach { if (managed(it.url)) File(it.url).delete() }
        listOf("part", "video.part", "audio.part", "part.total", "video.part.total", "audio.part.total").forEach { File(dir, "$base.$it").delete() }
        chapterTempDir(dir, base).deleteRecursively()
    }

    /** Copies a DONE row's managed file and managed sidecars into [target], calls [save] with the updated row, then deletes the old copies. False when there is no managed file to move. */
    suspend fun move(e: DownloadEntry, target: File, save: suspend (DownloadEntry) -> Unit): Boolean {
        if (e.path?.let(::File)?.isDirectory == true) return moveChapter(e, target, save)
        val old = e.path?.takeIf(::managed)?.let(::File)?.takeIf { it.exists() } ?: return false
        val copied = mutableListOf<File>()
        fun copy(f: File) = File(target, f.name).also {
            copied += it
            f.copyTo(it, overwrite = true)
        }
        val subs = decodeSubtitles(e.subtitlesJson)
        val moved: File
        val newSubs: List<Subtitle>
        try {
            moved = copy(old)
            newSubs = subs.map { s -> File(s.url).takeIf { managed(s.url) && it.exists() }?.let { f -> s.copy(url = copy(f).path) } ?: s }
        } catch (@Suppress("TooGenericExceptionCaught") t: Throwable) {
            // why: cleans up, then rethrows the same exception
            copied.forEach { it.delete() }
            throw t
        }
        save(e.copy(path = moved.path, subtitlesJson = encodeSubtitles(newSubs)))
        old.delete()
        subs.zip(newSubs).forEach { (o, n) -> if (o.url != n.url) File(o.url).delete() }
        return true
    }

    private suspend fun moveChapter(e: DownloadEntry, target: File, save: suspend (DownloadEntry) -> Unit): Boolean {
        val old = chapterDir(e.path) ?: return false
        val copy = File(target, old.name)
        try {
            old.copyRecursively(copy, overwrite = true)
        } catch (@Suppress("TooGenericExceptionCaught") t: Throwable) {
            // why: cleans up, then rethrows the same exception
            copy.deleteRecursively()
            throw t
        }
        save(e.copy(path = copy.path))
        old.deleteRecursively()
        return true
    }
}
