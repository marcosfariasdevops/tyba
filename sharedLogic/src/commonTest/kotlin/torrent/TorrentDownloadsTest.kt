package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.NOBODY_ERROR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.UNAVAILABLE_ERROR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.decodeSubtitles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.downloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.fakeHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.fileBase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRoute
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.random.nextULong
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val FIRST = "H/H.S01E01.mkv"
private const val SECOND = "H/H.S01E02.mkv"

/** docs/torrents.md: files of a torrent through the download queue, kept while unfinished and shared once done. */
class TorrentDownloadsTest {
    private val link = assertNotNull(torrentLink("magnet:?xt=urn:btih:${"a".repeat(40)}&dn=Harbor.Lights.S01"))
    private val video = ByteArray(100) { it.toByte() }
    private val engine = FakeTorrentEngine(
        listOf(FakeTorrentContent(link.id, setOf(link.source), mapOf(FIRST to video, SECOND to ByteArray(80), "H/H.S01E01.pt.srt" to "1\n00:00:01,000 --> 00:00:02,000\nOlá\n".encodeToByteArray()))),
    )
    private val graph = testGraph(torrentEngine = engine)
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-torrent-downloads-${Random.nextULong()}"
    private val files = systemFileSystem()
    private val data = graph.get<Path>(CacheDir) / "torrents" / link.id
    private val downloads = downloads(TorrentWaits(patience = 300.milliseconds, network = 0.seconds))
    private val manager = manager(downloads)
    private val dao = graph.db.downloads()

    private fun downloads(waits: TorrentWaits) = TorrentDownloads(graph.get(), graph.get(), graph.prefs, graph.scope, files, waits, graph.get(IoDispatcher))

    private fun manager(downloads: TorrentDownloads): DownloadManager = downloadManager(graph, fakeHost(folder), graph.network.httpClient(), torrents = downloads)

    @AfterTest fun cleanUp() {
        files.deleteRecursively(folder)
        files.deleteRecursively(data)
    }

    private fun test(block: suspend CoroutineScope.() -> Unit): Unit = runBlocking {
        graph.prefs.set(TorrentsOnPref, true)
        withTimeout(30.seconds) { block() }
    }

    private fun item(path: String = FIRST) = PlayItem(TORRENT_SOURCE, "${link.id}/$path", ContentType.VIDEO, "Harbor Lights", link.magnet)

    private suspend fun row(path: String = FIRST): DownloadEntry? = dao.get(TORRENT_SOURCE, "${link.id}/$path")

    private suspend fun DownloadManager.fetch(path: String = FIRST): DownloadEntry {
        download(item(path))
        assertTrue(runNext())
        return assertNotNull(row(path))
    }

    private fun written() = files.listOrNull(folder / "a").orEmpty().map { it.name.substringAfter("] ").substringAfter("].") }.sorted()

    private suspend fun eventually(what: suspend () -> Boolean) {
        while (!what()) delay(5)
    }

    /** Starts the download of the first episode and waits until half of it is there. */
    private suspend fun CoroutineScope.half(): Job {
        engine.arrived.value = 50
        manager.download(item())
        val running = launch { manager.runNext() }
        eventually { row()?.status == DownloadStatus.RUNNING && engine.isRunning && files.exists(data) }
        return running
    }

    @Test fun aFileIsKeptWithItsSubtitlesAndSharedUntilTheRatio() = test {
        val done = manager.fetch()
        assertEquals(DownloadStatus.DONE, done.status)
        assertEquals(100, done.sizeBytes)
        assertContentEquals(video, files.read(assertNotNull(done.path).toPath()) { readByteArray() })
        val subtitle = decodeSubtitles(done.subtitlesJson).single()
        assertEquals("pt", subtitle.language)
        assertTrue("Olá" in files.read(subtitle.url.toPath()) { readUtf8() })
        assertEquals(listOf("0.pt.srt", "mkv"), written())
        assertTrue(manager.pending().first(), "Android keeps the app alive while it shares")
        engine.report(link.id, TorrentStatus(uploaded = 65))
        eventually { downloads.sharing.first()[link.id] == TorrentSharing(0.6, 1.0) }
        engine.report(link.id, TorrentStatus(uploaded = 100))
        eventually { !engine.isRunning }
        eventually { downloads.sharing.first().isEmpty() && !manager.pending().first() }
        assertFalse(files.exists(data))
        assertTrue(files.exists(assertNotNull(done.path).toPath()))
    }

