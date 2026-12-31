package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivalHold
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeFileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.RepositoryNavigation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.playerParts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.starves
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.FakeSessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.random.nextULong
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val FIRST = "H/H.S01E01.mkv"
private const val SECOND = "H/H.S01E02.mkv"

class TorrentPlaybackTest {
    private val link = assertNotNull(torrentLink("magnet:?xt=urn:btih:${"a".repeat(40)}&dn=Harbor.Lights.S01"))
    private val video = ByteArray(100) { it.toByte() }
    private val engine = FakeTorrentEngine(
        listOf(FakeTorrentContent(link.id, setOf(link.source), mapOf(FIRST to video, SECOND to ByteArray(80), "H/H.S01E01.pt.srt" to "1\n00:00:01,000 --> 00:00:02,000\nOlá\n".encodeToByteArray()))),
    )
    private val server = FakeFileServer()
    private val graph = testGraph(torrentEngine = engine, fileServer = server)
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-playback-${Random.nextULong()}"
    private val threads = TestThreads()

    @AfterTest fun cleanUp() {
        threads.close()
        systemFileSystem().deleteRecursively(folder)
    }

    private fun playback(waits: TorrentWaits = TorrentWaits(linger = 0.seconds)) = TorrentPlayback(added(), graph.get(), graph.prefs, server, graph.scope, folder, systemFileSystem(), waits, graph.get(IoDispatcher))

    private fun added() = AddedTorrents(graph.db, graph.get(), { 5L }, graph.scope, graph.get(DefaultDispatcher))

    private fun test(block: suspend CoroutineScope.() -> Unit): Unit = runBlocking {
        graph.prefs.set(TorrentsOnPref, true)
        withTimeout(30.seconds) {
            added().add(link)
            added().search(link.id)
            added().torrent(link.id).first { it?.content != null }
            while (engine.isRunning) delay(5)
            block()
        }
    }

    private suspend fun TorrentPlayback.media(path: String = FIRST): ArrivingMedia = assertNotNull(open("${link.id}/$path").arriving)

    private suspend fun stopped() {
        while (engine.isRunning) delay(5)
    }

    @Test fun aFilePlaysFromAnAddressUntilItIsClosed() = test {
        val resolved = playback().open("${link.id}/$FIRST")
        val file = server.files.value.getValue(resolved.streams.streams.single().url)
        assertEquals(100, file.size)
        // A seek ahead
        file.open(60L until 100L).use { reader ->
            val into = ByteArray(10)
            assertEquals(10, reader.read(60, into))
            assertContentEquals(video.copyOfRange(60, 70), into)
        }
        assertNotNull(resolved.arriving).close()
        assertEquals(emptyMap(), server.files.value)
        stopped()
    }

    @Test fun whatCannotPlaySaysWhy() = test {
        val playback = playback()
        assertFailsWith<IOException> { playback.open("${link.id}/H/none.mkv") }
        assertFailsWith<IOException> { playback.open("${"b".repeat(40)}/$FIRST") }
        graph.prefs.set(TorrentSpacePref, 90)
        assertEquals(100, assertFailsWith<TorrentSpaceException> { playback.open("${link.id}/$FIRST") }.size)
        graph.prefs.set(TorrentsOnPref, false)
        assertFailsWith<TorrentsOffException> { playback.open("${link.id}/$SECOND") }
        assertFalse(engine.isRunning)
    }

    @Test fun withoutAnEngineNothingAsksToTurnTorrentsOn() = test {
        val none = testGraph(torrentEngine = null, fileServer = server)
        assertFailsWith<TorrentsUnavailableException> { none.get<TorrentPlayback>().open("${link.id}/$FIRST") }
    }

    @Test fun theNextEpisodeFindsTheTorrentStillOpen() = test {
        val playback = playback(TorrentWaits(linger = 1.minutes))
        val starts = engine.starts
        playback.media().close()
        playback.media(SECOND).close()
        assertEquals(starts + 1, engine.starts)
    }

