package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.IOException
import kotlin.concurrent.Volatile

private const val READY_TIMEOUT_MILLIS = 15_000
private const val USER = "tyba"

/** A WireGuard client linked into the app (`app/iosApp/tunnel`), which runs one tunnel at a time. */
public interface TunnelLibrary {
    /**
     * Stops the running tunnel, starts one from [config], the file wireproxy reads, and blocks until its server answers. Returns the SOCKS5
     * port on 127.0.0.1; or a number below 1 after telling [failed] why it could not start, or with nothing told when the server did not
     * answer within [timeoutMillis] or [stop] was called meanwhile.
     */
    public fun start(config: String, timeoutMillis: Int, failed: (String) -> Unit): Int

    /** Opens the sockets of the running tunnel again, on the same port; false when they stayed closed, true also with no tunnel. */
    public fun resume(): Boolean

    /** Stops the tunnel, and a [start] that waits. */
    public fun stop()
}

/**
 * A [Tunnel] in the app's own process, for a system that lets no app start a program (ADR 0009). [resolve] looks up the server's endpoint name.
 */
public class LibraryTunnel(
    private val library: TunnelLibrary,
    private val resolve: (String) -> List<IpAddress>,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : Tunnel {
    private val lock = Mutex()

    @Volatile private var port: Int? = null

    override val available: Boolean get() = true

    override val localPort: Int? get() = port

    override suspend fun start(server: WireGuardConfig): TunnelRoute = withContext(ioDispatcher) {
        lock.withLock {
            halt()
            launch(server)
        }
    }

    override suspend fun stop() {
        withContext(ioDispatcher) { lock.withLock { halt() } }
    }

    /** Opens the tunnel's sockets again after the system took them from a suspended app; false when only a new start can help. */
    public fun resume(): Boolean = library.resume()

    private suspend fun launch(server: WireGuardConfig): TunnelRoute {
        val host = server.peer.endpointHost
        val found = try {
            resolve(host)
        } catch (e: IOException) {
            throw TunnelDownException("Cannot find $host", e)
        }
        val endpoint = found.firstOrNull { it.isIpv4 } ?: found.firstOrNull() ?: throw TunnelDownException("Cannot find $host")
        val password = loopbackSecret()
        var reason: String? = null
        // why: the system picks the port (0), so no other app can take it first
        val taken = startOrStop(server.wireproxyConfig(endpoint.hostAddress, 0, USER, password)) { reason = it }
        if (taken < 1) throw reason?.let(::TunnelDownException) ?: TunnelNoAnswerException("No answer from ${server.name} on port ${server.peer.endpointPort}")
        port = taken
        return TunnelRoute(taken, USER, password)
    }

    /** What the library's start returns; cancelled, it stops the library, whose start blocks a thread until its server answers. */
    private suspend fun startOrStop(config: String, failed: (String) -> Unit): Int {
        var returned = false
        try {
            return coroutineScope {
                val start = async { library.start(config, READY_TIMEOUT_MILLIS, failed) }
                try {
                    start.await()
                } finally {
                    if (!start.isCompleted) library.stop()
                }
            }.also { returned = true }
        } finally {
            // why: a stop that came before the library knew of the tunnel left it running
            if (!returned) library.stop()
        }
    }

    private fun halt() {
        port = null
        library.stop()
    }
}
