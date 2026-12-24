package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.FORBIDDEN_ERROR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.fileBase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeFileServer
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer
import okio.use
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

private const val CLIPS = -1_001_234L - 1_000_000_000_000L
private const val MB = 1024L * 1024

/** #1636: what a channel holds is downloaded through the app's queue, and its books open. */
class TelegramDownloadTest {
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-telegram-download-${Random.nextLong().toULong()}"
    private val disk = systemFileSystem()
    private val server = FakeTelegram().apply { channels = mapOf(TelegramChannel(CLIPS, "Harbor Clips") to TelegramChannelDetails(null, null)) }
    private val threads = TestThreads()
    private val graph = testGraph(telegramHost = TelegramHost(server, folder / "session") { TelegramDevice("Test", "Test", "1") }, fileServer = FakeFileServer())
    private val telegram: Telegram = graph.get()
    private val downloads = DownloadManager(graph, FakeDownloadHost(listOf(DownloadLocation((folder / "downloads").toString()))))
    private val sent = FakeTelegramFile(70 * MB)
    private val small = FakeTelegramFile(3 * MB)
    private val text = "The tide was low.".encodeToByteArray()
    private val video = TelegramMedia(
        CLIPS,
        1,
        TelegramMediaKind.VIDEO,
        "Low tide",
        fileName = "tide.mkv",
        files = listOf(TelegramMediaFile(TELEGRAM_SENT_FILE, sent.size, 1080, "video/x-matroska"), TelegramMediaFile(77, small.size, 480, "video/mp4")),
    )

    init {
        val book = TelegramMedia(CLIPS, 2, TelegramMediaKind.DOCUMENT, fileName = "log.txt", files = listOf(TelegramMediaFile(TELEGRAM_SENT_FILE, text.size.toLong())))
        server.media = listOf(video, book)
        server.files = mapOf(
            Triple(CLIPS, 1L, TELEGRAM_SENT_FILE) to sent,
            Triple(CLIPS, 1L, 77L) to small,
            Triple(CLIPS, 2L, TELEGRAM_SENT_FILE) to FakeTelegramFile(text.size.toLong()).also { it.content = text },
        )
    }

    @AfterTest fun clean() {
        threads.close()
        disk.deleteRecursively(folder)
    }

    // why: the library, the database and the timeouts run on real threads, which runTest's clock would overtake
    private fun signedIn(block: suspend CoroutineScope.() -> Unit): TestResult = runTest {
        threads.run {
            withTimeout(30.seconds) {
                telegram.setKey(checkNotNull(TelegramKey.of("12345", ("01234567" + "89abcdef").repeat(2))))
                val signIn = async(start = CoroutineStart.UNDISPATCHED) { telegram.signIn() }
                telegram.state.first { it is TelegramState.SigningIn && it.step == TelegramStep.PhoneOrQrCode }
                telegram.sendPhoneNumber("+5511999999999")
                telegram.checkCode(FAKE_TELEGRAM_CODE)
                signIn.await()
                telegram.pick(TelegramPick(CLIPS, "Harbor Clips"))
                block()
            }
        }
    }

    private fun item(message: Long, type: ContentType = ContentType.VIDEO) = PlayItem(TELEGRAM_SOURCE, "$CLIPS:$message", type, "Low tide", "https://t.me/c/1001234/$message")
    private suspend fun row(message: Long = 1): DownloadEntry = assertNotNull(graph.db.downloads().get(TELEGRAM_SOURCE, "$CLIPS:$message"))

    private fun DownloadEntry.checkBytes(size: Long) {
        val file = assertNotNull(path).toPath()
        assertEquals(size, disk.metadata(file).size)
        disk.source(file).buffer().use { bytes -> for (at in 0 until size) if (bytes.readByte() != FakeTelegramFile.byteAt(at)) error("wrong byte at $at") }
    }

