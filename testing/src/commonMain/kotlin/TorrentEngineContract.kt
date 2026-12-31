package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.ByteString
import okio.FileSystem
import okio.IOException
import okio.Path
import kotlin.random.Random
import kotlin.random.nextULong
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * What every [TorrentEngine] must do the same (ADR 0028); each engine's test extends this.
 * An engine is a real program with its own threads, so the tests run in real time.
 */
public abstract class TorrentEngineContract {
    private val folder: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-torrents-${Random.nextULong()}"
    private val started = mutableListOf<TorrentEngine>()

    /** A fresh engine for one test, not started. */
    protected abstract fun engine(): TorrentEngine

    /** The v1 info hash of the torrent the tests open. */
    protected abstract val id: String

    /** The torrent as a link and as a file. */
    protected abstract val link: TorrentSource.Link
    protected abstract val file: TorrentSource.File

    /** Its files by path, at least two, each over 100 000 bytes. */
    protected abstract val contents: Map<String, ByteArray>

    /** How long a blocked engine is watched for bytes that must not come. */
    protected open val quiet: Duration = 200.milliseconds

    /** Runs after each test, once its engines stopped. */
    protected open fun cleanUp(): Unit = Unit

    // why: on Dispatchers.Default the delays and timeouts are real, not the virtual ones of runTest, since the engine's threads do not follow those
    private fun test(realTime: CoroutineDispatcher = Dispatchers.Default, block: suspend () -> Unit): TestResult = runTest(timeout = 60.seconds) {
        withContext(realTime) {
            try {
                block()
            } finally {
                withContext(NonCancellable) { started.forEach { it.stop() } }
                systemFileSystem().deleteRecursively(folder)
                cleanUp()
            }
        }
    }

    private suspend fun started(route: TorrentRoute = TorrentRoute.Direct): TorrentEngine = engine().also {
        started += it
        it.start(TorrentSetup(folder / "data", route))
    }

    private fun first() = contents.entries.first().let { (path, bytes) -> TorrentFile(path, bytes.size.toLong()) }

    private suspend fun TorrentReader.readAt(position: Long, count: Int): ByteArray {
        val into = ByteArray(count)
        var got = 0
        while (got < count) {
            val part = ByteArray(count - got)
            val n = read(position + got, part)
            if (n < 0) break
            assertTrue(n > 0, "a read returns at least one byte")
            part.copyInto(into, got, 0, n)
            got += n
        }
        return into.copyOf(got)
    }

    @Test fun aLinkAndAFileOpenTheSameTorrent(): TestResult = test {
        for (source in listOf(link, file)) {
            val engine = started()
            val torrent = engine.open(source)
            assertEquals(id, torrent.id)
            assertEquals(contents.mapValues { it.value.size.toLong() }, torrent.files().associate { it.path to it.size })
            engine.stop()
        }
    }

    @Test fun aFileTellsItsDetailsBeforeAnythingRuns(): TestResult = test {
        val details = engine().details(file)
        assertEquals(id, details.id)
        assertEquals("Pack", details.name)
        assertEquals(id, torrentLink(details.link)?.id)
        assertEquals(contents.mapValues { it.value.size.toLong() }, details.files.associate { it.path to it.size })
        assertFailsWith<IOException> { engine().details(TorrentSource.File(ByteString.EMPTY)) }
    }

    @Test fun theRoomOnTheDiskIsKnownBeforeItsFolderIs(): TestResult = test {
        val engine = engine()
        val there = engine.freeBytes(folder)
        assertEquals(there == null, engine.freeBytes(folder / "later" / "torrents") == null)
        assertTrue(there == null || there > 0)
    }

    @Test fun openingAnOpenTorrentReturnsIt(): TestResult = test {
        val engine = started()
        val torrent = engine.open(link)
        assertSame(torrent, engine.open(link))
        assertSame(torrent, engine.open(file))
    }

    @Test fun whatIsNotATorrentFailsAsIo(): TestResult = test {
        val engine = started()
        assertFailsWith<IOException> { engine.open(TorrentSource.Link("magnet:?xt=urn:btih:nothing")) }
        assertFailsWith<IOException> { engine.open(TorrentSource.File(ByteString.EMPTY)) }
    }

    @Test fun readsGiveTheFilesBytesInAnyOrder(): TestResult = test {
        val bytes = contents.values.first()
        started().open(link).also { it.files() }.reader(first()).use { reader ->
            assertEquals(bytes.size.toLong(), reader.size)
            for (position in listOf(0, bytes.size - 1000, 50_000, 10)) {
                assertContentEquals(bytes.copyOfRange(position, position + 1000), reader.readAt(position.toLong(), 1000), "at $position")
            }
            assertEquals(1, reader.read(reader.size - 1, ByteArray(1000)))
            assertEquals(-1, reader.read(reader.size, ByteArray(1000)))
        }
    }

    @Test fun twoReadersOfOneFileDoNotDisturbEachOther(): TestResult = test {
        val bytes = contents.values.first()
        val torrent = started().open(link).also { it.files() }
        coroutineScope {
            listOf(0, 60_000).map { from ->
                async { torrent.reader(first()).use { assertContentEquals(bytes.copyOfRange(from, from + 40_000), it.readAt(from.toLong(), 40_000)) } }
            }.forEach { it.await() }
        }
    }

