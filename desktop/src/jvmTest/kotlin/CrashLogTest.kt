package io.gitlab.marcosfariasdev.tyba.desktop

import java.io.File
import java.time.Instant
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrashLogTest {
    private val file = File(createTempDirectory("crash").toFile(), "tyba/crash.log")

    @Test fun anOutOfMemoryErrorIsWrittenWithTimeThreadAndHeapCap() {
        appendCrash(file, "refresh-1", RuntimeException("wrapped", OutOfMemoryError("Java heap space")), Instant.parse("2026-11-21T10:00:00Z"))
        val log = file.readText()
        assertTrue(log.startsWith("2026-11-21T10:00:00Z [refresh-1] heap cap "), log)
        assertTrue("java.lang.OutOfMemoryError: Java heap space" in log, log)
    }

    @Test fun crashesAppendAndAFullLogStartsOver() {
        appendCrash(file, "a", IllegalStateException("first"))
        appendCrash(file, "b", IllegalStateException("second"))
        assertTrue("first" in file.readText() && "second" in file.readText())
        file.appendText("x".repeat(CRASH_LOG_MAX_BYTES.toInt()))
        appendCrash(file, "c", IllegalStateException("third"))
        assertFalse("first" in file.readText())
        assertTrue("third" in file.readText())
    }

    @Test fun anOutOfMemoryErrorIsFoundThroughCauses() {
        assertTrue(RuntimeException(OutOfMemoryError()).isOutOfMemory())
        assertFalse(RuntimeException("no").isOutOfMemory())
    }
}
