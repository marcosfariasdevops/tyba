package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pullProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.resumePart
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ResolvedMedia
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

// why: the index also marks a folder as one this app made, so a restored backup's odd path is never deleted or moved (ADR 0010 and docs/library.md)
internal const val AUDIOBOOK_INDEX = "parts.json"

/** One downloaded chapter of an audiobook: its part, and the audio file in the book's folder ("" while it is not fetched yet). */
@Serializable
internal data class AudiobookChapter(val id: String, val title: String, val durationSeconds: Long? = null, val file: String = "")

/** The index of a downloaded audiobook folder: its chapters in order. */
@Serializable
internal data class AudiobookIndex(val parts: List<AudiobookChapter>)

private val audiobookJson = Json { ignoreUnknownKeys = true }

internal fun audiobookTempDir(location: File, base: String): File = File(location, "$base.audiobook.part")

internal fun File.isAudiobookDir(): Boolean = isDirectory && File(this, AUDIOBOOK_INDEX).isFile

internal fun readAudiobookIndex(dir: File): AudiobookIndex? = try {
    audiobookJson.decodeFromString(AudiobookIndex.serializer(), File(dir, AUDIOBOOK_INDEX).readText())
} catch (ignored: Exception) {
    null
}

internal fun writeAudiobookIndex(dir: File, index: AudiobookIndex) {
    File(dir, AUDIOBOOK_INDEX).writeText(audiobookJson.encodeToString(AudiobookIndex.serializer(), index))
}

// why: zero-padded names sort in listening order
internal fun chapterFileBase(index: Int, count: Int): String = (index + 1).toString().padStart(maxOf(3, count.toString().length), '0')

/** The finished file of chapter [index] in [dir]: `<NNN>.<ext>`, never a part file or its size sidecar. */
internal fun finishedChapterFile(dir: File, index: Int, count: Int): File? {
    val prefix = chapterFileBase(index, count) + "."
    return dir.listFiles().orEmpty().firstOrNull { it.isFile && it.name.startsWith(prefix) && !it.name.endsWith(".part") && it.name.count { c -> c == '.' } == 1 }
}

// why: the index comes from a folder a restored backup may have filled, so a name that is not one plain file name is never opened
private fun File.child(name: String): File? = if (name.isNotEmpty() && File(name).name == name) File(this, name) else null

/** A finished audiobook download: its detail (parts from the folder's index, in order) and each chapter's file. */
internal data class LocalAudiobook(val detail: Detail, val files: List<File>, val audioOnly: Boolean)

/** The downloaded audiobook [itemId], or null unless its row is DONE, of type AUDIOBOOK and every chapter's file is there. */
internal suspend fun Library.localAudiobook(source: String, itemId: String): LocalAudiobook? {
    val e = db.downloads().get(source, itemId) ?: return null
    if (e.type != ContentType.AUDIOBOOK || e.status != DownloadStatus.DONE) return null
    val dir = e.path?.let(::File)?.takeIf { it.isAudiobookDir() } ?: return null
    val index = readAudiobookIndex(dir)?.takeIf { it.parts.isNotEmpty() } ?: return null
    val files = index.parts.map { dir.child(it.file)?.takeIf(File::isFile) ?: return null }
    val parts = index.parts.map { Part(it.id, it.title, it.durationSeconds) }
    val detail = decodeDetail(e.detailJson) ?: Detail(Item(itemId, ContentType.AUDIOBOOK, e.title, e.url))
    return LocalAudiobook(detail.copy(parts = parts), files, e.audioOnly)
}

/**
 * Plays a downloaded audiobook from its folder (docs/library.md): chapter [part], else the resumed one, else the first, each from its local file. A book
 * opened without a chapter picked still asks its source for the place first, as online; an unreachable source leaves the local place.
 */
internal suspend fun Library.localAudiobookMedia(item: PlayItem, part: Int?): ResolvedMedia? {
    val book = localAudiobook(item.source, item.itemId) ?: return null
    val parts = book.detail.parts
    if (part == null) {
        try {
            callSourceOrNull(item.source, item.sourceId) { pullProgress(it, item, parts) }
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: offline the source is often unreachable; the book plays from disk at the local place
            println("(tyba.audiobook) progress of ${item.itemId} failed: ${e.errorText()}")
        }
    }
    val ids = parts.map { it.id }
    val i = part?.takeIf { it in parts.indices } ?: resumePart(item, ids)?.let(ids::indexOf) ?: 0
    val file = book.files[i]
    val local = LocalMedia(file.path, book.audioOnly, book.detail, emptyList())
    return ResolvedMedia(book.detail, Streams(listOf(Stream(file.path, StreamKind.PROGRESSIVE))), i, local)
}
