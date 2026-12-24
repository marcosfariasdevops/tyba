package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.seconds

/** The real library, offline; a sign-in needs a person's account. */
class TdlTelegramClientTest : TelegramClientContract() {
    override fun client(): TelegramClient = TdlTelegramClient.create()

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
            (500 to "Request aborted") to TelegramRefusal.Other,
        ).forEach { (said, refusal) -> assertEquals(refusal, telegramRefusal(said.first, said.second).refusal, said.second) }
    }

    @Test fun anErrorNeverCarriesASentenceThatCouldQuoteWhatWasSent() {
        assertEquals("Telegram refused: 400 PHONE_CODE_INVALID", telegramRefusal(400, "PHONE_CODE_INVALID").message)
        assertFalse("5511" in telegramRefusal(400, "Wrong phone number +5511999999999").message.orEmpty())
    }
}
