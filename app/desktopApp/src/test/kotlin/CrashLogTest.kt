package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashEnvironment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashStore
import kotlinx.coroutines.MainScope
import okio.Path.Companion.toOkioPath
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrashLogTest {
    private val store = CrashStore(File(createTempDirectory("crash").toFile(), "crashes").toOkioPath(), { CrashEnvironment("1", "Linux", "pc") })
    private val before = Thread.getDefaultUncaughtExceptionHandler()

    @AfterTest fun restore() = Thread.setDefaultUncaughtExceptionHandler(before)

    @Test fun anUncaughtThrowableOnAnyThreadBecomesAReportAndReachesThePreviousHandler() {
        val seen = mutableListOf<Throwable>()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> seen += e }
        installCrashLog(store, MainScope()) { "notice" }
        val boom = IllegalStateException("boom")
        Thread({ throw boom }, "worker-1").apply {
            start()
            join()
        }
        assertEquals(listOf<Throwable>(boom), seen)
        val report = checkNotNull(store.read(store.reports().single().name))
        assertTrue("thread: worker-1" in report, report)
        assertTrue(store.hasUnseen())
    }

    @Test fun anOutOfMemoryErrorIsFoundThroughCauses() {
        assertTrue(RuntimeException(OutOfMemoryError()).isOutOfMemory())
        assertFalse(RuntimeException("no").isOutOfMemory())
    }
}
