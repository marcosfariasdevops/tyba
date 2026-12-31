package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingUnlessCancelled
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DB_VERSION
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.DeviceFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.Retention
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLSocket
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

private class Node(
    name: String,
    greetingTimeoutMillis: Int = 15_000,
    host: SyncHost = SyncHost(deviceName = name),
    clock: () -> Long = { System.currentTimeMillis() },
    dialEveryMillis: Long = 100,
) {
    val library: TestGraph = testGraph(clock = clock, syncHost = host)
    val sync = SyncService(library.db, library.prefs, library.syncHost, library.clock, library.syncSockets, library.network, library.loopbackProxies, platformName = name, port = 0, dialEveryMillis = dialEveryMillis, greetingTimeoutMillis = greetingTimeoutMillis)
    suspend fun address() = "127.0.0.1:${sync.boundPort.first { it != null }}"
    suspend fun id() = sync.identity().id
}

private suspend fun <T> eventually(block: suspend () -> T?): T = withTimeout(10_000) {
    while (true) {
        block()?.let { return@withTimeout it }
        kotlinx.coroutines.delay(50)
    }
    @Suppress("UNREACHABLE_CODE")
    error("unreachable")
}

private suspend fun pair(a: Node, b: Node) {
    b.sync.openPairing()
    a.sync.pair(b.address())
    val codeA = eventually { a.sync.pairing.value as? PairingState.Compare }
    val codeB = eventually { b.sync.pairing.value as? PairingState.Compare }
    assertEquals(codeA.code, codeB.code)
    a.sync.answer(codeA.peerId, true)
    b.sync.answer(codeB.peerId, true)
    eventually { a.sync.pairing.value as? PairingState.Paired }
    eventually { b.sync.pairing.value as? PairingState.Paired }
}

class SyncServiceTest {
    private val threads = TestThreads()

    // why: a TLS connection to the node from a device it has never seen
    private suspend fun stranger(to: Node, identity: DeviceIdentity = DeviceIdentity.generate()): TlsSocket = threads.run {
        val port = checkNotNull(to.sync.boundPort.first { it != null })
        to.library.syncSockets.tls(identity).syncSocket().apply {
            connect(PeerAddress("127.0.0.1", port), 5_000)
            // why: room for a TLS handshake on a loaded CI machine, and still under the 15 s greeting timeout, so a read timeout means B kept the connection
            soTimeout = 10_000
            startHandshake()
        }
    }

    // why: iOS gives an app that left the screen about 30 s, and every wait a stop could get stuck in (greeting 15 s, dial 90 s, pairing 180 s) is longer than this
    private suspend fun assertStopsSoon(node: Node) {
        val took = measureTime { node.sync.stop() }
        assertTrue(took < 8.seconds, "stop() took $took")
        assertFalse(node.sync.isRunning)
    }

    private val nodes = mutableListOf<Node>()
    private fun node(
        name: String,
        greetingTimeoutMillis: Int = 15_000,
        host: SyncHost = SyncHost(deviceName = name),
        clock: () -> Long = { System.currentTimeMillis() },
        dialEveryMillis: Long = 100,
    ) = Node(name, greetingTimeoutMillis, host, clock, dialEveryMillis).also { nodes += it }

    // why: a node that believes it is in A's group while A does not know it, so A answers every session with Bye("not paired")
    private suspend fun strangerThatBelievesItIsPaired(clock: () -> Long): Pair<Node, Node> {
        val a = node("A")
        val b = node("B")
        val stranger = node("Stranger", clock = clock)
        pair(a, b)
        stranger.sync.start()
        stranger.library.db.sync().putDevice(SyncDevice(a.id(), "A", a.sync.identity().certificateText, 0))
        stranger.sync.setAddress(a.id(), a.address())
        eventually { stranger.sync.status.value[a.id()]?.problem.takeIf { it == PeerProblem.NOT_PAIRED_THERE } }
        return a to stranger
    }

    @AfterTest fun stop() = runBlocking {
        nodes.forEach { it.sync.stop() }
        threads.close()
    }

