package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** docs/torrents.md: a torrent gets a frame of its video as its cover. */
class TorrentCoversTest {
    private val id = "a".repeat(40)
    private val link = checkNotNull(torrentLink("magnet:?xt=urn:btih:$id"))
    private val frame = picture(1)
    private val chosen = picture(2)
    private val playing = MutableStateFlow<NowPlaying?>(NowPlaying(PlayItem(TORRENT_SOURCE, "$id/H.mkv", ContentType.VIDEO, "H", link.magnet), loading = false))
    private val far = EngineState(playing = true, rendered = true, positionMillis = 240_000, durationMillis = 2_400_000)

    /** The first bytes of a JPEG, which is all the covers look at. */
    private fun picture(last: Byte) = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), last) + ByteArray(12)

    private val TestGraph.covers get() = TorrentCovers(db, artwork, Duration.ZERO)

    private suspend fun TestGraph.keep(state: EngineState = far) = covers.keep(id, playing, MutableStateFlow(state)) { frame }

    private suspend fun TestGraph.cover() = artwork.customCover(TORRENT_SOURCE, id).first()?.read()

    private fun test(block: suspend TestGraph.() -> Unit): Unit = runBlocking {
        withTimeout(30.seconds) { testGraph().run { get<AddedTorrents>().add(link).let { block() } } }
    }

    @Test fun aFrameFromWellIntoTheVideoIsTheCover() = test {
        val engine = MutableStateFlow(EngineState())
        runBlocking {
            val keeping = launch(start = CoroutineStart.UNDISPATCHED) { covers.keep(id, playing, engine) { frame } }
            // Each lacks one thing: the time, the first picture, playing, the picture of the place a seek went to
            for (early in listOf(far.copy(positionMillis = 239_999), far.copy(rendered = false), far.copy(playing = false), far.copy(buffering = true))) {
                engine.value = early
                repeat(20) { yield() }
                assertTrue(keeping.isActive)
                assertNull(cover())
            }
            engine.value = far
            keeping.join()
        }
        assertContentEquals(frame, cover())
    }

    @Test fun aLongVideoIsNotWaitedForPastFiveMinutes() = test {
        keep(far.copy(positionMillis = 300_000, durationMillis = 10_000_000))
        assertContentEquals(frame, cover())
    }

    @Test fun aChosenCoverStays() = test {
        artwork.setCustomCover(TORRENT_SOURCE, id, chosen)
        keep()
        assertContentEquals(chosen, cover())
        get<AddedTorrents>().remove(id)
        assertContentEquals(chosen, cover())
    }

    @Test fun aCoverChosenWhileItWasTakenStays() = test {
        covers.keep(id, playing, MutableStateFlow(far)) {
            artwork.setCustomCover(TORRENT_SOURCE, id, chosen)
            frame
        }
        assertContentEquals(chosen, cover())
    }

    @Test fun aResetCoverDoesNotComeBack() = test {
        keep()
        artwork.resetCustomCover(TORRENT_SOURCE, id)
        keep()
        assertNull(cover())
    }

    @Test fun theFrameGoesWithTheTorrent() = test {
        keep()
        get<AddedTorrents>().remove(id)
        assertNull(cover())
        keep()
        assertNull(cover())
    }

    private fun source(name: String, seriesId: String) = WorkSourceInfo(WorkKey(name, seriesId), name, "", null, ContentType.VIDEO)

    @Test fun aTorrentJoinedToAWorkGivesItNoFrame() = test {
        val works: WorkSourceRepository = get()
        works.join(source("show", "s"), source(TORRENT_SOURCE, id))
        keep()
        assertNull(artwork.customCover("show", "s").first(), "the work's own poster shows")
        artwork.setCustomCover("show", "s", chosen)
        keep()
        assertContentEquals(chosen, artwork.customCover("show", "s").first()?.read())
    }

    @Test fun aTorrentThatIsTheHomeOfItsWorkGetsItsFrame() = test {
        val works: WorkSourceRepository = get()
        works.join(source(TORRENT_SOURCE, id), source("show", "s"))
        keep()
        assertContentEquals(frame, cover())
    }

    @Test fun aPictureThatIsNoneLeavesThePlaceholder() = test {
        covers.keep(id, playing, MutableStateFlow(far)) { byteArrayOf(1, 2, 3) }
        assertNull(cover())
    }

    // why: on the test's own clock, or on a busy machine both waits were over at once and the picture was taken before the seek
    @Test fun aSeekWhileItSettlesStartsTheWaitAgain() = runTest {
        val graph = testGraph()
        graph.get<AddedTorrents>().add(link)
        val engine = MutableStateFlow(far)
        var pictures = 0
        val keeping = launch(start = CoroutineStart.UNDISPATCHED) {
            TorrentCovers(graph.db, graph.artwork, 200.milliseconds).keep(id, playing, engine) {
                pictures++
                frame
            }
        }
        delay(50)
        engine.value = far.copy(buffering = true)
        delay(400)
        assertEquals(0, pictures)
        engine.value = far
        keeping.join()
        assertEquals(1, pictures)
        assertContentEquals(frame, graph.cover())
    }

    @Test fun aPictureThatCannotBeTakenOrKeptEndsNothing() = test {
        covers.keep(id, playing, MutableStateFlow(far)) { throw IOException("The disk is full") }
        assertNull(cover())
        keep()
        assertContentEquals(frame, cover())
    }
}
