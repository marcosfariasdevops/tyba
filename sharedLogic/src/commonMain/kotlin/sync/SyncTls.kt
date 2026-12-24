package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import okio.BufferedSink
import okio.BufferedSource
import okio.Closeable

/** A peer destination. The platform resolves the name only when dialing. */
public data class PeerAddress(val hostString: String, val port: Int)

/**
 * The platform's sockets for device sync and watch together (ADR 0007): TLS that presents a device identity, the reachability probe and
 * the relay's splice. The platform module binds it (ADR 0002); a test binds a fake from :testing.
 */
public interface SyncSockets {
    /** Whether this platform has these sockets. Without them device sync, pairing, the relay and watch together say they are unavailable and nothing calls the rest. */
    public val available: Boolean get() = true

    /** Sockets and listeners that present [identity] and speak TLS 1.3 only; the peer's device id is checked after the handshake. */
    public fun tls(identity: DeviceIdentity): SyncTls

    /** A TLS handshake with [target] that sends no data: whether a tyba device answers at [address], and which. */
    public fun probe(address: String, target: PeerAddress, identity: DeviceIdentity, timeoutMillis: Int): Probe

    /** Copies bytes both ways between [peer] and [destination] until both directions end; blocks the calling thread. */
    public fun splice(peer: Upstream, destination: Upstream)
}

/** The TLS sockets of one identity ([SyncSockets.tls]). */
public interface SyncTls {
    public fun syncSocket(): TlsSocket

    public fun syncServerSocket(port: Int): TlsListener

    /** A listener on [port], or on a free port when that one is taken. */
    public fun watchListener(port: Int): TlsListener
}

public interface TlsListener : Closeable {
    public val localPort: Int
    public val isClosed: Boolean

    public fun accept(): TlsSocket
}

public interface TlsSocket : Closeable {
    public val input: BufferedSource
    public val output: BufferedSink
    public val remoteHost: String?
    public val isClosed: Boolean
    public var soTimeout: Int

    public fun connect(target: PeerAddress, timeoutMillis: Int)

    public fun startHandshake()

    public fun peerCertificate(): DeviceCertificate

    /** Transfers the stream to the relay after the last frame. */
    public fun asUpstream(): Upstream
}
