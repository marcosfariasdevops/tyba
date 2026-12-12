package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WatchInviteTest {
    private val invite = WatchInvite(
        "ae".repeat(32),
        "AAAAAAAAAAAAAAAAAAAAAA",
        123456L,
        "Ana & 李 +",
        listOf("127.0.0.1:47111", "[::1]:47111", "tyba.example.ts.net"),
    )

    @Test fun roundTripsEncodedValuesAndAddresses() {
        assertEquals(invite, WatchInvite.parse(invite.encode()))
        assertEquals(invite, WatchInvite.parse(invite.encode() + "&a=host%3A99999"))
    }

    @Test fun refusesOtherLinksMissingFieldsAndInvalidAddresses() {
        assertNull(WatchInvite.parse(invite.encode().replace("://watch?", "://pair?")))
        for (key in listOf("f", "t", "e", "n", "a")) {
            val params = invite.encode().substringAfter('?').split('&').filterNot { it.startsWith("$key=") }
            assertNull(WatchInvite.parse("tyba://watch?" + params.joinToString("&")), key)
        }
        assertNull(WatchInvite.parse(invite.copy(addresses = listOf("host:0", "two words")).encode()))
        assertNull(WatchInvite.parse(invite.copy(fingerprint = "ae").encode()))
        assertNull(WatchInvite.parse(invite.copy(token = "invalid").encode()))
    }
}