    @Test fun aPauseKeepsWhatArrivedAndResumingGoesOn() = test {
        val running = half()
        manager.pause(TORRENT_SOURCE, item().itemId)
        running.cancelAndJoin()
        eventually { !engine.isRunning }
        assertTrue(files.exists(data))
        assertEquals(emptyList(), written())
        // A restart of the app
        graph.get<Torrents>().tidy()
        assertTrue(files.exists(data))
        engine.arrived.value = Long.MAX_VALUE
        manager.resume(TORRENT_SOURCE, item().itemId)
        assertTrue(manager.runNext())
        assertEquals(DownloadStatus.DONE, row()?.status)
    }

    @Test fun whatWasWatchedIsNotFetchedAgain() = test {
        graph.get<AddedTorrents>().bring(link.id, link.magnet)
        val watching = graph.get<Torrents>().open(link.source)
        watching.reader(watching.files().first { it.path == FIRST }).use { it.read(0, ByteArray(100)) }
        manager.fetch()
        assertTrue(watching.status.value.downloaded < 100)
        watching.close()
    }

    @Test fun cancellingDeletesWhatArrivedUnlessItIsBeingWatched() = test {
        val running = half()
        val watching = graph.get<Torrents>().open(link.source)
        running.cancelAndJoin()
        manager.cancel(TORRENT_SOURCE, item().itemId)
        assertNull(row())
        assertTrue(files.exists(data))
        watching.close()
        assertFalse(files.exists(data))
        assertFalse(engine.isRunning)
    }

    // why: an app that is closed while the subtitles arrive leaves them by names that no row knows
    @Test fun cancellingDeletesTheSubtitlesOfADownloadThatNeverEnded() = test {
        val running = half()
        running.cancelAndJoin()
        val base = fileBase(assertNotNull(row()))
        listOf("part", "sub.part", "0.pt.srt", "1.srt").forEach { files.write(folder / "a" / "$base.$it") { writeUtf8("x") } }
        listOf("$base.jpg", "$base.nfo", "$base.pt.srt", "other.srt").forEach { files.write(folder / "a" / it) { writeUtf8("x") } }
        manager.cancel(TORRENT_SOURCE, item().itemId)
        assertEquals(listOf("jpg", "nfo", "other.srt", "pt.srt"), written().sorted())
    }

    @Test fun deletingADownloadEndsItsSharingAlone() = test {
        manager.fetch()
        manager.fetch(SECOND)
        assertEquals(1, engine.openIds.size)
        // The ratio is of both files together
        engine.report(link.id, TorrentStatus(uploaded = 100))
        delay(50)
        assertTrue(engine.isRunning)
        manager.delete(TORRENT_SOURCE, item().itemId)
        eventually { !engine.isRunning }
        assertNull(row())
        assertEquals(DownloadStatus.DONE, row(SECOND)?.status)
    }

    @Test fun deletingOneOfTwoSharedDownloadsDeletesItsData() = test {
        manager.fetch()
        manager.fetch(SECOND)
        manager.delete(TORRENT_SOURCE, item().itemId)
        assertTrue(engine.isRunning)
        assertFalse(files.exists(data / FIRST))
        assertTrue(files.exists(data / SECOND))
    }

