package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.notOnIos
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream

/** The TLS sockets of device sync and watch together, not written yet: they say so in [available], and every call fails. */
public class IosSyncSockets : SyncSockets {
    override val available: Boolean get() = false

    override fun tls(identity: DeviceIdentity): SyncTls = notOnIos("TLS 1.3 sockets for sync and watch together; Network.framework's NWConnection and NWListener have them")

    override fun probe(address: String, target: PeerAddress, identity: DeviceIdentity, timeoutMillis: Int): Probe = notOnIos("probing a sync peer")

    override fun splice(peer: Upstream, destination: Upstream): Unit = notOnIos("relaying a peer's connection")
}
