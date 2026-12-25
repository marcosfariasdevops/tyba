package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.ktor.utils.io.ByteChannel
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import okio.IOException

/** One end of an in-memory connection. */
internal class PipeEnd(override val input: ByteChannel, override val output: ByteChannel) : Connection {
    var closed = false
        private set

    override fun close() {
        closed = true
        input.cancel(null)
        output.close()
    }
}

/** The two ends of an in-memory connection. */
internal fun pipe(): Pair<PipeEnd, PipeEnd> {
    val there = ByteChannel()
    val back = ByteChannel()
    return PipeEnd(back, there) to PipeEnd(there, back)
}

/** What a [PipeSockets] address does with a connection. */
internal enum class Peer { ACCEPTS, REFUSES, SILENT }

/** [Sockets] in memory, over pipes. Here and not in `:testing`, which cannot see the internal types it implements. */
internal class PipeSockets(private val names: Map<String, List<List<String>>> = emptyMap(), private val peers: Map<String, Peer> = emptyMap()) : Sockets {
    /** Each name asked for, in order. */
    val resolved = mutableListOf<String>()

    /** Each address a connection was tried to, as `address:port`. */
    val tried = mutableListOf<String>()

    /** Our end and the peer's end of each connection made. */
    val made = mutableListOf<Pair<PipeEnd, PipeEnd>>()

    /** What the peer of each new connection runs. */
    var onConnect: (PipeEnd) -> Unit = {}

    val clients = Channel<Connection>(Channel.UNLIMITED)
    var listening = 0
    var listenerClosed = false

    /** Each address listened on, in order, as `address:port`. */
    val listenedOn = mutableListOf<String>()

    /** The addresses nobody can listen on, as `address:port`: another program has the port, or the device lacks the address. */
    val taken = mutableSetOf<String>()

    /** How many listeners are open. */
    var open = 0

    override suspend fun connect(address: IpAddress, port: Int): Connection {
        tried += "${address.hostAddress}:$port"
        when (peers[address.hostAddress] ?: Peer.ACCEPTS) {
            Peer.ACCEPTS -> Unit
            Peer.REFUSES -> throw IOException("refused")
            Peer.SILENT -> awaitCancellation()
        }
        val ends = pipe()
        made += ends
        onConnect(ends.second)
        return ends.first
    }

    /** The answers of [names] for [host], a new one at each call as a rebinding name gives. */
    override suspend fun resolve(host: String): List<IpAddress> {
        val answers = names[host] ?: throw IOException("cannot resolve $host")
        val turn = resolved.count { it == host }
        resolved += host
        return answers[minOf(turn, answers.size - 1)].map(::resolveLiteral)
    }

    override fun listen(port: Int, address: String): Listener {
        val at = "$address:$port"
        if (at in taken) throw IOException("cannot listen on $at")
        listening++
        listenedOn += at
        open++
        return object : Listener {
            override val port = if (port == 0) 4321 else port
            private var closed = false

            override suspend fun accept(): Connection = clients.receiveCatching().getOrNull() ?: throw IOException("the socket is gone")

            override fun close() {
                if (!closed) open--
                closed = true
                listenerClosed = open == 0
            }
        }
    }

    /** Connects a client to the listener and returns its end. */
    fun client(): PipeEnd = pipe().let { (ours, theirs) ->
        clients.trySend(theirs)
        ours
    }
}
