package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.pointerIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val LENGTH = 600_000L

// why: "film" has parts, "season" episodes, "book" chapters whose source calls them episodes; any other id is an entry of a series of two; streams() echoes the id, so a test sees what loaded
private const val BUNDLE = """const two = [{ id: "p1", title: "A" }, { id: "p2", title: "B" }];
const ep = n => ({ id: "e" + n, type: "video", title: "E" + n, url: "https://e/e" + n });
globalThis.extension = {
  detail(id) {
    const item = { id, type: id === "book" ? "audiobook" : "video", title: id, url: "https://e/" + id };
    if (id === "film") return { item, parts: two, partsKind: "parts" };
    if (id === "season" || id === "book") return { item, parts: two, partsKind: "episodes" };
    return { item };
  },
  series(id) { return { id, title: "Show", url: "https://e/sr", sections: [{ id: "s1", title: "Section 1", number: 1 }] }; },
  section() { return { items: [ep(1), ep(2)] }; },
  streams(id) { return { streams: [{ url: "https://e/" + id, kind: "progressive", height: 720 }] }; } };"""

/** docs/player.md, "Autoplay": what plays by itself once an item ends, with the setting on and off. */
class AutoplayTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private class Fixture(val graph: TestGraph, val engine: FakeEngine, val controller: PlayerController) {
        /** The address loaded last, which names the item, part or entry. */
        val loaded get() = engine.loaded.last().url.substringAfterLast('/')
        val item get() = controller.nowPlaying.value?.item?.itemId

        /** The source reaches its end, as both engines report it: ended, not playing, at the last position. */
        suspend fun end() {
            engine.state.update { it.copy(ended = true, playing = false, positionMillis = LENGTH, durationMillis = LENGTH) }
            controller.onEvent(EngineEvent.Ended)
        }

        suspend fun queue(vararg ids: String) = ids.forEach { graph.queueRepository.enqueue(track(it)) }

