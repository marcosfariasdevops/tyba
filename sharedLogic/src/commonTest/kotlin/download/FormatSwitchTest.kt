package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toDownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okio.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val VIDEO = "https://m/v.mp4"
private const val AUDIO = "https://m/a.m4a"
private val PARTIALS = listOf("part", "part.total", "video.part", "video.part.total", "audio.part", "audio.part.total")
private val STOPPED = listOf(DownloadStatus.FAILED, DownloadStatus.MISSING, DownloadStatus.PAUSED)

private fun video(type: ContentType = ContentType.VIDEO) = PlayItem("ext", "1", type, "Title", "https://e/1")

private class SwitchEnv(scope: CoroutineScope? = null, resolve: (suspend () -> Unit)? = null) {
    val lib = TestGraph(
        Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build(),
        scope = CoroutineScope(UnconfinedTestDispatcher()),
        clock = { 1_000_000L },
    )
    val dir: Path = tempDirectory("switch")
    val folder: Path = testFile(dir, "a").apply { mkdirs() }
    var status = HttpStatusCode.OK
    var streams = Streams(listOf(Stream(VIDEO, StreamKind.PROGRESSIVE, "video/mp4", 720), Stream(AUDIO, StreamKind.AUDIO_ONLY, "audio/mp4")))
    private val http = HttpClient(
        MockEngine { req ->
            val body = req.url.toString().encodeToByteArray()
            if (status == HttpStatusCode.OK) respond(body, status, headersOf(HttpHeaders.ContentLength, body.size.toString())) else respond("", status)
        },
    )
    val m = downloadManager(lib, fakeHost(dir), http, scope ?: lib.scope, { "de" }, {
        resolve?.invoke()
        null as Detail? to streams
    })
    val dao get() = lib.db.downloads()

    suspend fun row(): DownloadEntry = dao.get("ext", "1")!!

    suspend fun put(status: DownloadStatus, audioOnly: Boolean, kind: DownloadKind = DownloadKind.MANUAL, type: ContentType = ContentType.VIDEO, change: DownloadEntry.() -> DownloadEntry = { this }) = dao.upsert(video(type).toDownloadEntry(kind, audioOnly, 720, 1).copy(status = status, attempts = 4, error = "x", downloadedBytes = 5, totalBytes = 9).change())

    suspend fun partials(): List<Path> = PARTIALS.map { testFile(folder, "${fileBase(row())}.$it") }

    suspend fun writePartials() = partials().forEach { it.writeText("5") }

    suspend fun downloaded(): String {
        assertTrue(m.runNext())
        assertEquals(DownloadStatus.DONE, row().status)
        return testFile(row().path!!).readText()
    }
}

