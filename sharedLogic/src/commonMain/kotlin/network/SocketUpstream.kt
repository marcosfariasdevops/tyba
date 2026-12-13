package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import kotlin.concurrent.thread

// why: SyncService still bridges its SSLSocket tunnels with these until the sync slice of #714 gives it a TLS socket interface;
// then this file moves to jvmSharedMain unchanged and leaves the CommonMainJdkAllowlist714 and 719 lists

/** An [Upstream] on [socket]; [input] is the stream to read it from (it may hold bytes already read past a reply). */
public class SocketUpstream(public val socket: Socket, public val input: InputStream) : Upstream {
    override fun close(): Unit = socket.close()
}

/** An [Upstream] on [socket], read from [input]. */
public fun Upstream(socket: Socket, input: InputStream): Upstream = SocketUpstream(socket, input)

private fun pipe(from: InputStream, to: OutputStream) {
    runCatching {
        from.copyTo(to)
        to.flush()
    }
}

// why: a TLS socket cannot always half-close (Android's provider refuses), so closing it is how the end reaches the other side
private fun Socket.endOutput() {
    runCatching { shutdownOutput() }.onFailure { runCatching { close() } }
}

/** Copies bytes both ways between [a] and [b] until both directions end; returns when they have. */
public fun splice(a: Socket, aInput: InputStream, b: Socket, bInput: InputStream) {
    val down = thread(isDaemon = true) {
        pipe(bInput, a.getOutputStream())
        a.endOutput()
    }
    pipe(aInput, b.getOutputStream())
    b.endOutput()
    down.join()
}
