package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.isKeptSubtitle
import okio.Path
import okio.Path.Companion.toPath

/** Where downloads live. Never deletes or moves a file outside every download location (a restored backup can carry any path). */
internal class DownloadStore(private val prefs: PrefStore, private val host: DownloadHost) {
    fun locations(): List<DownloadLocation> = host.locations()

    /** The chosen location ([DownloadLocationPref]), else the first. */
    suspend fun current(): DownloadLocation {
        val path = prefs.prefValue(DownloadLocationPref)
        return host.locations().firstOrNull { it.path == path } ?: host.locations().first()
    }

    suspend fun choose(to: DownloadLocation) = prefs.set(DownloadLocationPref, to.path)

    // why: a restored backup can carry any path, so only a folder under a location, not a location itself, holding the page index may go
    private fun chapterDir(path: String?): Path? = markedDir(path) { it.isChapterDir() }

    private fun bookDir(path: String?): Path? = markedDir(path) { it.isBookDir() }

    private fun audiobookDir(path: String?): Path? = markedDir(path) { it.isAudiobookDir() }

    private fun folderOf(path: String?): Path? = chapterDir(path) ?: bookDir(path) ?: audiobookDir(path)

    private fun markedDir(path: String?, marked: (Path) -> Boolean): Path? {
        val f = path?.takeIf(::managed)?.toPath() ?: return null
        val canonical = f.canonical()
        if (host.locations().any { it.path.toPath().canonical() == canonical }) return null
        return f.takeIf(marked)
    }

    fun managed(path: String): Boolean {
        val f = path.toPath().canonical()
        return host.locations().any { f.isUnder(it.path.toPath().canonical()) }
    }

    /** The row's file and subtitle sidecars when managed, and the temp files of [base]; for a torrent, also the subtitles kept beside it. */
    fun deleteFiles(e: DownloadEntry, base: String) {
        e.path?.takeIf(::managed)?.toPath()?.let { f -> if (f.isDirectory()) folderOf(e.path)?.deleteTree() else f.deleteQuietly() }
        decodeSubtitles(e.subtitlesJson).forEach { if (managed(it.url)) it.url.toPath().deleteQuietly() }
        deletePartials(base)
        // why: an app that was closed before the end left subtitles that the row does not know of
        if (e.source == TORRENT_SOURCE) locations().flatMap { it.path.toPath().children() }.filter { isKeptSubtitle(it.name, base) }.forEach { it.deleteQuietly() }
    }

    /** The temp files of [base] in every location: another one can have been chosen since they were written. */
    fun deletePartials(base: String) = locations().forEach { deletePartials(base, it.path.toPath()) }

    private fun deletePartials(base: String, dir: Path) {
        listOf("part", "video.part", "audio.part", "part.total", "video.part.total", "audio.part.total").forEach { (dir / "$base.$it").deleteQuietly() }
        chapterTempDir(dir, base).deleteTree()
        bookTempDir(dir, base).deleteTree()
        audiobookTempDir(dir, base).deleteTree()
        listOf("epub.part", "epub.part.total").forEach { (dir / "$base.$it").deleteQuietly() }
    }

    /** Deletes the managed file or folder and the sidecars [old] still pointed at when it was fetched again as [new]: a missing file can be back (an SD card), and no row leads to it now. */
    fun deleteReplaced(old: DownloadEntry, new: Path, subtitles: List<Subtitle> = emptyList()) {
        val kept = (subtitles.map { it.url.toPath() } + new).map { it.canonical() }
        (decodeSubtitles(old.subtitlesJson).map { it.url } + listOfNotNull(old.path)).filter(::managed).map { it.toPath() }
            .filter { it.isFile() && it.canonical() !in kept }.forEach { it.deleteQuietly() }
        folderOf(old.path)?.takeIf { it.canonical() !in kept }?.deleteTree()
    }

    /** Copies a DONE row's managed file and managed sidecars into [target] and returns the row for the copies; the originals stay until [deleteOriginals]. Null when there is no managed file to move. */
    fun copyTo(e: DownloadEntry, target: Path): DownloadEntry? {
        if (e.path?.toPath()?.isDirectory() == true) return copyFolder(e, target)
        val old = e.path?.takeIf(::managed)?.toPath()?.takeIf { it.exists() } ?: return null
        val copied = mutableListOf<Path>()
        fun copy(f: Path) = (target / f.name).also {
            copied += it
            f.copyFileTo(it)
        }
        return undoOnFailure({ copied.forEach { it.deleteQuietly() } }) {
            val moved = copy(old)
            val newSubs = decodeSubtitles(e.subtitlesJson).map { s -> s.url.toPath().takeIf { managed(s.url) && it.exists() }?.let { f -> s.copy(url = copy(f).toString()) } ?: s }
            e.copy(path = moved.toString(), subtitlesJson = encodeSubtitles(newSubs))
        }
    }

    /** Deletes the files [old] points at once [copy] (from [copyTo]) is saved; a sidecar [copyTo] did not copy is left alone. */
    fun deleteOriginals(old: DownloadEntry, copy: DownloadEntry) {
        val path = old.path ?: return
        if (path == copy.path) return
        path.toPath().let { if (it.isDirectory()) it.deleteTree() else it.deleteQuietly() }
        subtitleUrlsChanged(old, copy).forEach { it.toPath().deleteQuietly() }
    }

    /** Deletes the copies [copyTo] made for [copy], never the originals of [old]. */
    fun discardCopy(old: DownloadEntry, copy: DownloadEntry) {
        val path = copy.path?.takeIf { it != old.path } ?: return
        path.toPath().let { if (it.isDirectory()) it.deleteTree() else it.deleteQuietly() }
        decodeSubtitles(copy.subtitlesJson).map { it.url }.filter { it !in decodeSubtitles(old.subtitlesJson).map { s -> s.url } }.forEach { it.toPath().deleteQuietly() }
    }

    private fun subtitleUrlsChanged(old: DownloadEntry, copy: DownloadEntry): List<String> = decodeSubtitles(old.subtitlesJson).zip(decodeSubtitles(copy.subtitlesJson)).filter { (o, n) -> o.url != n.url }.map { it.first.url }

    // why: a chapter, book and audiobook folder are copied the same way, each found by its own index file
    private fun copyFolder(e: DownloadEntry, target: Path): DownloadEntry? {
        val old = folderOf(e.path) ?: return null
        val copy = target / old.name
        undoOnFailure({ copy.deleteTree() }) { old.copyTreeTo(copy) }
        return e.copy(path = copy.toString())
    }
}
