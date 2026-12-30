package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncPeer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class Peers(val id: String, members: List<String> = emptyList()) {
    val library: TestGraph = testGraph(clock = { System.currentTimeMillis() })
    val store = SyncStore(library.db)
    val records = PeerRecords(library.db, library.prefs, library.clock, store)
    val dialed = CopyOnWriteArrayList<Pair<String, Int>>()
    val opened = CopyOnWriteArrayList<Socket>()
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    val selection = SyncSelection(library.prefs, library.clock, store) { members }
    val admitted = AdmittedPeers(library.db, library.prefs, library.syncHost, library.clock, store, selection, records, flowOf(null), tunnelDial = { h, p ->
        dialed += h to p
        val s = Socket(InetAddress.getLoopbackAddress(), server.localPort).also { opened += it }
        server.accept()
        Upstream(s, s.getInputStream())
    })

    suspend fun member(peer: String) = library.db.sync().putDevice(SyncDevice(peer, peer, "cert", 0))
    fun close() {
        server.close()
        opened.forEach { val _ = runCatching { it.close() } }
    }
}

private suspend fun <T> soon(block: suspend () -> T?): T = withTimeout(10_000) {
    while (true) {
        block()?.let { return@withTimeout it }
        delay(20)
    }
    @Suppress("UNREACHABLE_CODE")
    error("unreachable")
}

class AdmittedPeersTest {
    private val threads = TestThreads(MAX_TUNNELS + 8)
    private val all = mutableListOf<Peers>()
    private fun peers(id: String, members: List<String> = emptyList()) = Peers(id, members).also { all += it }

    @AfterTest fun close() {
        all.forEach { it.close() }
        threads.close()
    }

    private val request = Message.Tunnel("media.example", 443)

    @Test fun relayRulesDecideInOrder() {
        val allow = RelayDecision.Allow
        fun deny(reason: String) = RelayDecision.Deny(reason)
        val rows = listOf(
            // member, relay on, allowed, proxy set, open => decision
            listOf(true, true, true, false, 0) to allow,
            listOf(true, true, true, false, MAX_TUNNELS - 1) to allow,
            listOf(true, true, true, false, MAX_TUNNELS) to deny(BYE_BUSY),
            listOf(false, true, true, false, 0) to deny(BYE_NOT_PAIRED),
            listOf(false, false, false, true, MAX_TUNNELS) to deny(BYE_NOT_PAIRED),
            listOf(true, false, true, false, 0) to deny(BYE_RELAY_OFF),
            listOf(true, true, false, false, 0) to deny(BYE_RELAY_OFF),
            listOf(true, false, true, true, 0) to deny(BYE_RELAY_OFF),
            listOf(true, true, true, true, 0) to deny(BYE_PROXY_SET),
            listOf(true, true, true, true, MAX_TUNNELS) to deny(BYE_PROXY_SET),
        )
        for ((input, expected) in rows) {
            val (m, on, allowed, proxy, open) = input
            assertEquals(expected, relayDecision(m as Boolean, on as Boolean, allowed as Boolean, proxy as Boolean, open as Int), input.toString())
        }
    }

    @Test fun aMemberGetsATunnelWhenTheRelayIsOn() = runBlocking<Unit> {
        val p = peers("me")
        p.member("peer")
        p.library.prefs.set(RelayOnPref, true)
        val pipe = Pipe()
        var admits = 0
        var bridged = false
        p.admitted.serveTunnel("peer", request, pipe.b, admit = { admits++ }) { bridged = soon { p.records.tunnels.value["peer"] } == 1 }
        assertEquals(listOf("media.example" to 443), p.dialed.toList())
        assertEquals(listOf<Message>(Message.TunnelOpen), pipe.fromB.toList())
        assertEquals(1, admits)
        assertTrue(bridged)
        assertTrue(p.records.tunnels.value.isEmpty())
    }

