package io.gitlab.marcosfariasdev.tyba.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class UploadsTest {
    @Test fun titlesReachGdbusAsQuotedStrings() {
        assertEquals("'[Live] it\\'s on'", gvariant("[Live] it's on"))
        assertEquals("'a\\\\b\\nc'", gvariant("a\\b\nc"))
    }
}