    @Test fun closeCancelsTheScopeWhileStopKeepsItReusable() = runBlocking<Unit> {
        val service = node("A").sync
        service.start()
        assertTrue(service.isRunning)
        service.stop()
        assertFalse(service.isRunning)
        service.start()
        assertTrue(service.isRunning)
        service.close()
        assertFalse(service.isRunning)
        assertNull(service.boundPort.value)
        assertFalse(service.discovering.value)
        // why: only close() permanently cancels the scope; stop() must leave later starts working
        service.start()
        assertFalse(service.isRunning)
    }

    // why: a device that iOS is about to suspend must not leave its peers waiting for a read to time out, or count as one that failed (#1704)
    @Test fun stoppingTellsTheConnectedDevices() = runBlocking<Unit> {
        val a = node("A")
        a.sync.start()
        val peer = DeviceIdentity.generate()
        a.library.db.sync().putDevice(SyncDevice(peer.id, "Peer", peer.certificateText, 0))
        val channel = SocketChannel(stranger(a, peer))
        assertIs<Message.Hello>(channel.receive())
        channel.send(Message.Hello("Peer", DB_VERSION))
        eventually { a.sync.status.value[peer.id]?.takeIf { it.connected } }
        a.sync.stop()
        var last: Message? = null
        while (last !is Message.Bye) last = assertNotNull(channel.receive(), "closed without a Bye")
        assertEquals(Message.Bye(BYE_RESTART), last)
        assertNull(channel.receive())
        channel.close()
    }

    @Test fun stoppingDoesNotWaitForConnectionsThatAreStillGreeting() = runBlocking<Unit> {
        val a = node("A")
        a.sync.start()
        val port = checkNotNull(a.sync.boundPort.first { it != null })
        val silent = threads.run { java.net.Socket("127.0.0.1", port) }
        val channel = SocketChannel(stranger(a))
        assertIs<Message.Hello>(channel.receive())
        assertStopsSoon(a)
        // why: the stop closed it, so the read ends at once instead of at its own timeout
        assertTrue(runCatchingUnlessCancelled { channel.receive() }.let { it.getOrNull() == null && it.exceptionOrNull() !is SocketTimeoutException })
        channel.close()
        silent.close()
    }

    // why: iOS closes sync while the person reads the code on the other device, and the dialog must not go on asking about an exchange that is gone (#1794)
    @Test fun stoppingEndsAPairingThatWaitsForTheOtherDevice() = runBlocking<Unit> {
        val b = node("B")
        b.sync.openPairing()
        val peer = DeviceIdentity.generate()
        val channel = SocketChannel(stranger(b, peer))
        val nonce = newNonce()
        assertIs<Message.Hello>(channel.receive())
        channel.send(Message.Hello("Peer", DB_VERSION, pairing = true))
        channel.send(Message.Commit(commitment(nonce)))
        assertIs<Message.Nonce>(channel.receive())
        channel.send(Message.Reveal(Base64.encode(nonce)))
        eventually { b.sync.pairing.value as? PairingState.Compare }
        b.sync.answer(peer.id, true)
        assertEquals(Message.Confirm(true), channel.receive())
        eventually { b.sync.pairing.value as? PairingState.Waiting }
        assertStopsSoon(b)
        assertEquals(PairingState.Failed(PairingFailure.PROTOCOL), b.sync.pairing.value)
        channel.close()

        // why: the slot of the exchange that was cut off is free again
        val a = node("A")
        pair(a, b)
    }

    @Test fun anOpenPairingOutlivesAStop() = runBlocking<Unit> {
        val b = node("B")
        b.sync.openPairing()
        b.sync.stop()
        assertEquals(PairingState.Open, b.sync.pairing.value)
    }

    @Test fun stoppingEndsADialThatGetsNoAnswer() = runBlocking<Unit> {
        val a = node("A")
        a.sync.start()
        java.net.ServerSocket(0).use { mute ->
            val peer = DeviceIdentity.generate()
            a.sync.setAddress(peer.id, "127.0.0.1:${mute.localPort}")
            a.library.db.sync().putDevice(SyncDevice(peer.id, "Peer", peer.certificateText, 0))
            threads.run {
                mute.soTimeout = 10_000
                mute.accept()
            }.use { assertStopsSoon(a) }
            // why: the member did not fail, this device stopped, so the next start dials it at once
            assertTrue(a.sync.backoffDue(peer.id))
            assertFalse(a.sync.status.value[peer.id]?.unreachable == true)
        }
    }

