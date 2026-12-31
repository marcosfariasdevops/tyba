package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.testing.awaitBlocking
import kotlinx.coroutines.Job
import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import okio.IOException
import kotlin.concurrent.Volatile

/**
 * [SyncSockets] without a network: a listener takes the port it was asked for ([port] for 0) and accepts nothing until it is closed, a
 * dial fails, a probe finds no route and a splice closes both ends. It records the ports listened on, the addresses probed and the device
 * ids it was asked to present, in order. Not [available], it stands for a platform that has no such sockets.
 */
public class FakeSyncSockets(private val port: Int = 47_999, override val available: Boolean = true) : SyncSockets {
    /** The ports asked for by each listener, in order. */
    public val listened: MutableList<Int> = copyOnWriteList()

    /** The addresses probed, in order. */
    public val probed: MutableList<String> = copyOnWriteList()

    /** The device ids of the identities the sockets and probes presented, in order. */
    public val identities: MutableList<String> = copyOnWriteList()

    override fun tls(identity: DeviceIdentity): SyncTls {
        identities += identity.id
        return OfflineTls()
    }

    override fun probe(address: String, target: PeerAddress, identity: DeviceIdentity, timeoutMillis: Int): Probe {
        identities += identity.id
        probed += address
        return Probe(address, Reach.NO_ROUTE)
    }

    override fun splice(peer: Upstream, destination: Upstream) {
        peer.close()
        destination.close()
    }

    private inner class OfflineTls : SyncTls {
        override fun syncSocket(): TlsSocket = OfflineSocket()

        override fun syncServerSocket(port: Int): TlsListener = listen(port)

        override fun watchListener(port: Int): TlsListener = listen(port)
    }

    private fun listen(requested: Int): TlsListener {
        listened += requested
        return IdleListener(requested.takeIf { it != 0 } ?: port)
    }
}

/** A listener that holds [accept] until it is closed, then fails it the way a closed server socket does. */
private class IdleListener(override val localPort: Int) : TlsListener {
    private val closed = Job()

    override val isClosed: Boolean get() = closed.isCompleted

    override fun accept(): TlsSocket {
        closed.awaitBlocking()
        throw IOException("Socket closed")
    }

    override fun close() {
        closed.complete()
    }
}

/** A socket with no network under it: connecting fails, so nothing is read or written. */
private class OfflineSocket : TlsSocket {
    override val input: BufferedSource = Buffer()
    override val output: BufferedSink = Buffer()
    override val remoteHost: String? = null

    @Volatile override var isClosed: Boolean = false
        private set
    override var soTimeout: Int = 0

    override fun connect(target: PeerAddress, timeoutMillis: Int): Unit = throw IOException("No network")

    override fun startHandshake(): Unit = throw IOException("Not connected")

    override fun peerCertificate(): DeviceCertificate = throw IOException("Not connected")

    override fun asUpstream(): Upstream = throw IOException("Not connected")

    override fun close() {
        isClosed = true
    }
}
