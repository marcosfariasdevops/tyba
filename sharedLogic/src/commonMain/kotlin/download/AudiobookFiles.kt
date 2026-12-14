package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Path

// why: the index also marks a folder as one this app made, so a restored backup's odd path is never deleted or moved (ADR 0010 and docs/library.md)
internal const val AUDIOBOOK_INDEX = "parts.json"

/** One downloaded chapter of an audiobook: its part, and the audio file in the book's folder ("" while it is not fetched yet). */
@Serializable
internal data class AudiobookChapter(val id: String, val title: String, val durationSeconds: Long? = null, val file: String = "")

/** The index of a downloaded audiobook folder: its chapters in order. */
@Serializable
internal data class AudiobookIndex(val parts: List<AudiobookChapter>)

private val audiobookJson = Json { ignoreUnknownKeys = true }

internal fun audiobookTempDir(location: Path, base: String): Path = location / "$base.audiobook.part"

internal fun Path.isAudiobookDir(): Boolean = isDirectory() && (this / AUDIOBOOK_INDEX).isFile()

internal fun readAudiobookIndex(dir: Path): AudiobookIndex? = try {
    audiobookJson.decodeFromString(AudiobookIndex.serializer(), (dir / AUDIOBOOK_INDEX).readText())
} catch (ignored: Exception) {
    null
}

internal fun writeAudiobookIndex(dir: Path, index: AudiobookIndex) {
    (dir / AUDIOBOOK_INDEX).writeText(audiobookJson.encodeToString(AudiobookIndex.serializer(), index))
}

// why: zero-padded names sort in listening order
internal fun chapterFileBase(index: Int, count: Int): String = (index + 1).toString().padStart(maxOf(3, count.toString().length), '0')

/** The finished file of chapter [index] in [dir]: `<NNN>.<ext>`, never a part file or its size sidecar. */
internal fun finishedChapterFile(dir: Path, index: Int, count: Int): Path? {
    val prefix = chapterFileBase(index, count) + "."
    return dir.children().firstOrNull { it.isFile() && it.name.startsWith(prefix) && !it.name.endsWith(".part") && it.name.count { c -> c == '.' } == 1 }
}

/** A finished audiobook download: its detail (parts from the folder's index, in order) and each chapter's file. */
internal data class LocalAudiobook(val detail: Detail, val files: List<Path>, val audioOnly: Boolean)
