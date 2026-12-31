package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

internal fun probePeer(address: String, target: PeerAddress, identity: DeviceIdentity, timeoutMillis: Int): Probe {
    val resolved = InetSocketAddress(target.hostString, target.port)
    if (resolved.isUnresolved) return Probe(address, Reach.UNKNOWN_HOST)
    val socket = syncContext(identity).syncSocket()
    return try {
        val started = System.nanoTime()
        try {
            socket.connect(resolved, timeoutMillis)
        } catch (ignored: NoRouteToHostException) {
            return Probe(address, Reach.NO_ROUTE)
        } catch (e: ConnectException) {
            return Probe(address, if ("unreachable" in e.message.orEmpty().lowercase()) Reach.NO_ROUTE else Reach.REFUSED)
        } catch (ignored: SocketTimeoutException) {
            return Probe(address, Reach.TIMED_OUT)
        } catch (ignored: UnknownHostException) {
            return Probe(address, Reach.UNKNOWN_HOST)
        } catch (ignored: SocketException) {
            return Probe(address, Reach.NO_ROUTE)
        }
        val millis = (System.nanoTime() - started) / 1_000_000
        val id = runCatching {
            socket.soTimeout = timeoutMillis
            socket.startHandshake()
            deviceIdOf(socket.peerCertificate())
        }.getOrNull() ?: return Probe(address, Reach.NOT_TYBA, millis)
        Probe(address, if (id == identity.id) Reach.THIS_DEVICE else Reach.REACHABLE, millis, id)
    } finally {
        val _ = runCatching { socket.close() }
    }
}
