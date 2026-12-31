package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

/** Where a [LoopbackSocks] listens and the login it takes. */
public class SocksAddress(public val host: String, public val port: Int, public val user: String, public val password: String)

/**
 * The app's own SOCKS5 server on 127.0.0.1, for a library that opens its connections itself and takes only a SOCKS5 proxy: each one is dialed
 * as the app dials ([AppNetwork.dialLikeApp]), so an HTTP proxy or DNS-over-HTTPS applies to it too (ADR 0009).
 */
public interface LoopbackSocks {
    /** Starts it if it is not running and returns the way in, with a new login for each run. */
    public suspend fun open(): SocksAddress

    /**
     * Stops it with every connection it carries; does nothing when it is not running. A connection keeps the proxy or resolver it was dialed
     * with, so a change of network closes it before the next [open].
     */
    public suspend fun close()
}
