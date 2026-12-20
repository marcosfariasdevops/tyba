package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.IOException

internal class InMemoryWatchNetwork(
    private val scope: CoroutineScope,
    private val toHostMillis: Long = 0,
    private val toGuestMillis: Long = 0,
) {
    private val events = Channel<HostEvent>(Channel.UNLIMITED)
    private val guests = mutableMapOf<String, Endpoint>()

    val host: HostLink = object : HostLink {
        override val selfId = "host"
        override val events = this@InMemoryWatchNetwork.events.receiveAsFlow()

        override fun remove(id: String) = leave(id)

        override suspend fun send(to: String, frame: JsonObject) {
            guests[to]?.deliver(frame)
        }

        override suspend fun broadcast(frame: JsonObject) {
            guests.values.forEach { it.deliver(frame) }
        }
    }

    fun join(id: String): Endpoint {
        val guest = Endpoint(id)
        guests[id] = guest
        check(events.trySend(HostEvent.Joined(WatchPeer(id, id))).isSuccess)
        return guest
    }

    fun leave(id: String) {
        guests.remove(id)?.close()
        check(events.trySend(HostEvent.Left(id)).isSuccess)
    }

    fun end() {
        guests.values.forEach { it.close() }
        guests.clear()
        events.close()
    }

    internal inner class Endpoint(override val selfId: String) : GuestLink {
        private val inbox = Channel<JsonObject>(Channel.UNLIMITED)
        override val frames = inbox.receiveAsFlow()
        override val hostId = host.selfId

        var sendAttempts = 0
            private set
        var failSends = false

        override suspend fun send(frame: JsonObject) {
            sendAttempts++
            if (failSends) throw IOException("Connection closed")
            val copy = frame.onWire()
            scope.launch {
                delay(toHostMillis)
                if (!failSends) events.trySend(HostEvent.Frame(selfId, copy))
            }
        }

        fun deliver(frame: JsonObject) {
            val copy = frame.onWire()
            scope.launch {
                delay(toGuestMillis)
                inbox.trySend(copy)
            }
        }

        fun close() {
            failSends = true
            inbox.close()
        }
    }

    private fun JsonObject.onWire(): JsonObject = Json.parseToJsonElement(toString()).jsonObject
}
