package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingReader
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeFileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ResolvedMedia
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import okio.FileSystem
import okio.IOException
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

private const val CLIPS = -1_001_234L - 1_000_000_000_000L
private const val MB = 1024L * 1024
private const val GB = 1024 * MB

/** #1633: a video or a sound of a channel plays while it arrives. */
class TelegramPlaybackTest {
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-telegram-playback-${Random.nextLong().toULong()}"
    private val telegramServer = FakeTelegram().apply { channels = mapOf(TelegramChannel(CLIPS, "Harbor Clips") to TelegramChannelDetails(null, null)) }
    private val fileServer = FakeFileServer()
    private val graph = testGraph(telegramHost = TelegramHost(telegramServer, folder) { TelegramDevice("Test", "Test", "1") }, fileServer = fileServer)
    private val telegram: Telegram = graph.get()
    private val sent = FakeTelegramFile(3 * GB)
    private val small = FakeTelegramFile(200 * MB)

    init {
        telegramServer.media = listOf(
            TelegramMedia(
                CLIPS,
                1,
                TelegramMediaKind.VIDEO,
                "Low tide",
                files = listOf(TelegramMediaFile(TELEGRAM_SENT_FILE, sent.size, 1080, "video/mp4"), TelegramMediaFile(77, small.size, 480, "video/mp4")),
            ),
            TelegramMedia(CLIPS, 2, TelegramMediaKind.AUDIO, title = "Fog", mimeType = "audio/mpeg", files = listOf(TelegramMediaFile(TELEGRAM_SENT_FILE, small.size, mimeType = "audio/mpeg"))),
            TelegramMedia(CLIPS, 3, TelegramMediaKind.DOCUMENT, fileName = "log.epub", files = listOf(TelegramMediaFile(TELEGRAM_SENT_FILE, 10))),
        )
        telegramServer.files = mapOf(Triple(CLIPS, 1L, TELEGRAM_SENT_FILE) to sent, Triple(CLIPS, 1L, 77L) to small, Triple(CLIPS, 2L, TELEGRAM_SENT_FILE) to small)
    }

    private val threads = TestThreads()

    @AfterTest fun clean() {
        threads.close()
        systemFileSystem().deleteRecursively(folder)
    }

