package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DB_VERSION
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.BYE_NOT_PAIRED
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.Change
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceIdentity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.JsseSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.MAX_GREETING_FRAME_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.Message
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncTls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.TlsListener
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.TlsSocket
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.commitment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.newNonce
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.readMessage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncSocket
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.writeMessage
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okio.Buffer
import okio.BufferedSink
import okio.ForwardingSink
import okio.buffer
import okio.sink
import okio.source
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLSocket
import kotlin.coroutines.CoroutineContext
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchTransportTest {
    private val hosts = mutableListOf<WatchHost>()
    private val guests = mutableListOf<WatchGuest>()

    @AfterTest fun closeSessions() = runBlocking {
        guests.forEach { it.leave() }
        hosts.forEach { it.end() }
    }

    @Test fun comparesCodesAndCarriesOnlySessionFramesInBothDirections() = watchTest {
        val host = openHost()
        val guest = dial(host.loopbackInvite(), "  " + "G".repeat(80))
        host.events.test {
            val request = compare(host, guest)
            guest.confirm(true)
            guest.state.filterIsInstance<JoinState.Waiting>().first()
            host.accept(request.id)
            val joined = assertIs<HostEvent.Joined>(awaitItem())
            val frame = frame("s-play")
            host.broadcast(frame)
            val link = guest.state.filterIsInstance<JoinState.Joined>().first().link
            assertEquals("G".repeat(64), request.name)
            assertEquals(host.selfId, link.hostId)
            assertEquals(joined.peer, WatchPeer(link.selfId, request.name))
            link.frames.test { assertEquals(frame, awaitItem()) }
            link.send(frame)
            assertEquals(HostEvent.Frame(link.selfId, frame), awaitItem())
            host.end()
            assertEquals(WatchEnd.HOST_ENDED, ended(guest))
            assertEquals(HostEvent.Left(link.selfId), awaitItem())
            awaitComplete()
        }
    }

    @Test fun tokenlessConnectionsDoNotEvictAGuestComparingCodes() = watchTest {
        val host = openHost()
        val guest = dial(host.loopbackInvite())
        val request = compare(host, guest)
        val flood = List(20) { raw(host) }
        try {
            admit(host, guest, request)
        } finally {
            flood.forEach { it.close() }
        }
    }

    @Test fun stripsControlAndDirectionCharactersFromGuestNames() = watchTest {
        val host = openHost()
        val guest = dial(host.loopbackInvite(), "Ev\u202Eil\u0007 \u200Bguest")
        assertEquals("Evil guest", compare(host, guest).name)
    }

    @Test fun ignoresUnknownFramesFromAnAdmittedPeer() = watchTest {
        val host = openHost()
        raw(host).use { peer ->
            host.events.test {
                val request = admitRaw(host, peer)
                assertIs<HostEvent.Joined>(awaitItem())
                peer.write(frame("x-foo"))
                peer.write(frame("w-foo"))
                peer.write(frame("s-ready"))
                assertEquals(HostEvent.Frame(request.id, frame("s-ready")), awaitItem())
            }
        }
    }

    @Test fun syncFramesCloseBeforeAndAfterAdmissionWithoutChangingSyncRows() = watchTest {
        val library = testGraph()
        val host = library.watchTogether.host()
        try {
            val before = syncRows(library)
            for (message in syncMessages) {
                raw(host).use { peer ->
                    peer.socket.outputStream.sink().buffer().writeMessage(message)
                    peer.assertClosed()
                }
                raw(host).use { peer ->
                    admitRaw(host, peer)
                    peer.socket.outputStream.sink().buffer().writeMessage(message)
                    peer.assertClosed()
                    host.participants.first { it.isEmpty() }
                }
            }
            assertEquals(before, syncRows(library))
            assertTrue(library.db.sync().devices().isEmpty())
        } finally {
            library.watchTogether.end()
        }
    }

    @Test fun endingAnOldSessionDoesNotCloseItsReplacement() = watchTest {
        val watch = testGraph().watchTogether
        watch.host()
        val previous = assertNotNull(watch.active.value)
        val replacement = watch.host()
        val current = assertNotNull(watch.active.value)
        try {
            watch.end(previous)
            assertEquals(ActiveWatch.Hosting(replacement), watch.active.value)
            watch.end(current)
            assertNull(watch.active.value)
        } finally {
            watch.end()
        }
    }

    @Test fun deviceSyncAndWatchRejectEachOthersIdentities() = watchTest {
        val host = openHost()
        val library = testGraph()
        val sync = library.deviceSync
        sync.start()
        try {
            raw(host, sync.identity()).use { peer ->
                peer.socket.outputStream.sink().buffer().writeMessage(Message.Hello("Sync", DB_VERSION))
                peer.assertClosed()
            }
            val watchIdentity = DeviceIdentity.generate()
            raw(host, watchIdentity).use { admitRaw(host, it) }
            assertTrue(library.db.sync().devices().none { it.id == watchIdentity.id })
            val syncPort = assertNotNull(sync.boundPort.value)
            raw(syncPort, watchIdentity).use { peer ->
                peer.socket.outputStream.sink().buffer().writeMessage(Message.Hello("Watch", DB_VERSION))
                val input = peer.socket.inputStream.source().buffer()
                assertIs<Message.Hello>(input.readMessage(MAX_GREETING_FRAME_BYTES))
                assertEquals(Message.Bye(BYE_NOT_PAIRED), input.readMessage(MAX_GREETING_FRAME_BYTES))
            }
        } finally {
            sync.stop()
        }
    }

    @Test fun validatesFingerprintAndConsumesAnInviteEvenWhenDeclined() = watchTest {
        val host = openHost()
        val invite = host.loopbackInvite()
        assertNotEquals(invite.token, host.loopbackInvite().token)
        assertEquals(WatchEnd.WRONG_HOST, ended(dial(invite.copy(fingerprint = "00".repeat(32)))))
        assertEquals(WatchEnd.INVITE_REFUSED, ended(dial(invite.copy(token = "AAAAAAAAAAAAAAAAAAAAAA"))))
        val guest = dial(invite)
        host.decline(compare(host, guest).id)
        assertEquals(WatchEnd.DECLINED, ended(guest))
        assertEquals(WatchEnd.INVITE_REFUSED, ended(dial(invite)))
    }

    @Test fun hostClockDeterminesInviteExpiry() = watchTest {
        val now = AtomicLong(100L)
        val host = openHost(clock = now::get)
        val invite = host.loopbackInvite()
        assertEquals(now.get() + INVITE_TTL_MILLIS, invite.expiresAtMillis)
        now.set(invite.expiresAtMillis)
        assertEquals(WatchEnd.INVITE_REFUSED, ended(dial(invite)))
    }

    @Test fun codeMismatchAndUnansweredComparisonEndTheJoin() = watchTest {
        val host = openHost(timeouts = WatchTimeouts(handshakeMillis = 2_000))
        val guest = dial(host.loopbackInvite())
        compare(host, guest)
        guest.confirm(false)
        assertEquals(WatchEnd.MISMATCH, ended(guest))
        val waiting = dial(host.loopbackInvite())
        compare(host, waiting)
        assertEquals(WatchEnd.TIMEOUT, ended(waiting))
        host.requests.first { it.isEmpty() }
    }

    @Test fun rejectsAnOversizedGreetingWithoutWaitingForItsBody() = watchTest {
        val host = openHost()
        raw(host).use { peer ->
            DataOutputStream(peer.socket.outputStream).apply {
                writeInt(MAX_GREETING_FRAME_BYTES + 1)
                flush()
            }
            peer.assertClosed()
        }
    }

    @Test fun endAndIdleTimeoutCloseTheListener() = watchTest {
        val host = openHost()
        assertNotNull(host.port.value)
        val guest = dial(host.loopbackInvite())
        val request = compare(host, guest)
        admit(host, guest, request)
        // why: the guest hears that it is in before the host lists it, and an end between the two closes the link without a goodbye
        host.participants.first { peers -> peers.any { it.id == request.id } }
        host.end()
        assertEquals(WatchEnd.HOST_ENDED, ended(guest))
        // why: end() closes the listener before it clears the port, so a null port is the transport's own closed state; probing the OS port can fail while the socket is still being released
        assertNull(host.port.value)

        val idle = openHost(timeouts = WatchTimeouts(idleMillis = 200))
        assertNotNull(idle.port.value)
        idle.port.first { it == null }
    }

    @Test fun aGuestAdmittedAsTheHostEndsHearsThatItEnded() = watchTest {
        val admitting = CompletableDeferred<Unit>()
        lateinit var host: WatchHost
        val sockets = AdmissionSockets {
            admitting.complete(Unit)
            // why: the port clears as the end takes hold, so the end falls between the word to the guest and the host's list of guests
            runBlocking { host.port.first { it == null } }
        }
        host = openHost(sockets = sockets, ioDispatcher = GoodbyesLast())
        val guest = dial(host.loopbackInvite())
        coroutineScope {
            launch(hostEnd) {
                admitting.await()
                host.end()
            }
            val request = compare(host, guest)
            guest.confirm(true)
            host.accept(request.id)
            assertEquals(WatchEnd.HOST_ENDED, ended(guest))
        }
    }

    @Test fun removalAndReadTimeoutEachEmitLeft() = watchTest {
        val host = openHost(timeouts = WatchTimeouts(readMillis = 1_000))
        val guest = dial(host.loopbackInvite())
        host.events.test {
            val request = compare(host, guest)
            admit(host, guest, request)
            assertIs<HostEvent.Joined>(awaitItem())
            host.remove(request.id)
            assertEquals(WatchEnd.REMOVED, ended(guest))
            assertEquals(HostEvent.Left(request.id), awaitItem())
            raw(host).use { peer ->
                val silent = admitRaw(host, peer)
                assertIs<HostEvent.Joined>(awaitItem())
                assertEquals(HostEvent.Left(silent.id), awaitItem())
                peer.assertClosed()
            }
        }
    }

    @Test fun reportsWhichPeerNeedsAnUpdate() = watchTest {
        val host = openHost()
        val invite = host.loopbackInvite()
        assertEquals(WatchEnd.TOO_OLD_HERE, ended(dial(invite, protocol = 0)))
        assertEquals(WatchEnd.TOO_OLD_THERE, host.versionFailure.first { it != null })
        assertEquals(WatchEnd.INVITE_REFUSED, ended(dial(invite)))
        val oldHost = openHost(protocol = 0)
        assertEquals(WatchEnd.TOO_OLD_THERE, ended(dial(oldHost.loopbackInvite())))
        assertEquals(WatchEnd.TOO_OLD_HERE, oldHost.versionFailure.first { it != null })
        // why: an older protocol cannot decode the newer command, message or snapshot fields
        listOf(2, WATCH_PROTOCOL - 1).forEach { oldProtocol ->
            val previous = openHost(protocol = oldProtocol)
            assertEquals(WatchEnd.TOO_OLD_THERE, ended(dial(previous.loopbackInvite())))
            assertEquals(WatchEnd.TOO_OLD_HERE, previous.versionFailure.first { it != null })
        }
    }

    @Test fun holderReleasesAClosedSessionAndCapRefusesAnExtraGuest() = watchTest {
        val library = testGraph()
        val holder = library.watchTogether
        val first = holder.host()
        assertEquals(ActiveWatch.Hosting(first), holder.active.value)
        first.end()
        holder.active.first { it == null }
        val host = openHost(maxGuests = 1)
        val guest = holder.join(host.loopbackInvite(), "G")
        admit(host, guest, compare(host, guest))
        assertEquals(WatchEnd.FULL, ended(dial(host.loopbackInvite())))
        host.end()
        holder.active.first { it == null }
    }

    private fun watchTest(block: suspend () -> Unit) = runBlocking { withTimeout(15_000) { block() } }

    private suspend fun openHost(
        clock: () -> Long = System::currentTimeMillis,
        timeouts: WatchTimeouts = WatchTimeouts(),
        protocol: Int = WATCH_PROTOCOL,
        maxGuests: Int? = null,
        sockets: SyncSockets = JsseSyncSockets(),
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ): WatchHost = WatchHost("Host", sockets, preferredPort = 0, maxGuests = maxGuests, clock = clock, timeouts = timeouts, protocol = protocol, ioDispatcher = ioDispatcher).also {
        hosts += it
        it.open()
    }

    private suspend fun dial(invite: WatchInvite, name: String = "Guest", protocol: Int = WATCH_PROTOCOL): WatchGuest = WatchGuest(JsseSyncSockets(), protocol = protocol).also {
        guests += it
        it.join(invite, name)
    }

    private suspend fun WatchHost.loopbackInvite() = invite().copy(addresses = listOf("127.0.0.1:${port.value}"))

    private suspend fun compare(host: WatchHost, guest: WatchGuest): JoinRequest {
        val comparison = guest.state.filterIsInstance<JoinState.Compare>().first()
        val request = host.requests.first { it.isNotEmpty() }.single()
        assertEquals("Host", comparison.hostName)
        assertEquals(request.code, comparison.code)
        assertTrue(comparison.code.matches(Regex("[0-9]{6}")))
        return request
    }

    private suspend fun admit(host: WatchHost, guest: WatchGuest, request: JoinRequest): GuestLink {
        guest.confirm(true)
        guest.state.filterIsInstance<JoinState.Waiting>().first()
        host.accept(request.id)
        return guest.state.filterIsInstance<JoinState.Joined>().first().link
    }

    private suspend fun ended(guest: WatchGuest): WatchEnd = guest.state.filterIsInstance<JoinState.Ended>().first().reason

    private suspend fun admitRaw(host: WatchHost, peer: RawWatchPeer): JoinRequest {
        val invite = host.loopbackInvite()
        peer.write(
            buildJsonObject {
                put("type", "w-hello")
                put("protocol", WATCH_PROTOCOL)
                put("name", "Raw guest")
                put("token", invite.token)
            },
        )
        assertEquals("w-hello", peer.type())
        val nonce = newNonce()
        peer.write(frame("w-commit", "hash", commitment(nonce)))
        assertEquals("w-nonce", peer.type())
        peer.write(frame("w-reveal", "nonce", Base64.encode(nonce)))
        val request = host.requests.first { requests -> requests.any { it.id == peer.id } }.first { it.id == peer.id }
        host.accept(request.id)
        peer.write(
            buildJsonObject {
                put("type", "w-confirm")
                put("accepted", true)
            },
        )
        assertEquals("w-confirm", peer.type())
        assertEquals("w-admitted", peer.type())
        return request
    }

    private suspend fun syncRows(library: TestGraph) = library.db.sync().let { dao ->
        listOf(dao.devices(), dao.observePeers().first(), dao.state(), dao.lastSeq())
    }

    private fun raw(host: WatchHost, identity: DeviceIdentity = DeviceIdentity.generate()) = raw(assertNotNull(host.port.value), identity)

    private fun raw(port: Int, identity: DeviceIdentity): RawWatchPeer = RawWatchPeer(
        syncContext(identity).syncSocket().apply {
            soTimeout = 5_000
            connect(InetSocketAddress("127.0.0.1", port), 1_000)
            startHandshake()
        },
        identity.id,
    )

    private companion object {
        val syncMessages = listOf(
            Message.Hello("Sync", DB_VERSION),
            Message.Pull(0, listOf("settings")),
            Message.Changes(listOf(Change("settings", "[]", 1, "sync", deleted = true)), more = false, upTo = 1),
            Message.Now(null),
            Message.Commit("commitment"),
            Message.Nonce("nonce"),
            Message.Reveal("reveal"),
            Message.Confirm(true),
            Message.Pace(30_000),
            Message.Ping,
            Message.Tunnel("example.test", 443),
            Message.TunnelOpen,
            Message.Offer(false),
            Message.Bye("left"),
        )
    }
}

