package io.gitlab.marcosfariasdev.tyba.desktop.player

import kotlin.test.Test
import kotlin.test.assertEquals

class MpvNetworkTimeoutTest {
    @Test fun mpvGivesUpOnAServerThatSendsNothing() {
        assertEquals("20", MPV_OPTIONS["network-timeout"])
    }
}
