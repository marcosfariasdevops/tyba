package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketUpstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import java.io.InputStream
import java.net.Socket

// why: SyncService bridges a tunnel's SSLSocket with the dialed Upstream's socket until the sync slice of #714 gives it a TLS socket interface;
// then these go with network/SocketUpstream.kt to jvmSharedMain and leave the CommonMainJdkAllowlist714 and 719 lists

/** The socket of an [Upstream] the platform opened. */
internal val Upstream.socket: Socket get() = (this as SocketUpstream).socket

/** The stream to read an [Upstream] from. */
internal val Upstream.input: InputStream get() = (this as SocketUpstream).input
