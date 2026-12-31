package io.gitlab.marcosfariasdev.tyba.sharedlogic.time

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The platform pieces of the time package (#718): text normal form and the date readers moved out of commonMain. */
class PlatformTimeTest {
    @Test fun decomposesAccentedLettersIntoLetterAndMark() = assertEquals("e" + 0x301.toChar(), decomposeNfd(0xE9.toChar().toString()))

    @Test fun composesALetterAndItsMarksIntoTheAccentedLetter() = assertEquals(0xE9.toChar().toString(), composeNfc("e" + 0x301.toChar()))

    @Test fun localDateOfCutsTheDayInTheGivenZone() {
        val oneAmUtc = 1L * 3_600_000
        assertEquals(LocalDate(1970, 1, 1), localDateOf(oneAmUtc, TimeZone.UTC))
        assertEquals(LocalDate(1969, 12, 31), localDateOf(oneAmUtc, TimeZoneContext.System.get("America/Sao_Paulo")))
    }

    @Test fun cookieExpiryReadsRfc1123AndTheDashedForms() {
        val expected = 1_765_375_800_000L
        assertEquals(expected, parseCookieExpiryMillis("Wed, 10 Dec 2025 14:10:00 GMT"))
        assertEquals(expected, parseCookieExpiryMillis("Wed, 10-Dec-2025 14:10:00 GMT"))
        assertEquals(expected, parseCookieExpiryMillis("Wed, 10-Dec-25 14:10:00 GMT"))
        assertNull(parseCookieExpiryMillis("tomorrow"))
    }

    @Test fun feedDateReadsIsoRfcAndHandWrittenForms() {
        val zones = mapOf("EST" to "-0500")
        val expected = 1_765_375_800_000L
        assertEquals(expected, parseFeedDateMillis("2025-12-10T14:10:00Z", "2025-12-10T14:10:00Z", zones))
        assertEquals(expected, parseFeedDateMillis("2025-12-10T09:10:00-05:00", "2025-12-10T09:10:00-05:00", zones))
        assertEquals(expected, parseFeedDateMillis("Wed, 10 Dec 2025 09:10:00 EST", "Wed, 10 Dec 2025 09:10:00 -0500", zones))
        assertEquals(expected, parseFeedDateMillis("Mon, 10 December 2025 14:10 UTC", "Mon, 10 December 2025 14:10 UTC", zones))
        assertNull(parseFeedDateMillis("soon", "soon", zones))
    }

    @Test fun shortDayNameIsNotEmpty() = assertEquals(false, shortDayName(DayOfWeek.MONDAY).isEmpty())
}