    // why: a worker or an app that leaves the screen cancels a stop while its goodbye is on the way, and the next stop finds nothing running to clean up (#1794)
    @Test fun aStopWhoseCallerIsCancelledStillFinishes() = runBlocking<Unit> {
        var stops = 0
        val discovery = object : Discovery {
            override val found: StateFlow<List<Found>> = MutableStateFlow(emptyList())
            override fun start(deviceId: String, name: String, port: Int) {}
            override fun stop() {
                stops++
            }
        }
        val a = node("A", host = SyncHost(discovery = discovery, deviceName = "A"))
        val b = node("B")
        pair(a, b)
        eventually { a.sync.status.value[b.id()]?.takeIf { it.connected } }
        launch(start = CoroutineStart.UNDISPATCHED) { a.sync.stop() }.cancelAndJoin()
        assertEquals(1, stops)
        assertFalse(a.sync.discovering.value)
        assertTrue(a.sync.status.value.values.none { it.connected })
        a.sync.start()
        assertTrue(a.sync.isRunning)
    }

    @Test fun aStartCancelledWhileItBindsLeavesNothingBound() = runBlocking<Unit> {
        // why: UploadsWorker and the keep-alive service cancel a start that is under way; what it opened must not outlive it
        var cancelOnce = true
        val discovery = object : Discovery {
            override val found: StateFlow<List<Found>> = MutableStateFlow(emptyList())
            override fun start(deviceId: String, name: String, port: Int) {
                if (cancelOnce) {
                    cancelOnce = false
                    throw CancellationException("the start was cancelled")
                }
            }
            override fun stop() {}
        }
        val a = node("Desktop", host = SyncHost(discovery = discovery, deviceName = "Desktop"))
        assertFailsWith<CancellationException> { a.sync.start() }
        assertNull(a.sync.boundPort.value)
        assertFalse(a.sync.isRunning)
        a.sync.start()
        assertNotNull(a.sync.boundPort.value)
        assertTrue(a.sync.isRunning)
        a.sync.stop()
        assertNull(a.sync.boundPort.value)
    }

    @Test fun aRefusedSearchIsTriedAgainWhenTheNetworkOrThePersonSaysSo() = runBlocking<Unit> {
        var tries = 0
        val discovery = object : Discovery {
            override val found: StateFlow<List<Found>> = MutableStateFlow(emptyList())
            override val refused = MutableStateFlow(true)
            override fun start(deviceId: String, name: String, port: Int) {}
            override fun stop() {}
            override fun retry() {
                tries++
                refused.value = false
            }
        }
        val a = node("Phone", host = SyncHost(discovery = discovery, deviceName = "Phone"))
        assertTrue(a.sync.localNetworkRefused.value)
        a.sync.networkChanged()
        assertFalse(a.sync.localNetworkRefused.value)
        a.sync.searchAgain()
        assertEquals(2, tries)
    }

    @Test fun idleConnectionsDoNotHoldOffPairing() = runBlocking<Unit> {
        val a = node("Desktop")
        val b = node("Phone", greetingTimeoutMillis = 300)
        b.sync.start()
        val port = checkNotNull(b.sync.boundPort.first { it != null })
        val idle = threads.run { List(4) { java.net.Socket("127.0.0.1", port) } }
        try {
            kotlinx.coroutines.delay(1_000)
            pair(a, b)
        } finally {
            idle.forEach { val _ = runCatching { it.close() } }
        }
    }

    @Test fun pairedDevicesSyncBothWays() = runBlocking<Unit> {
        val a = node("Desktop")
        val b = node("Phone")
        a.library.db.subscriptions().upsert(Subscription("yt", "before", "Before pairing"))
        pair(a, b)
        assertEquals(listOf("Phone"), a.sync.devices().first().map { it.name })
        assertEquals(listOf("Desktop"), b.sync.devices().first().map { it.name })

        eventually { b.library.db.subscriptions().get("yt", "before") }
        b.library.db.subscriptions().upsert(Subscription("yt", "after", "From the phone"))
        eventually { a.library.db.subscriptions().get("yt", "after") }
        assertTrue(a.sync.status.value.getValue(b.id()).connected)
    }

