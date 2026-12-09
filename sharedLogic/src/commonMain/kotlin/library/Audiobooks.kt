package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ListeningProgress
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Where the listening of an audiobook stands in the whole book (ADR 0148): [elapsedMillis] of [totalMillis], the sum of its chapters' lengths. */
public data class BookPlace(val elapsedMillis: Long, val totalMillis: Long) {
    val fraction: Float get() = if (totalMillis <= 0) 0f else (elapsedMillis.toFloat() / totalMillis).coerceIn(0f, 1f)
    val remainingMillis: Long get() = (totalMillis - elapsedMillis).coerceAtLeast(0)
}

/**
 * The place in the whole book of a listener [positionMillis] into chapter [partIndex] of [parts]. Null when there is no such chapter, or when a
 * chapter has no length, since the book's length is then unknown.
 */
public fun bookPlace(parts: List<Part>, partIndex: Int, positionMillis: Long): BookPlace? {
    if (partIndex !in parts.indices) return null
    val lengths = parts.map { p -> p.durationSeconds?.takeIf { it > 0 }?.times(MILLIS) ?: return null }
    return BookPlace(lengths.take(partIndex).sum() + positionMillis.coerceIn(0, lengths[partIndex]), lengths.sum())
}

private const val MILLIS = 1_000L

// why: the source is asked while the book opens, so a slow server delays the first chapter by at most this, then the local place stands
private const val PULL_TIMEOUT_MILLIS = 5_000L

/** Marks chapter [part] of audiobook [item] heard or not heard (ADR 0148), and tells the source when it keeps the place. Not gated by history settings: the user asked. */
public suspend fun Library.markPartHeard(item: PlayItem, part: Part, heard: Boolean) {
    val length = part.durationSeconds?.times(MILLIS)
    val row = db.partProgress().get(item.source, item.itemId, part.id)
    val position = if (heard) length ?: row?.positionMillis ?: 0 else 0
    db.partProgress().upsert(PartProgress(item.source, item.itemId, part.id, position, length ?: row?.durationMillis, heard, clock()))
    pushProgress(item, part.id, position, heard)
}

/**
 * Takes the source's place for audiobook [item] (chapters [parts]) when it is newer than this device's history row (ADR 0148): its chapter and
 * position become the history row, and its heard chapters are marked. Returns whether it did. A source that says nothing older changes nothing.
 */
public suspend fun Library.adoptProgress(item: PlayItem, parts: List<Part>, remote: ListeningProgress): Boolean {
    val local = db.history().get(item.source, item.itemId)?.lastWatchedAtMillis ?: 0
    if (remote.updatedAtMillis <= local) return false
    val at = parts.indexOfFirst { it.id == remote.partId }
    if (at >= 0) {
        val p = parts[at]
        recordPartProgress(item, PartRef(p.id, at + 1, parts.size, "parts"), (remote.positionSeconds * MILLIS).toLong().coerceAtLeast(0), p.durationSeconds?.times(MILLIS))
    }
    val now = clock()
    parts.filter { it.id in remote.finishedPartIds }.forEach { p ->
        val length = p.durationSeconds?.times(MILLIS)
        val row = db.partProgress().get(item.source, item.itemId, p.id)
        db.partProgress().upsert(PartProgress(item.source, item.itemId, p.id, length ?: row?.positionMillis ?: 0, length ?: row?.durationMillis, true, now))
    }
    return true
}

/** Asks [rt] for its place in audiobook [item] and adopts it when newer ([adoptProgress]). A failure or a slow answer is logged and leaves the local place: playback never waits on it. */
internal suspend fun Library.pullProgress(rt: ExtensionRuntime, item: PlayItem, parts: List<Part>, dispatcher: CoroutineDispatcher = Dispatchers.Default) {
    if (item.type != ContentType.AUDIOBOOK || parts.isEmpty()) return
    try {
        // why: on a real dispatcher, so the timeout is real time also under runTest's virtual clock, as in the runtime's own calls
        val remote = withContext(dispatcher) { withTimeoutOrNull(PULL_TIMEOUT_MILLIS) { if (rt.hasProgress()) rt.progress(item.itemId) else null } } ?: return
        adoptProgress(item, parts, remote)
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // why: the failure is reported, never fatal here; CancellationException is rethrown above
        println("(tyba.audiobook) progress of ${item.itemId} failed: ${e.errorText()}")
    }
}

/** Tells the source of audiobook [item] where its listening stands, when the source keeps it (ADR 0148). A failure is logged; playback never waits on it. */
public suspend fun Library.pushProgress(item: PlayItem, partId: String, positionMillis: Long, finished: Boolean) {
    if (item.type != ContentType.AUDIOBOOK || item.source == RSS_SOURCE) return
    try {
        callSourceOrNull(item.source, item.sourceId) { rt -> if (rt.hasProgress()) rt.setProgress(item.itemId, partId, positionMillis / MILLIS.toDouble(), finished) }
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // why: the failure is reported, never fatal here; CancellationException is rethrown above
        println("(tyba.audiobook) saving progress of ${item.itemId} failed: ${e.errorText()}")
    }
}
