package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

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
    private fun chapterDir(path: String?): File? = markedDir(path) { it.isChapterDir() }

    private fun bookDir(path: String?): File? = markedDir(path) { it.isBookDir() }

    private fun audiobookDir(path: String?): File? = markedDir(path) { it.isAudiobookDir() }

    private fun folderOf(path: String?): File? = chapterDir(path) ?: bookDir(path) ?: audiobookDir(path)

    private fun markedDir(path: String?, marked: (File) -> Boolean): File? {
        val f = path?.takeIf(::managed)?.let(::File) ?: return null
        val canonical = f.canonicalFile
        if (host.locations().any { File(it.path).canonicalFile == canonical }) return null
        return f.takeIf(marked)
    }

    fun managed(path: String): Boolean {
        val f = File(path).canonicalFile.toPath()
        return host.locations().any { f.startsWith(File(it.path).canonicalFile.toPath()) }
    }

    /** The row's file and subtitle sidecars when managed, and the temp files of [base] in [dir]. */
    fun deleteFiles(e: DownloadEntry, base: String, dir: File) {
        e.path?.takeIf(::managed)?.let(::File)?.let { f -> if (f.isDirectory) folderOf(e.path)?.deleteRecursively() else f.delete() }
        decodeSubtitles(e.subtitlesJson).forEach { if (managed(it.url)) File(it.url).delete() }
        listOf("part", "video.part", "audio.part", "part.total", "video.part.total", "audio.part.total").forEach { File(dir, "$base.$it").delete() }
        chapterTempDir(dir, base).deleteRecursively()
        bookTempDir(dir, base).deleteRecursively()
        audiobookTempDir(dir, base).deleteRecursively()
        listOf("epub.part", "epub.part.total").forEach { File(dir, "$base.$it").delete() }
    }

    /** Copies a DONE row's managed file and managed sidecars into [target] and returns the row for the copies; the originals stay until [deleteOriginals]. Null when there is no managed file to move. */
    fun copyTo(e: DownloadEntry, target: File): DownloadEntry? {
        if (e.path?.let(::File)?.isDirectory == true) return copyFolder(e, target)
        val old = e.path?.takeIf(::managed)?.let(::File)?.takeIf { it.exists() } ?: return null
        val copied = mutableListOf<File>()
        fun copy(f: File) = File(target, f.name).also {
            copied += it
            f.copyTo(it, overwrite = true)
        }
        try {
            val moved = copy(old)
            val newSubs = decodeSubtitles(e.subtitlesJson).map { s -> File(s.url).takeIf { managed(s.url) && it.exists() }?.let { f -> s.copy(url = copy(f).path) } ?: s }
            return e.copy(path = moved.path, subtitlesJson = encodeSubtitles(newSubs))
        } catch (@Suppress("TooGenericExceptionCaught") t: Throwable) {
            // why: cleans up, then rethrows the same exception
            copied.forEach { it.delete() }
            throw t
        }
    }

    /** Deletes the files [old] points at once [copy] (from [copyTo]) is saved; a sidecar [copyTo] did not copy is left alone. */
    fun deleteOriginals(old: DownloadEntry, copy: DownloadEntry) {
        val path = old.path ?: return
        if (path == copy.path) return
        File(path).let { if (it.isDirectory) it.deleteRecursively() else it.delete() }
        subtitleUrlsChanged(old, copy).forEach { File(it).delete() }
    }

    /** Deletes the copies [copyTo] made for [copy], never the originals of [old]. */
    fun discardCopy(old: DownloadEntry, copy: DownloadEntry) {
        val path = copy.path?.takeIf { it != old.path } ?: return
        File(path).let { if (it.isDirectory) it.deleteRecursively() else it.delete() }
        decodeSubtitles(copy.subtitlesJson).map { it.url }.filter { it !in decodeSubtitles(old.subtitlesJson).map { s -> s.url } }.forEach { File(it).delete() }
    }

    private fun subtitleUrlsChanged(old: DownloadEntry, copy: DownloadEntry): List<String> = decodeSubtitles(old.subtitlesJson).zip(decodeSubtitles(copy.subtitlesJson)).filter { (o, n) -> o.url != n.url }.map { it.first.url }

    // why: a chapter, book and audiobook folder are copied the same way, each found by its own index file
    private fun copyFolder(e: DownloadEntry, target: File): DownloadEntry? {
        val old = folderOf(e.path) ?: return null
        val copy = File(target, old.name)
        try {
            old.copyRecursively(copy, overwrite = true)
        } catch (@Suppress("TooGenericExceptionCaught") t: Throwable) {
            // why: cleans up, then rethrows the same exception
            copy.deleteRecursively()
            throw t
        }
        return e.copy(path = copy.path)
    }
}