    @Test fun aDownloadIsTheWholeFileAndTheNextOneWorksToo(): TestResult = test {
        val torrent = started().open(file)
        for (file in torrent.files()) {
            val target = folder / "out" / file.path.substringAfterLast('/')
            torrent.download(file, target)
            assertContentEquals(contents.getValue(file.path), systemFileSystem().read(target) { readByteArray() })
        }
    }

    @Test fun aDownloadTellsHowMuchOfItIsThere(): TestResult = test {
        val whole = first()
        val heard = mutableListOf<Long>()
        val torrent = started().open(file).also { it.files() }
        torrent.download(whole, folder / "out") { heard += it }
        assertEquals(heard.sorted(), heard)
        assertEquals(whole.size, heard.last())
    }

    @Test fun whatWasKeptIsNotFetchedAgain(): TestResult = test {
        val target = folder / "out"
        val before = started()
        before.open(file).also { it.files() }.run {
            download(first(), target)
            remove(keepData = true)
        }
        // why: what becomes of the copy changes nothing of what was kept
        systemFileSystem().delete(target)
        before.stop()
        for (source in listOf(file, link)) {
            val engine = started()
            val torrent = engine.open(source).also { it.files() }
            torrent.download(first(), target)
            assertContentEquals(contents.values.first(), systemFileSystem().read(target) { readByteArray() })
            // why: the engine counts what arrived some time later
            delay(quiet)
            assertEquals(0, torrent.status.value.downloaded)
            torrent.remove(keepData = true)
            engine.stop()
        }
    }

    // why: an engine still tidies up after a download when the torrent goes, and what fails there would end the app
    @Test fun aTorrentCanGoRightAfterItsDownload(): TestResult = test {
        val engine = started()
        repeat(50) {
            val torrent = engine.open(file)
            torrent.download(torrent.files().last(), folder / "out")
            torrent.remove(keepData = true)
        }
    }

    @Test fun aDroppedFileIsGoneAndTheOthersGoOn(): TestResult = test {
        val engine = started()
        val torrent = engine.open(file)
        val (one, two) = torrent.files()
        for (file in listOf(one, two)) torrent.download(file, folder / "out")
        torrent.drop(setOf(one.path, "none"))
        val data = folder / "data" / id
        assertFalse(systemFileSystem().exists(data / one.path))
        assertTrue(systemFileSystem().exists(data / two.path))
        // why: an engine that still wanted it would bring it back
        delay(quiet)
        assertFalse(systemFileSystem().exists(data / one.path))
        for (file in listOf(two, one)) {
            torrent.download(file, folder / "out")
            assertContentEquals(contents.getValue(file.path), systemFileSystem().read(folder / "out") { readByteArray() })
        }
    }

    // why: the last bytes of a file and the first of the next can be in one piece, and what stays must not need them from others again
    @Test fun aDroppedFileTakesNothingFromItsNeighbour(): TestResult = test {
        for (kept in 0..1) {
            val engine = started()
            val torrent = engine.open(file)
            val files = torrent.files().take(2)
            for (file in files) torrent.download(file, folder / "out")
            torrent.drop(setOf(files[1 - kept].path))
            engine.changeRoute(TorrentRoute.Blocked)
            torrent.download(files[kept], folder / "out")
            assertContentEquals(contents.getValue(files[kept].path), systemFileSystem().read(folder / "out") { readByteArray() })
            assertFalse(systemFileSystem().exists(folder / "data" / id / files[1 - kept].path))
            torrent.remove()
            engine.stop()
        }
    }

    @Test fun nothingArrivesWhileBlockedAndItGoesOnAfterwards(): TestResult = test {
        val engine = started(TorrentRoute.Blocked)
        val torrent = engine.open(file)
        val got = CompletableDeferred<ByteArray>()
        coroutineScope {
            launch { torrent.also { it.files() }.reader(first()).use { got.complete(it.readAt(0, 1000)) } }
            assertNull(withTimeoutOrNull(quiet) { got.await() })
            engine.changeRoute(TorrentRoute.Direct)
            assertContentEquals(contents.values.first().copyOf(1000), got.await())
        }
    }

    @Test fun stoppingFailsAReadThatWaits(): TestResult = test {
        val engine = started(TorrentRoute.Blocked)
        val torrent = engine.open(link)
        coroutineScope {
            val waiting = async { runCatchingExceptions { torrent.files().also { torrent.reader(first()).read(0, ByteArray(10)) } }.exceptionOrNull() }
            assertNull(withTimeoutOrNull(quiet) { waiting.join() })
            engine.stop()
            assertTrue(waiting.await() is IOException, "it failed with ${waiting.await()}")
        }
    }

    @Test fun removingDeletesTheTemporaryData(): TestResult = test {
        val torrent = started().open(link).also { it.files() }
        torrent.reader(first()).use { it.readAt(0, 1000) }
        torrent.remove()
        withTimeoutOrNull(10.seconds) { while (left().isNotEmpty()) delay(20.milliseconds) }
        assertEquals(emptyList(), left())
    }

    private fun left(): List<Path> = systemFileSystem().listRecursively(folder / "data").filterNot { systemFileSystem().metadata(it).isDirectory }.toList()

    @Test fun itStartsAgainAfterItStoppedAndAStopTwiceIsFine(): TestResult = test {
        val engine = started()
        engine.stop()
        engine.stop()
        assertFailsWith<IOException> { engine.open(link) }
        engine.start(TorrentSetup(folder / "data", TorrentRoute.Direct))
        assertEquals(contents.size, engine.open(link).files().size)
    }
}