    @Test fun historyCarriesTheDeviceItWasWatchedOn() = runBlocking<Unit> {
        val a = node("Desktop")
        val b = node("Phone")
        pair(a, b)
        val item = PlayItem("yt", "v", ContentType.VIDEO, "V", "u")
        // why: the library's own service reads the identity the node's service stored, so both name the same device
        assertEquals(a.id(), a.library.deviceSync.identity().id)
        a.library.history.recordProgress(item, 30_000, 100_000, live = false)
        a.library.history.recordWatch(item, 1, 30_000)
        val row = eventually { b.library.db.history().get("yt", "v") }
        assertEquals(a.id() to "Desktop", row.deviceId to row.deviceName)
        val session = eventually { b.library.db.watchSessions().list().singleOrNull() }
        assertEquals(a.id(), session.deviceId)
        assertEquals(listOf("v"), b.library.history.entries(device = DeviceFilter.On(a.id())).first().map { it.itemId })
    }

    @Test fun prunedHistoryRowsStayOnThePeer() = runBlocking<Unit> {
        val a = node("Desktop")
        val b = node("Phone")
        pair(a, b)
        val day = 24L * 60 * 60 * 1000
        a.library.db.history().upsert(HistoryEntry("yt", "old", ContentType.VIDEO, "old", "u", lastWatchedAtMillis = 1_000))
        a.library.db.history().upsert(HistoryEntry("yt", "new", ContentType.VIDEO, "new", "u", lastWatchedAtMillis = 400 * day))
        eventually { b.library.db.history().get("yt", "old") }
        eventually { b.library.db.history().get("yt", "new") }
        a.library.prefs.set(HistoryKeepPref, Retention.DAYS_30)
        assertEquals(1, a.library.history.prune(nowMillis = 401 * day))
        a.library.db.history().upsert(HistoryEntry("yt", "marker", ContentType.VIDEO, "marker", "u", lastWatchedAtMillis = 401 * day))
        eventually { b.library.db.history().get("yt", "marker") }
        assertNotNull(b.library.db.history().get("yt", "old"))
        assertNotNull(b.library.db.history().get("yt", "new"))
    }

    @Test fun bothSidesShowThePeersAddress() = runBlocking<Unit> {
        val a = node("Desktop")
        val b = node("Phone")
        pair(a, b)
        val dialer = eventually { a.sync.status.value[b.id()]?.takeIf { it.connected } }
        val listener = eventually { b.sync.status.value[a.id()]?.takeIf { it.connected } }
        assertEquals(b.address(), dialer.address)
        assertEquals("127.0.0.1", listener.address)
    }

    @Test fun aTypeSwitchedBackOnArrivesInFullBothWays() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        fun watched(id: String) = HistoryEntry("yt", id, ContentType.VIDEO, id, "u", lastWatchedAtMillis = 1)
        b.sync.selection.setSyncs(SyncType.HISTORY, false)
        a.library.db.history().upsert(watched("there"))
        b.library.db.history().upsert(watched("here"))
        pair(a, b)
        a.library.db.subscriptions().upsert(Subscription("yt", "marker", "Marker"))
        eventually { b.library.db.subscriptions().get("yt", "marker") }
        assertNull(b.library.db.history().get("yt", "there"))
        assertNull(a.library.db.history().get("yt", "here"))
        val off = b.sync.overview().first { o -> o.types.any { it.type == SyncType.HISTORY && !it.on } }
        assertEquals(1, off.types.single { it.type == SyncType.HISTORY }.rows)
        assertEquals(listOf(a.id()), off.peers.map { it.device.id })

