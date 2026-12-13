package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketUpstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.splice
import java.io.InputStream
import java.net.Socket

/** The socket of an [Upstream] the platform opened. */
internal val Upstream.socket: Socket get() = (this as SocketUpstream).socket

/** The stream to read an [Upstream] from. */
internal val Upstream.input: InputStream get() = (this as SocketUpstream).input

internal actual fun spliceTunnel(peer: Upstream, destination: Upstream) {
    splice(peer.socket, peer.input, destination.socket, destination.input)
}
