package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.publicOnly
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okio.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val HANDSHAKE_TIMEOUT = 10.seconds

/** RFC 8305's delay before the next address is tried beside the last one. */
private val NEXT_ADDRESS = 250.milliseconds
private const val LOOPBACK = "127.0.0.1"

/**
 * How the app opens a connection where [Sockets] does it: through the tunnel or the proxy, or to an address of the chosen resolver.
 * Reads [network]'s settings at each call, and never goes another way when the chosen one fails. [doh] asks the DNS-over-HTTPS resolver at a URL.
 */
internal class AppDialer(private val network: AppNetwork, private val sockets: Sockets, private val doh: suspend (url: String, host: String) -> List<IpAddress>) {
    /** [host]'s addresses: a literal is its own, a local name asks the system, and any other name the chosen resolver. */
    suspend fun lookup(host: String): List<IpAddress> {
        if (isIpLiteral(host)) return listOf(resolveLiteral(host.removeSurrounding("[", "]")))
        val url = if (isLocalName(host)) null else network.settings.dohUrlOrThrow()
        return if (url == null) sockets.resolve(host) else doh(url, host)
    }

    /**
     * A connection to [host]:[port] on [route], once the stored settings and its tunnel are there. With [publicOnly] and no proxy or tunnel, a
     * public name is held to its public addresses (ADR 0004): one lookup is checked, and the connection goes to an address that passed.
     */
    suspend fun dial(host: String, port: Int, route: Route, publicOnly: Boolean): Connection {
        if (route == Route.APP) network.ensureTunnel() else network.awaitStored()
        val settings = network.settings
        if (route == Route.LOCAL_ONLY && (settings.proxy != null || settings.tunnel != null || !localDestination(host))) {
            throw IOException("Local route unavailable")
        }
        val tunnel = settings.tunnel.takeIf { route == Route.APP }
        val proxy = settings.proxy
        return when {
            tunnel != null -> through(LOOPBACK, tunnel.port ?: throw TunnelDownException("The WireGuard tunnel is not up")) {
                it.socks5Connect(host, port, tunnel.user, tunnel.password, network.authMessage())
            }

            proxy != null -> through(proxy.host, proxy.port) {
                when (proxy.type) {
                    ProxyType.HTTP -> it.httpConnect(host, port, proxy, network.authMessage())
                    ProxyType.SOCKS -> it.socks5Connect(host, port, proxy.user, proxy.password, network.authMessage())
                }
            }

            else -> {
                val all = lookup(host)
                val allowed = if (publicOnly) publicOnly(host, all) { it } ?: throw IOException("$host resolves only to local addresses") else all
                sockets.connectAny(host, allowed, port)
            }
        }
    }

    /** A connection to the proxy at [host]:[port] after its [handshake]. The system resolves its name: the chosen resolver may be what it leads to. */
    private suspend fun through(host: String, port: Int, handshake: suspend (Connection) -> Unit): Connection = holding { keep ->
        val addresses = if (isIpLiteral(host)) listOf(resolveLiteral(host.removeSurrounding("[", "]"))) else sockets.resolve(host)
        val connection = keep(sockets.connectAny(host, addresses, port))
        try {
            withTimeout(HANDSHAKE_TIMEOUT) { asIoFailure { handshake(connection) } }
        } catch (e: TimeoutCancellationException) {
            throw IOException("the proxy did not answer in time", e)
        }
        connection
    }
}

/** The first connection to one of [addresses], each tried once the one before it failed or took [NEXT_ADDRESS]; [host] only names them in the error. */
internal suspend fun Sockets.connectAny(host: String, addresses: List<IpAddress>, port: Int): Connection = holding { keep ->
    coroutineScope {
        val first = CompletableDeferred<Connection>()
        val attempts = launch {
            val failed = Channel<Unit>(Channel.UNLIMITED)
            for (address in addresses) {
                launch {
                    val connection = try {
                        connect(address, port)
                    } catch (_: IOException) {
                        failed.trySend(Unit)
                        return@launch
                    }
                    if (first.complete(connection)) {
                        val _ = keep(connection)
                    } else {
                        connection.close()
                    }
                }
                withTimeoutOrNull(NEXT_ADDRESS) { failed.receive() }
            }
        }
        launch {
            attempts.join()
            first.completeExceptionally(IOException("cannot reach $host"))
        }
        first.await().also { coroutineContext.job.cancelChildren() }
    }
}
