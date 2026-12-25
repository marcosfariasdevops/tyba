package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LibraryTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelLibrary
import org.koin.core.Koin

/**
 * The WireGuard client of `iosApp/tunnel`. The Swift shell brings it (`LinkedWireGuard.swift`), since only a Mac can give Kotlin a view of its C
 * functions. Its calls are those of [TunnelLibrary].
 */
public interface WireGuardClient {
    /** Blocks until the server of [config] answers and returns the port; or a number below 1, after telling [failed] why unless the server was silent. */
    public fun start(config: String, timeoutMillis: Int, failed: (String) -> Unit): Int

    /** Opens the sockets again that iOS took from the suspended app; false when they stayed closed. */
    public fun resume(): Boolean

    /** Stops the tunnel, and a [start] that waits. */
    public fun stop()
}

private class ClientLibrary(private val client: WireGuardClient) : TunnelLibrary {
    override fun start(config: String, timeoutMillis: Int, failed: (String) -> Unit): Int = client.start(config, timeoutMillis, failed)

    override fun resume(): Boolean = client.resume()

    override fun stop(): Unit = client.stop()
}

/** The tunnel of iOS, which looks its server up through [network]'s resolver. */
internal fun iosTunnel(client: WireGuardClient, network: AppNetwork): LibraryTunnel = LibraryTunnel(ClientLibrary(client), network::lookup)

/** Gives the tunnel its sockets back when the app runs again; a tunnel that could not take its port starts anew. */
internal fun resumeTunnel(koin: Koin) {
    if (!koin.get<LibraryTunnel>().resume()) koin.get<TunnelControl>().restart()
}
