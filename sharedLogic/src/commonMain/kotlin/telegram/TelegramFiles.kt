package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.openSink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.size
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.withContext
import okio.EOFException
import okio.Path
import okio.buffer
import okio.use

/** How much is saved before the library's copy of it goes. */
private const val SAVED_AT_ONCE = 64L * 1024 * 1024
private const val CHUNK = 256 * 1024

/**
 * The files of messages that are in use. The library downloads one part of a file at a time, so whoever plays one and whoever saves it share its
 * [TelegramArrival], which divides the time between them.
 */
internal class TelegramFiles(private val telegram: Telegram, private val scope: CoroutineScope, private val ioDispatcher: CoroutineDispatcher) {
    private data class Key(val channel: Long, val message: Long, val file: Long)

    private data class Held(val arrival: TelegramArrival, val users: Int)

    private val held = MutableStateFlow(emptyMap<Key, Held>())
    private val leftovers = TelegramLeftovers()

    /** [file] of [media], to give back with [release]. */
    fun take(media: TelegramMedia, file: TelegramMediaFile): TelegramArrival {
        val key = Key(media.channel, media.message, file.id)
        val new = TelegramArrival(telegram, media.channel, media.message, file.id, file.size, scope, leftovers)
        // why: one that failed never goes on, so whoever comes next starts anew
        return held.updateAndGet { all -> all + (key to (all[key]?.takeIf { it.arrival.isGoing }?.let { it.copy(users = it.users + 1) } ?: Held(new, 1))) }.getValue(key).arrival
    }

    fun release(arrival: TelegramArrival) {
        val before = held.getAndUpdate { all ->
            val (key, now) = all.entries.firstOrNull { it.value.arrival === arrival } ?: return@getAndUpdate all
            if (now.users > 1) all + (key to now.copy(users = now.users - 1)) else all - key
        }
        if (before.values.none { it.arrival === arrival && it.users > 1 }) arrival.close()
    }

    private fun isShared(arrival: TelegramArrival) = held.value.values.any { it.arrival === arrival && it.users > 1 }

    /** [file] of [media] as something to save; [detail] goes with it, and [extension] ends its name. */
    fun saving(media: TelegramMedia, file: TelegramMediaFile, detail: Detail, extension: String): SourceFile = object : SourceFile {
        override val detail = detail
        override val extension = extension
        override val size = file.size
        override val mayBeKept = media.canBeSaved

        override suspend fun save(into: Path, onProgress: (done: Long) -> Unit) {
            val arrival = take(media, file)
            try {
                withContext(ioDispatcher) { copy(arrival, into, onProgress) }
            } finally {
                release(arrival)
            }
        }
    }

    private suspend fun copy(arrival: TelegramArrival, into: Path, onProgress: (done: Long) -> Unit) = into.openSink(append = true).buffer().use { out ->
        var done = into.size()
        val chunk = ByteArray(CHUNK)
        while (done < arrival.size) {
            val end = minOf(arrival.size, done + SAVED_AT_ONCE)
            arrival.openBehind(done until end).use { reader ->
                while (done < end) {
                    val read = reader.read(done, chunk)
                    if (read <= 0) throw EOFException("the file ended before its size")
                    out.write(chunk, 0, read)
                    done += read
                    onProgress(done)
                }
            }
            out.flush()
            // why: the whole file would be on the device twice until the end
            if (!isShared(arrival)) arrival.clear()
        }
    }
}
