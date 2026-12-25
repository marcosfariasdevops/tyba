package io.gitlab.marcosfariasdev.tyba.sharedlogic.reader

import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.IMAGE_EXTENSIONS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.children
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteTree
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.fileUri
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.lastModifiedMillis
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.openSink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.openZip
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.pageFileName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.size
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.undoOnFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import okio.buffer
import okio.use
import kotlin.uuid.Uuid

/** The extension of a comic that is one zip file of page images. */
internal const val COMIC_ARCHIVE: String = "cbz"

private const val MB = 1024L * 1024
private const val READ_CHUNK = 64L * 1024
private const val ARCHIVE_DIR = "chapters"
private val zipRoot = "/".toPath()

/** Why a comic file was refused. */
public enum class ComicRejection { TOO_LARGE, BROKEN, EMPTY }

/** A comic file the app does not open: anyone may have made it, so it is held to [ComicLimits]. */
public class ComicRejected(public val reason: ComicRejection, message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * How large a comic file may be: the [file], its number of [entries] (pages or not), one [page] and all pages together ([unpacked]), and what its list of
 * entries takes in memory: the [list] in the file, and the [folders] in all of its names with the bytes of their [paths].
 */
internal data class ComicLimits(
    val file: Long = 1024 * MB,
    val entries: Int = 10_000,
    val page: Long = 64 * MB,
    val unpacked: Long = 2048 * MB,
    val list: Long = 8 * MB,
    val folders: Int = 100_000,
    val paths: Long = 16 * MB,
) {
    fun checkFile(size: Long) {
        if (size > file) throw ComicRejected(ComicRejection.TOO_LARGE, "the comic is larger than $file bytes")
    }

    fun checkList(archive: Path) {
        fun past(list: ZipDirectory) = list.entries > entries || list.bytes > this.list || list.folders > folders || list.paths > paths
        if (past(zipDirectory(archive, ::past))) throw ComicRejected(ComicRejection.TOO_LARGE, "the comic's list of files is longer than the app accepts")
    }
}

/** A chapter's pages, which may be read until it is closed. */
public class OpenedChapter(public val pages: Pages, private val onClose: () -> Unit = {}) : AutoCloseable {
    override fun close(): Unit = onClose()
}

/** The chapters read from a comic file without a download. Each is unpacked into a folder of its own in the cache, which goes when the chapter closes. */
internal class ComicArchives(
    /** [CacheDir][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir]. */
    cacheDir: Path,
    /** [IoDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher]. */
    private val ioDispatcher: CoroutineDispatcher,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    clock: () -> Long,
    private val limits: ComicLimits = ComicLimits(),
) {
    private val dir = cacheDir / ARCHIVE_DIR
    private val startedAt = clock()

    /** Fetches [from] whole, telling how much of it is here, and unpacks it. Throws [ComicRejected] for a file it refuses. */
    suspend fun open(from: SourceFile, onProgress: (done: Long, total: Long) -> Unit): OpenedChapter {
        limits.checkFile(from.size)
        val folder = dir / Uuid.random().toString()
        // why: around the change of thread, since a cancellation can still drop what it gives back
        return undoOnFailure({ withContext(NonCancellable + ioDispatcher) { folder.deleteTree() } }) {
            withContext(ioDispatcher) {
                folder.mkdirs()
                val archive = folder / COMIC_ARCHIVE
                from.save(archive) { onProgress(it, from.size) }
                val names = unpackComic(archive, folder, limits)
                archive.deleteTree()
                OpenedChapter(Pages(names.map { PageImage(fileUri(folder / it)) })) { folder.deleteTree() }
            }
        }
    }

    /** Deletes what a crash of an earlier run left. */
    suspend fun prune(): Unit = withContext(ioDispatcher) {
        dir.children().filter { it.lastModifiedMillis() < startedAt }.forEach { it.deleteTree() }
    }
}

/**
 * Writes the pages of the comic [archive] into the folder [into] in reading order and gives their file names, which never come from the archive.
 * Entries that are no picture are left out. Throws [ComicRejected] for a file past [limits], without a page, or that is no readable zip.
 */
internal suspend fun unpackComic(archive: Path, into: Path, limits: ComicLimits = ComicLimits()): List<String> {
    limits.checkFile(archive.size())
    val zip = reading {
        limits.checkList(archive)
        archive.openZip()
    }
    val pages = reading { zip.listRecursively(zipRoot).filter { zip.isPage(it) }.toList() }.sortedWith(readingOrder)
    if (pages.isEmpty()) throw ComicRejected(ComicRejection.EMPTY, "no pages in the comic")
    var left = limits.unpacked
    return pages.mapIndexed { i, page ->
        currentCoroutineContext().ensureActive()
        val name = pageFileName(i, pages.size, "page.${page.extension}")
        left -= reading { zip.source(page) }.use { it.copyCapped(into / name, minOf(limits.page, left)) }
        name
    }
}

// why: what the archive's bytes make Okio throw says that it is damaged; what writing a page throws (a full disk) does not, and stays as it is
private inline fun <T> reading(block: () -> T): T = try {
    block()
} catch (e: ComicRejected) {
    throw e
} catch (e: IOException) {
    throw broken(e)
} catch (e: IllegalArgumentException) {
    throw broken(e)
} catch (e: IllegalStateException) {
    throw broken(e)
}

private fun broken(cause: Exception) = ComicRejected(ComicRejection.BROKEN, "not a readable comic: ${cause.message}", cause)

private fun Source.copyCapped(target: Path, max: Long): Long = target.openSink(append = false).buffer().use { out ->
    val chunk = Buffer()
    var total = 0L
    var read = reading { read(chunk, READ_CHUNK) }
    while (read >= 0) {
        total += read
        if (total > max) throw ComicRejected(ComicRejection.TOO_LARGE, "the comic unpacks to more than the app accepts")
        out.write(chunk, read)
        read = reading { read(chunk, READ_CHUNK) }
    }
    total
}

private val Path.extension: String get() = name.substringAfterLast('.', "").lowercase()

// why: macOS adds a hidden twin with a picture's extension beside every picture it zips
private fun FileSystem.isPage(path: Path): Boolean = path.extension in IMAGE_EXTENSIONS && path.segments.none { it.startsWith('.') || it == "__MACOSX" } && metadataOrNull(path)?.isRegularFile == true

/** Folder by folder and name by name, with 2 before 10. */
private val readingOrder: Comparator<Path> = Comparator { a, b ->
    val one = a.segments
    val other = b.segments
    for (i in 0 until minOf(one.size, other.size)) {
        val order = compareNaturally(one[i], other[i])
        if (order != 0) return@Comparator order
    }
    one.size - other.size
}

private val numberOrText = Regex("[0-9]+|[^0-9]+")

/** Compares the numbers in two names by their value and the rest without case. */
internal fun compareNaturally(a: String, b: String): Int {
    val one = numberOrText.findAll(a.lowercase()).map { it.value }.toList()
    val other = numberOrText.findAll(b.lowercase()).map { it.value }.toList()
    for (i in 0 until minOf(one.size, other.size)) {
        val order = compareParts(one[i], other[i])
        if (order != 0) return order
    }
    return if (one.size != other.size) one.size - other.size else a.compareTo(b)
}

private fun compareParts(a: String, b: String): Int {
    if (a[0] !in '0'..'9' || b[0] !in '0'..'9') return a.compareTo(b)
    // why: a name may hold more digits than any number type
    val one = a.trimStart('0')
    val other = b.trimStart('0')
    return if (one.length != other.length) one.length - other.length else one.compareTo(other)
}