    @Test fun refusalsSayWhyAndDialNothing() = runBlocking<Unit> {
        suspend fun reply(setup: suspend (Peers) -> Unit, member: Boolean = true): Pair<Message, Int> {
            val p = peers("me")
            if (member) p.member("peer")
            setup(p)
            val pipe = Pipe()
            var admits = 0
            p.admitted.serveTunnel("peer", request, pipe.b, admit = { admits++ }) { error("no bridge") }
            assertTrue(p.dialed.isEmpty())
            return pipe.fromB.single() to admits
        }
        assertEquals(Message.Bye(BYE_NOT_PAIRED) to 0, reply({ it.library.prefs.set(RelayOnPref, true) }, member = false))
        assertEquals(Message.Bye(BYE_RELAY_OFF) to 1, reply({}))
        assertEquals(
            Message.Bye(BYE_RELAY_OFF) to 1,
            reply({
                it.library.prefs.set(RelayOnPref, true)
                it.library.syncHost.relayAllowed.value = false
            }),
        )
        assertEquals(
            Message.Bye(BYE_PROXY_SET) to 1,
            reply({
                it.library.prefs.set(RelayOnPref, true)
                it.library.prefs.set(ProxyPref, ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050))
            }),
        )
    }

    @Test fun noMoreThanTheMostTunnelsAtOnce() = runBlocking<Unit> {
        val p = peers("me")
        p.member("peer")
        p.library.prefs.set(RelayOnPref, true)
        val release = CompletableDeferred<Unit>()
        val held = (1..MAX_TUNNELS).map { async(threads.dispatcher) { p.admitted.serveTunnel("peer", request, Pipe().b, admit = {}) { release.await() } } }
        soon { p.records.tunnels.value["peer"]?.takeIf { it == MAX_TUNNELS } }
        val pipe = Pipe()
        p.admitted.serveTunnel("peer", request, pipe.b, admit = {}) { error("no bridge") }
        assertEquals(listOf<Message>(Message.Bye(BYE_BUSY)), pipe.fromB.toList())
        release.complete(Unit)
        held.forEach { it.await() }
        assertTrue(p.records.tunnels.value.isEmpty())
        val again = Pipe()
        p.admitted.serveTunnel("peer", request, again.b, admit = {}) {}
        assertEquals(listOf<Message>(Message.TunnelOpen), again.fromB.toList())
    }

    @Test fun aTargetThatIsRefusedEndsTheTunnelWithItsReason() = runBlocking<Unit> {
        val p = peers("me")
        p.member("peer")
        p.library.prefs.set(RelayOnPref, true)
        val refusing = AdmittedPeers(p.library.db, p.library.prefs, p.library.syncHost, p.library.clock, p.store, SyncSelection(p.library.prefs, p.library.clock, p.store) { emptyList() }, p.records, flowOf(null), tunnelDial = { _, _ -> throw TunnelException(BYE_REFUSED) })
        val pipe = Pipe()
        refusing.serveTunnel("peer", Message.Tunnel("127.0.0.1", 443), pipe.b, admit = {}) { error("no bridge") }
        assertEquals(listOf<Message>(Message.Bye(BYE_REFUSED)), pipe.fromB.toList())
        assertTrue(p.records.tunnels.value.isEmpty())
    }

    @Test fun playbackCrossesAndPausesTheDeviceThatPlays() = runBlocking<Unit> {
        val a = peers("a")
        val b = peers("b")
        for ((x, other) in listOf(a to "b", b to "a")) {
            x.store.start(x.id)
            x.library.db.sync().putPeer(SyncPeer(other))
        }
        val pipe = Pipe()
        val scope = CoroutineScope(threads.dispatcher)
        val hello = { name: String -> Message.Hello(name, io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DB_VERSION) }
        scope.launch { a.admitted.sync(pipe.a, "b", hello("B")) { true } }
        scope.launch { b.admitted.sync(pipe.b, "a", hello("A")) { true } }
        val item = WireItem("yt", "v", ContentType.VIDEO, "V", "u")
        b.admitted.publish(RemotePlayback("b", "B", item, 1_000, playing = true, atMillis = 1))
        soon { a.records.remote.value["b"] }
        val pauses = b.admitted.pauseRequests.value
        a.admitted.publish(RemotePlayback("a", "A", item, 2_000, playing = true, atMillis = 2))
        soon { b.records.remote.value["a"]?.takeIf { it.positionMillis == 2_000L } }
        soon { b.admitted.pauseRequests.value.takeIf { it > pauses } }
        assertEquals(pauses + 1, b.admitted.pauseRequests.value)
        pipe.cut()
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    @Test fun aPeerFirstHeardPlayingPausesTheDeviceThatPlays() = runBlocking<Unit> {
        val a = peers("a")
        val b = peers("b")
        for ((x, other) in listOf(a to "b", b to "a")) {
            x.store.start(x.id)
            x.library.db.sync().putPeer(SyncPeer(other))
        }
        val item = WireItem("yt", "v", ContentType.VIDEO, "V", "u")
        a.admitted.publish(RemotePlayback("a", "A", item, 2_000, playing = true, atMillis = 2))
        b.admitted.publish(RemotePlayback("b", "B", item, 1_000, playing = true, atMillis = 1))
        val pipe = Pipe()
        val scope = CoroutineScope(threads.dispatcher)
        val hello = { name: String -> Message.Hello(name, io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DB_VERSION) }
        scope.launch { a.admitted.sync(pipe.a, "b", hello("B")) { true } }
        scope.launch { b.admitted.sync(pipe.b, "a", hello("A")) { true } }
        soon { b.admitted.pauseRequests.value.takeIf { it > 0 } }
        assertEquals(1, b.admitted.pauseRequests.value)
        pipe.cut()
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    // why: what this device plays is published once it is loaded, so while it told nothing the request goes by what the peer did
    @Test fun whileThisDeviceToldNothingOnlyAPeerThatStartsFromRestAsksForThePause() = runBlocking<Unit> {
        val a = peers("a")
        val b = peers("b")
        for ((x, other) in listOf(a to "b", b to "a")) {
            x.store.start(x.id)
            x.library.db.sync().putPeer(SyncPeer(other))
        }
        val item = WireItem("yt", "v", ContentType.VIDEO, "V", "u", durationSeconds = 100)
        suspend fun tell(position: Long, playing: Boolean) {
            a.admitted.publish(RemotePlayback("a", "A", item, position, playing, atMillis = position))
            soon { b.records.remote.value["a"]?.takeIf { it.positionMillis == position && it.playing == playing } }
        }
        suspend fun tellNothing() {
            a.admitted.publish(null)
            soon { true.takeIf { b.records.remote.value["a"] == null } }
        }
        val pauses = { b.admitted.pauseRequests.value }
        a.admitted.publish(RemotePlayback("a", "A", item, 1_000, playing = true, atMillis = 1))
        val pipe = Pipe()
        val scope = CoroutineScope(threads.dispatcher)
        val hello = { name: String -> Message.Hello(name, io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DB_VERSION) }
        scope.launch { a.admitted.sync(pipe.a, "b", hello("B")) { true } }
        scope.launch { b.admitted.sync(pipe.b, "a", hello("A")) { true } }
        tell(2_000, playing = true)
        assertEquals(0, pauses(), "it was playing when it was first heard")
        tellNothing()
        tell(3_000, playing = true)
        tell(4_000, playing = true)
        assertEquals(0, pauses(), "it went on to its next item")
        tell(100_000, playing = false)
        tellNothing()
        tell(5_000, playing = true)
        tell(6_000, playing = true)
        assertEquals(0, pauses(), "it went on after telling the end")
        tell(7_000, playing = false)
        tell(8_000, playing = true)
        // why: the count follows what the peer told, so the message after the start shows that it was counted
        tell(9_000, playing = true)
        assertEquals(1, pauses(), "it was paused")
        tell(10_000, playing = false)
        tellNothing()
        tell(11_000, playing = true)
        tell(12_000, playing = true)
        assertEquals(2, pauses(), "it was paused, then another item was opened on it")
        pipe.cut()
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    @Test fun aReconnectWhileBothPlayPausesNeither() = runBlocking<Unit> {
        val a = peers("a")
        val b = peers("b")
        for ((x, other) in listOf(a to "b", b to "a")) {
            x.store.start(x.id)
            x.library.db.sync().putPeer(SyncPeer(other))
        }
        val scope = CoroutineScope(threads.dispatcher)
        val hello = { name: String -> Message.Hello(name, io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DB_VERSION) }
        val item = WireItem("yt", "v", ContentType.VIDEO, "V", "u")
        suspend fun settle(positionA: Long, positionB: Long) {
            a.admitted.publish(RemotePlayback("a", "A", item, positionA, playing = true, atMillis = System.currentTimeMillis()))
            b.admitted.publish(RemotePlayback("b", "B", item, positionB, playing = true, atMillis = System.currentTimeMillis()))
            soon { b.records.remote.value["a"]?.takeIf { it.positionMillis == positionA } }
            soon { a.records.remote.value["b"]?.takeIf { it.positionMillis == positionB } }
        }
        a.admitted.publish(RemotePlayback("a", "A", item, 1_000, playing = true, atMillis = System.currentTimeMillis()))
        b.admitted.publish(RemotePlayback("b", "B", item, 2_000, playing = true, atMillis = System.currentTimeMillis()))
        val first = Pipe()
        val jobs = listOf(
            scope.launch { a.admitted.sync(first.a, "b", hello("B")) { true } },
            scope.launch { b.admitted.sync(first.b, "a", hello("A")) { true } },
        )
        settle(1_500, 2_500)
        val pa = a.admitted.pauseRequests.value
        val pb = b.admitted.pauseRequests.value
        first.cut()
        jobs.forEach { it.cancel() }
        a.records.disconnected("b", current = true)
        b.records.disconnected("a", current = true)
        assertEquals(false, a.records.remote.value["b"]?.playing)
        assertEquals(false, b.records.remote.value["a"]?.playing)
        val second = Pipe()
        scope.launch { a.admitted.sync(second.a, "b", hello("B")) { true } }
        scope.launch { b.admitted.sync(second.b, "a", hello("A")) { true } }
        settle(3_000, 4_000)
        assertEquals(pa, a.admitted.pauseRequests.value)
        assertEquals(pb, b.admitted.pauseRequests.value)
        second.cut()
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    @Test fun aWeekOldPausedPlaybackIsDatedAWeekBack() = runBlocking<Unit> {
        val week = 7 * 24 * 3_600_000L
        val a = peers("a")
        val b = peers("b")
        for ((x, other) in listOf(a to "b", b to "a")) {
            x.store.start(x.id)
            x.library.db.sync().putPeer(SyncPeer(other))
        }
        val pipe = Pipe()
        val scope = CoroutineScope(threads.dispatcher)
        val hello = { name: String -> Message.Hello(name, io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DB_VERSION) }
        b.admitted.publish(RemotePlayback("b", "B", WireItem("yt", "v", ContentType.VIDEO, "V", "u"), 1_000, playing = false, atMillis = System.currentTimeMillis() - week))
        scope.launch { a.admitted.sync(pipe.a, "b", hello("B")) { true } }
        scope.launch { b.admitted.sync(pipe.b, "a", hello("A")) { true } }
        val heard = soon { a.records.remote.value["b"] }
        val age = System.currentTimeMillis() - heard.atMillis
        assertTrue(age >= week && age < week + 10_000)
        pipe.cut()
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    private suspend fun repull(pausedPeer: Boolean): Map<String, Set<SyncType>> = coroutineScope {
        val a = peers("a", listOf("b"))
        val b = peers("b")
        for (p in listOf(a, b)) p.store.start(p.id)
        a.member("b")
        b.member("a")
        a.library.db.sync().putPeer(SyncPeer("b"))
        b.library.db.sync().putPeer(SyncPeer("a"))
        a.selection.setSyncs(SyncType.FEED, false)
        a.selection.setSyncs(SyncType.FEED, true)
        b.library.prefs.set(SyncPausedPref, pausedPeer)
        a.records.connected("b", dialed = true, address = null, inboundHost = null, hello = null)
        val pipe = Pipe()
        val sessions = listOf(
            async(threads.dispatcher) { a.admitted.sync(pipe.a, "b", Message.Hello("a", io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DB_VERSION)) { true } },
            async(threads.dispatcher) { b.admitted.sync(pipe.b, "a", Message.Hello("b", io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DB_VERSION)) { true } },
        )
        soon { a.records.status.value["b"]?.takeIf { it.caughtUp } }
        pipe.cut()
        withTimeout(5_000) { sessions.forEach { it.await() } }
        a.library.prefs.prefValue(RefetchPref)
    }

    @Test fun aPeerWithSyncPausedLeavesTheRepullOwed() = runBlocking<Unit> {
        assertEquals(mapOf("b" to setOf(SyncType.FEED)), repull(pausedPeer = true))
    }

    @Test fun aPeerThatTakesTheTypeClearsTheRepull() = runBlocking<Unit> {
        assertEquals(emptyMap(), repull(pausedPeer = false))
    }
}