    @Test fun anEpisodeThatDoesNotFitBesideTheLastOneTakesItsPlace() = test {
        graph.prefs.set(TorrentSpacePref, 150)
        val playback = playback(TorrentWaits(linger = 1.minutes))
        val starts = engine.starts
        playback.media().close()
        playback.media(SECOND).close()
        assertEquals(starts + 2, engine.starts)
    }

    @Test fun anEpisodeThatDoesNotFitOnTheDiskTakesThePlaceOfTheLastOne() = test {
        val playback = playback(TorrentWaits(linger = 1.minutes))
        engine.free = 79
        val starts = engine.starts
        playback.media().close()
        playback.media(SECOND).close()
        assertEquals(starts + 2, engine.starts)
        // why: what it fetched is there already, so the space left says nothing
        playback.media(SECOND).close()
        assertEquals(starts + 2, engine.starts)
    }

    @Test fun whatAClosedAppLeftBehindGoes() = test {
        val left = graph.get<okio.Path>(CacheDir) / "torrents" / "left"
        for (each in listOf(left, folder)) {
            systemFileSystem().createDirectories(each)
            systemFileSystem().write(each / "a") { writeUtf8("a") }
        }
        val playback = playback()
        val media = playback.media(SECOND)
        assertFalse(systemFileSystem().exists(left))
        playback.tidy()
        assertTrue(systemFileSystem().exists(folder / "a"))
        media.close()
        stopped()
        systemFileSystem().createDirectories(left)
        while (systemFileSystem().exists(folder)) {
            playback.tidy()
            delay(5)
        }
        assertFalse(systemFileSystem().exists(left))
    }

    // why: a player reads ahead while it plays from what it has, and while it is paused
    @Test fun readingAheadIsNotAWait() = test {
        engine.arrived.value = 10
        val media = playback(TorrentWaits(patience = 50.milliseconds, linger = 0.seconds)).media()
        media.starving(false)
        val reading = launch { runCatchingExceptions { server.files.value.values.single().open(0L until 100L).read(50, ByteArray(10)) } }
        delay(200)
        assertNull(media.arrival.value.failure)
        media.starving(true)
        assertIs<TorrentNobodyException>(media.arrival.first { it.failure != null }.failure)
        media.close()
        reading.cancel()
    }

    @Test fun aPlayerStarvesWhenItIsOutOfDataAndMeantToPlay() {
        val np = NowPlaying(PlayItem(TORRENT_SOURCE, "a", ContentType.VIDEO, "a", ""))
        val ready = np.copy(loading = false)
        val playing = EngineState(loaded = true, started = true, playing = true)
        assertTrue(np.starves(playing))
        assertFalse(ready.starves(playing))
        assertTrue(ready.starves(playing.copy(buffering = true)))
        assertTrue(ready.starves(playing.copy(started = false)))
        assertFalse(ready.starves(playing.copy(buffering = true, playing = false)))
        assertTrue(ready.starves(playing.copy(buffering = true, playing = false, playWhenReady = true)))
    }

    @Test fun nobodySharingEndsTheWait() = test {
        engine.arrived.value = 10
        val media = playback(TorrentWaits(patience = 50.milliseconds, linger = 0.seconds)).media()
        // why: only a player that waits has run out of patience
        delay(150)
        assertNull(media.arrival.value.failure)
        val reading = launch { runCatchingExceptions { server.files.value.values.single().open(0L until 100L).read(50, ByteArray(10)) } }
        assertIs<TorrentNobodyException>(media.arrival.first { it.failure != null }.failure)
        media.close()
        reading.cancel()
    }

