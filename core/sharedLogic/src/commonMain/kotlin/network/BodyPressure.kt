package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.coroutines.CoroutineScope
import kotlin.coroutines.CoroutineContext

/** How much of a body may wait for its reader before its sender pauses, and how little of it calls for more. */
internal const val MOST_WAITING = 4L * 1024 * 1024
internal const val FEW_WAITING = 1L * 1024 * 1024

private const val PIECE_BYTES = 16 * 1024

/** Makes the sender of one body wait for its reader, where the HTTP client keeps in memory whatever arrives. */
internal class BodyPressure {
    private val lock = newLock()
    private var waiting = 0L
    private var goOn: (() -> Unit)? = null

    /** [bytes] arrived. Calls [pause] when too much waits now, and [resume] once the reader took most of it: as often as [pause]. */
    // why: both are called with the lock held, or a sender could be told to go on before it was told to wait, and would wait for good
    fun came(bytes: Long, pause: () -> Unit, resume: () -> Unit): Unit = lock.withLock {
        waiting += bytes
        if (goOn == null && waiting >= MOST_WAITING) {
            goOn = resume
            pause()
        }
    }

    /** The reader took [bytes]. */
    fun taken(bytes: Long): Unit = lock.withLock {
        waiting -= bytes
        if (waiting <= FEW_WAITING) {
            goOn?.invoke()
            goOn = null
        }
    }
}

/** This body, telling [pressure] what its reader takes, for as long as the call of [context] lasts. */
internal fun ByteReadChannel.under(pressure: BodyPressure, context: CoroutineContext): ByteReadChannel {
    val body = this
    return CoroutineScope(context).writer {
        val piece = ByteArray(PIECE_BYTES)
        while (true) {
            val read = body.readOrThrow(piece)
            if (read < 0) break
            channel.writeFully(piece, 0, read)
            // why: this is what waits for the reader
            channel.flush()
            pressure.taken(read.toLong())
        }
    }.channel
}