private fun frame(type: String, field: String = "data", value: String = "value"): JsonObject = buildJsonObject {
    put("type", type)
    put(field, value)
}

/** The real sockets for a host, with [onAdmission] run while the host tells a guest that it is in. */
private class AdmissionSockets(private val real: SyncSockets = JsseSyncSockets(), private val onAdmission: () -> Unit) : SyncSockets by real {
    override fun tls(identity: DeviceIdentity): SyncTls = real.tls(identity).let { tls ->
        object : SyncTls by tls {
            override fun watchListener(port: Int): TlsListener = tls.watchListener(port).let { listener ->
                object : TlsListener by listener {
                    override fun accept(): TlsSocket = AdmissionSocket(listener.accept(), onAdmission)
                }
            }
        }
    }
}

private class AdmissionSocket(private val real: TlsSocket, private val onAdmission: () -> Unit) : TlsSocket by real {
    override val output: BufferedSink by lazy {
        val frames = object : ForwardingSink(real.output) {
            override fun write(source: Buffer, byteCount: Long) {
                val admission = "w-admitted" in source.copy().readUtf8()
                super.write(source, byteCount)
                if (admission) onAdmission()
            }
        }
        frames.buffer()
    }
}

/** Names the coroutine that ends a host, and with it the goodbyes that the end starts, for [GoodbyesLast]. */
private val hostEnd = CoroutineName("host end")