    @Test fun whatWasOnlyWatchedGoesWhileAnotherFileIsShared() = test {
        manager.fetch()
        val watching = graph.get<Torrents>().open(link.source)
        watching.reader(watching.files().first { it.path == SECOND }).use { it.read(0, ByteArray(80)) }
        assertTrue(files.exists(data / SECOND))
        watching.close()
        assertTrue(engine.isRunning)
        assertFalse(files.exists(data / SECOND))
        assertTrue(files.exists(data / FIRST))
    }

    // why: Android's worker, and its notification with Stop sharing, end at the first false
    @Test fun nothingEndsBetweenADownloadAndItsSharing() = test {
        engine.arrived.value = 0
        manager.download(item())
        val seen = mutableListOf<Boolean>()
        val collecting = launch { manager.pending().collect { seen += it } }
        val running = launch { manager.runNext() }
        eventually { row()?.status == DownloadStatus.RUNNING && seen.isNotEmpty() }
        engine.arrived.value = Long.MAX_VALUE
        running.join()
        eventually { downloads.sharing.first().isNotEmpty() }
        assertEquals(listOf(true), seen)
        downloads.stopSharing()
        eventually { seen.lastOrNull() == false }
        collecting.cancelAndJoin()
    }

    @Test fun theLastDownloadDeletedEndsTheSharing() = test {
        manager.fetch()
        manager.delete(TORRENT_SOURCE, item().itemId)
        assertFalse(engine.isRunning)
        assertFalse(files.exists(data))
        assertEquals(emptyList(), written())
    }

    @Test fun aRemovedTorrentIsSharedNoMoreAndItsDownloadStays() = test {
        val done = manager.fetch()
        graph.get<AddedTorrents>().remove(link.id)
        eventually { !engine.isRunning }
        assertTrue(files.exists(assertNotNull(done.path).toPath()))
        assertEquals(DownloadStatus.DONE, row()?.status)
    }

    @Test fun theFinishedFileCanGoWhileItIsShared() = test {
        val done = manager.fetch()
        files.delete(assertNotNull(done.path).toPath())
        assertTrue(engine.shares(link.id))
        downloads.stopSharing()
        assertFalse(engine.isRunning)
        assertEquals(DownloadStatus.DONE, row()?.status)
    }

    @Test fun withNoNetworkForTorrentsItWaitsWithoutFailing() = test {
        half()
        graph.network.apply(NetworkSettings(tunnel = TunnelRoute(null)))
        eventually { row()?.status == DownloadStatus.QUEUED }
        assertEquals(0, row()?.attempts)
        assertFalse(manager.runNext(), "it is not tried while the tunnel is down")
        assertFalse(manager.pending().first())
        assertTrue(files.exists(data))
        engine.arrived.value = Long.MAX_VALUE
        graph.network.apply(NetworkSettings())
        eventually { manager.runNext() }
        assertEquals(DownloadStatus.DONE, row()?.status)
    }

    @Test fun turningTorrentsOffLeavesItWaiting() = test {
        half()
        graph.prefs.set(TorrentsOnPref, false)
        eventually { row()?.status == DownloadStatus.QUEUED }
        assertEquals(0, row()?.attempts)
        assertFalse(engine.isRunning)
    }

    @Test fun aFileNobodySendsFailsOnceItsTriesAreOver() = test {
        engine.arrived.value = 50
        manager.download(item())
        repeat(4) {
            dao.upsert(assertNotNull(row()).copy(retryAtMillis = 0))
            assertTrue(manager.runNext())
        }
        assertEquals(DownloadStatus.FAILED to NOBODY_ERROR, row()?.let { it.status to it.error })
        assertTrue(files.exists(data), "a retry goes on from it")
    }

    @Test fun aFileThatIsNotInTheTorrentIsUnavailable() = test {
        assertEquals(UNAVAILABLE_ERROR, manager.fetch("H/none.mkv").error)
        assertFalse(engine.isRunning)
    }

    @Test fun nothingIsArchivedByItself() = test {
        manager.archive(item(), 1080, audioOnly = false)
        assertNull(row())
    }
}