    @Test fun aNetworkThatTorrentsMayNotUseIsNotNobody() = test {
        graph.prefs.set(TorrentsRoutedOnlyPref, true)
        val media = playback(TorrentWaits(patience = 50.milliseconds, linger = 0.seconds)).media()
        val reading = async { server.files.value.values.single().open(0L until 100L).read(0, ByteArray(10)) }
        media.arrival.first { it.hold == ArrivalHold.ROUTE }
        delay(150)
        assertNull(media.arrival.value.failure)
        graph.prefs.set(TorrentsRoutedOnlyPref, false)
        assertEquals(10, reading.await())
        media.close()
    }

    @Test fun thePlayerSeesWhoSendsItAndHowFast() = test {
        val media = playback().media()
        engine.report(link.id, TorrentStatus(people = 24, downloadSpeed = 3_100_000))
        assertEquals(3_100_000, media.arrival.first { it.people == 24 }.speed)
        media.close()
    }

    @Test fun turningTorrentsOffEndsIt() = test {
        val media = playback().media()
        graph.prefs.set(TorrentsOnPref, false)
        assertIs<TorrentsOffException>(media.arrival.first { it.failure != null }.failure)
        media.close()
    }

    @Test fun aDiskThatFillsUpEndsIt() = test {
        val full = object : TorrentEngine by engine {
            override suspend fun open(source: TorrentSource): Torrent {
                val real = engine.open(source)
                return object : Torrent by real {
                    override suspend fun reader(file: TorrentFile): TorrentReader = throw TorrentDiskException()
                }
            }
        }
        val graph = testGraph(db = graph.db, torrentEngine = full, fileServer = server)
        val media = TorrentPlayback(graph.get(), graph.get(), graph.prefs, server, graph.scope, folder, systemFileSystem(), TorrentWaits(linger = 0.seconds), graph.get(IoDispatcher)).media()
        assertFailsWith<TorrentDiskException> { server.files.value.values.single().open(0L until 100L).read(0, ByteArray(10)) }
        assertIs<TorrentDiskException>(media.arrival.value.failure)
        media.close()
    }

    @Test fun itsSubtitlesAreTracksWhileItIsOpen() = test {
        val media = playback().media()
        val track = media.subtitles().single()
        assertEquals("pt" to "srt", track.language to track.format)
        assertTrue("Olá" in systemFileSystem().read(track.url.toPath()) { readUtf8() })
        media.close()
        stopped()
        assertFalse(systemFileSystem().exists(track.url.toPath()))
    }

    @Test fun aRetryKeepsItsSubtitlesWhenTheFirstTryCloses() = test {
        val playback = playback(TorrentWaits(linger = 50.milliseconds))
        val first = playback.media()
        first.subtitles()
        val retry = playback.media()
        val track = retry.subtitles().single()
        first.close()
        delay(300)
        assertTrue(systemFileSystem().exists(track.url.toPath()))
        retry.close()
        stopped()
        assertFalse(systemFileSystem().exists(track.url.toPath()))
    }

    @Test fun subtitlesThatDoNotComeAreLeftOut() = test {
        val media = playback(TorrentWaits(subtitles = 20.milliseconds, linger = 0.seconds)).media()
        engine.arrived.value = 5
        engine.report(link.id, TorrentStatus(downloaded = 5))
        assertEquals(emptyList(), media.subtitles())
        media.close()
    }

    // why: the load it cancels had opened the torrent, and nobody else would close it
    @Test fun nextWhileItWaitsLeavesNothingOpen() = test {
        engine.arrived.value = 5
        val scope = CoroutineScope(threads.dispatcher + Job())
        threads.run {
            val controller = PlayerController(graph, FakeEngine(), scope)
            controller.open(PlayItem(TORRENT_SOURCE, "${link.id}/$FIRST", ContentType.VIDEO, "The first boat", ""))
            val first = controller.nowPlaying.first { it?.arriving != null }?.arriving
            val next = launch { controller.next() }
            controller.nowPlaying.first { it?.arriving != null && it.arriving !== first }
            assertEquals(1, server.files.value.size)
            next.cancel()
            controller.close()
            assertEquals(emptyMap(), server.files.value)
        }
        scope.cancel()
    }

