package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceCertificate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.MAX_GREETING_FRAME_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.commitment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.deviceIdOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.newNonce
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.pairingCode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.peerCertificate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.sha256
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import okio.IOException
import java.io.DataInputStream
import java.io.DataOutputStream
import javax.net.ssl.SSLSocket
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.io.encoding.Base64

/** The time limits for establishing and maintaining a watch connection. */
internal data class WatchTimeouts(
    val connectMillis: Int = 5_000,
    val handshakeMillis: Long = 120_000,
    val pingMillis: Long = 15_000,
    val readMillis: Int = 45_000,
    val idleMillis: Long = IDLE_TIMEOUT_MILLIS,
) {
    init {
        require(connectMillis > 0 && handshakeMillis > 0 && pingMillis > 0 && readMillis > 0 && idleMillis > 0)
    }
}

/** How long a host listens with no admitted guests. */
public const val IDLE_TIMEOUT_MILLIS: Long = 30 * 60 * 1_000L

internal class WatchFailure(val reason: WatchEnd) : IOException(reason.name)

internal fun watchFingerprint(certificate: DeviceCertificate): String = sha256(certificate.publicKey)
    .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

// why: a name is shown in the host's accept dialog; control and direction-override characters could disguise who asks
internal fun String.watchName(): String = filterNot { it.category == CharCategory.CONTROL || it.category == CharCategory.FORMAT }.trim().take(64)

private const val GOODBYE_MILLIS = 500L

internal class WatchConnection(private val socket: SSLSocket) {
    private val input by lazy { DataInputStream(socket.inputStream) }
    private val output by lazy { DataOutputStream(socket.outputStream) }
    private val writeLock = Any()
    private val finishing = AtomicBoolean(false)
    val closed = CompletableDeferred<Unit>()
    val isFinishing: Boolean get() = finishing.load()

    @Volatile private var ready = false

    val certificate: DeviceCertificate
        get() = socket.peerCertificate()

    val id: String get() = deviceIdOf(certificate)

    fun handshake() {
        socket.startHandshake()
        ready = true
    }

    fun read(maxBytes: Int): JsonObject {
        val frame = input.readWatchFrame(maxBytes)
        if (frame.watchType in syncTypes) {
            close()
            throw IOException("Device sync frame on a watch connection")
        }
        return frame
    }

    fun write(message: WatchMessage) {
        synchronized(writeLock) {
            if (!finishing.load()) writeTransport(message)
        }
    }

    private fun writeTransport(message: WatchMessage) {
        output.writeWatchFrame(watchJson.encodeToString(WatchMessage.serializer(), message), MAX_GREETING_FRAME_BYTES)
    }

    fun send(frame: JsonObject) {
        synchronized(writeLock) {
            if (finishing.load() || socket.isClosed) throw IOException("Watch connection closed")
            if (frame.watchType?.startsWith(SESSION_TYPE_PREFIX) == true) output.writeWatchFrame(frame.toString(), MAX_WATCH_FRAME_BYTES)
        }
    }

    fun close() {
        finishing.store(true)
        runCatching { socket.close() }
        closed.complete(Unit)
    }

    suspend fun finish(reason: String) {
        if (!finishing.compareAndSet(false, true)) return
        try {
            // why: a peer that stops reading must not keep a removal or session shutdown waiting on a write
            if (ready) {
                deadline(GOODBYE_MILLIS) {
                    synchronized(writeLock) { writeTransport(WatchMessage.Bye(reason)) }
                }
            }
        } catch (_: IOException) {
            // The peer may already have closed, or the final write timed out.
        } finally {
            close()
        }
    }

