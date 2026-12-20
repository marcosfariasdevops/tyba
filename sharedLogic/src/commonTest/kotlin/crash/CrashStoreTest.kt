package io.gitlab.marcosfariasdev.tyba.sharedlogic.crash

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.exists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.length
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.testZipEntryNames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class CrashStoreTest {
    private val dir = tempDirectory("crashes")
    private var now = Instant.parse("2026-11-21T10:00:00Z")
    private val env = CrashEnvironment("0.7.2", "Linux 6.1", "Test device")
    private val store = CrashStore(dir / "crashes", { env }, { now })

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
        val extra = (dir / "errors.log").also { it.writeText("[sync] x") }
        fun names(bytes: ByteArray) = testZipEntryNames(bytes)
        assertEquals(setOf(a, "errors.log"), names(store.zip(setOf(a), listOf(extra))).toSet())
        assertEquals(3, names(store.zip(null, listOf(extra))).size)
    }

    @Test fun savingToAnUnwritableDirectoryReturnsNullInsteadOfThrowing() {
        val blocked = CrashStore(((dir / "file").also { it.writeText("x") }) / "sub", { env })
        assertNull(blocked.record("t", RuntimeException("x")))
    }

    @Test fun errorLogRollsOverToTwoFilesAndSilencesRepeats() {
        val log = ErrorLog(dir / "logs", maxBytes = 200, clock = { now })
        log.log("sync", "same")
        log.log("sync", "same")
        assertEquals(1, log.current.readText().lines().count { it.contains("[sync] same") })
        now = now + 61.seconds
        log.log("sync", "same")
        assertEquals(2, log.current.readText().lines().count { it.contains("[sync] same") })
        repeat(20) { i ->
            now = now + 61.seconds
            log.log("ext", "failure number $i " + "x".repeat(50))
        }
        assertTrue(log.previous.isFile())
        assertTrue(log.current.length() < 400, "${log.current.length()}")
        assertEquals(2, log.files().size)
        assertTrue("failure number 19" in log.current.readText())
    }

    @Test fun theTunnelLogIsExportedAndDeletedWithTheErrorLog() {
        val log = ErrorLog(dir / "logs", clock = { now })
        assertEquals(dir / "logs/wireproxy.log", log.tunnel)
        (dir / "logs").mkdirs()
        log.tunnel.writeText("handshake\n")
        assertEquals(listOf(log.tunnel), log.files())
        log.deleteAll()
        assertFalse(log.tunnel.exists())
    }
}
