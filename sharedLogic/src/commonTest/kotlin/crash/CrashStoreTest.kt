package io.gitlab.marcosfariasdev.tyba.sharedlogic.crash

import okio.Path.Companion.toOkioPath
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class CrashStoreTest {
    private val dir = createTempDirectory("crashes").toFile()
    private var now = Instant.parse("2026-11-21T10:00:00Z")
    private val env = CrashEnvironment("0.7.2", "Linux 6.1", "Test device")
    private val store = CrashStore(File(dir, "crashes").toOkioPath(), { env }, { now })

    @Test fun aReportHasVersionOsDeviceThreadHeapAndTheStackTrace() {
        val name = checkNotNull(store.record("refresh-1", IllegalStateException("boom"), heapCapMb = 2048))
        val text = checkNotNull(store.read(name))
        assertTrue(text.startsWith("tyba crash report\ntime: 2026-11-21T10:00:00Z\napp: 0.7.2\nos: Linux 6.1\ndevice: Test device\nthread: refresh-1\nheap cap: 2048 MB\n\n"), text)
        assertTrue("java.lang.IllegalStateException: boom" in text, text)
    }

    @Test fun reportsListNewestFirstWithTimeAndFirstLine() {
        store.record("a", RuntimeException("first"))
        now = now + 5.seconds
        store.record("b", RuntimeException("second"))
        val list = store.reports()
        assertEquals(listOf("java.lang.RuntimeException: second", "java.lang.RuntimeException: first"), list.map { it.summary })
        assertEquals(Instant.parse("2026-11-21T10:00:05Z"), list[0].time)
    }

    @Test fun twoCrashesInOneMillisecondKeepBoth() {
        store.record("a", RuntimeException("x"))
        store.record("b", RuntimeException("y"))
        assertEquals(2, store.reports().size)
    }

    @Test fun onlyTheNewestTwentyAreKept() {
        repeat(25) { i ->
            now = now + 1.seconds
            store.record("t", RuntimeException("crash $i"))
        }
        val list = store.reports()
        assertEquals(CRASH_REPORTS_KEPT, list.size)
        assertEquals("java.lang.RuntimeException: crash 24", list.first().summary)
        assertEquals("java.lang.RuntimeException: crash 5", list.last().summary)
    }

    @Test fun aCrashIsUnseenUntilAcknowledgedAndDeleteAllClearsEverything() {
        assertFalse(store.hasUnseen())
        store.record("t", RuntimeException("x"))
        assertTrue(store.hasUnseen())
        store.acknowledge()
        assertFalse(store.hasUnseen())
        assertEquals(1, store.reports().size)
        store.record("t", RuntimeException("y"))
        store.deleteAll()
        assertTrue(store.reports().isEmpty())
        assertFalse(store.hasUnseen())
    }

    @Test fun zipHoldsTheChosenReportsAndExtraFiles() {
        val a = checkNotNull(store.record("a", RuntimeException("a")))
        now = now + 1.seconds
        store.record("b", RuntimeException("b"))
        val extra = File(dir, "errors.log").apply { writeText("[sync] x") }
        fun names(bytes: ByteArray) = ZipInputStream(bytes.inputStream()).use { z -> generateSequence { z.nextEntry }.map { it.name }.toList() }
        assertEquals(setOf(a, "errors.log"), names(store.zip(setOf(a), listOf(extra.toOkioPath()))).toSet())
        assertEquals(3, names(store.zip(null, listOf(extra.toOkioPath()))).size)
    }

    @Test fun savingToAnUnwritableDirectoryReturnsNullInsteadOfThrowing() {
        val blocked = CrashStore(File(File(dir, "file").apply { writeText("x") }, "sub").toOkioPath(), { env })
        assertNull(blocked.record("t", RuntimeException("x")))
    }

    @Test fun errorLogRollsOverToTwoFilesAndSilencesRepeats() {
        val log = ErrorLog(File(dir, "logs").toOkioPath(), maxBytes = 200, clock = { now })
        log.log("sync", "same")
        log.log("sync", "same")
        assertEquals(1, log.current.toFile().readText().lines().count { it.contains("[sync] same") })
        now = now + 61.seconds
        log.log("sync", "same")
        assertEquals(2, log.current.toFile().readText().lines().count { it.contains("[sync] same") })
        repeat(20) { i ->
            now = now + 61.seconds
            log.log("ext", "failure number $i " + "x".repeat(50))
        }
        assertTrue(log.previous.toFile().isFile)
        assertTrue(log.current.toFile().length() < 400, "${log.current.toFile().length()}")
        assertEquals(2, log.files().size)
        assertTrue("failure number 19" in log.current.toFile().readText())
    }

    @Test fun theTunnelLogIsExportedAndDeletedWithTheErrorLog() {
        val log = ErrorLog(File(dir, "logs").toOkioPath(), clock = { now })
        assertEquals(File(dir, "logs/wireproxy.log"), log.tunnel.toFile())
        File(dir, "logs").mkdirs()
        log.tunnel.toFile().writeText("handshake\n")
        assertEquals(listOf(log.tunnel), log.files())
        log.deleteAll()
        assertFalse(log.tunnel.toFile().exists())
    }
}