    // why: a torrent that nobody sends now would keep the person at it for minutes
    @Test fun nextDoesNotWaitForWhatStillArrives() = test {
        engine.arrived.value = 5
        val section = graph.seriesRepository.info(TORRENT_SOURCE, link.id).series.sections.first()
        val (first, second) = graph.seriesRepository.sectionEntries(TORRENT_SOURCE, link.id, section.id, null).items.map { it.toPlayItem(TORRENT_SOURCE) }
        val scope = CoroutineScope(threads.dispatcher + Job())
        threads.run {
            val player = FakeEngine()
            val controller = PlayerController(graph, player, scope)
            controller.open(first)
            controller.nowPlaying.first { it?.arriving != null }
            // A headset only skips once the engine is told that it can
            player.navigationFlow.first { it == (false to true) }
            val next = launch { controller.next() }
            controller.nowPlaying.first { it?.item?.itemId == second.itemId && it.arriving != null }
            player.navigationFlow.first { it == (true to false) }
            next.cancel()
            val previous = launch { controller.previous() }
            controller.nowPlaying.first { it?.item?.itemId == first.itemId && it.arriving != null }
            previous.cancel()
            controller.close()
        }
        scope.cancel()
    }

    // why: nobody in a session gets another's link, and the history keeps the one of the item that plays
    @Test fun aRetryInAWatchTogetherUsesTheLinkThatIsHereByThen() = test {
        added().remove(link.id)
        val scope = CoroutineScope(threads.dispatcher + Job())
        val item = PlayItem(TORRENT_SOURCE, "${link.id}/$FIRST", ContentType.VIDEO, "The first boat", "")
        val session = FakeSessionControl("guest") { 0 }
        threads.run {
            val navigation = RepositoryNavigation(graph.queueRepository, graph.seriesRepository)
            val controller = PlayerController(playerParts(graph), FakeEngine(), scope, { "en" }, graph.cacheDir, navigation, MutableStateFlow(session), threads.dispatcher)
            session.state.value = SessionState(1, "host", item = item.toWire(), playing = false, positionMillis = 0)
            assertEquals("", controller.nowPlaying.first { it?.error != null }?.item?.url)
            added().add(link)
            added().search(link.id)
            added().torrent(link.id).first { it?.content != null }
            controller.retry()
            assertEquals(link.magnet, controller.nowPlaying.first { it?.loading == false && it.error == null }?.item?.url)
            controller.close()
        }
        scope.cancel()
    }

    @Test fun thePlayerStopsWithTheReasonAndTriesAgain() = test {
        val scope = CoroutineScope(threads.dispatcher + Job())
        val player = FakeEngine()
        threads.run {
            val controller = PlayerController(graph, player, scope)
            controller.play(PlayItem(TORRENT_SOURCE, "${link.id}/$FIRST", ContentType.VIDEO, "The first boat", ""))
            val playing = controller.nowPlaying.first { it?.loading == false }
            assertNull(playing?.error)
            assertEquals(server, player.loaded.single().servedBy)
            assertEquals(listOf("pt"), player.loaded.single().subtitles.map { it.language })
            player.seekTo(30_000)
            graph.prefs.set(TorrentsOnPref, false)
            val failed = controller.nowPlaying.first { it?.error != null }
            assertIs<TorrentsOffException>(failed?.errorCause)
            assertNull(failed?.arriving)
            assertEquals(emptyMap(), server.files.value)
            graph.prefs.set(TorrentsOnPref, true)
            controller.retry(failed?.errorCause)
            controller.nowPlaying.first { it?.loading == false && it.error == null }
            assertEquals(30_000, player.loaded.last().startMillis)
            controller.close()
            assertEquals(emptyMap(), server.files.value)
        }
        scope.cancel()
    }
}
