package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.channels.Channel
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The in-memory [MessageChannel] adapter: a connection whose two ends are [a] and [b]. Every frame goes through the wire's JSON, as over TLS.
 * [relayFromA] and [relayFromB] decide what of each sent frame reaches the other end (the frame, nothing, or more) and may [cut] the connection.
 */
internal class Pipe {
    private val toA = Channel<String>(Channel.UNLIMITED)
    private val toB = Channel<String>(Channel.UNLIMITED)

    /** Every frame each end sent, in order, whatever the relay did with it. */
    val fromA = CopyOnWriteArrayList<Message>()
    val fromB = CopyOnWriteArrayList<Message>()

    var relayFromA: (Message) -> List<Message> = { listOf(it) }
    var relayFromB: (Message) -> List<Message> = { listOf(it) }

    val a: MessageChannel = End(toB, toA, fromA) { relayFromA(it) }
    val b: MessageChannel = End(toA, toB, fromB) { relayFromB(it) }

    /** Ends the connection: frames already sent still arrive, then both ends read the end of the stream and sending fails. */
    fun cut() {
        toA.close()
        toB.close()
    }

    private inner class End(
        private val out: Channel<String>,
        private val inbox: Channel<String>,
        private val sent: MutableList<Message>,
        private val relay: (Message) -> List<Message>,
    ) : MessageChannel {
        @OptIn(DelicateCoroutinesApi::class)
        override suspend fun send(m: Message) {
            if (out.isClosedForSend) throw IOException("Connection cut")
            sent += m
            for (x in relay(m)) if (out.trySend(wireJson.encodeToString(Message.serializer(), x)).isFailure) throw IOException("Connection cut")
        }

        override suspend fun receive(): Message? = inbox.receiveCatching().getOrNull()?.let { wireJson.decodeFromString(Message.serializer(), it) }

        override fun close() = cut()
    }
}
