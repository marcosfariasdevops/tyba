package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import okio.BufferedSink
import okio.BufferedSource
import okio.Closeable

/** A peer destination. The platform resolves the name only when dialing. */
public data class PeerAddress(val hostString: String, val port: Int)

internal expect fun syncTls(identity: DeviceIdentity): SyncTls

internal interface SyncTls {
    fun syncSocket(): TlsSocket
    fun syncServerSocket(port: Int): TlsListener
    fun watchListener(port: Int): TlsListener
}

internal interface TlsListener : Closeable {
    val localPort: Int
    val isClosed: Boolean
    fun accept(): TlsSocket
}

internal interface TlsSocket : Closeable {
    val input: BufferedSource
    val output: BufferedSink
    val remoteHost: String?
    val isClosed: Boolean
    var soTimeout: Int
    fun connect(target: PeerAddress, timeoutMillis: Int)
    fun startHandshake()
    fun peerCertificate(): DeviceCertificate

    /** Transfers the stream to the relay after the last frame. */
    fun asUpstream(): Upstream
}

internal expect fun spliceTunnel(peer: Upstream, destination: Upstream)

internal expect fun probePeer(address: String, target: PeerAddress, identity: DeviceIdentity, timeoutMillis: Int): Probe
