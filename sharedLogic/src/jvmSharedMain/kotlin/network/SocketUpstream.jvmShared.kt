package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.io.InputStream
import java.net.Socket
import kotlin.concurrent.thread

/** An [Upstream] on [socket]; [input] is the stream to read it from (it may hold bytes already read past a reply). */
public class SocketUpstream(public val socket: Socket, public val input: InputStream) : Upstream() {
    override fun close(): Unit = socket.close()
}

/** An [Upstream] on [socket], read from [input]. */
public fun Upstream(socket: Socket, input: InputStream): Upstream = SocketUpstream(socket, input)

// why: a socket closed from another thread refuses its stream too, which must end the copy and not the process
private fun pipe(from: InputStream, to: Socket) {
    val _ = runCatching {
        val output = to.getOutputStream()
        from.copyTo(output)
        output.flush()
    }
}

// why: a TLS socket cannot always half-close (Android's provider refuses), so closing it is how the end reaches the other side
private fun Socket.endOutput() {
    runCatching { shutdownOutput() }.onFailure { val _ = runCatching { close() } }
}

/** Copies bytes both ways between [a] and [b] until both directions end; returns when they have. */
public fun splice(a: Socket, aInput: InputStream, b: Socket, bInput: InputStream) {
    val down = thread(isDaemon = true) {
        pipe(bInput, a)
        a.endOutput()
    }
    pipe(aInput, b)
    b.endOutput()
    down.join()
}
