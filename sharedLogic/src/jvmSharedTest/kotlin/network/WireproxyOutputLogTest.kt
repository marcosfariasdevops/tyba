package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class WireproxyOutputLogTest {
    private val file = File(createTempDirectory("wireproxy-log").toFile(), "logs/wireproxy.log")

    @Test fun `keeps the output and leaves out the lines that name hosts`() {
        WireproxyOutputLog(file).use { log ->
            log.line("DEBUG: peer(Sb5V…0zhI) - Handshake did not complete after 5 seconds, retrying (try 2)")
            log.line("2026/12/16 15:05:04 Resolving address for example.com")
            log.line("2026/12/16 15:05:04 Health metric request: /readyz")
            log.line("ERROR: Failed to read ping response from 1.1.1.1: i/o timeout")
        }
        assertEquals(
            listOf("DEBUG: peer(Sb5V…0zhI) - Handshake did not complete after 5 seconds, retrying (try 2)", "ERROR: Failed to read ping response from 1.1.1.1: i/o timeout"),
            file.readLines(),
        )
    }

    @Test fun `each run replaces the previous run's log`() {
        WireproxyOutputLog(file).use { it.line("first run") }
        WireproxyOutputLog(file).use { it.line("second run") }
        assertEquals(listOf("second run"), file.readLines())
    }

    @Test fun `the log stops growing at its cap`() {
        WireproxyOutputLog(file, maxBytes = 25).use { log -> repeat(10) { log.line("0123456789") } }
        assertEquals(listOf("0123456789", "0123456789"), file.readLines())
    }

    @Test fun `a closed log writes nothing more`() {
        val log = WireproxyOutputLog(file)
        log.line("before")
        log.close()
        log.line("after")
        assertEquals(listOf("before"), file.readLines())
    }

    @Test fun `without a file nothing is written`() {
        WireproxyOutputLog(null).use { it.line("x") }
        assertFalse(file.exists())
    }
}
