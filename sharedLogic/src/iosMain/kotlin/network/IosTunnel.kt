package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

/** No WireGuard client on iOS: wireproxy is a program the app would have to start, which iOS does not allow. The app shows the tunnel as unavailable. */
public object IosTunnel : Tunnel {
    override val available: Boolean get() = false
    override val localPort: Int? get() = null

    override suspend fun start(server: WireGuardConfig): TunnelRoute = throw TunnelDownException("This device cannot run a WireGuard tunnel")

    override suspend fun stop(): Unit = Unit
}