    @Test fun aVideoIsSavedOnceAndPlaysWithNoAccount() = signedIn {
        downloads.download(item(1))
        assertTrue(downloads.runNext())
        val done = row()
        assertEquals(DownloadStatus.DONE, done.status)
        assertTrue(assertNotNull(done.path).endsWith(".mkv"))
        done.checkBytes(sent.size)
        // why: the library's copy goes with each part, so the file is never there twice
        assertEquals(0, sent.kept)
        assertEquals(2, sent.deletes.value)
        telegram.signOut()
        val media = graph.streams.resolveMedia(item(1))
        assertEquals(done.path, media.streams.streams.single().url)
        assertNull(media.arriving)
    }

    @Test fun aPauseGoesOnFromTheLastByte() = signedIn {
        downloads.download(item(1))
        val running = async { runCatching { downloads.runNext() } }
        while (sent.fetches.size < 3) delay(5)
        sent.online.value = false
        downloads.pause(TELEGRAM_SOURCE, "$CLIPS:1")
        running.cancel()
        running.join()
        val part = disk.list(folder / "downloads").single { it.name.endsWith(".part") }
        val have = assertNotNull(disk.metadata(part).size)
        assertTrue(have > 0)
        sent.fetches.clear()
        sent.online.value = true
        downloads.resume(TELEGRAM_SOURCE, "$CLIPS:1")
        assertTrue(downloads.runNext())
        row().checkBytes(sent.size)
        assertTrue(sent.fetches.minOf { it.first } >= have)
    }

    @Test fun whatIsLeftOfAnotherFileIsNotItsStart() = signedIn {
        downloads.download(item(1))
        disk.createDirectories(folder / "downloads")
        val queued = row()
        val base = fileBase(queued)
        disk.write(folder / "downloads" / "$base.part") { write(ByteArray(1000) { 1 }) }
        disk.write(folder / "downloads" / "$base.part.total") { writeUtf8("5000") }
        downloads.runNext()
        row().checkBytes(sent.size)
    }

    @Test fun aDeletedMessageFailsAndSaysSo() = signedIn {
        downloads.download(item(1))
        server.media = emptyList()
        downloads.runNext()
        assertEquals(DownloadStatus.QUEUED, row().status)
        assertEquals(1, row().attempts)
        assertEquals(emptyList(), sent.fetches)
    }

    @Test fun aChannelThatForbidsSavingIsNeverSaved() = signedIn {
        server.media = listOf(video.copy(canBeSaved = false))
        downloads.archive(item(1), null, audioOnly = false)
        assertNull(graph.db.downloads().get(TELEGRAM_SOURCE, "$CLIPS:1"))
        downloads.download(item(1))
        downloads.runNext()
        assertEquals(DownloadStatus.FAILED to FORBIDDEN_ERROR, row().let { it.status to it.error })
        assertEquals(emptyList(), sent.fetches)
        assertNotNull(graph.streams.resolveMedia(item(1)).arriving).close()
    }

    @Test fun theSoundAloneIsItsSmallestVersion() = signedIn {
        downloads.download(item(1), audioOnly = true)
        downloads.runNext()
        row().checkBytes(small.size)
        assertEquals(emptyList(), sent.fetches)
    }

    @Test fun aBookOpensAndLeavesNothingUnlessItIsDownloaded() = signedIn {
        val books: LocalBookRepository = graph.get()
        val bookItem = item(2, ContentType.BOOK)
        books.open(TELEGRAM_SOURCE, bookItem.itemId).use { assertTrue(it.document.toString().contains("tide")) }
        assertEquals(emptyList(), disk.listOrNull(graph.get(BooksDir)).orEmpty())
        downloads.download(bookItem)
        downloads.runNext()
        assertEquals(DownloadStatus.DONE, row(2).status)
        telegram.signOut()
        books.open(TELEGRAM_SOURCE, bookItem.itemId).use { assertTrue(it.document.toString().contains("tide")) }
    }

    @Test fun whatPlaysAndDownloadsSharesOneFetch() = signedIn {
        val media = graph.streams.resolveMedia(item(1))
        downloads.download(item(1))
        downloads.runNext()
        row().checkBytes(sent.size)
        // why: the player may still read what is there
        assertEquals(0, sent.deletes.value)
        assertEquals(1, sent.lookups.value)
        assertNotNull(media.arriving).close()
    }
}
