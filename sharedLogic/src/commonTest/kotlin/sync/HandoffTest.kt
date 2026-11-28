package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.UnplayableSink
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class Player(name: String, val scope: CoroutineScope) {
    val library: Library = testLibrary(clock = { System.currentTimeMillis() }, syncHost = SyncHost(deviceName = name))
    val engine = FakeEngine()
    val controller = PlayerController(library, engine, scope)
    val events = CopyOnWriteArrayList<HandoffEvent>()
    val handed = CopyOnWriteArrayList<String>()
    init {
        controller.unplayable = UnplayableSink { handed += it.itemId }
    }
    fun startHandoff() = scope.launch { Handoff(library, controller).run { events += it } }
    suspend fun address() = "127.0.0.1:${library.deviceSync.boundPort.first { it != null }}"
}

// why: pairing and the first connect run real TLS on loopback; a full parallel test run on a loaded machine took over 10 s
private suspend fun <T> soon(block: suspend () -> T?): T = withTimeout(30_000) {
    while (true) {
        block()?.let { return@withTimeout it }
        delay(50)
    }
    @Suppress("UNREACHABLE_CODE")
    error("unreachable")
}

private fun episode(id: String) = PlayItem(RSS_SOURCE, id, ContentType.PODCAST, "Episode $id", "https://x/$id.mp3", durationSeconds = 3_600)

// why: real threads are the point of these tests (Room flows, sockets, timeouts run outside the test scheduler); the default makes the dispatcher a parameter
private fun defaultDispatcher(dispatcher: CoroutineDispatcher = Dispatchers.Default): CoroutineDispatcher = dispatcher

class HandoffTest {
    private val scope = CoroutineScope(SupervisorJob() + defaultDispatcher())
    private val players = mutableListOf<Player>()

    @AfterTest fun stop() = runBlocking {
        players.forEach { it.library.deviceSync.stop() }
        scope.cancel()
    }

    private suspend fun pairedPair(): Pair<Player, Player> {
        val a = Player("Desktop", scope).also { players += it }
        val b = Player("Phone", scope).also { players += it }
        b.library.deviceSync.openPairing()
        a.library.deviceSync.pair(b.address())
        val codeA = soon { a.library.deviceSync.pairing.value as? PairingState.Compare }
        val codeB = soon { b.library.deviceSync.pairing.value as? PairingState.Compare }
        a.library.deviceSync.answer(codeA.peerId, true)
        b.library.deviceSync.answer(codeB.peerId, true)
        val bid = b.library.deviceSync.identity().id
        soon { a.library.deviceSync.status.value[bid]?.connected?.takeIf { it } }
        a.startHandoff()
        b.startHandoff()
        return a to b
    }

    @Test fun theIdleDeviceTakesUpThePeersItemPausedAndCatchesUpOnPlay() = runBlocking<Unit> {
        val (a, b) = pairedPair()
        a.controller.play(episode("e1"))
        a.engine.seekTo(600_000)
        val aid = a.library.deviceSync.identity().id
        soon { b.library.deviceSync.remote.value[aid]?.takeIf { it.positionMillis >= 600_000 } }
        soon { b.controller.nowPlaying.value?.takeIf { it.item.itemId == "e1" && !it.loading } }
        assertEquals(false, b.engine.state.value.playing)
        assertEquals(HandoffEvent.Prepared("Desktop"), soon { b.events.firstOrNull() })

        b.controller.togglePlay()
        // why: b loaded at a's position or seeked there on play, depending on which update came first
        soon { b.engine.state.value.positionMillis.takeIf { it >= 600_000 } }
        soon { a.engine.state.value.playing.takeIf { !it } }
        assertEquals(HandoffEvent.PlayingElsewhere("Phone"), soon { a.events.firstOrNull() })
    }

    @Test fun aStoredPlaybackFromAPeerClockSlightlyAheadIsTakenUp() = runBlocking<Unit> {
        val (_, b) = pairedPair()
        val ahead = RemotePlayback("other", "Tablet", episode("stored").toWire(), 60_000, false, System.currentTimeMillis() + 1_000)
        b.library.set(HandoffPref, ahead)
        soon { b.controller.nowPlaying.value?.takeIf { it.item.itemId == "stored" } }
        assertEquals(HandoffEvent.Prepared("Tablet"), soon { b.events.firstOrNull() })
    }

    @Test fun aHandedOffComicGoesToTheOpenerNotTheEngine() = runBlocking<Unit> {
        val (_, b) = pairedPair()
        val comic = PlayItem(RSS_SOURCE, "ch1", ContentType.COMIC, "Chapter", "https://x/ch1", durationSeconds = 20)
        b.library.set(HandoffPref, RemotePlayback("other", "Tablet", comic.toWire(), 3, false, System.currentTimeMillis() + 1_000))
        soon { b.handed.firstOrNull() }
        assertEquals(HandoffEvent.Prepared("Tablet"), soon { b.events.firstOrNull() })
        delay(300)
        assertEquals(listOf("ch1"), b.handed.toList())
        assertEquals(null, b.controller.nowPlaying.value)
        assertEquals(1, b.events.count { it is HandoffEvent.Prepared })
    }

    @Test fun aHandedOffComicIsHandedOnceWhenStateChangesAfterwards() = runBlocking<Unit> {
        val (_, b) = pairedPair()
        val comic = PlayItem(RSS_SOURCE, "ch1", ContentType.COMIC, "Chapter", "https://x/ch1", durationSeconds = 20)
        val at = System.currentTimeMillis() + 1_000
        b.library.set(HandoffPref, RemotePlayback("other", "Tablet", comic.toWire(), 3, false, at))
        soon { b.handed.firstOrNull() }
        b.engine.setVolume(0.5f)
        delay(200)
        b.library.set(HandoffPref, RemotePlayback("other", "Tablet", comic.toWire(), 3, false, at + 1_000))
        delay(500)
        assertEquals(listOf("ch1"), b.handed.toList())
        assertEquals(1, b.events.count { it is HandoffEvent.Prepared })
    }

    @Test fun aDeviceThatPlaysKeepsItsOwnItem() = runBlocking<Unit> {
        val (a, b) = pairedPair()
        b.controller.play(episode("mine"))
        a.controller.play(episode("theirs"))
        soon { b.library.deviceSync.remote.value.values.firstOrNull { it.item.itemId == "theirs" } }
        delay(300)
        assertEquals("mine", b.controller.nowPlaying.value?.item?.itemId)
        assertTrue(b.events.none { it is HandoffEvent.Prepared })
    }
}
