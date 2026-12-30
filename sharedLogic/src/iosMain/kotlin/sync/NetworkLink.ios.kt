@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Connection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.asIoFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.resolveLiteral
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okio.IOException
import platform.Network.nw_connection_cancel
import platform.Network.nw_connection_copy_current_path
import platform.Network.nw_connection_copy_endpoint
import platform.Network.nw_connection_copy_protocol_metadata
import platform.Network.nw_connection_force_cancel
import platform.Network.nw_connection_receive
import platform.Network.nw_connection_send
import platform.Network.nw_connection_set_queue
import platform.Network.nw_connection_set_state_changed_handler
import platform.Network.nw_connection_start
import platform.Network.nw_connection_state_cancelled
import platform.Network.nw_connection_state_failed
import platform.Network.nw_connection_state_ready
import platform.Network.nw_connection_state_waiting
import platform.Network.nw_content_context_create
import platform.Network.nw_content_context_set_is_final
import platform.Network.nw_endpoint_copy_address_string
import platform.Network.nw_error_get_error_code
import platform.Network.nw_error_get_error_domain
import platform.Network.nw_error_t
import platform.Network.nw_path_copy_effective_remote_endpoint
import platform.Network.nw_protocol_copy_tls_definition
import platform.Network.nw_tls_copy_sec_protocol_metadata
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSEC_PER_SEC
import platform.darwin.NSObject
import platform.darwin.dispatch_after
import platform.darwin.dispatch_data_apply
import platform.darwin.dispatch_data_create
import platform.darwin.dispatch_data_get_size
import platform.darwin.dispatch_data_t
import platform.darwin.dispatch_queue_create
import platform.darwin.dispatch_time
import platform.posix.free
import kotlin.concurrent.Volatile
import kotlin.time.Duration.Companion.seconds

private const val MAX_READ = 64 * 1024
private const val CHUNK = 16 * 1024

/** How long a closed connection still sends what it took. */
private const val LINGER_SECONDS = 10

/** What Network.framework said of a connection: [domain] is an `nw_error_domain_*`, [code] the error's number in it. */
internal class NetworkFailure(val domain: UInt, val code: Int) : IOException("network error $code of domain $domain")

private fun failureOf(error: nw_error_t): IOException = if (error == null) IOException("the connection ended") else NetworkFailure(nw_error_get_error_domain(error), nw_error_get_error_code(error))

/** One `nw_connection`, dialed or accepted, with its calls as suspending ones. Nothing is sent before [open]. Every failure is an [IOException]. */
internal class NetworkLink(private val connection: NSObject) {
    // why: a serial queue, so the callbacks of one connection never run at once
    private val queue = dispatch_queue_create("tyba.sync", null)
    private val established = CompletableDeferred<Unit>()

    // why: a read that timed out stays asked for, and the next one waits for its bytes instead of losing them
    @Volatile private var reading: CompletableDeferred<ByteArray?>? = null

    @Volatile private var writing: CompletableDeferred<Unit>? = null

    @Volatile private var finished = false

    @Volatile var isClosed: Boolean = false
        private set

    init {
        nw_connection_set_queue(connection, queue)
        nw_connection_set_state_changed_handler(connection) { state, error ->
            when (state) {
                nw_connection_state_ready -> established.complete(Unit)

                // why: it would wait for a better network and try again; whoever dials has its own tries
                nw_connection_state_waiting, nw_connection_state_failed -> established.completeExceptionally(failureOf(error))

                nw_connection_state_cancelled -> established.completeExceptionally(IOException("closed"))
            }
        }
    }

    /** Connects, with the handshake, and returns once both are done. */
    suspend fun open() {
        nw_connection_start(connection)
        established.await()
    }

    /** The next bytes; null once the peer ended its side. For one caller at a time. */
    suspend fun receive(): ByteArray? {
        if (finished) return null
        val asked = reading ?: CompletableDeferred<ByteArray?>().also { next ->
            reading = next
            nw_connection_receive(connection, 1u, MAX_READ.toUInt()) { data, _, complete, error ->
                val bytes = data?.toByteArray()
                if (complete) finished = true
                when {
                    bytes != null && bytes.isNotEmpty() -> next.complete(bytes)
                    complete -> next.complete(null)
                    else -> next.completeExceptionally(failureOf(error))
                }
            }
            // why: a close between the two would leave nothing to end the wait
            if (isClosed) next.completeExceptionally(IOException("closed"))
        }
        return asked.await().also { reading = null }
    }