        /** The ids in the queue and where its pointer is. */
        suspend fun queued() = graph.queueRepository.queue().first().let { rows -> rows.map { it.itemId } to rows.pointerIndex() }
    }

    private fun player(autoplay: Boolean?, block: suspend Fixture.() -> Unit) = runTest {
        val graph = testGraph()
        val engine = FakeEngine()
        val scope = CoroutineScope(threads.dispatcher + Job())
        try {
            val keys = Keys()
            graph.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            val info = lenientJson.encodeToString(manifest().copy(id = "au.ext", capabilities = setOf(Capability.DETAIL, Capability.STREAMS), sources = listOf(SourceSpec("vid", "Videos"))))
            graph.db.extensions().upsertInstalled(InstalledExtension("au.ext", "https://repo.test/index.json", "A", "1.0.0", info, BUNDLE, keys.sign(info.encodeToByteArray(), BUNDLE.encodeToByteArray())))
            if (autoplay != null) graph.prefs.set(AutoplayPref, autoplay)
            threads.run { Fixture(graph, engine, PlayerController(graph, engine, scope)).block() }
        } finally {
            scope.cancel()
        }
    }

    // why: Room flows and the extension calls run on real time, outside the test scheduler; the timeout only guards a hang
    private suspend fun <T> Flow<T>.await(p: (T) -> Boolean): T = withTimeout(10_000) { first(p) }

    private fun work(id: String, type: ContentType = ContentType.VIDEO) = PlayItem("au.ext", id, type, id, "https://e/$id")

    private suspend fun Fixture.playEntry(n: Int) {
        controller.play(work("e$n").copy(entry = EntryRef("sr", "Show", "s1", 1, n.toDouble())))
        controller.nowPlaying.await { it?.entries?.size == 2 }
    }

    @Test fun itIsOnByDefaultAndSyncs() {
        assertTrue(AutoplayPref.default)
        assertEquals(PrefScope.SYNCED, AutoplayPref.scope)
    }

    @Test fun untouchedTheQueueGoesOn() = player(null) {
        queue("b")
        controller.play(track("a"))
        end()
        assertEquals("b", item)
        assertTrue(engine.state.value.playing)
    }

    @Test fun offTheItemEndsWatchedAndTheQueueStaysWhereItIs() = player(false) {
        queue("a", "b")
        graph.queueRepository.advanceQueue()
        controller.play(track("a"))
        val before = queued()
        end()
        assertEquals("a", item)
        assertEquals(1, engine.loaded.size)
        assertFalse(engine.state.value.playing)
        assertNull(controller.nowPlaying.value?.error)
        assertEquals(before, queued())
        assertEquals(true, graph.db.history().get(RSS_SOURCE, "a")?.finished)
    }

    @Test fun offNextPlaysWhatFollowsFromTheAppAndFromOutsideIt() = player(false) {
        queue("b", "c")
        controller.play(track("a"))
        end()
        engine.navigationFlow.await { it.second }
        controller.next()
        assertEquals("b", item)
        assertTrue(engine.state.value.playing)
        end()
        assertEquals("b", item)
        // the notification, the lock screen and the media keys
        controller.onEvent(EngineEvent.NextRequested)
        assertEquals("c", item)
        assertTrue(engine.state.value.playing)
    }

    @Test fun offAPickPlaysAfterTheStop() = player(false) {
        queue("b", "c")
        controller.play(track("a"))
        end()
        val picked = graph.queueRepository.queue().first().last()
        controller.play(assertNotNull(graph.queueRepository.playFromQueue(picked.id)))
        assertEquals("c", item)
        assertTrue(engine.state.value.playing)
    }

    @Test fun playAfterTheStopStartsTheItemAgain() = player(false) {
        queue("b")
        controller.play(track("a"))
        end()
        controller.togglePlay()
        assertEquals(listOf(0L), engine.seeks)
        assertTrue(engine.state.value.playing)
        assertEquals("a", item)
        assertEquals(1, engine.loaded.size)
    }

    @Test fun playAfterSeekingBackFromTheEndGoesOnFromThere() = player(false) {
        controller.play(track("a"))
        end()
        controller.seekTo(120_000)
        controller.togglePlay()
        assertEquals(listOf(120_000L), engine.seeks)
        assertTrue(engine.state.value.playing)
    }

    @Test fun theNextEpisodeStartsOnlyWithItOn() {
        player(true) {
            playEntry(1)
            end()
            assertEquals("e2", loaded)
        }
        player(false) {
            playEntry(1)
            end()
            assertEquals("e1", loaded)
            assertFalse(engine.state.value.playing)
            assertEquals(true, graph.db.history().get("au.ext", "e1")?.finished)
            controller.next()
            assertEquals("e2", loaded)
        }
    }

    @Test fun offTheNextPartOfTheSameItemStillStartsAndTheLastOneStops() = player(false) {
        queue("b")
        controller.play(work("film"))
        assertEquals("p1", loaded)
        end()
        controller.nowPlaying.await { it?.partIndex == 1 }
        assertEquals("p2", loaded)
        assertTrue(engine.state.value.playing)
        end()
        assertEquals("p2", loaded)
        assertFalse(engine.state.value.playing)
        controller.next()
        assertEquals("b", item)
    }

    /** With the history paused nothing remembers the part, so only the player knows which one failed. */
    @Test fun playAndTryAgainOnAFailedPartStartThatPartAgain() = listOf<Fixture.() -> Unit>({ controller.togglePlay() }, { controller.retry() }).forEach { again ->
        player(true) {
            graph.prefs.set(HistoryPausedPref, true)
            controller.play(work("film"))
            controller.playPart(1)
            controller.nowPlaying.await { it?.partIndex == 1 }
            // why: the source is asked once more by itself, so the error is shown when that fails too
            engine.state.update { it.copy(error = "the network went away", playing = false) }
            engine.loadCount.await { it == 3 }
            controller.nowPlaying.await { it?.loading == false }
            // why: another message, so that the state is a new one even to a collector that missed the load in between
            engine.state.update { it.copy(error = "the network is still away", playing = false) }
            controller.nowPlaying.await { it?.error != null }
            again()
            engine.loadCount.await { it == 4 }
            assertEquals("p2", loaded)
            controller.nowPlaying.await { it?.loading == false && it.error == null }
            assertEquals(1, controller.nowPlaying.value?.partIndex)
            assertTrue(engine.state.value.playing)
        }
    }

    @Test fun aFailedItemStartsAgainWhereItStopped() = listOf<Triple<Long, Long, suspend Fixture.() -> Unit>>(
        Triple(100_000L, 100_000L) { engine.state.update { it.copy(error = "the network went away", playing = false) } },
        // the source says it is over long before it is
        Triple(100_000L, 100_000L) {
            engine.state.update { it.copy(ended = true, playing = false) }
            controller.onEvent(EngineEvent.Ended)
        },
        // there is nothing left to go on with
        Triple(LENGTH, 0L) { engine.state.update { it.copy(error = "the network went away", playing = false) } },
    ).forEach { (stopped, start, fail) ->
        player(true) {
            graph.prefs.set(HistoryPausedPref, true)
            // why: opened paused and started by hand, so the retry plays by what the item did and not by how it was opened
            controller.prepare(track("a"))
            controller.nowPlaying.await { it?.loading == false }
            controller.setPlaying(true)
            engine.state.update { it.copy(positionMillis = stopped, durationMillis = LENGTH) }
            fail()
            controller.nowPlaying.await { it?.error != null }
            controller.retry()
            engine.loadCount.await { it == 2 }
            assertEquals(start, engine.loaded.last().startMillis)
            controller.nowPlaying.await { it?.loading == false && it.error == null }
            assertTrue(engine.state.value.playing)
        }
    }

    @Test fun aRetryThatFailsBeforeItStartsKeepsThePlace() = player(true) {
        graph.prefs.set(HistoryPausedPref, true)
        controller.play(track("a"))
        engine.state.update { it.copy(positionMillis = 100_000, durationMillis = LENGTH, error = "the network went away", playing = false) }
        controller.nowPlaying.await { it?.error != null }
        controller.retry()
        engine.loadCount.await { it == 2 }
        controller.nowPlaying.await { it?.loading == false && it.error == null }
        // the engine opened the source and got no further, so its own position says nothing
        engine.state.update { it.copy(started = false, positionMillis = 0, error = "the network is still away", playing = false) }
        controller.nowPlaying.await { it?.error != null }
        controller.retry()
        engine.loadCount.await { it == 3 }
        assertEquals(100_000, engine.loaded.last().startMillis)
    }

    @Test fun partsThatAreEpisodesFollowTheSetting() {
        player(true) {
            controller.play(work("season"))
            end()
            assertEquals("p2", loaded)
        }
        player(false) {
            controller.play(work("season"))
            end()
            assertEquals("p1", loaded)
            assertFalse(engine.state.value.playing)
            controller.next()
            assertEquals("p2", loaded)
        }
    }

    @Test fun offAnAudiobookPlaysOnToItsLastChapter() = player(false) {
        controller.play(work("book", ContentType.AUDIOBOOK))
        end()
        assertEquals("p2", loaded)
    }

    @Test fun offRepeatStillRepeatsTheItem() = player(false) {
        queue("b")
        controller.play(track("a"))
        controller.setLoop(true)
        end()
        assertEquals("a", item)
        assertEquals(listOf(0L), engine.seeks)
        assertTrue(engine.state.value.playing)
    }

    @Test fun theSleepTimerAtTheEndIsUsedUpWhateverTheSetting() = listOf(true, false).forEach { on ->
        player(on) {
            queue("b")
            controller.play(track("a"))
            controller.sleepTimer.endOfItem()
            end()
            assertEquals("a", item)
            assertFalse(engine.state.value.playing)
            assertEquals(SleepState.Off, controller.sleepTimer.state.value)
            controller.togglePlay()
            assertEquals(listOf(0L), engine.seeks)
            end()
            assertEquals(if (on) "b" else "a", item)
        }
    }

    @Test fun anItemThatStopsBeforeItsEndLeadsNowhere() = listOf(true, false).forEach { on ->
        player(on) {
            queue("b")
            controller.play(track("a"))
            engine.state.update { it.copy(playing = false, ended = true, positionMillis = 100_000, durationMillis = LENGTH) }
            controller.onEvent(EngineEvent.Ended)
            assertEquals("a", item)
            assertNotNull(controller.nowPlaying.value?.error)
        }
    }

    @Test fun anItemThatCannotStartLeadsNowhere() = listOf(true, false).forEach { on ->
        player(on) {
            queue("b")
            controller.play(PlayItem("none.ext", "x", ContentType.VIDEO, "x", "https://e/x"))
            assertEquals("x", item)
            assertNotNull(controller.nowPlaying.value?.error)
            assertTrue(engine.loaded.isEmpty())
        }
    }

    @Test fun turnedOffWhileAnItemPlaysItHoldsForThatItem() = player(true) {
        queue("b", "c")
        controller.play(track("a"))
        graph.prefs.set(AutoplayPref, false)
        end()
        assertEquals("a", item)
        graph.prefs.set(AutoplayPref, true)
        assertFalse(engine.state.value.playing, "turning it on starts nothing by itself")
        controller.togglePlay()
        end()
        assertEquals("b", item)
    }
}

private fun track(id: String) = PlayItem(RSS_SOURCE, id, ContentType.PODCAST, "T$id", "https://x/$id")