    suspend fun <T> deadline(millis: Long, notifyPeer: Boolean = false, block: suspend () -> T): T = supervisorScope {
        val expired = AtomicBoolean(false)
        val exchange = async { block() }
        // why: cancelling a coroutine does not interrupt a blocking TLS read or write; closing the socket unblocks it
        val watchdog = launch {
            delay(millis)
            expired.store(true)
            if (notifyPeer) finish("timeout") else close()
            exchange.cancel()
        }
        try {
            exchange.await().also { if (expired.load()) throw WatchFailure(WatchEnd.TIMEOUT) }
        } catch (e: CancellationException) {
            // why: an external cancellation must also unblock the exchange before the scope can finish
            close()
            currentCoroutineContext().ensureActive()
            if (expired.load()) throw WatchFailure(WatchEnd.TIMEOUT)
            throw e
        } catch (e: IOException) {
            if (expired.load()) throw WatchFailure(WatchEnd.TIMEOUT)
            throw e
        } finally {
            watchdog.cancel()
        }
    }

    suspend fun receiveSession(timeouts: WatchTimeouts, onFrame: (JsonObject) -> Unit): WatchEnd = coroutineScope {
        socket.soTimeout = timeouts.readMillis
        val pings = launch {
            try {
                while (isActive) {
                    delay(timeouts.pingMillis)
                    write(WatchMessage.Ping)
                }
            } finally {
                close()
            }
        }
        try {
            readSession(onFrame)
        } finally {
            close()
            pings.cancel()
        }
    }

    private fun readSession(onFrame: (JsonObject) -> Unit): WatchEnd {
        while (true) {
            val frame = read(MAX_WATCH_FRAME_BYTES)
            val type = frame.watchType.orEmpty()
            when {
                type == "w-bye" -> return watchJson.decodeFromJsonElement<WatchMessage.Bye>(frame).reason.toWatchEnd()
                type.startsWith(SESSION_TYPE_PREFIX) -> onFrame(frame)
            }
        }
    }
}

internal fun WatchConnection.dialerCode(mine: DeviceCertificate): String {
    val nonce = newNonce()
    write(WatchMessage.Commit(commitment(nonce)))
    val other = decodeNonce(expect<WatchMessage.Nonce>().nonce)
    write(WatchMessage.Reveal(Base64.encode(nonce)))
    return pairingCode(mine, certificate, nonce, other)
}

internal fun WatchConnection.listenerCode(mine: DeviceCertificate): String {
    val hash = expect<WatchMessage.Commit>().hash
    val nonce = newNonce()
    write(WatchMessage.Nonce(Base64.encode(nonce)))
    val other = decodeNonce(expect<WatchMessage.Reveal>().nonce)
    if (commitment(other) != hash) {
        write(WatchMessage.Bye("mismatch"))
        throw WatchFailure(WatchEnd.MISMATCH)
    }
    return pairingCode(certificate, mine, other, nonce)
}

private fun decodeNonce(value: String): ByteArray = Base64.decode(value).also {
    if (it.size != 16) throw IOException("Invalid watch nonce")
}

internal suspend fun WatchConnection.compareCode(
    answer: CompletableDeferred<Boolean>,
    refusedHere: WatchEnd,
    refusedThere: WatchEnd,
    onAccepted: () -> Unit = {},
): Unit = coroutineScope {
    // why: a peer can decline or send an invalid frame while the local comparison is still open
    val peer = async {
        try {
            Result.success(expect<WatchMessage.Confirm>().accepted)
        } catch (e: IOException) {
            Result.failure(e)
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        }
    }
    try {
        val accepted = select {
            answer.onAwait { it }
            peer.onAwait {
                if (!it.getOrThrow()) throw WatchFailure(refusedThere)
                select {
                    answer.onAwait { accepted -> accepted }
                    closed.onAwait { throw IOException("Watch connection closed") }
                }
            }
        }
        write(WatchMessage.Confirm(accepted))
        if (!accepted) throw WatchFailure(refusedHere)
        onAccepted()
        if (!peer.await().getOrThrow()) throw WatchFailure(refusedThere)
    } finally {
        if (!peer.isCompleted) close()
    }
}
