package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

/** Both directions of one connection to a peer, one [Message] at a time. */
internal interface MessageChannel {
    suspend fun send(m: Message)

    /** Null once the peer has closed its side. */
    suspend fun receive(): Message?
    fun close()

    /** How long [receive] waits for a frame before the connection counts as gone. */
    fun readTimeout(millis: Int) {}
}

/**
 * How the hellos went: [Ready] to pair or sync, or [Mismatch] when the versions differ, after which this side has said [Message.Bye].
 * [Tunnel]: the peer asked for a tunnel instead of saying hello (ADR 0007).
 */
internal sealed interface Greeting {
    data class Ready(val hello: Message.Hello) : Greeting
    data class Mismatch(val hello: Message.Hello, val problem: PeerProblem) : Greeting
    data class Tunnel(val request: Message.Tunnel) : Greeting
}

internal const val BYE_NOT_PAIRED = "not paired"

internal const val BYE_PAIRING_CLOSED = "pairing closed"
