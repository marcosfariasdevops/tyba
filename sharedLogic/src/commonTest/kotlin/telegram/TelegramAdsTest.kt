package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.FakeAd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.VideoAd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.VideoAdBreaks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

private const val PIER = -1_001_234L - 1_000_000_000_000L

/** #1634: Telegram's ads come only for the channels that the person picked, and never stand in the way of one. */
class TelegramAdsTest {
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-telegram-ads-${Random.nextLong().toULong()}"
    private val ad = FakeAd()
    private val server = FakeTelegram().apply {
        channels = mapOf(TelegramChannel(PIER, "Pier Nine") to TelegramChannelDetails(48_000, null))
        ads = mapOf(PIER to ad)
    }
    private val graph = testGraph(telegramHost = TelegramHost(server, folder) { TelegramDevice("Test", "Test", "1") })
    private val telegram: Telegram = graph.get()
    private val source: AdSource = checkNotNull(graph.sourceCalls.ads(TELEGRAM_SOURCE))

    @AfterTest fun clean() = systemFileSystem().deleteRecursively(folder)

    // why: the library, the database and the timeouts run on real threads, which runTest's clock would overtake
    private fun signedIn(threads: CoroutineDispatcher = Dispatchers.Default, block: suspend CoroutineScope.() -> Unit): TestResult = runTest {
        withContext(threads) {
            withTimeout(30.seconds) {
                telegram.setKey(checkNotNull(TelegramKey.of("12345", "0123456789abcdef".repeat(2))))
                val signIn = async(start = CoroutineStart.UNDISPATCHED) { telegram.signIn() }
                telegram.state.first { it is TelegramState.SigningIn && it.step == TelegramStep.PhoneOrQrCode }
                telegram.sendPhoneNumber("+5511999999999")
                telegram.checkCode(FAKE_TELEGRAM_CODE)
                signIn.await()
                block()
            }
        }
    }

    @Test fun onlyAPickedChannelIsAskedAbout() = signedIn {
        assertNull(source.inChannel(PIER.toString()).first())
        assertEquals(0, server.adAsks.value)
        telegram.pick(TelegramPick(PIER, "Pier Nine"))
        assertSame(ad, source.inChannel(PIER.toString()).filterNotNull().first())
        assertEquals(1, server.adAsks.value)
    }

    @Test fun anAdThatDoesNotComeIsNone() = signedIn {
        telegram.pick(TelegramPick(PIER, "Pier Nine"))
        server.gone = setOf(PIER)
        assertNull(source.inChannel(PIER.toString()).first())
        assertEquals(1, server.adAsks.value)
    }

    @Test fun aVideoOfAPickedChannelHasItsOwnAds() = signedIn {
        val breaks = VideoAdBreaks(listOf(VideoAd(ad, 5.seconds, 20.seconds)), 10.seconds, 60.seconds)
        server.videoAds = mapOf((PIER to 7L) to breaks)
        val video = telegramItemId(PIER, 7)
        assertNull(source.inVideo(video).first())
        assertNull(source.inVideo("not a message").first())
        assertEquals(0, server.adAsks.value)
        telegram.pick(TelegramPick(PIER, "Pier Nine"))
        assertSame(breaks, source.inVideo(video).filterNotNull().first())
        assertNull(source.inVideo(telegramItemId(PIER, 8)).first())
        server.gone = setOf(PIER)
        assertNull(source.inVideo(video).first())
    }

    @Test fun onlyTelegramsOwnPagesOpenWithoutAsking() {
        assertTrue(isTelegramPage("https://t.me/paperpress"))
        assertTrue(isTelegramPage("https://telegram.org/blog"))
        assertFalse(isTelegramPage("https://t.me.example.com/paperpress"))
        assertFalse(isTelegramPage("https://t.me@example.com/"))
        assertFalse(isTelegramPage("http://t.me/paperpress"))
        assertFalse(isTelegramPage("tg://resolve?domain=paperpress"))
    }
}
