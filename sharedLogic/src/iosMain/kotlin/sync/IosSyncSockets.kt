@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ConnectionUpstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.asIoFailure
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.getOrElse
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okio.Buffer
import okio.IOException
import okio.Sink
import okio.Source
import okio.Timeout
import okio.buffer
import platform.Network.nw_connection_create
import platform.Network.nw_endpoint_create_host
import platform.Network.nw_error_domain_dns
import platform.Network.nw_error_domain_posix
import platform.Network.nw_error_domain_tls
import platform.Network.nw_listener_cancel
import platform.Network.nw_listener_create_with_port
import platform.Network.nw_listener_get_port
import platform.Network.nw_listener_set_new_connection_handler
import platform.Network.nw_listener_set_queue
import platform.Network.nw_listener_set_state_changed_handler
import platform.Network.nw_listener_start
import platform.Network.nw_listener_state_cancelled
import platform.Network.nw_listener_state_failed
import platform.Network.nw_listener_state_ready
import platform.Network.nw_listener_state_waiting
import platform.darwin.NSObject
import platform.darwin.dispatch_queue_create
import platform.posix.ECONNREFUSED
import platform.posix.ECONNRESET
import platform.posix.ENOTCONN
import platform.posix.EPIPE
import platform.posix.ETIMEDOUT
import kotlin.concurrent.Volatile
import kotlin.time.TimeSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.splice as spliceConnections

/** How long the system may take to open a listener. */
private const val LISTEN_TIMEOUT_MILLIS = 5_000

/** How long closing a listener waits for the system to free its port. */
private const val UNLISTEN_TIMEOUT_MILLIS = 1_000L

/** Connections that wait to be accepted; one more is refused. */
private const val BACKLOG = 50

/** `kDNSServiceErr_PolicyDenied`: the person has not let the app use the local network. */
private const val LOCAL_NETWORK_DENIED = -65_570

/** The TLS sockets of device sync and watch together, on Network.framework. */
public class IosSyncSockets : SyncSockets {
    override fun tls(identity: DeviceIdentity): SyncTls = NetworkSyncTls(syncParameters(identity))

    override fun probe(address: String, target: PeerAddress, identity: DeviceIdentity, timeoutMillis: Int): Probe {
        val started = TimeSource.Monotonic.markNow()
        val socket = NetworkTlsSocket(syncParameters(identity))
        return try {
            socket.connect(target, timeoutMillis)
            val millis = started.elapsedNow().inWholeMilliseconds
            val id = runCatching {
                socket.startHandshake()
                deviceIdOf(socket.peerCertificate())
            }.getOrNull()
            when (id) {
                null -> Probe(address, Reach.NOT_TYBA, millis)
                identity.id -> Probe(address, Reach.THIS_DEVICE, millis, id)
                else -> Probe(address, Reach.REACHABLE, millis, id)
            }
        } catch (e: NetworkFailure) {
            Probe(address, reachOf(e))
        } catch (ignored: IOException) {
            // why: the handshake is part of connecting here, so a host that takes the connection and says nothing looks like one that is off
            Probe(address, if (answers(target, timeoutMillis)) Reach.NOT_TYBA else Reach.TIMED_OUT)
        } finally {
            socket.close()
        }
    }

    override fun splice(peer: Upstream, destination: Upstream) {
        require(peer is ConnectionUpstream && destination is ConnectionUpstream)
        runBlocking {
            try {
                asIoFailure { spliceConnections(peer.connection, destination.connection) }
            } catch (ignored: IOException) {
                // why: one of the two sides went away, which is how a tunnel may end
            } finally {
                // why: whoever asked closes the socket next, and with it goes what was not sent yet
                (peer.connection as? LinkConnection)?.finish()
            }
        }
    }
}

private fun reachOf(failure: NetworkFailure): Reach = when (failure.domain) {
    nw_error_domain_tls -> Reach.NOT_TYBA

    nw_error_domain_dns -> if (failure.code == LOCAL_NETWORK_DENIED) Reach.NO_ROUTE else Reach.UNKNOWN_HOST

    nw_error_domain_posix -> when (failure.code) {
        ECONNREFUSED -> Reach.REFUSED
        ETIMEDOUT -> Reach.TIMED_OUT
        ECONNRESET, ENOTCONN, EPIPE -> Reach.NOT_TYBA
        else -> Reach.NO_ROUTE
    }

    else -> Reach.NO_ROUTE
}

/** Whether something takes a TCP connection at [target]. */
private fun answers(target: PeerAddress, timeoutMillis: Int): Boolean {
    val link = dial(target, plainParameters())
    return try {
        runCatching { inTime(timeoutMillis) { link.open() } }.isSuccess
    } finally {
        link.close()
    }
}

private fun dial(target: PeerAddress, parameters: NSObject): NetworkLink = NetworkLink(nw_connection_create(nw_endpoint_create_host(target.hostString, target.port.toString()), parameters) ?: throw IOException("no connection to ${target.hostString}"))

/** Runs [block] on this thread for at most [millis], or with no limit for 0, as a socket's timeout counts. */
private fun <T : Any> inTime(millis: Int, block: suspend () -> T): T = runBlocking {
    if (millis == 0) block() else withTimeoutOrNull(millis.toLong()) { block() } ?: throw IOException("timed out")
}

