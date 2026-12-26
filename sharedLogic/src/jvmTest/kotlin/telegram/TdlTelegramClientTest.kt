package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import dev.g000sha256.tdl.dto.ReportOption
import dev.g000sha256.tdl.dto.ReportSponsoredResultAdsHidden
import dev.g000sha256.tdl.dto.ReportSponsoredResultFailed
import dev.g000sha256.tdl.dto.ReportSponsoredResultOk
import dev.g000sha256.tdl.dto.ReportSponsoredResultOptionRequired
import dev.g000sha256.tdl.dto.ReportSponsoredResultPremiumRequired
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdReportOption
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.toByteString
import okio.Path.Companion.toOkioPath
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

/** The real library, offline; a sign-in needs a person's account. */
class TdlTelegramClientTest : TelegramClientContract() {
    private val clients = TdlTelegramClient.Factory { it.toFile().usableSpace }

    override fun client(): TelegramClient = clients.create()

    @Test fun whatTelegramRefusesIsSaidInTheAppsWords() {
        mapOf(
            (400 to "API_ID_INVALID") to TelegramRefusal.Key,
            (400 to "API_ID_PUBLISHED_FLOOD") to TelegramRefusal.Key,
            (400 to "PHONE_NUMBER_INVALID") to TelegramRefusal.PhoneNumber,
            (400 to "PHONE_NUMBER_BANNED") to TelegramRefusal.PhoneNumber,
            (400 to "PHONE_NUMBER_FLOOD") to TelegramRefusal.TooMany(null),
            (400 to "PHONE_CODE_INVALID") to TelegramRefusal.Code,
            (400 to "PHONE_CODE_EMPTY") to TelegramRefusal.Code,
            (400 to "PHONE_CODE_EXPIRED") to TelegramRefusal.CodeExpired,
            (400 to "PASSWORD_HASH_INVALID") to TelegramRefusal.Password,
            (429 to "Too Many Requests: retry after 37") to TelegramRefusal.TooMany(37.seconds),
            (420 to "FLOOD_WAIT_12") to TelegramRefusal.TooMany(12.seconds),
            (429 to "Too Many Requests") to TelegramRefusal.TooMany(null),
            (400 to "CHANNEL_PRIVATE") to TelegramRefusal.Channel,
            (400 to "Chat not found") to TelegramRefusal.Channel,
            (500 to "Request aborted") to TelegramRefusal.Other,
        ).forEach { (said, refusal) -> assertEquals(refusal, telegramRefusal(said.first, said.second).refusal, said.second) }
    }

    @Test fun aDownloadThatFailsForWantOfRoomSaysSo() {
        val said = "File download has failed or was canceled"
        assertEquals(TelegramRefusal.Full, downloadRefusal(400, said, room = 1000, needed = 1001).refusal)
        assertEquals(TelegramRefusal.Other, downloadRefusal(400, said, room = 1001, needed = 1001).refusal)
        assertEquals(TelegramRefusal.Channel, downloadRefusal(400, "CHANNEL_PRIVATE", room = 0, needed = 1).refusal)
    }

    @Test fun whatTelegramSaysToAReportIsKeptApart() {
        val option = ReportOption(byteArrayOf(7), "Scam")
        assertEquals(AdReport.Ask("Why?", listOf(AdReportOption(byteArrayOf(7).toByteString(), "Scam"))), reportOf(ReportSponsoredResultOptionRequired("Why?", arrayOf(option))))
        assertEquals(AdReport.Done, reportOf(ReportSponsoredResultOk()))
        assertEquals(AdReport.NoMoreAds, reportOf(ReportSponsoredResultAdsHidden()))
        assertEquals(AdReport.NeedsPayment, reportOf(ReportSponsoredResultPremiumRequired()))
        assertEquals(AdReport.TooOld, reportOf(ReportSponsoredResultFailed()))
    }

    @Test fun anErrorNeverCarriesASentenceThatCouldQuoteWhatWasSent() {
        assertEquals("Telegram refused: 400 PHONE_CODE_INVALID", telegramRefusal(400, "PHONE_CODE_INVALID").message)
        assertFalse("5511" in telegramRefusal(400, "Wrong phone number +5511999999999").message.orEmpty())
    }

    /** Accepts one SOCKS5 connection, says that it reached Telegram and then nothing more; returns how long the client kept it. */
    private fun ServerSocket.keepOneSilent(): Duration = accept().use { socket ->
        val input = DataInputStream(socket.getInputStream())
        val output = socket.getOutputStream()
        input.skipNBytes(1)
        input.skipNBytes(input.readUnsignedByte().toLong())
        output.write(byteArrayOf(5, 2))
        input.skipNBytes(1)
        input.skipNBytes(input.readUnsignedByte().toLong())
        input.skipNBytes(input.readUnsignedByte().toLong())
        output.write(byteArrayOf(1, 0))
        input.skipNBytes(3)
        input.skipNBytes((if (input.readUnsignedByte() == IPV4) 4L else 16L) + 2)
        output.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        measureTimedValue { input.readAllBytes() }.duration
    }

    // why: past 5 seconds TDLib asks Google for Telegram's addresses, outside the proxy. The connections it makes there cannot be seen from here, but the restart that stops them can
    @Test fun aProxyBehindWhichTelegramIsSilentIsTriedAgainBeforeTheLibraryLooksElsewhere() {
        val folder = Files.createTempDirectory("tyba-telegram")
        val client = clients.create()
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            server.soTimeout = 20_000
            var kept: Result<Duration>? = null
            val proxy = thread { kept = runCatching { server.keepOneSilent() } }
            try {
                runBlocking {
                    client.start(
                        TelegramSetup(checkNotNull(TelegramKey.of("12345", "0123456789abcdef".repeat(2))), folder.toOkioPath(), ByteArray(32), TelegramDevice("Test", "Test", "1")),
                        TelegramRoute.Socks("127.0.0.1", server.localPort, "u", "p"),
                    )
                }
                proxy.join(20_000)
                assertTrue(assertNotNull(kept).getOrThrow() < 5.seconds, "$kept")
            } finally {
                runBlocking { client.stop() }
                folder.toFile().deleteRecursively()
            }
        }
    }

    private companion object {
        const val IPV4 = 1
    }
}
