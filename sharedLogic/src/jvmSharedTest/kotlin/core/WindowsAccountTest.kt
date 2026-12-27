package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WindowsAccountTest {
    @Test fun theDomainQualifiesTheNameSoALocalAccountOfThatNameIsNotMeant() {
        assertEquals("CORP\\ann", windowsAccountName("ann", "CORP"))
    }

    @Test fun withoutADomainTheNameStandsAlone() {
        assertEquals("ann", windowsAccountName("ann", null))
        assertEquals("ann", windowsAccountName("ann", " "))
    }

    @Test fun withoutANameThereIsNoAccount() {
        assertNull(windowsAccountName(null, "CORP"))
        assertNull(windowsAccountName("", "CORP"))
    }
}