private class NetworkSyncTls(private val parameters: NSObject) : SyncTls {
    override fun syncSocket(): TlsSocket = NetworkTlsSocket(parameters)

    override fun syncServerSocket(port: Int): TlsListener = NetworkTlsListener(port, parameters)

    override fun watchListener(port: Int): TlsListener = runCatching { syncServerSocket(port) }.getOrElse { if (it is IOException) syncServerSocket(0) else throw it }
}

private class NetworkTlsListener(port: Int, parameters: NSObject) : TlsListener {
    private val listener = nw_listener_create_with_port(port.toString(), parameters) ?: throw IOException("no listener on port $port")
    private val waiting = Channel<NetworkLink>(BACKLOG)
    private val freed = CompletableDeferred<Unit>()

    @Volatile override var isClosed: Boolean = false
        private set

    init {
        val opened = CompletableDeferred<Unit>()
        nw_listener_set_queue(listener, dispatch_queue_create("tyba.sync.listener", null))
        nw_listener_set_new_connection_handler(listener) { connection ->
            val link = connection?.let(::NetworkLink)
            if (link != null && waiting.trySend(link).isFailure) link.close()
        }
        nw_listener_set_state_changed_handler(listener) { state, error ->
            when (state) {
                nw_listener_state_ready -> opened.complete(Unit)

                // why: with no network yet; one that is open already listens again by itself once the network is back
                nw_listener_state_waiting -> opened.completeExceptionally(IOException("the listener on port $port cannot open: $error"))

                // why: iOS also ends the listener of an app it suspended, and whoever accepts has to hear of it as a failure, not as a close of their own
                nw_listener_state_failed -> {
                    val failure = IOException("the listener on port $port failed: $error")
                    opened.completeExceptionally(failure)
                    waiting.close(failure)
                    nw_listener_cancel(listener)
                }

                nw_listener_state_cancelled -> freed.complete(Unit)
            }
        }
        nw_listener_start(listener)
        runCatching { inTime(LISTEN_TIMEOUT_MILLIS) { opened.await() } }.onFailure {
            close()
            throw it
        }
    }

    override val localPort: Int = nw_listener_get_port(listener).toInt()

    override fun accept(): TlsSocket = NetworkTlsSocket(runBlocking { waiting.receiveCatching() }.getOrElse { throw it ?: IOException("the listener is closed") })

    override fun close() {
        if (isClosed) return
        isClosed = true
        nw_listener_cancel(listener)
        waiting.close()
        while (true) (waiting.tryReceive().getOrNull() ?: break).close()
        // why: the system stops listening a moment after it is told, and until then the port still answers and cannot be opened again
        runBlocking { withTimeoutOrNull(UNLISTEN_TIMEOUT_MILLIS) { freed.await() } }
    }
}

/** A socket over a [NetworkLink]: [parameters] for one to dial, or [link] for one that was accepted. */
private class NetworkTlsSocket(private val parameters: NSObject?, @Volatile private var link: NetworkLink?) : TlsSocket {
    constructor(parameters: NSObject) : this(parameters, null)

    constructor(accepted: NetworkLink) : this(null, accepted)

    @Volatile override var isClosed: Boolean = false
        private set

    @Volatile override var soTimeout: Int = 0

    /** How the handshake that ran inside [connect] failed. */
    private var refused: NetworkFailure? = null
    private var connected = false

    /** What the system gave beyond what was asked for. */
    private val ahead = Buffer()

    override val input = object : Source {
        override fun read(sink: Buffer, byteCount: Long): Long {
            if (byteCount == 0L) return 0
            if (ahead.exhausted()) ahead.write(inTime(soTimeout) { open().receive() ?: ByteArray(0) })
            return ahead.read(sink, byteCount)
        }

        override fun timeout(): Timeout = Timeout.NONE

        override fun close() = this@NetworkTlsSocket.close()
    }.buffer()

    override val output = object : Sink {
        override fun write(source: Buffer, byteCount: Long) = runBlocking { open().send(source.readByteArray(byteCount)) }

        override fun flush() = Unit

        override fun timeout(): Timeout = Timeout.NONE

        override fun close() = this@NetworkTlsSocket.close()
    }.buffer()

    override val remoteHost: String? get() = link?.remoteHost()

    private fun open(): NetworkLink = link ?: throw IOException("not connected")

    // why: Network.framework connects and shakes hands in one step, so [timeoutMillis] covers both and startHandshake says how it went
    override fun connect(target: PeerAddress, timeoutMillis: Int) {
        val dialed = dial(target, checkNotNull(parameters) { "an accepted socket does not dial" })
        link = dialed
        if (isClosed) dialed.close()
        try {
            inTime(timeoutMillis) { dialed.open() }
        } catch (e: NetworkFailure) {
            if (e.domain != nw_error_domain_tls) throw e
            refused = e
        }
        connected = true
    }

    override fun startHandshake() {
        refused?.let { throw it }
        if (!connected) inTime(soTimeout) { open().open() }
        connected = true
    }

    override fun peerCertificate(): DeviceCertificate = DeviceCertificate(peerCertificates(open().tlsMetadata()).singleOrNull() ?: throw IOException("the peer showed no certificate"))

    override fun asUpstream(): Upstream = ConnectionUpstream(LinkConnection(open(), input.buffer.readByteArray() + ahead.readByteArray()))

    override fun close() {
        isClosed = true
        link?.close()
    }
}