/** A host's threads, on which the goodbyes of its end start only once nothing else of the host has anything left to run. */
private class GoodbyesLast(private val real: CoroutineDispatcher = Dispatchers.IO) : CoroutineDispatcher() {
    private val held = mutableListOf<Pair<CoroutineContext, Runnable>>()
    private var ending = false
    private var running = 0

    @Synchronized
    override fun dispatch(context: CoroutineContext, block: Runnable) {
        if (context[CoroutineName] != hostEnd) {
            running++
            real.dispatch(
                context,
                Runnable {
                    try {
                        block.run()
                    } finally {
                        ran()
                    }
                },
            )
        } else if (ending && running > 0) {
            held += context to block
        } else {
            // why: the first is the end itself, which the host's other work waits for
            ending = true
            real.dispatch(context, block)
        }
    }

    // why: what a block starts is dispatched before the block is over, so the count reaches zero only when the host is done or waits
    @Synchronized
    private fun ran() {
        running--
        if (running > 0) return
        held.forEach { (context, block) -> real.dispatch(context, block) }
        held.clear()
    }
}

private class RawWatchPeer(val socket: SSLSocket, val id: String) : AutoCloseable {
    private val input = DataInputStream(socket.inputStream)
    private val output = DataOutputStream(socket.outputStream)

    fun write(frame: JsonObject) {
        val bytes = frame.toString().encodeToByteArray()
        output.writeInt(bytes.size)
        output.write(bytes)
        output.flush()
    }

    fun type(): String = Json.decodeFromString<JsonObject>(ByteArray(input.readInt()).also { input.readFully(it) }.decodeToString()).getValue("type").toString().trim('"')

    // why: an admitted peer may already have session frames on the way (the holder's session sends its state on Joined); skip them until the end
    fun assertClosed() {
        while (true) {
            // why: the close can also cut a session frame short
            val frame = try {
                ByteArray(input.readInt()).also { input.readFully(it) }.decodeToString()
            } catch (_: java.io.EOFException) {
                return
            }
            assertTrue(frame.contains("\"type\":\"s-"), "Expected only session frames before the close, got $frame")
        }
    }

    override fun close() = socket.close()
}
