package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.UnplayableSink
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class Player(name: String, val scope: CoroutineScope, now: AtomicLong, private val dispatcher: CoroutineDispatcher, private val feed: Channel<List<RemotePlayback>>? = null) {
    val library: TestGraph = testGraph(clock = { now.get() }, syncHost = SyncHost(deviceName = name))
    val engine = FakeEngine()
    val controller = PlayerController(library, engine, scope)
    val events = MutableStateFlow<List<HandoffEvent>>(emptyList())
    val handed = MutableStateFlow<List<String>>(emptyList())
    private val handoff = if (feed == null) Handoff(library.deviceSync, library.watchTogether, library.prefs, library.clock, controller) else Handoff(library.deviceSync, library.watchTogether, library.prefs, library.clock, controller, feed.consumeAsFlow())
    init {
        controller.unplayable = UnplayableSink { id -> handed.update { it + id.itemId } }
    }
    fun startHandoff() = scope.launch(dispatcher) { handoff.run { e -> events.update { it + e } } }

    /** Hands [candidates] to the take-up and returns once it has looked at them: the empty list after them is taken only when that pass is done. */
    suspend fun lookAt(vararg candidates: RemotePlayback) = withTimeout(GUARD_MILLIS) {
        val f = checkNotNull(feed)
        f.send(candidates.toList())
        f.send(emptyList())
    }

    suspend fun address() = "127.0.0.1:${library.deviceSync.boundPort.first { it != null }}"
}

// why: guards the wait on an event; pairing and the first connect run real TLS on loopback, and a full parallel test run on a loaded machine took over 10 s
private const val GUARD_MILLIS = 30_000L

private suspend fun <T, R : Any> StateFlow<T>.await(pick: (T) -> R?): R = withTimeout(GUARD_MILLIS) { mapNotNull(pick).first() }

private fun from(item: PlayItem, position: Long = 0, playing: Boolean = false, at: Long) = RemotePlayback("other", "Tablet", item.toWire(), position, playing, at)

private fun episode(id: String) = PlayItem(RSS_SOURCE, id, ContentType.PODCAST, "Episode $id", "https://x/$id.mp3", durationSeconds = 3_600)

class HandoffTest {
    private val threads = TestThreads()
    private val scope = threads.scope()
    private val now = AtomicLong(System.currentTimeMillis())
    private val players = mutableListOf<Player>()

    @AfterTest fun stop() = runBlocking {
        players.forEach { it.library.deviceSync.stop() }
        scope.cancel()
        threads.close()
    }

    /** Two paired players with handoff running; [first] runs on the first one before either handoff starts, [second] on the second one before its own starts. */
    private suspend fun pairedPair(first: suspend (Player) -> Unit = {}, second: suspend (Player) -> Unit = {}): Pair<Player, Player> {
        val a = Player("Desktop", scope, now, threads.dispatcher.limitedParallelism(1)).also { players += it }
        val b = Player("Phone", scope, now, threads.dispatcher.limitedParallelism(1)).also { players += it }
        first(a)
        b.library.deviceSync.openPairing()
        a.library.deviceSync.pair(b.address())
        val codeA = a.library.deviceSync.pairing.await { it as? PairingState.Compare }
        val codeB = b.library.deviceSync.pairing.await { it as? PairingState.Compare }
        a.library.deviceSync.answer(codeA.peerId, true)
        b.library.deviceSync.answer(codeB.peerId, true)
        val bid = b.library.deviceSync.identity().id
        a.library.deviceSync.status.await { it[bid]?.connected?.takeIf { c -> c } }
        a.startHandoff()
        second(b)
        b.startHandoff()
        return a to b
    }

    /** A player fed candidates directly: no pairing, so no TLS. */
    private fun fed(): Player = Player("Phone", scope, now, threads.dispatcher.limitedParallelism(1), Channel()).also {
        players += it
        it.startHandoff()
    }

    @Test fun theIdleDeviceTakesUpThePeersItemPausedAndCatchesUpOnPlay() = runBlocking<Unit> {
        // why: a is at 600 s before its handoff starts, so the only playback b can take up is at 600 s. Seeking after the start let b
        // take up a's first playback at 0 s and press play before its handoff saw the 600 s one, so it never caught up (#541)
        val (a, b) = pairedPair(
            first = { a ->
                a.controller.play(episode("e1"))
                a.engine.seekTo(600_000)
            },
            // why: a's stored playback can sync before its live one. It never counts as playing, so a b that took it up and pressed play
            // before the live one came stayed at 600 s (#1867)
            second = { b -> b.library.deviceSync.remote.await { all -> Unit.takeIf { all.values.any { p -> p.playing } } } },
        )
        b.controller.nowPlaying.await { it?.takeIf { n -> n.item.itemId == "e1" && !n.loading } }
        assertEquals(600_000L, b.engine.state.value.positionMillis)
        assertEquals(false, b.engine.state.value.playing)
        assertEquals(HandoffEvent.Prepared("Desktop"), b.events.await { it.firstOrNull() })

        // why: a minute passes while a plays, so on play b catches up to where a is by now
        now.addAndGet(60_000)
        b.controller.togglePlay()
        b.engine.state.await { it.positionMillis.takeIf { p -> p >= 660_000 } }
        a.engine.state.await { it.playing.takeIf { p -> !p } }
        assertEquals(HandoffEvent.PlayingElsewhere("Phone"), a.events.await { it.firstOrNull() })
    }