    /** Returns once the system took [bytes], so a slow reader holds the writer back. For one caller at a time. */
    suspend fun send(bytes: ByteArray): Unit = send(bytes.toDispatchData(), last = false)

    /** Ends this side and leaves the other open. */
    suspend fun end(): Unit = send(null, last = true)

    private suspend fun send(content: dispatch_data_t, last: Boolean) {
        val sent = CompletableDeferred<Unit>()
        writing = sent
        nw_connection_send(connection, content, messageContext(last), true) { error ->
            if (error == null) sent.complete(Unit) else sent.completeExceptionally(failureOf(error))
        }
        if (isClosed) sent.completeExceptionally(IOException("closed"))
        sent.await()
    }

    /** The peer's address as text, an IPv6 one of a link with its scope. */
    fun remoteHost(): String? {
        val endpoint = nw_connection_copy_current_path(connection)?.let(::nw_path_copy_effective_remote_endpoint) ?: nw_connection_copy_endpoint(connection)
        val address = nw_endpoint_copy_address_string(endpoint) ?: return null
        val text = address.toKString()
        free(address)
        // why: an IPv4 peer of a dual listener reads as an IPv6 address that holds its own
        return if ('%' in text) text else runCatching { resolveLiteral(text).hostAddress }.getOrDefault(text)
    }

    /** What the handshake agreed on; null before it. */
    fun tlsMetadata(): NSObject? = nw_connection_copy_protocol_metadata(connection, nw_protocol_copy_tls_definition())?.let(::nw_tls_copy_sec_protocol_metadata)

    /** Ends every wait at once; what was sent still goes out, for a limited time. A second call does nothing. */
    fun close() {
        if (isClosed) return
        isClosed = true
        val closed = IOException("closed")
        established.completeExceptionally(closed)
        reading?.completeExceptionally(closed)
        writing?.completeExceptionally(closed)
        nw_connection_cancel(connection)
        // why: a peer that stopped reading would hold the connection for as long as the app runs
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, LINGER_SECONDS * NSEC_PER_SEC.toLong()), queue) { nw_connection_force_cancel(connection) }
    }
}

/** An open [link] as the connection a proxy or the relay copies bytes with; [head] was read from it before. */
internal class LinkConnection(private val link: NetworkLink, head: ByteArray, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) : Connection {
    // why: nothing cancels it, since what is still on its way goes out after [close]; each of its coroutines ends with the link
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    override val input = ByteChannel()
    override val output = ByteChannel()

    private val receiving = scope.launch {
        runCatching {
            asIoFailure {
                if (head.isNotEmpty()) input.writeFully(head)
                while (true) {
                    input.flush()
                    input.writeFully(link.receive() ?: break)
                }
                input.flushAndClose()
            }
        }.onFailure { input.cancel(it) }
    }

    private val sending = scope.launch {
        runCatching {
            asIoFailure {
                val chunk = ByteArray(CHUNK)
                while (true) {
                    val count = output.readAvailable(chunk)
                    if (count < 0) break
                    link.send(chunk.copyOf(count))
                }
                link.end()
            }
        }.onFailure { output.cancel(it) }
    }

    override fun close() {
        scope.launch {
            finish()
            link.close()
        }
    }

    /** Stops reading and returns once what was written is sent, or the time for it is over; the link stays open. */
    suspend fun finish() {
        receiving.cancel()
        input.cancel(null)
        withTimeoutOrNull(LINGER_SECONDS.seconds) {
            val _ = runCatching { output.flushAndClose() }
            sending.join()
        }
        sending.cancel()
    }
}

// why: reading the framework's own contexts (`_nw_content_context_default_message`) ends the app, since Kotlin takes them for blocks it cannot convert
private fun messageContext(last: Boolean) = nw_content_context_create("tyba").also { nw_content_context_set_is_final(it, last) }

// why: with no destructor named, the call copies the bytes
private fun ByteArray.toDispatchData(): dispatch_data_t = if (isEmpty()) null else usePinned { dispatch_data_create(it.addressOf(0), size.convert(), null, null) }

private fun NSObject.toByteArray(): ByteArray {
    val bytes = ByteArray(dispatch_data_get_size(this).toInt())
    dispatch_data_apply(this) { _, offset, buffer, size ->
        buffer?.reinterpret<ByteVar>()?.readBytes(size.toInt())?.copyInto(bytes, offset.toInt())
        true
    }
    return bytes
}
