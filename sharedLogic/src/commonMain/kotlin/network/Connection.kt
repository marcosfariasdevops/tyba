package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.exhausted
import io.ktor.utils.io.readByte
import io.ktor.utils.io.writeFully
import okio.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * One open byte stream to a peer. [input] ends when the peer ends its side; closing [output] ends this one and leaves [input] open.
 * Each side holds a bounded number of bytes, so a writer waits for a slow reader.
 */
internal interface Connection : AutoCloseable {
    val input: ByteReadChannel
    val output: ByteWriteChannel

    /** Stops reading at once; what [output] already took is still sent, for a limited time. A second call does nothing. */
    override fun close()
}

/** A socket open for connections, on one of this device's loopback addresses. */
internal interface Listener : AutoCloseable {
    val port: Int

    /** The next client; throws [IOException] when there is none to take. */
    suspend fun accept(): Connection
}

/** The addresses `localhost` leads to; a device may lack the second. */
internal const val LOOPBACK_IPV4 = "127.0.0.1"
internal const val LOOPBACK_IPV6 = "::1"

/** The TCP and resolver calls of a platform with no OkHttp. Every failure is an [IOException]. */
internal interface Sockets {
    /** Connects to [address] itself, no name involved, within a time limit. */
    suspend fun connect(address: IpAddress, port: Int): Connection

    /** What the system's resolver answers for [host]. */
    suspend fun resolve(host: String): List<IpAddress>

    /** Listens on [address], a loopback one, on [port] or, for 0, on one the system picks. */
    fun listen(port: Int = 0, address: String = LOOPBACK_IPV4): Listener
}

/** An [Upstream] over [connection]. */
internal class ConnectionUpstream(val connection: Connection) : Upstream() {
    override fun close(): Unit = connection.close()
}

/**
 * Runs [open], which hands each connection it makes to `keep`; the last one is closed when [open] fails or is cancelled.
 */
// why: a coroutine scope or a timeout can drop its result when it is cancelled at the moment it returns, and a dropped socket stays open
internal suspend fun holding(open: suspend (keep: (Connection) -> Connection) -> Connection): Connection {
    var held: Connection? = null
    var returned = false
    try {
        return open { made -> made.also { held = it } }.also { returned = true }
    } finally {
        if (!returned) held?.close()
    }
}

/** Runs [block] so that its failures are okio's [IOException], the one the app catches. */
// why: off the JVM Ktor throws the IOException of kotlinx-io, which is another class there
internal inline fun <T> asIoFailure(block: () -> T): T = runCatching(block).getOrElse {
    throw if (it is IOException || it is CancellationException) it else IOException(it.message, it)
}

private const val MAX_HEAD = 64 * 1024
private const val HEAD_END = 0x0D0A0D0A
private const val BYTE = 0xff

/** The request or response head up to the blank line, read without taking a byte past it; null if the stream ends first or [max] bytes hold none. */
internal suspend fun ByteReadChannel.readHead(max: Int = MAX_HEAD): String? {
    val head = StringBuilder()
    var tail = 0
    while (head.length < max && !exhausted()) {
        val b = readByte().toInt() and BYTE
        head.append(b.toChar())
        tail = (tail shl Byte.SIZE_BITS) or b
        if (tail == HEAD_END) return head.toString().removeSuffix("\r\n\r\n")
    }
    return null
}

/** Sends [head], whose characters are bytes as [readHead] makes them. */
internal suspend fun ByteWriteChannel.writeHead(head: String) {
    writeFully(ByteArray(head.length) { head[it].code.toByte() })
    flush()
}
