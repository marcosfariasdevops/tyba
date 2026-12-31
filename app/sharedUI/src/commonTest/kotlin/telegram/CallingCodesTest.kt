package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import io.gitlab.marcosfariasdev.tyba.sharedui.core.regionNames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CallingCodesTest {
    @Test fun aNumberGetsItsCountrysCode() {
        assertEquals("+5511900000000", internationalNumber("BR", "(11) 90000-0000"))
        assertEquals("+12025550123", internationalNumber("US", "202-555-0123"))
    }

    @Test fun theZeroDialledInsideACountryStaysOut() {
        assertEquals("+447700900123", internationalNumber("GB", "07700 900123"))
        assertEquals("+390612345678", internationalNumber("IT", "06 1234 5678"), "Italy's numbers keep theirs")
    }

    @Test fun aNumberWithItsOwnCodeGoesAsItIs() {
        assertEquals("+351912345678", internationalNumber("BR", " +351 912 345 678"))
        assertEquals("+351912345678", internationalNumber(null, "00351912345678"))
    }

    @Test fun whatCannotBeANumberIsNone() {
        assertNull(internationalNumber(null, "11900000000"))
        assertNull(internationalNumber("BR", ""))
        assertNull(internationalNumber("BR", "123"))
        assertNull(internationalNumber("BR", "1234567890123456"))
        assertNull(internationalNumber("AQ", "11900000000"))
    }

    @Test fun nearlyEveryCountryHasACode() {
        val without = regionNames().map { it.first }.filter { callingCode(it) == null }
        assertTrue(without.size < 12, "$without")
    }
}