/** Downloading an item again in the other format: full video, or its audio only. */
class FormatSwitchTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    @Test fun aStoppedRowFetchesTheFormatPickedAndDropsItsPartialFiles() = runTest {
        for (status in STOPPED) {
            for (audioOnly in listOf(true, false)) {
                val t = SwitchEnv()
                t.put(status, audioOnly = !audioOnly)
                t.writePartials()
                t.m.download(video(), audioOnly)
                val r = t.row()
                val case = "$status to audioOnly=$audioOnly"
                assertEquals(audioOnly, r.audioOnly, case)
                assertEquals(DownloadStatus.QUEUED, r.status, case)
                assertEquals(0, r.attempts, case)
                assertNull(r.error, case)
                assertEquals(0, r.downloadedBytes, case)
                assertNull(r.totalBytes, case)
                assertEquals(720, r.height, case)
                assertEquals(emptyList(), t.partials().filter { it.exists() }, case)
                assertEquals(if (audioOnly) AUDIO else VIDEO, t.downloaded(), case)
            }
        }
    }

    @Test fun aSwitchDropsThePartialFilesOfEveryLocation() = runTest {
        val t = SwitchEnv()
        t.put(DownloadStatus.FAILED, audioOnly = false)
        t.writePartials()
        t.m.locations().forEach { t.lib.prefs.set(DownloadLocationPref, it.path) }
        assertTrue(testFile(t.m.currentLocation().path) != t.folder)
        t.m.download(video(), audioOnly = true)
        assertEquals(emptyList(), t.partials().filter { it.exists() })
    }

    @Test fun aStoppedRowThatKeepsItsFormatIgnoresTheOnePicked() = runTest {
        for (status in STOPPED) {
            val t = SwitchEnv()
            t.put(status, audioOnly = true)
            t.writePartials()
            t.m.download(video(), audioOnly = false, keepsFormat = true)
            assertEquals(DownloadStatus.QUEUED to true, t.row().status to t.row().audioOnly, "$status")
            assertTrue(t.partials().all { it.exists() }, "$status")
        }
    }

    @Test fun aRowSwitchesBackAgain() = runTest {
        val t = SwitchEnv()
        t.put(DownloadStatus.FAILED, audioOnly = false)
        t.m.download(video(), audioOnly = true)
        assertTrue(t.row().audioOnly)
        t.m.pause("ext", "1")
        t.m.download(video(), audioOnly = false)
        assertEquals(VIDEO, t.downloaded())
        assertFalse(t.row().audioOnly)
    }

    @Test fun aRetryThatPicksNothingKeepsTheFormatAndThePartialFiles() = runTest {
        for (status in STOPPED) {
            for (audioOnly in listOf(true, false)) {
                val t = SwitchEnv()
                t.put(status, audioOnly)
                t.writePartials()
                t.m.download(video())
                assertEquals(audioOnly, t.row().audioOnly)
                assertEquals(DownloadStatus.QUEUED, t.row().status)
                assertEquals(5, t.row().downloadedBytes)
                assertTrue(t.partials().all { it.exists() }, "the same format resumes from what is there")
                t.m.pause("ext", "1")
                t.m.download(video(), audioOnly)
                assertTrue(t.partials().all { it.exists() }, "picking the row's own format is a resume too")
            }
        }
    }

    @Test fun aFormatWithNothingToDownloadDoesNotStopTheOther() = runTest {
        val t = SwitchEnv()
        t.put(DownloadStatus.FAILED, audioOnly = false) { copy(error = UNAVAILABLE_ERROR) }
        t.m.download(video(), audioOnly = false)
        assertEquals(DownloadStatus.FAILED, t.row().status)
        t.m.download(video(), audioOnly = true)
        assertEquals(AUDIO, t.downloaded())
    }

    @Test fun aRowThatIsNotStoppedKeepsItsFormatAndFiles() = runTest {
        for (status in listOf(DownloadStatus.RUNNING, DownloadStatus.QUEUED, DownloadStatus.DONE)) {
            val t = SwitchEnv()
            t.put(status, audioOnly = false)
            t.writePartials()
            val before = t.row()
            t.m.download(video(), audioOnly = true)
            assertEquals(before, t.row())
            assertTrue(t.partials().all { it.exists() })
        }
    }

    @Test fun anArchiveRowBecomesManualAndSwitchesOnlyWhenItIsStopped() = runTest {
        val failed = SwitchEnv()
        failed.put(DownloadStatus.FAILED, audioOnly = true, kind = DownloadKind.ARCHIVE)
        failed.m.download(video(), audioOnly = false)
        assertEquals(DownloadKind.MANUAL, failed.row().kind)
        assertEquals(VIDEO, failed.downloaded())
        val done = SwitchEnv()
        done.put(DownloadStatus.DONE, audioOnly = true, kind = DownloadKind.ARCHIVE)
        done.m.download(video(), audioOnly = false)
        assertEquals(DownloadKind.MANUAL, done.row().kind)
        assertEquals(DownloadStatus.DONE, done.row().status)
        assertTrue(done.row().audioOnly)
    }

    @Test fun aTypeWithoutAnAudioFormatIsOnlyResumed() = runTest {
        for (type in listOf(ContentType.COMIC, ContentType.BOOK, ContentType.AUDIOBOOK)) {
            val t = SwitchEnv()
            t.put(DownloadStatus.FAILED, audioOnly = false, type = type)
            val pages = testFile(chapterTempDir(t.folder, fileBase(t.row())).apply { mkdirs() }, "1.jpg").apply { writeText("page") }
            t.m.download(video(type), audioOnly = true)
            assertFalse(t.row().audioOnly, "$type")
            assertEquals(DownloadStatus.QUEUED, t.row().status, "$type")
            assertTrue(pages.exists(), "$type")
        }
    }

    @Test fun aFileFoundAgainStaysUntilTheOtherFormatIsThere() = runTest {
        val t = SwitchEnv()
        val old = testFile(t.folder, "old.mp4").apply { writeText("old") }
        val oldSubtitle = testFile(t.folder, "old.en.vtt").apply { writeText("old") }
        t.put(DownloadStatus.MISSING, audioOnly = false) { copy(path = old.path, subtitlesJson = encodeSubtitles(listOf(Subtitle(oldSubtitle.path, "en")))) }
        t.m.download(video(), audioOnly = true)
        assertTrue(old.exists() && oldSubtitle.exists())
        t.status = HttpStatusCode.InternalServerError
        assertTrue(t.m.runNext())
        assertTrue(old.exists() && oldSubtitle.exists(), "a failed attempt leaves the old file")
        t.status = HttpStatusCode.OK
        t.dao.upsert(t.row().copy(retryAtMillis = 0))
        assertEquals(AUDIO, t.downloaded())
        assertFalse(old.exists() || oldSubtitle.exists(), "no row points at the old file any more")
    }

    @Test fun aFileFoundAgainStaysOverAMoveUntilItsReplacementIsThere() = runTest {
        for (status in STOPPED) {
            val t = SwitchEnv()
            val old = testFile(t.folder, "old.mp4").apply { writeText("old") }
            t.put(status, audioOnly = false) { copy(path = old.path) }
            t.writePartials()
            val partials = t.partials()
            t.m.moveTo(t.m.locations()[1])
            assertTrue(old.exists(), "$status")
            assertEquals(emptyList(), partials.filter { it.exists() }, "$status")
            t.m.download(video())
            assertEquals(VIDEO, t.downloaded(), "$status")
            assertFalse(old.exists(), "$status")
        }
    }

    @Test fun aNewFileOverTheOldOneStays() = runTest {
        val t = SwitchEnv()
        t.streams = t.streams.copy(subtitles = listOf(Subtitle("https://m/en.vtt", "en")))
        t.put(DownloadStatus.PAUSED, audioOnly = false)
        t.downloadedAgain()
        val path = t.row().path
        t.dao.upsert(t.row().copy(status = DownloadStatus.MISSING))
        t.downloadedAgain()
        assertEquals(path, t.row().path)
        assertTrue(testFile(decodeSubtitles(t.row().subtitlesJson).single().url).exists())
    }

    private suspend fun SwitchEnv.downloadedAgain() {
        m.download(video())
        assertEquals(VIDEO, downloaded())
    }

    @Test fun anOldFileOutsideTheDownloadFoldersStays() = runTest {
        val t = SwitchEnv()
        val outside = tempFile("outside", ".mp4")
        t.put(DownloadStatus.MISSING, audioOnly = false) { copy(path = outside.path) }
        t.m.download(video(), audioOnly = true)
        assertEquals(AUDIO, t.downloaded())
        assertTrue(outside.exists())
    }

    @Test fun aSwitchWaitsForThePausedDownloadToLetGoOfItsFiles() = runTest {
        val scope = CoroutineScope(threads.dispatcher + SupervisorJob())
        val reached = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val t = SwitchEnv(scope) {
            // why: stands in for a write or a mux that a cancellation does not cut short
            if (reached.complete(Unit)) withContext(NonCancellable) { release.await() }
        }
        t.m.download(video())
        t.m.start()
        threads.run {
            withTimeout(10_000) {
                reached.await()
                t.m.pause("ext", "1")
                t.writePartials()
                val switch = async { t.m.download(video(), audioOnly = true) }
                assertNull(withTimeoutOrNull(200) { switch.await() })
                assertEquals(DownloadStatus.PAUSED, t.row().status)
                assertTrue(t.partials().all { it.exists() })
                release.complete(Unit)
                switch.await()
                t.dao.observe().first { rows -> rows.single().status == DownloadStatus.DONE }
            }
        }
        assertTrue(t.row().audioOnly)
        assertEquals(AUDIO, testFile(t.row().path!!).readText())
        scope.cancel()
    }
}
