package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import okio.ByteString.Companion.encodeUtf8
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TelegramSettingsTest {
    private val hash = "0123456789abcdef".repeat(2)

    @Test fun aKeyIsANumberAndThirtyTwoHexDigits() {
        assertNotNull(TelegramKey.of(" 12345 ", " ${hash.uppercase()}\n")).let {
            assertEquals(12345, it.id)
            assertEquals(hash, it.hash)
        }
        listOf("" to hash, "0" to hash, "-1" to hash, "x" to hash, "99999999999" to hash, "1" to "", "1" to hash.drop(1), "1" to "g".repeat(32))
            .forEach { (id, h) -> assertNull(TelegramKey.of(id, h), "$id $h") }
    }

    @Test fun theKeyAndTheSessionComeBackAsTheyWereStored() {
        val key = TelegramKey.of("12345", hash)
        assertEquals(key, TelegramKeyPref.decode(TelegramKeyPref.encode(key)))
        val session = assertNotNull(TelegramSessionPref.decode(TelegramSessionPref.encode(TelegramSession(7, "Ana", "c3Q="))))
        assertEquals(TelegramAccount(7, "Ana"), session.account)
        assertEquals("c3Q=", session.storageKey)
        assertNull(TelegramSessionPref.decode("broken"))
        assertNull(TelegramKeyPref.decode("broken"))
    }

    @Test fun thePickedChannelsComeBackAsTheyWereStored() {
        val picks = TelegramPicks(7, listOf(TelegramPick(-100, "Harbor Clips"), TelegramPick(-200, "Paper Press", TelegramContent.COMICS, Audience.ADULT)))
        assertEquals(picks, TelegramPicksPref.decode(TelegramPicksPref.encode(picks)))
        assertEquals(TelegramPick(-100, "Harbor Clips", TelegramContent.AUTOMATIC, Audience.MIXED), picks.channels.first())
        assertNull(TelegramPicksPref.decode("broken"))
    }

    @Test fun noneSyncs() = listOf(TelegramKeyPref, TelegramSessionPref, TelegramPicksPref).forEach { assertEquals(PrefScope.DEVICE, PrefScope.of(it.key), it.key) }

    @Test fun nothingPrivateShowsInText() {
        val texts = listOf(
            TelegramKey.of("12345", hash),
            TelegramSession(7, "Ana", "c3Q="),
            TelegramAccount(7, "Ana"),
            TelegramStep.QrCode("tg://login?token=12345"),
            TelegramStep.Password("Ana"),
            TelegramChannel(7, "Ana"),
            TelegramChannelDetails(7, "Ana".encodeUtf8()),
            TelegramPick(7, "Ana"),
            TelegramMedia(7, 7, TelegramMediaKind.VIDEO, "Ana", "Ana"),
            TelegramPicks(7, listOf(TelegramPick(7, "Ana"))),
            TelegramRoute.Socks("proxy.example", 1, "Ana", "12345"),
        ).map { it.toString() }
        listOf("12345", hash, "Ana", "c3Q=", "7").forEach { secret -> texts.forEach { assertFalse(secret in it, it) } }
    }
}