    @Test fun aStoredPlaybackFromAPeerClockSlightlyAheadIsTakenUp() = runBlocking<Unit> {
        val (_, b) = pairedPair()
        val ahead = RemotePlayback("other", "Tablet", episode("stored").toWire(), 60_000, false, now.get() + 1_000)
        b.library.prefs.set(HandoffPref, ahead)
        b.controller.nowPlaying.await { it?.takeIf { n -> n.item.itemId == "stored" } }
        assertEquals(HandoffEvent.Prepared("Tablet"), b.events.await { it.firstOrNull() })
    }

    @Test fun aStoredPlaybackFromAPeerClockFarAheadIsTakenUp() = runBlocking<Unit> {
        val (_, b) = pairedPair()
        val ahead = RemotePlayback("other", "Tablet", episode("stored").toWire(), 60_000, false, now.get() + 10 * 60_000)
        b.library.prefs.set(HandoffPref, ahead)
        b.controller.nowPlaying.await { it?.takeIf { n -> n.item.itemId == "stored" } }
        assertEquals(HandoffEvent.Prepared("Tablet"), b.events.await { it.firstOrNull() })
    }

    @Test fun aClosedTakeUpIsNotPreparedAgain() = runBlocking<Unit> {
        val b = fed()
        b.lookAt(from(episode("e1"), 600_000, at = now.get()))
        b.controller.nowPlaying.await { it?.takeIf { n -> n.item.itemId == "e1" && !n.loading } }
        b.events.await { it.firstOrNull() }
        b.controller.close()
        b.controller.nowPlaying.await { if (it == null) true else null }
        b.lookAt(from(episode("e1"), 700_000, at = now.get() + 5_000))
        assertEquals(null, b.controller.nowPlaying.value)
        assertEquals(1, b.events.value.count { it is HandoffEvent.Prepared })

        b.lookAt(from(episode("e2"), at = now.get()))
        b.controller.nowPlaying.await { it?.takeIf { n -> n.item.itemId == "e2" } }
        assertEquals(2, b.events.await { it.takeIf { e -> e.count { x -> x is HandoffEvent.Prepared } == 2 } }.size)
    }

    @Test fun aHandedOffComicGoesToTheOpenerNotTheEngine() = runBlocking<Unit> {
        val b = fed()
        val comic = PlayItem(RSS_SOURCE, "ch1", ContentType.COMIC, "Chapter", "https://x/ch1", durationSeconds = 20)
        val at = now.get() + 1_000
        b.lookAt(from(comic, 3, at = at))
        b.handed.await { it.firstOrNull() }
        assertEquals(HandoffEvent.Prepared("Tablet"), b.events.await { it.firstOrNull() })
        b.lookAt(from(comic, 3, at = at + 1_000))
        assertEquals(listOf("ch1"), b.handed.value)
        assertEquals(null, b.controller.nowPlaying.value)
        assertEquals(1, b.events.value.count { it is HandoffEvent.Prepared })
    }

    @Test fun aHandedOffComicIsHandedOnceWhenStateChangesAfterwards() = runBlocking<Unit> {
        val b = fed()
        val comic = PlayItem(RSS_SOURCE, "ch1", ContentType.COMIC, "Chapter", "https://x/ch1", durationSeconds = 20)
        val at = now.get() + 1_000
        b.lookAt(from(comic, 3, at = at))
        b.handed.await { it.firstOrNull() }
        b.engine.setVolume(0.5f)
        b.lookAt(from(comic, 3, at = at + 1_000))
        assertEquals(listOf("ch1"), b.handed.value)
        assertEquals(1, b.events.value.count { it is HandoffEvent.Prepared })
    }

    @Test fun aDeviceThatPlaysKeepsItsOwnItem() = runBlocking<Unit> {
        val b = fed()
        b.controller.play(episode("mine"))
        b.lookAt(from(episode("theirs"), playing = true, at = now.get()))
        assertEquals("mine", b.controller.nowPlaying.value?.item?.itemId)
        assertTrue(b.events.value.none { it is HandoffEvent.Prepared })
    }
}
