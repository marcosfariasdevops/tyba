package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import okio.IOException

/**
 * Where [AppNetwork] sends the app's traffic while a WireGuard tunnel is on: the SOCKS5 port on 127.0.0.1 with this run's login.
 * [port] is null while the tunnel is on but not up, and requests then fail instead of leaving directly (ADR 0009).
 */
public data class TunnelRoute(val port: Int?, val user: String = "", val password: String = "")

/** The tunnel is on but not up: it is starting, failed, or this build has no WireGuard client. */
public open class TunnelDownException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** The server never passed the health check in time: no handshake on its port. The same server may answer on another port (#1177). */
public class TunnelNoAnswerException(message: String) : TunnelDownException(message)

/** A WireGuard client that serves the app's traffic on a local SOCKS5 port (ADR 0009). */
public interface Tunnel {
    /** True when this build can run a tunnel (the client binary is present). */
    public val available: Boolean

    /** The SOCKS5 port of the running tunnel, or null when none runs. */
    public val localPort: Int?

    /**
     * Stops any running server, connects to [server] and returns once traffic flows; throws [TunnelDownException] otherwise, and
     * [TunnelNoAnswerException] when the server never answered.
     */
    public suspend fun start(server: WireGuardConfig): TunnelRoute

    /** Moves to [server]; an implementation may change peers in place, the default restarts. */
    public suspend fun switchServer(server: WireGuardConfig): TunnelRoute = start(server)

    /** Stops the tunnel; does nothing when none runs. */
    public suspend fun stop()
}

/** What a screen shows about the tunnel. */
public sealed interface TunnelState {
    /** The tunnel is off, or has no server. */
    public data object Off : TunnelState

    /** This build cannot run a tunnel. */
    public data object Unavailable : TunnelState

    /** [server] is being connected. */
    public data class Connecting(val server: String) : TunnelState

    /** Traffic flows through [server]. */
    public data class Up(val server: String) : TunnelState

    /** [server] did not come up, for [message]; null when no server was tried. */
    public data class Failed(val server: String?, val message: String) : TunnelState
}
