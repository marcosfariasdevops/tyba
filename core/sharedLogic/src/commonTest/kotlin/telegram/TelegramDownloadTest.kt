package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.FORBIDDEN_ERROR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.fileBase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.fileUriPath
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeFileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ResolvedMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ComicRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.zipOf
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
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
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
    private val fileServer = FakeFileServer()
    private val graph = testGraph(telegramHost = TelegramHost(server, folder / "session") { TelegramDevice("Test", "Test", "1") }, fileServer = fileServer)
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
    private fun served(media: ResolvedMedia, quality: Int = 0): ArrivingFile = fileServer.files.value.getValue(media.streams.streams[quality].url)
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

    @Test fun anAlbumOfComicsIsSavedAsAChapterOfItsWholePictures() = signedIn {
        telegram.pick(TelegramPick(CLIPS, "Harbor Clips", TelegramContent.COMICS))
        server.media = (3L..5L).map { TelegramMedia(CLIPS, it, TelegramMediaKind.PICTURE, hasPicture = true, album = 9) }
        downloads.download(item(3, ContentType.COMIC))
        assertTrue(downloads.runNext())
        val done = row(3)
        assertEquals(DownloadStatus.DONE, done.status)
        val pages = disk.list(assertNotNull(done.path).toPath()).filter { it.name.endsWith(".img") }
        assertEquals(List(3) { server.wholePicture }, pages.map { page -> disk.read(page) { readByteString() } })
    }

    @Test fun aChapterOfAChannelThatForbidsSavingIsReadButNotSaved() = signedIn {
        telegram.pick(TelegramPick(CLIPS, "Harbor Clips", TelegramContent.COMICS))
        val chapter = (3L..5L).map { TelegramMedia(CLIPS, it, TelegramMediaKind.PICTURE, hasPicture = true, album = 9) }
        server.media = chapter
        assertTrue(graph.seriesRepository.mayKeepPages(TELEGRAM_SOURCE, "$CLIPS:3"))
        server.media = chapter.map { it.copy(canBeSaved = false) }
        downloads.download(item(3, ContentType.COMIC))
        downloads.runNext()
        assertEquals(FORBIDDEN_ERROR, row(3).error)
        assertEquals(emptyList(), disk.list(folder / "downloads"))
        assertEquals(3, graph.seriesRepository.chapterPages(TELEGRAM_SOURCE, "$CLIPS:3").images.size)
        assertFalse(graph.seriesRepository.mayKeepPages(TELEGRAM_SOURCE, "$CLIPS:3"))
    }

    /** A message whose file is a comic of [bytes]. */
    private fun comic(bytes: ByteArray, canBeSaved: Boolean = true) {
        server.media = listOf(TelegramMedia(CLIPS, 6, TelegramMediaKind.DOCUMENT, fileName = "Tide 6.cbz", files = listOf(TelegramMediaFile(TELEGRAM_SENT_FILE, bytes.size.toLong())), canBeSaved = canBeSaved))
        server.files = mapOf(Triple(CLIPS, 6L, TELEGRAM_SENT_FILE) to FakeTelegramFile(bytes.size.toLong()).also { it.content = bytes })
    }

    private suspend fun readPages(): List<String> = graph.seriesRepository.openChapter(TELEGRAM_SOURCE, "$CLIPS:6").use { open ->
        open.pages.images.map { page -> disk.read(fileUriPath(page.url).toPath()) { readUtf8() } }
    }

    @Test fun aComicFileOfAnyChannelIsReadAndLeavesNothing() = signedIn {
        comic(zipOf("10.jpg" to "ten", "2.jpg" to "two"))
        val told = mutableListOf<Long>()
        val opened = graph.seriesRepository.openChapter(TELEGRAM_SOURCE, "$CLIPS:6") { done, _ -> told += done }
        assertEquals(server.media.single().files.single().size, told.last())
        val chapter = checkNotNull(fileUriPath(opened.pages.images.first().url).toPath().parent)
        assertEquals(2, disk.list(chapter).size)
        opened.close()
        assertFalse(disk.exists(chapter))
        assertEquals(listOf("two", "ten"), readPages())
    }

    @Test fun aDownloadedComicFileIsAChapterThatReadsWithNoAccountAndKeepsItsPlace() = signedIn {
        comic(zipOf("10.jpg" to "ten", "2.jpg" to "two", "3.jpg" to "three"))
        val chapter = item(6, ContentType.COMIC)
        downloads.download(chapter)
        assertTrue(downloads.runNext())
        val done = row(6)
        assertEquals(Triple(DownloadStatus.DONE, 3, 3), Triple(done.status, done.pagesDone, done.pageCount))
        assertEquals(1, disk.list(folder / "downloads").size)
        graph.history.recordPageProgress(chapter, 1, 3)
        telegram.signOut()
        assertEquals(listOf("two", "three", "ten"), readPages())
        assertEquals(1, graph.history.resumePage(chapter))
    }

    @Test fun aComicFileThatIsRefusedFailsAtOnceAndLeavesNothing() = signedIn {
        comic("no zip at all".encodeToByteArray())
        downloads.download(item(6, ContentType.COMIC))
        downloads.runNext()
        assertEquals(DownloadStatus.FAILED, row(6).status)
        assertTrue(assertNotNull(row(6).error).startsWith("not a readable comic"))
        assertEquals(emptyList(), disk.list(folder / "downloads"))
        assertFailsWith<ComicRejected> { readPages() }
    }

    @Test fun aComicFileOfAChannelThatForbidsSavingIsReadButNotSaved() = signedIn {
        comic(zipOf("1.jpg" to "one"), canBeSaved = false)
        downloads.download(item(6, ContentType.COMIC))
        downloads.runNext()
        assertEquals(FORBIDDEN_ERROR, row(6).error)
        assertEquals(listOf("one"), readPages())
        assertFalse(graph.seriesRepository.mayKeepPages(TELEGRAM_SOURCE, "$CLIPS:6"))
    }

    @Test fun aPauseGoesOnFromTheLastByte() = signedIn {
        downloads.download(item(1))
        val running = async { runCatchingExceptions { downloads.runNext() } }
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

    @Test fun aRestartGoesOnFromTheLastByte() = signedIn {
        downloads.download(item(1))
        val base = fileBase(row())
        disk.createDirectories(folder / "downloads")
        disk.write(folder / "downloads" / "$base.part") { for (at in 0 until 5 * MB) writeByte(FakeTelegramFile.byteAt(at).toInt()) }
        disk.write(folder / "downloads" / "$base.part.total") { writeUtf8("${sent.size}") }
        // why: as the app left it when it was closed in the middle
        graph.db.downloads().upsert(row().copy(status = DownloadStatus.RUNNING))
        downloads.start()
        graph.db.downloads().observe().first { all -> all.single().status == DownloadStatus.DONE }
        row().checkBytes(sent.size)
        assertEquals(5 * MB, sent.fetches.minOf { it.first })
    }

    @Test fun aMessageDeletedInTheMiddleFails() = signedIn {
        sent.breaks += 4 * MB
        sent.online.value = false
        downloads.download(item(1))
        val running = async { downloads.runNext() }
        while (sent.fetches.isEmpty()) delay(5)
        server.media = emptyList()
        server.files = emptyMap()
        sent.online.value = true
        running.await()
        assertEquals(DownloadStatus.QUEUED, row().status)
        assertEquals(1, row().attempts)
    }

    @Test fun aChannelThatForbidsSavingMeanwhileLeavesNothing() = signedIn {
        downloads.download(item(1))
        val base = fileBase(row())
        disk.createDirectories(folder / "downloads")
        disk.write(folder / "downloads" / "$base.part") { write(ByteArray(1000)) }
        disk.write(folder / "downloads" / "$base.part.total") { writeUtf8("${sent.size}") }
        server.media = listOf(video.copy(canBeSaved = false))
        downloads.runNext()
        assertEquals(FORBIDDEN_ERROR, row().error)
        assertEquals(emptyList(), disk.list(folder / "downloads"))
    }

    @Test fun aSeekTakesTheFetchFromADownload() = signedIn {
        val media = graph.streams.resolveMedia(item(1))
        val file = served(media)
        sent.online.value = false
        downloads.download(item(1))
        val saving = async { downloads.runNext() }
        while (sent.fetches.isEmpty()) delay(5)
        val player = file.open(50 * MB until file.size)
        val read = async { player.read(50 * MB, ByteArray(10)) }
        while (sent.fetches.last().first != 50 * MB) delay(5)
        // why: as when the download starts its next part, and wakes with every byte that arrives
        val asked = sent.fetches.size
        delay(200)
        assertEquals(asked, sent.fetches.size)
        sent.online.value = true
        assertEquals(10, read.await())
        assertTrue(saving.await())
        row().checkBytes(sent.size)
        assertNotNull(media.arriving).close()
    }

    @Test fun aDownloadNeverTakesTheFetchOfWhoPlays() = signedIn {
        val media = graph.streams.resolveMedia(item(1))
        val file = served(media)
        sent.online.value = false
        val first = file.open(50 * MB until file.size)
        val waiting = async { first.read(50 * MB, ByteArray(10)) }
        while (sent.fetches.isEmpty()) delay(5)
        downloads.download(item(1))
        val saving = async { downloads.runNext() }
        delay(200)
        assertEquals(50 * MB, sent.fetches.last().first)
        sent.online.value = true
        assertEquals(10, waiting.await())
        assertTrue(saving.await())
        assertNotNull(media.arriving).close()
    }

    @Test fun aFailedDownloadOfAnotherQualityLeavesThePlayerAlone() = signedIn {
        val media = graph.streams.resolveMedia(item(1))
        val player = served(media, 1).open(0 until small.size)
        assertTrue(player.read(0, ByteArray(10)) > 0)
        sent.refusals += TelegramRefusal.Full
        downloads.download(item(1))
        downloads.runNext()
        assertEquals(1, row().attempts)
        delay(100)
        assertNull(assertNotNull(media.arriving).arrival.value.failure)
        assertNotNull(media.arriving).close()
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
