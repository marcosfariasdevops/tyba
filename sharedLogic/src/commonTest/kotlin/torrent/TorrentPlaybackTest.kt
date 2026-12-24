package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivalHold
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeFileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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

    private fun playback(waits: TorrentWaits = TorrentWaits(linger = 0.seconds)) = TorrentPlayback(added(), graph.get(), graph.prefs, server, graph.scope, folder, systemFileSystem(), waits)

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

    @Test fun nobodySharingEndsTheWait() = test {
        engine.arrived.value = 10
        val media = playback(TorrentWaits(patience = 50.milliseconds, linger = 0.seconds)).media()
        // why: only a player that waits has run out of patience
        delay(150)
        assertNull(media.arrival.value.failure)
        val reading = launch { runCatching { server.files.value.values.single().open(0L until 100L).read(50, ByteArray(10)) } }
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
        val media = TorrentPlayback(graph.get(), graph.get(), graph.prefs, server, graph.scope, folder, systemFileSystem(), TorrentWaits(linger = 0.seconds)).media()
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
