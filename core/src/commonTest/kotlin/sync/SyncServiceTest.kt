package io.gitlab.marcosfariasdev.tyba.core.sync

import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class Node(name: String) {
    val library: Library = testLibrary(clock = { System.currentTimeMillis() })
    val sync = SyncService(library, platformName = name, port = 0, dialEveryMillis = 100)
    suspend fun address() = "127.0.0.1:${sync.boundPort.first { it != null }}"
    suspend fun id() = sync.identity().id
}

private suspend fun <T> eventually(block: suspend () -> T?): T = withTimeout(10_000) {
    while (true) { block()?.let { return@withTimeout it }; kotlinx.coroutines.delay(50) }
    @Suppress("UNREACHABLE_CODE") error("unreachable")
}

private suspend fun pair(a: Node, b: Node) {
    b.sync.openPairing()
    a.sync.pair(b.address())
    val codeA = eventually { a.sync.pairing.value as? PairingState.Compare }
    val codeB = eventually { b.sync.pairing.value as? PairingState.Compare }
    assertEquals(codeA.code, codeB.code)
    a.sync.answer(true)
    b.sync.answer(true)
    eventually { a.sync.pairing.value as? PairingState.Paired }
    eventually { b.sync.pairing.value as? PairingState.Paired }
}

class SyncServiceTest {
    private val nodes = mutableListOf<Node>()
    private fun node(name: String) = Node(name).also { nodes += it }

    @AfterTest fun stop() = runBlocking { nodes.forEach { it.sync.stop() } }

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

    @Test fun declinedCodesPairNothing() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        b.sync.openPairing()
        a.sync.pair(b.address())
        eventually { a.sync.pairing.value as? PairingState.Compare }
        eventually { b.sync.pairing.value as? PairingState.Compare }
        a.sync.answer(true)
        b.sync.answer(false)
        assertEquals(PairingFailure.DECLINED, eventually { (a.sync.pairing.value as? PairingState.Failed)?.reason })
        assertTrue(a.sync.devices().first().isEmpty())
        assertTrue(b.sync.devices().first().isEmpty())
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

    @Test fun playbackTravelsAndPausesTheOtherDevice() = runBlocking<Unit> {
        val a = node("A")
        val b = node("B")
        pair(a, b)
        val item = WireItem("yt", "v", ContentType.VIDEO, "V", "u")
        eventually { a.sync.status.value[b.id()]?.connected?.takeIf { it } }
        b.sync.publish(RemotePlayback(b.id(), "B", item, 1_000, playing = true, atMillis = 1))
        eventually { a.sync.remote.value[b.id()] }
        a.sync.publish(RemotePlayback(a.id(), "A", item, 2_000, playing = true, atMillis = 2))
        val pauses = b.sync.pauseRequests.value
        eventually { b.sync.remote.value[a.id()]?.takeIf { it.positionMillis == 2_000L } }
        eventually { b.sync.pauseRequests.value.takeIf { it > pauses } }
        assertNotNull(a.sync.remote.value[b.id()])
    }

    @Test fun addressesParse() {
        assertEquals(47110, parseAddress("desktop.tail1234.ts.net")?.port)
        assertEquals(9000, parseAddress("100.64.0.2:9000")?.port)
        assertEquals("fd7a::1", parseAddress("[fd7a::1]:9000")?.hostString)
        assertNull(parseAddress("a b"))
        assertNull(parseAddress("host:99999"))
        assertIs<java.net.InetSocketAddress>(parseAddress("tyba://10.0.0.5"))
    }
}