        b.sync.selection.setSyncs(SyncType.HISTORY, true)
        eventually { b.library.db.history().get("yt", "there") }
        eventually { a.library.db.history().get("yt", "here") }
        eventually<Boolean> { b.library.prefs.prefValue(RefetchPref).isEmpty().takeIf { it } }
    }

    @Test fun catchUpWaitsForAMemberThatWasAway() = runBlocking<Unit> {
        val a = node("Desktop")
        val b = node("Phone")
        pair(a, b)
        eventually { a.sync.status.value[b.id()]?.takeIf { it.caughtUp } }
        a.sync.stop()
        b.library.db.subscriptions().upsert(Subscription("yt", "away", "Added while away"))
        a.sync.start()
        assertTrue(a.sync.catchUp(10_000))
        assertNotNull(a.library.db.subscriptions().get("yt", "away"))
    }

    @Test fun pauseHoldsChangesUntilResumed() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        pair(a, b)
        b.library.prefs.set(SyncPausedPref, true)
        val aid = a.id()
        b.library.db.subscriptions().upsert(Subscription("yt", "held", "Held"))
        a.library.db.subscriptions().upsert(Subscription("yt", "waits", "Waits"))
        kotlinx.coroutines.delay(1_000)
        eventually { b.sync.status.value[aid]?.takeIf { it.connected && it.caughtUp } }
        assertNull(a.library.db.subscriptions().get("yt", "held"))
        assertNull(b.library.db.subscriptions().get("yt", "waits"))

        b.library.prefs.set(SyncPausedPref, false)
        eventually { a.library.db.subscriptions().get("yt", "held") }
        eventually<Subscription> { b.library.db.subscriptions().get("yt", "waits") }
    }

    // why: each restart used to end the peer's session with an error soon after it began, which it took for a failed dial and backed off 15 s
    @Test fun restartingTheSessionsReconnectsAtOnce() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        pair(a, b)
        val aid = a.id()
        repeat(3) {
            eventually { b.sync.status.value[aid]?.takeIf { it.connected && it.caughtUp } }
            b.sync.syncNow()
        }
        b.library.db.subscriptions().upsert(Subscription("yt", "after", "After"))
        eventually<Subscription> { a.library.db.subscriptions().get("yt", "after") }
    }

    @Test fun aThirdDeviceJoinsTheWholeGroup() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        val c = node("C")
        pair(a, b)
        pair(c, b)
        val cid = c.id()
        eventually { a.sync.devices().first().firstOrNull { it.id == cid } }
        a.sync.setAddress(cid, c.address())
        c.library.db.subscriptions().upsert(Subscription("yt", "x", "From C"))
        assertEquals("From C", eventually { a.library.db.subscriptions().get("yt", "x") }.name)
    }

    @Test fun pairingSkipsAddressesThatLeadNowhereOrBackHere() = runBlocking<Unit> {
        val a = node("Phone")
        val b = node("Desktop")
        a.sync.start()
        val dead = java.net.ServerSocket(0).use { it.localPort }
        b.sync.openPairing()
        a.sync.pair("127.0.0.1:$dead", a.address(), b.address())
        eventually { a.sync.pairing.value as? PairingState.Compare }
        assertEquals(b.id(), (a.sync.pairing.value as PairingState.Compare).peerId)
    }

    @Test fun pairingNeedsTheOtherSideOpen() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        b.sync.start()
        a.sync.pair(b.address())
        assertEquals(PairingFailure.CLOSED, eventually { (a.sync.pairing.value as? PairingState.Failed)?.reason })
    }

    @Test fun aStrangerGetsNothing() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        val stranger = node("Stranger")
        pair(a, b)
        a.library.db.subscriptions().upsert(Subscription("yt", "secret", "Secret"))
        stranger.sync.start()
        stranger.library.db.sync().putDevice(SyncDevice(a.id(), "A", a.sync.identity().certificateText, 0))
        stranger.sync.setAddress(a.id(), a.address())
        eventually { stranger.sync.status.value[a.id()]?.problem }
        assertNull(stranger.library.db.subscriptions().get("yt", "secret"))
    }

    @Test fun aMemberThatSaysNotPairedIsBackedOff() = runBlocking<Unit> {
        val now = java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis())
        val (a, stranger) = strangerThatBelievesItIsPaired { now.get() }
        eventually { true.takeIf { !stranger.sync.backoffDue(a.id()) } }
        now.addAndGet(DIAL_BASE_MILLIS + 1)
        assertTrue(stranger.sync.backoffDue(a.id()))
    }

    @Test fun catchUpDoesNotWaitForAMemberThatCannotAnswer() = runBlocking<Unit> {
        val (_, stranger) = strangerThatBelievesItIsPaired { System.currentTimeMillis() }
        assertTrue(stranger.sync.awaitCaughtUp(60_000))
    }

    @Test fun aDeviceRemovedElsewhereIsForgottenHere() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        val c = node("C")
        pair(a, b)
        pair(c, b)
        val cid = c.id()
        eventually { a.sync.devices().first().firstOrNull { it.id == cid } }
        eventually { b.sync.status.value[cid]?.takeIf { it.connected } }
        b.library.prefs.set(RefetchPref, mapOf(cid to setOf(SyncType.entries.first())))
        a.sync.remove(cid)
        withTimeout(10_000) { b.sync.devices().first { list -> list.none { it.id == cid } } }
        eventually { b.library.db.sync().removed(cid) }
        eventually { true.takeIf { cid !in b.sync.status.value && b.library.db.sync().peer(cid) == null } }
        eventually { true.takeIf { cid !in b.library.prefs.prefValue(RefetchPref) && cid !in b.library.prefs.prefValue(PeerDetailsPref) } }

        c.sync.rename("Renamed")
        c.sync.networkChanged()
        eventually { c.sync.status.value[b.id()]?.problem.takeIf { it == PeerProblem.NOT_PAIRED_THERE } }
        assertTrue(b.sync.devices().first().none { it.id == cid })
        assertTrue(a.sync.devices().first().none { it.id == cid })
    }

    @Test fun nothingSyncsAfterStop() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        pair(a, b)
        eventually { a.sync.status.value[b.id()]?.takeIf { it.connected } }
        a.sync.stop()
        b.sync.networkChanged()
        eventually { true.takeIf { b.sync.status.value[a.id()]?.connected != true } }
        assertTrue(a.sync.status.value.values.none { it.connected })
        assertTrue(!a.sync.isRunning)
    }

    @Test fun aStrangersBigFrameIsRefusedBeforeItIsRead() = runBlocking<Unit> {
        val b = node("B")
        b.sync.start()
        val socket = stranger(b)
        threads.run {
            assertIs<Message.Hello>(SocketChannel(socket).receive())
            socket.output.apply {
                writeInt(MAX_FRAME_BYTES)
                flush()
            }
            val read = runCatching { socket.input.readByte().toInt() }
            assertTrue(read.getOrNull() == -1 || read.exceptionOrNull().let { it is IOException && it !is SocketTimeoutException }, "still reading: $read")
        }
    }

    @Test fun aFullAddressLosesItsOldestSilentConnection() = runBlocking<Unit> {
        val b = node("B")
        b.sync.start()
        val port = checkNotNull(b.sync.boundPort.first { it != null })
        // why: plain TCP, not TLS: a connection holds its slot from accept on, like a silent host, and the kernel's accept queue is FIFO,
        // so B takes the slots in connect order; five TLS handshakes made the test hang on a loaded CI machine instead of on the eviction
        val sockets = threads.run { List(MAX_UNADMITTED_PER_HOST + 1) { java.net.Socket("127.0.0.1", port) } }
        try {
            threads.run {
                val oldest = sockets.first()
                // why: under the 15 s greeting timeout, so a read timeout means B kept the oldest connection
                oldest.soTimeout = 10_000
                // why: B's close may first send a few bytes of a TLS alert; the loop skips them and waits for the end
                val ended = generateSequence { runCatching { oldest.inputStream.read() } }.first { it.isFailure || it.getOrNull() == -1 }
                assertTrue(ended.exceptionOrNull().let { it == null || (it is IOException && it !is SocketTimeoutException) }, "still open: $ended")
            }
        } finally {
            sockets.forEach { val _ = runCatching { it.close() } }
        }
    }

    @Test fun aStrangersHelloCarriesOnlyTheName() = runBlocking<Unit> {
        val b = node("B", host = SyncHost(deviceName = "B", description = "Android 16 · Pixel", appVersion = { "1.2.3" }))
        b.sync.start()
        val socket = stranger(b)
        val hello = threads.run { SocketChannel(socket).receive() }
        assertIs<Message.Hello>(hello)
        assertEquals("B", hello.name)
        assertNull(hello.app)
        assertNull(hello.platform)
        socket.close()
    }

    @Test fun onlyTls13IsAccepted() = runBlocking<Unit> {
        val b = node("B")
        b.sync.start()
        val port = checkNotNull(b.sync.boundPort.first { it != null })
        threads.run {
            val old = syncContext(DeviceIdentity.generate()).socketFactory.createSocket("127.0.0.1", port) as SSLSocket
            old.soTimeout = 5_000
            old.enabledProtocols = arrayOf("TLSv1.2")
            assertFails { old.startHandshake() }
            old.close()
            val current = syncContext(DeviceIdentity.generate()).socketFactory.createSocket("127.0.0.1", port) as SSLSocket
            current.soTimeout = 5_000
            current.enabledProtocols = arrayOf("TLSv1.3")
            current.startHandshake()
            assertEquals("TLSv1.3", current.session.protocol)
            current.close()
        }
    }

    @Test fun aSecondPairingDuringAnExchangeIsRefusedAndTheFirstCompletes() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        b.sync.openPairing()
        val first = DeviceIdentity.generate()
        val channel = SocketChannel(stranger(b, first))
        val nonce = newNonce()
        assertIs<Message.Hello>(channel.receive())
        channel.send(Message.Hello("First", DB_VERSION, pairing = true))
        channel.send(Message.Commit(commitment(nonce)))
        assertIs<Message.Nonce>(channel.receive())

        a.sync.pair(b.address())
        assertEquals(PairingFailure.CLOSED, eventually { (a.sync.pairing.value as? PairingState.Failed)?.reason })

        channel.send(Message.Reveal(Base64.encode(nonce)))
        assertEquals(first.id, eventually { b.sync.pairing.value as? PairingState.Compare }.peerId)
        b.sync.answer(a.id(), false)
        b.sync.answer(first.id, true)
        assertEquals(Message.Confirm(true), channel.receive())
        channel.send(Message.Confirm(true))
        assertEquals("First", eventually { b.sync.pairing.value as? PairingState.Paired }.peerName)
        channel.close()
    }

    // why: a dial round (and the 15 s backoff after a refused dial) is longer than eventually's 10 s, so only a connect started at once passes (#542)
    @Test fun theFirstConnectAfterPairingStartsAtOnce() = runBlocking<Unit> {
        repeat(3) {
            val a = node("A$it", dialEveryMillis = 60_000)
            val b = node("B$it", dialEveryMillis = 60_000)
            pair(a, b)
            assertTrue(eventually { a.sync.status.value[b.id()]?.connected?.takeIf { c -> c } })
            assertTrue(eventually { b.sync.status.value[a.id()]?.connected?.takeIf { c -> c } })
        }
    }

    @Test fun playbackTravelsAndPausesTheOtherDevice() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        pair(a, b)
        val item = WireItem("yt", "v", ContentType.VIDEO, "V", "u")
        eventually { a.sync.status.value[b.id()]?.connected?.takeIf { it } }
        b.sync.publish(RemotePlayback(b.id(), "B", item, 1_000, playing = true, atMillis = 1))
        eventually { a.sync.remote.value[b.id()] }
        // why: read before publishing so a fast loopback delivery cannot increment pauseRequests before the baseline is captured (#566)
        val pauses = b.sync.pauseRequests.value
        a.sync.publish(RemotePlayback(a.id(), "A", item, 2_000, playing = true, atMillis = 2))
        eventually { b.sync.remote.value[a.id()]?.takeIf { it.positionMillis == 2_000L } }
        eventually { b.sync.pauseRequests.value.takeIf { it > pauses } }
        assertNotNull(a.sync.remote.value[b.id()])
    }

    @Test fun probeTellsWhatAnswersAtAnAddress() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        a.sync.start()
        b.sync.start()
        val dead = java.net.ServerSocket(0).use { it.localPort }
        val reached = a.sync.probe(b.address())
        assertEquals(Reach.REACHABLE, reached.reach)
        assertEquals(b.id(), reached.deviceId)
        assertEquals(Reach.THIS_DEVICE, a.sync.probe(a.address()).reach)
        assertEquals(Reach.REFUSED, a.sync.probe("127.0.0.1:$dead").reach)
        assertEquals(Reach.INVALID, a.sync.probe("not an address").reach)
        java.net.ServerSocket(0).use { plain ->
            kotlin.concurrent.thread { val _ = runCatching { plain.accept().use { it.getOutputStream().write("HTTP/1.1 400\r\n\r\n".toByteArray()) } } }
            assertEquals(Reach.NOT_TYBA, a.sync.probe("127.0.0.1:${plain.localPort}").reach)
        }
    }

    @Test fun aScannedLinkPairsOnlyWithItsDevice() = runBlocking<Unit> {
        val a = node("Phone")
        val b = node("Desktop")
        val c = node("Other")
        c.sync.openPairing()
        b.sync.openPairing()
        val link = PairLink(b.id(), "Desktop", listOf(c.address(), b.address()))
        assertEquals(link, PairLink.parse(link.encode()))
        a.sync.pairTo(link.encode())
        assertEquals(b.id(), eventually { a.sync.pairing.value as? PairingState.Compare }.peerId)
        assertNull(c.sync.pairing.value as? PairingState.Compare)
    }

    @Test fun pairLinkCarriesThisDevice() = runBlocking<Unit> {
        val a = node("Desktop")
        assertNull(a.sync.pairLink())
        a.sync.start()
        a.address()
        val link = a.sync.pairLink()
        if (link != null) {
            assertEquals(a.id(), link.deviceId)
            assertEquals("Desktop", link.name)
            assertTrue(link.addresses.all { it.endsWith(":${a.sync.boundPort.value}") })
        }
        assertNull(PairLink.parse("192.168.1.2"))
        assertNull(PairLink.parse("tyba://pair?id=x"))
    }

    @Test fun aPeersDetailsArriveWithItsConnectionAndStayAfter() = runBlocking<Unit> {
        val a = node("Desktop")
        val b = node("Phone", host = SyncHost(deviceName = "Phone", description = "Android 16 · Google Pixel 8", appVersion = { "0.14.2" }))
        b.sync.selection.setSyncs(SyncType.QUEUE, false)
        pair(a, b)
        b.library.db.subscriptions().upsert(Subscription("yt", "s", "From the phone"))
        eventually { a.library.db.subscriptions().get("yt", "s") }
        val live = eventually { a.sync.overview().first().peers.singleOrNull()?.takeIf { it.details.takes != null && it.details.received > 0 } }
        assertEquals("Android 16 · Google Pixel 8", live.details.platform)
        assertEquals("0.14.2", live.details.app)
        assertEquals(SYNC_PROTOCOL, live.details.protocol)
        assertNotNull(live.details.connectedAtMillis)
        val syncs = assertNotNull(live.details.syncs)
        assertTrue(SyncType.SUBSCRIPTIONS in syncs && SyncType.HANDOFF in syncs)
        assertTrue(SyncType.QUEUE !in syncs)

        b.sync.stop()
        // why: the overview reads the stored details through an observer that can lag the write, so it is awaited until it shows what is stored
        val after = eventually {
            a.sync.overview().first().peers.single().takeIf { !it.status.connected && it.details.received == a.library.prefs.prefValue(PeerDetailsPref)[b.id()]?.received }
        }
        // why: the count is the open connection's, and a newer connection replacing the first starts it at 0, so it is no floor from `live`; what stays is what was stored
        assertEquals(live.details.syncs, after.details.syncs)
        assertEquals("0.14.2", after.details.app)

        a.sync.remove(b.id())
        assertTrue(a.library.prefs.prefValue(PeerDetailsPref).isEmpty())
    }

    @Test fun knownAddressesKeepTheDialOrder() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        pair(a, b)
        a.sync.setAddress(b.id(), "100.64.0.2")
        val known = a.sync.knownAddresses(b.id())
        assertEquals(AddressSource.MANUAL, known.first().source)
        assertEquals("100.64.0.2", known.first().address)
        assertEquals(b.address(), known.last { it.source == AddressSource.LAST }.address)
    }

    @Test fun addressesParse() {
        assertEquals(47110, parseAddress("desktop.tail1234.ts.net")?.port)
        assertEquals(9000, parseAddress("100.64.0.2:9000")?.port)
        assertEquals("fd7a::1", parseAddress("[fd7a::1]:9000")?.hostString)
        assertNull(parseAddress("a b"))
        assertNull(parseAddress("host:99999"))
        assertIs<PeerAddress>(parseAddress("tyba://10.0.0.5"))
    }
}