    // why: the library, the database and the timeouts run on real threads, which runTest's clock would overtake
    private fun signedIn(block: suspend CoroutineScope.() -> Unit): TestResult = runTest {
        withContext(threads.dispatcher) {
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

    private fun item(message: Long) = PlayItem(TELEGRAM_SOURCE, "$CLIPS:$message", ContentType.VIDEO, "x", "https://t.me/c/1001234/$message")
    private suspend fun resolve(message: Long = 1): ResolvedMedia = graph.streams.resolveMedia(item(message))
    private fun served(media: ResolvedMedia, quality: Int = 0): ArrivingFile = fileServer.files.value.getValue(media.streams.streams[quality].url)

    /** Reads [count] bytes from [position] on and checks every one. */
    private suspend fun ArrivingReader.check(position: Long, count: Int) {
        var at = 0
        while (at < count) {
            val into = ByteArray(count - at)
            val read = read(position + at, into)
            assertTrue(read > 0)
            repeat(read) { assertEquals(FakeTelegramFile.byteAt(position + at + it), into[it]) }
            at += read
        }
    }

    @Test fun everyQualityHasAnAddressAndOnlyTheOneReadIsFetched() = signedIn {
        val media = resolve()
        assertEquals(listOf(1080, 480), media.streams.streams.map { it.height })
        assertEquals("Low tide", media.detail?.item?.title)
        val file = served(media, 1)
        assertEquals(small.size, file.size)
        file.open(0 until file.size).check(0, 100_000)
        assertEquals(emptyList(), sent.fetches)
        assertNull(assertNotNull(media.arriving).arrival.value.people)
    }

    @Test fun aSoundIsASoundAndABookDoesNotPlay() = signedIn {
        assertEquals(StreamKind.AUDIO_ONLY, resolve(2).streams.streams.single().kind)
        assertFailsWith<IOException> { resolve(3) }
        assertFailsWith<TelegramGoneException> { resolve(4) }
    }

    @Test fun aSeekFetchesFromThereEvenPastTwoGigabytes() = signedIn {
        val file = served(resolve())
        val first = file.open(0 until file.size)
        first.check(0, 1000)
        first.close()
        val far = file.size - 5000
        file.open(far until file.size).check(far, 5000)
        assertTrue(sent.fetches.any { it.first == far })
        // why: only what is close to the reader is asked for, never the gap a seek jumps over
        assertTrue(sent.fetches.sumOf { it.last - it.first + 1 } < 100 * MB)
    }

    @Test fun theFetchStaysAheadOfWhoReads() = signedIn {
        val file = served(resolve())
        val reader = file.open(0 until file.size)
        for (at in 0 until 40) reader.check(at * MB, 1000)
        assertEquals((0 until 40 * MB).last, sent.fetches.filter { it.first <= 40 * MB }.fold(-1L) { end, it -> if (it.first <= end + 1) maxOf(end, it.last) else end }.coerceAtMost(40 * MB - 1))
    }

    @Test fun aLostConnectionIsWaitedFor() = signedIn {
        val media = resolve()
        sent.online.value = false
        val reader = served(media).open(0 until sent.size)
        val reading = async { reader.check(0, 1000) }
        sent.lookups.first { it == 1 }
        assertNull(media.arriving?.arrival?.value?.failure)
        sent.online.value = true
        reading.await()
    }

    @Test fun anExpiredReferenceIsLookedUpAgain() = signedIn {
        val reader = served(resolve()).open(0 until sent.size)
        reader.check(0, 1000)
        sent.expire()
        reader.check(100 * MB, 1000)
        assertEquals(2, sent.lookups.value)
        assertEquals(0, telegramServer.trims.value)
    }

    @Test fun aFullDiskEndsItAtOnce() = signedIn {
        val media = resolve()
        sent.refusals += TelegramRefusal.Full
        val reader = served(media).open(0 until sent.size)
        assertEquals(TelegramRefusal.Full, assertFailsWith<TelegramException> { reader.read(0, ByteArray(10)) }.refusal)
        val failure = assertNotNull(media.arriving).arrival.first { it.failure != null }.failure
        assertEquals(TelegramRefusal.Full, assertIs<TelegramException>(failure).refusal)
        assertEquals(1, sent.fetches.size)
    }

    @Test fun aRefusalIsTriedAgainBeforeItCounts() = signedIn {
        repeat(2) { sent.refusals += TelegramRefusal.Other }
        served(resolve()).open(0 until sent.size).check(0, 1000)
        assertEquals(3, sent.lookups.value)
        assertEquals(0, telegramServer.trims.value)
    }

    @Test fun aPartThatWentFromTheDeviceIsFetchedAgain() = signedIn {
        served(resolve()).open(0 until sent.size).check(0, 1000)
        sent.lose()
        served(resolve()).open(0 until sent.size).check(0, 1000)
        assertEquals(2, sent.fetches.count { it.first == 0L })
    }

    @Test fun aFileThatNeverReadsIsNotFetchedForEver() = signedIn {
        sent.lose(times = 100)
        assertFailsWith<TelegramException> { served(resolve()).open(0 until sent.size).read(0, ByteArray(10)) }
        assertEquals(4, sent.lookups.value)
    }

    @Test fun aSlowLineIsNoReasonToGiveUp() = signedIn {
        val reader = served(resolve()).open(0 until sent.size)
        repeat(5) { sent.breaks += 1 * MB }
        reader.check(0, 7 * MB.toInt())
        assertEquals(6, sent.lookups.value)
    }

    @Test fun anItemThatFailedForGoodCutsTheCache() = signedIn {
        sent.refusals += TelegramRefusal.Full
        assertFailsWith<TelegramException> { served(resolve()).open(0 until sent.size).read(0, ByteArray(10)) }
        telegramServer.trims.first { it == 1 }
    }

    @Test fun theRunEndsUnderneathAndTheReaderGoesOn() = signedIn {
        val reader = served(resolve()).open(0 until sent.size)
        reader.check(0, 1000)
        sent.online.value = false
        val reading = async { reader.check(50 * MB, 1000) }
        while (sent.fetches.none { it.first == 50 * MB }) yield()
        telegramServer.clients.last().stop()
        while (sent.lookups.value < 2) yield()
        sent.online.value = true
        reading.await()
        assertTrue(telegramServer.clients.size >= 2)
    }

    @Test fun closingStopsItAndCutsTheCache() = signedIn {
        val media = resolve()
        sent.online.value = false
        val reader = served(media).open(0 until sent.size)
        val reading = async { runCatchingExceptions { reader.read(0, ByteArray(10)) } }
        sent.lookups.first { it == 1 }
        assertNotNull(media.arriving).close()
        assertIs<IOException>(reading.await().exceptionOrNull())
        assertEquals(emptyMap(), fileServer.files.value)
        sent.stops.first { it > 0 }
        telegramServer.trims.first { it > 0 }
    }

    @Test fun theCacheIsNotCutWhileSomethingElsePlays() = signedIn {
        val ending = resolve()
        val next = resolve(2)
        served(ending).open(0 until sent.size).check(0, 1000)
        val reader = served(next).open(0 until small.size)
        reader.check(0, 1000)
        assertNotNull(ending.arriving).close()
        sent.stops.first { it > 0 }
        reader.check(20 * MB, 1000)
        assertEquals(0, telegramServer.trims.value)
        assertNotNull(next.arriving).close()
        telegramServer.trims.first { it == 1 }
    }

    @Test fun thePlayerStopsWithTheReasonAndGoesOnFromThere() = signedIn {
        val scope = CoroutineScope(threads.dispatcher + Job())
        val player = FakeEngine()
        threads.run {
            val controller = PlayerController(graph, player, scope)
            controller.play(item(1))
            assertNull(controller.nowPlaying.first { it?.loading == false }?.error)
            assertEquals(fileServer, player.loaded.single().servedBy)
            player.seekTo(30_000)
            sent.refusals += TelegramRefusal.Full
            val (address, file) = fileServer.files.value.entries.first()
            assertEquals(player.loaded.single().url, address)
            launch { runCatchingExceptions { file.open(0 until file.size).read(0, ByteArray(10)) } }
            val failed = controller.nowPlaying.first { it?.error != null }
            assertEquals(TelegramRefusal.Full, assertIs<TelegramException>(failed?.errorCause).refusal)
            assertEquals(emptyMap(), fileServer.files.value)
            controller.retry(failed?.errorCause)
            controller.nowPlaying.first { it?.loading == false && it.error == null }
            assertEquals(30_000, player.loaded.last().startMillis)
            controller.close()
            assertEquals(emptyMap(), fileServer.files.value)
        }
        scope.cancel()
    }

    @Test fun aReaderThatClosesLetsTheOneThatWaitsHaveTheFetch() = signedIn {
        val file = served(resolve())
        sent.online.value = false
        val old = file.open(0 until file.size)
        val waiting = async { old.check(0, 1000) }
        while (sent.fetches.isEmpty()) yield()
        val new = file.open(GB until file.size)
        val other = async { runCatchingExceptions { new.read(GB, ByteArray(10)) } }
        while (sent.fetches.none { it.first == GB }) yield()
        new.close()
        assertIs<IOException>(other.await().exceptionOrNull())
        sent.online.value = true
        waiting.await()
    }
}
