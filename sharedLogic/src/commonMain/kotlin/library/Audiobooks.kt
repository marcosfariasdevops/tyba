package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ListeningProgress
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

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

internal const val MILLIS = 1_000L

// why: the source is asked while the book opens, so a slow server delays the first chapter by at most this, then the local place stands
private const val PULL_TIMEOUT_MILLIS = 5_000L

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

/** Asks [rt] for its place in audiobook [item] and adopts it when newer ([HistoryRepository.adoptProgress]). A failure or a slow answer is logged and leaves the local place: playback never waits on it. */
internal suspend fun Library.pullProgress(rt: ExtensionRuntime, item: PlayItem, parts: List<Part>, dispatcher: CoroutineDispatcher = Dispatchers.Default) {
    if (item.type != ContentType.AUDIOBOOK || parts.isEmpty()) return
    try {
        // why: on a real dispatcher, so the timeout is real time also under runTest's virtual clock, as in the runtime's own calls
        val remote = withContext(dispatcher) { withTimeoutOrNull(PULL_TIMEOUT_MILLIS) { if (rt.hasProgress()) rt.progress(item.itemId) else null } } ?: return
        history.adoptProgress(item, parts, remote)
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // why: the failure is reported, never fatal here; CancellationException is rethrown above
        println("(tyba.audiobook) progress of ${item.itemId} failed: ${e.errorText()}")
    }
}
