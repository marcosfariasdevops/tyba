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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

/** Where the listening of an audiobook stands in the whole book (docs/library.md): [elapsedMillis] of [totalMillis], the sum of its chapters' lengths. */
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

/** Marks chapter [part] of audiobook [item] heard or not heard (docs/library.md), and tells the source when it keeps the place. Not gated by history settings: the user asked. */
public suspend fun Library.markPartHeard(item: PlayItem, part: Part, heard: Boolean) {
    val length = part.durationSeconds?.times(MILLIS)
    val row = db.partProgress().get(item.source, item.itemId, part.id)
    val position = if (heard) length ?: row?.positionMillis ?: 0 else 0
    db.partProgress().upsert(PartProgress(item.source, item.itemId, part.id, position, length ?: row?.durationMillis, heard, clock()))
    pushProgress(item, part.id, position, heard)
}

/**
 * What this device knows of an audiobook's place at its source (docs/library.md): the source's [ListeningProgress.updatedAtMillis] it last read ([seen]),
 * and the chapter and position it last told the source ([pushedPartId], [pushedSeconds]).
 */
@Serializable
public data class RemoteSync(val seen: Long? = null, val pushedPartId: String? = null, val pushedSeconds: Double? = null)

private val syncJson = Json { ignoreUnknownKeys = true }

// why: device scoped, since each device reads and writes the source on its own; a small row per audiobook listened to with a progress source
public fun remoteSyncPref(source: String, itemId: String): Pref<RemoteSync> = Pref("device.audiobook.sync.$source.$itemId", PrefScope.DEVICE, RemoteSync(), { syncJson.encodeToString(RemoteSync.serializer(), it) }) { s ->
    runCatching { syncJson.decodeFromString(RemoteSync.serializer(), s) }.getOrNull()
}

// why: the source may round the position it stores, so its echo of our own push is matched within this many seconds
private const val ECHO_SECONDS = 1.0

/**
 * Takes the source's place for audiobook [item] (chapters [parts]) when it changed there (docs/library.md): its chapter and position become the history
 * row, and its heard chapters are marked. Returns whether it did.
 * [ListeningProgress.updatedAtMillis] is the source's own write time, on the source's clock, so it is compared with the local clock only the first
 * time this device reads the book's place. After that the place counts as changed when its time differs from the one last read, so a source clock
 * that runs ahead or behind neither wins every time nor never. A place that is only the echo of this device's last push changes nothing.
 */
public suspend fun Library.adoptProgress(item: PlayItem, parts: List<Part>, remote: ListeningProgress): Boolean {
    val pref = remoteSyncPref(item.source, item.itemId)
    val sync = prefValue(pref)
    set(pref, sync.copy(seen = remote.updatedAtMillis))
    val echo = remote.partId != null && remote.partId == sync.pushedPartId && sync.pushedSeconds?.let { abs(it - remote.positionSeconds) <= ECHO_SECONDS } == true
    val seen = sync.seen
    val changed = when {
        echo -> false
        seen != null -> remote.updatedAtMillis != seen
        else -> remote.updatedAtMillis > (db.history().get(item.source, item.itemId)?.lastWatchedAtMillis ?: 0)
    }
    if (!changed) return false
    val at = parts.indexOfFirst { it.id == remote.partId }
    if (at >= 0) {
        val p = parts[at]
        history.recordPartProgress(item, PartRef(p.id, at + 1, parts.size, "parts"), (remote.positionSeconds * MILLIS).toLong().coerceAtLeast(0), p.durationSeconds?.times(MILLIS))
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

/** Tells the source of audiobook [item] where its listening stands, when the source keeps it (docs/library.md). A failure is logged; playback never waits on it. */
public suspend fun Library.pushProgress(item: PlayItem, partId: String, positionMillis: Long, finished: Boolean) {
    if (item.type != ContentType.AUDIOBOOK || item.source == RSS_SOURCE) return
    try {
        val seconds = positionMillis / MILLIS.toDouble()
        val told = callSourceOrNull(item.source, item.sourceId) { rt -> rt.hasProgress().also { if (it) rt.setProgress(item.itemId, partId, seconds, finished) } } == true
        if (told) {
            val pref = remoteSyncPref(item.source, item.itemId)
            set(pref, prefValue(pref).copy(pushedPartId = partId, pushedSeconds = seconds))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // why: the failure is reported, never fatal here; CancellationException is rethrown above
        println("(tyba.audiobook) saving progress of ${item.itemId} failed: ${e.errorText()}")
    }
}
